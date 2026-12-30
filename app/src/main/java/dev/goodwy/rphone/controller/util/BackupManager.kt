package dev.goodwy.rphone.controller.util

import android.content.Context
import androidx.core.net.toUri
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.rphone.modal.`interface`.IContactsRepository
import org.json.JSONArray
import org.json.JSONObject
import org.koin.core.context.GlobalContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import dev.goodwy.rphone.modal.data.Contact
import dev.goodwy.rphone.view.screen.settings.setExtraLauncherAliasEnabled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.UUID
import androidx.core.content.edit
import androidx.documentfile.provider.DocumentFile
import dev.goodwy.rphone.BuildConfig

object BackupManager {

    const val BACKUP_VERSION = BuildConfig.VERSION_CODE
    private const val PREF_RECORDER_MAIN = "rillcallrecorder_prefs"
    private const val PREF_RECORDER_SORT = "sort_config"
    private const val PREF_RECORDER_DURATION = "recording_duration"
    private const val PREF_RECORDER_FAV = "home_favourites"
    private const val PREF_RECORDER_NOTES = "recording_notes"
    private const val DIR_RECORDER_PREFS = "recorder_prefs"
    private const val DIR_RECORDINGS = "recordings"

    private val RECORDER_PREFS_RAW = listOf(
        PREF_RECORDER_MAIN,
        PREF_RECORDER_SORT,
        PREF_RECORDER_DURATION,
    )

    private val backupJson = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private fun isCallingCardKey(key: String): Boolean =
        key.startsWith(PreferenceManager.CONTACT_BACKGROUND_PREFIX) ||
                key.startsWith(PreferenceManager.CALLING_CARD_STYLE_PREFIX)

    private fun isExcludedFromSettingsBackup(key: String): Boolean =
        isCallingCardKey(key) ||
                key == PreferenceManager.KEY_MANUAL_BACKUP_ENCRYPTION_MODE ||
                key == PreferenceManager.KEY_AUTO_BACKUP_ENCRYPTION_MODE

    sealed class BackupEncryptionConfig {
        data object None : BackupEncryptionConfig()
        class Passphrase(val passphrase: CharArray) : BackupEncryptionConfig()
        data object Keystore : BackupEncryptionConfig()
    }

    data class BackupContents(
        val version: Int = 0,
        val createdAt: Long = 0L,
        val hasSettings: Boolean = false,
        val hasCallBackgrounds: Boolean = false,
        val hasNotes: Boolean = false,
        val hasContacts: Boolean = false,
        val hasPrivateContacts: Boolean = false,
        val hasCallLogs: Boolean = false,
        val hasRecordings: Boolean = false,
        val encryptionMode: BackupEncryptionMode = BackupEncryptionMode.NONE,
    )

    fun getBackupDir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(base, "Backups")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun writeBackup(
        context: Context,
        outputStream: OutputStream,
        backupSettings: Boolean = true,
        backupCallBackgrounds: Boolean = true,
        backupNotes: Boolean = true,
        backupContacts: Boolean = false,
        backupPrivateContacts: Boolean = false,
        backupCallLogs: Boolean = false,
        backupRecordings: Boolean = false,
        encryption: BackupEncryptionConfig = BackupEncryptionConfig.None,
    ): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val targetStream: OutputStream = when (encryption) {
                is BackupEncryptionConfig.None -> outputStream
                is BackupEncryptionConfig.Passphrase ->
                    BackupCrypto.openPassphraseEncryptingStream(outputStream, encryption.passphrase)
                is BackupEncryptionConfig.Keystore -> {
                    val publicKey = BackupKeystoreManager.getOrCreateBackupPublicKey(context)
                    BackupCrypto.openKeystoreEncryptingStream(outputStream, publicKey)
                }
            }
            ZipOutputStream(targetStream).use { zip ->
                // 0. Version
                val versionJson = JSONObject().apply {
                    put("version", BACKUP_VERSION)
                    put("createdAt", System.currentTimeMillis())
                }.toString()
                zip.putNextEntry(ZipEntry("backup_version.json"))
                zip.write(versionJson.toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                if (backupSettings) {
                    // 1. Backup Preferences
                    val manager = PreferenceManager(context)
                    val allPrefs = manager.getAllPreferences()
                    val filtered = allPrefs.filterKeys { !isExcludedFromSettingsBackup(it) }
                    val prefsJson = prefsToJson(filtered)
                    zip.putNextEntry(ZipEntry("prefs.json"))
                    zip.write(prefsJson.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()

                    // 2. Backup custom font if set
                    try {
                        val fontFile = File(context.filesDir, "custom_font.ttf")
                        if (fontFile.exists() && fontFile.isFile && fontFile.length() > 0) {
                            zip.putNextEntry(ZipEntry("custom_font.ttf"))
                            FileInputStream(fontFile).use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    } catch (_: Exception) {}
                }

                // 3. Backup call backgrounds
                if (backupCallBackgrounds) {
                    val manager = PreferenceManager(context)
                    val allPrefs = manager.getAllPreferences()
                    val filtered = allPrefs.filterKeys { isCallingCardKey(it) }
                    if (filtered.isNotEmpty()) {
                        val json = prefsToJson(filtered)
                        zip.putNextEntry(ZipEntry("calling_cards.json"))
                        zip.write(json.toByteArray(Charsets.UTF_8))
                        zip.closeEntry()
                    }
                    CallBackgroundStore.exportBackgroundsToZip(context, zip)
                }

                // 4. Backup call notes
                if (backupNotes) {
                    val notesDir = NoteManager.getNotesDir(context)
                    notesDir.listFiles()?.filter { it.extension == "txt" }?.forEach { noteFile ->
                        zip.putNextEntry(ZipEntry("notes/${noteFile.name}"))
                        FileInputStream(noteFile).use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }

                // 5. Backup contacts
                if (backupContacts || backupPrivateContacts) {
                    val contactsRepo = runCatching { GlobalContext.get().get<IContactsRepository>() }.getOrNull()
                    if (contactsRepo == null) {
                        android.util.Log.e("BackupManager", "IContactsRepository not registered")
                    } else {
                        if (backupContacts) {
                            val publicContacts = contactsRepo.getContactsFull(includePrivate = false, includeHidden = false)
                            if (publicContacts.isNotEmpty()) {
                                writeContactsToZip(context, zip, "contacts/contacts.json", publicContacts, "contacts/photos/")
                            }
                        }
                        if (backupPrivateContacts) {
                            val privateContacts = contactsRepo.getPrivateContacts()
                            if (privateContacts.isNotEmpty()) {
                                writeContactsToZip(context, zip, "contacts/private_contacts.json", privateContacts, "contacts/private_photos/")
                            }
                        }
                    }
                }

                // 5. Backup call logs
                if (backupCallLogs) {
                    try {
                        val cursor = context.contentResolver.query(
                            android.provider.CallLog.Calls.CONTENT_URI,
                            arrayOf(
                                android.provider.CallLog.Calls.NUMBER,
                                android.provider.CallLog.Calls.CACHED_NAME,
                                android.provider.CallLog.Calls.TYPE,
                                android.provider.CallLog.Calls.DATE,
                                android.provider.CallLog.Calls.DURATION,
                                android.provider.CallLog.Calls.PHONE_ACCOUNT_ID,
                                android.provider.CallLog.Calls.IS_READ,
                                android.provider.CallLog.Calls.NEW
                            ),
                            null,
                            null,
                            "${android.provider.CallLog.Calls.DATE} DESC"
                        )
                        cursor?.use { c ->
                            val numIdx = c.getColumnIndex(android.provider.CallLog.Calls.NUMBER)
                            val nameIdx = c.getColumnIndex(android.provider.CallLog.Calls.CACHED_NAME)
                            val typeIdx = c.getColumnIndex(android.provider.CallLog.Calls.TYPE)
                            val dateIdx = c.getColumnIndex(android.provider.CallLog.Calls.DATE)
                            val durIdx = c.getColumnIndex(android.provider.CallLog.Calls.DURATION)
                            val accIdx = c.getColumnIndex(android.provider.CallLog.Calls.PHONE_ACCOUNT_ID)
                            val isReadIdx = c.getColumnIndex(android.provider.CallLog.Calls.IS_READ)
                            val newIdx = c.getColumnIndex(android.provider.CallLog.Calls.NEW)

                            val jsonArray = JSONArray()
                            while (c.moveToNext()) {
                                val obj = JSONObject()
                                if (numIdx >= 0) obj.put("number", c.getString(numIdx) ?: "")
                                if (nameIdx >= 0 && !c.isNull(nameIdx)) obj.put("cachedName", c.getString(nameIdx))
                                if (typeIdx >= 0) obj.put("type", c.getInt(typeIdx))
                                if (dateIdx >= 0) obj.put("date", c.getLong(dateIdx))
                                if (durIdx >= 0) obj.put("duration", c.getLong(durIdx))
                                if (accIdx >= 0 && !c.isNull(accIdx)) obj.put("phoneAccountId", c.getString(accIdx))
                                if (isReadIdx >= 0) obj.put("isRead", c.getInt(isReadIdx))
                                if (newIdx >= 0) obj.put("isNew", c.getInt(newIdx))
                                jsonArray.put(obj)
                            }
                            if (jsonArray.length() > 0) {
                                zip.putNextEntry(ZipEntry("call_logs/call_logs.json"))
                                zip.write(jsonArray.toString().toByteArray(Charsets.UTF_8))
                                zip.closeEntry()
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("BackupManager", "Failed to backup call logs", e)
                    }
                }

                // 6. Backup Recordings
                if (backupRecordings) {
                    backupRecorderPrefsToZip(context, zip)
                    backupRecordingsToZip(context, zip)
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun backupRecorderPrefsToZip(context: Context, zip: ZipOutputStream) {
        RECORDER_PREFS_RAW.forEach { prefName ->
            val prefs = context.getSharedPreferences(prefName, Context.MODE_PRIVATE)
            if (prefs.all.isNotEmpty()) {
                val safeMap: Map<String, Any> = prefs.all.entries.associate { (k, v) ->
                    k to (v ?: "")
                }
                val json = prefsToJson(safeMap)
                zip.putNextEntry(ZipEntry("$DIR_RECORDER_PREFS/$prefName.json"))
                zip.write(json.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }

    private fun backupRecordingsToZip(context: Context, zip: ZipOutputStream) {
        if (!RecorderBridge.isAvailable) return

        val backedUpNames = mutableSetOf<String>()
        val metaArray = JSONArray()
        val favPrefs = context.getSharedPreferences(PREF_RECORDER_FAV, Context.MODE_PRIVATE)
        val notesPrefs = context.getSharedPreferences(PREF_RECORDER_NOTES, Context.MODE_PRIVATE)
        val authority = RecorderBridge.authority(context)

        fun archive(name: String, openInput: () -> java.io.InputStream, uriString: String?) {
            if (!backedUpNames.add(name)) return
            try {
                zip.putNextEntry(ZipEntry("$DIR_RECORDINGS/$name"))
                openInput().use { it.copyTo(zip) }
                zip.closeEntry()

                val isFav = uriString?.let { favPrefs.getBoolean(it, false) } ?: false
                val note = uriString?.let { notesPrefs.getString(it, "") } ?: ""
                if (isFav || note.isNotBlank()) {
                    val item = JSONObject()
                    item.put("fileName", name)
                    item.put("isFavourite", isFav)
                    item.put("noteText", note)
                    metaArray.put(item)
                }
            } catch (_: Exception) { }
        }

        // Private folder
        RecorderBridge.privateDir(context).listFiles()?.filter { it.isFile }?.forEach { f ->
            val uri = runCatching {
                androidx.core.content.FileProvider.getUriForFile(context, authority, f).toString()
            }.getOrNull()
            archive(f.name, { FileInputStream(f) }, uri)
        }

        // The SAF folder, if the user has selected it
        RecorderBridge.folderUri(context)?.let { treeUri ->
            runCatching {
                val dir = DocumentFile.fromTreeUri(context, treeUri)
                dir?.listFiles()?.filter { it.isFile && it.name != null }?.forEach { doc ->
                    val name = doc.name!!
                    archive(
                        name,
                        { context.contentResolver.openInputStream(doc.uri) ?: throw java.io.FileNotFoundException() },
                        doc.uri.toString()
                    )
                }
            }
        }

        if (metaArray.length() > 0) {
            zip.putNextEntry(ZipEntry("$DIR_RECORDINGS/recordings_meta.json"))
            zip.write(metaArray.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    private fun writeContactsToZip(
        context: Context,
        zip: ZipOutputStream,
        jsonEntryName: String,
        contacts: List<Contact>,
        photosDir: String,
    ) {
        val photoByIndex = mutableMapOf<Int, Pair<String, ByteArray>>()
        contacts.forEachIndexed { index, c ->
            val uri = c.photoUri ?: return@forEachIndexed
            val bytes = readPhotoBytes(context, uri) ?: return@forEachIndexed
            val fileName = "photo_${index}_${UUID.randomUUID()}.jpg"
            photoByIndex[index] = fileName to bytes
        }
        // Save the photo
        photoByIndex.forEach { (_, pair) ->
            val (name, bytes) = pair
            zip.putNextEntry(ZipEntry("$photosDir$name"))
            zip.write(bytes)
            zip.closeEntry()
        }
        // We serialize it with photoUri = "photo:<name>" (an indicator that this is a local photo in the ZIP file)
        val sanitized = contacts.mapIndexed { index, c ->
            val marker = photoByIndex[index]?.first?.let { "photo:$it" }
            c.copy(photoUri = marker)
        }
        val json = backupJson.encodeToString(sanitized)
        zip.putNextEntry(ZipEntry(jsonEntryName))
        zip.write(json.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun readPhotoBytes(context: Context, uriString: String): ByteArray? {
        if (uriString.startsWith("photo:")) return null
        return try {
            val uri = uriString.toUri()
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (_: Exception) { null }
    }

    suspend fun createBackup(
        context: Context,
        backupSettings: Boolean = true,
        backupCallBackgrounds: Boolean = true,
        backupNotes: Boolean = true,
        backupContacts: Boolean = false,
        backupPrivateContacts: Boolean = false,
        backupCallLogs: Boolean = false,
        backupRecordings: Boolean = false,
        encryption: BackupEncryptionConfig = BackupEncryptionConfig.None,
    ): File? = withContext(Dispatchers.IO) {
        return@withContext try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val backupFile = File(
                getBackupDir(
                    context
                ), "RPhone_Backup_$timestamp.rphone")
            val ok = FileOutputStream(backupFile).use { outputStream ->
                writeBackup(
                    context = context,
                    outputStream = outputStream,
                    backupSettings = backupSettings,
                    backupCallBackgrounds = backupCallBackgrounds,
                    backupNotes = backupNotes,
                    backupContacts = backupContacts,
                    backupPrivateContacts = backupPrivateContacts,
                    backupCallLogs = backupCallLogs,
                    backupRecordings = backupRecordings,
                    encryption = encryption,
                )
            }
            if (ok) {
                backupFile
            } else {
                runCatching { backupFile.delete() }
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun probeBackup(backupFile: File): BackupCrypto.BackupProbe = BackupCrypto.probe(backupFile)

    private fun openZipInputStream(
        backupFile: File,
        encryptedHeader: BackupCrypto.BackupHeader?,
        dek: ByteArray?,
    ): ZipInputStream {
        return if (encryptedHeader != null && dek != null) {
            ZipInputStream(BackupCrypto.openDecryptingStream(backupFile, encryptedHeader, dek))
        } else {
            ZipInputStream(FileInputStream(backupFile))
        }
    }

    fun inspectBackup(
        backupFile: File,
        encryptedHeader: BackupCrypto.BackupHeader? = null,
        dek: ByteArray? = null,
    ): BackupContents {
        var version = 0
        var createdAt = 0L
        var hasSettings = false
        var hasCallBackgrounds = false
        var hasNotes = false
        var hasContacts = false
        var hasPrivateContacts = false
        var hasCallLogs = false
        var hasRecordings = false

        val mode = when (encryptedHeader) {
            is BackupCrypto.BackupHeader.Passphrase -> BackupEncryptionMode.PASSPHRASE
            is BackupCrypto.BackupHeader.Keystore -> BackupEncryptionMode.KEYSTORE
            null -> BackupEncryptionMode.NONE
        }

        try {
            openZipInputStream(backupFile, encryptedHeader, dek).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    when {
                        name == "backup_version.json" -> {
                            val json = runCatching { JSONObject(zip.readBytes().toString(Charsets.UTF_8)) }.getOrNull()
                            version = json?.optInt("version", 0) ?: 0
                            createdAt = json?.optLong("createdAt", 0L) ?: 0L
                        }
                        name == "prefs.json" -> {
                            hasSettings = true
                        }
                        name == "calling_cards.json" -> {
                            hasCallBackgrounds = true
                        }
                        name.startsWith("call_backgrounds/") -> {
                            hasCallBackgrounds = true
                        }
                        name.startsWith("notes/") -> {
                            hasNotes = true
                        }
                        name == "contacts/contacts.json" -> {
                            hasContacts = isNonEmptyJsonArray(zip)
                        }
                        name == "contacts/private_contacts.json" -> {
                            hasPrivateContacts = isNonEmptyJsonArray(zip)
                        }
                        name == "call_logs/call_logs.json" -> {
                            hasCallLogs = isNonEmptyJsonArray(zip)
                        }
                        name.startsWith("$DIR_RECORDINGS/") -> {
                            if (!name.endsWith("/") && !name.endsWith(".json")) hasRecordings = true
                        }
                        name.startsWith("$DIR_RECORDER_PREFS/") -> {
                            if (!name.endsWith("/")) hasRecordings = true
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } catch (_: Exception) {}

        return BackupContents(
            version = version,
            createdAt = createdAt,
            hasSettings = hasSettings,
            hasCallBackgrounds = hasCallBackgrounds,
            hasNotes = hasNotes,
            hasContacts = hasContacts,
            hasPrivateContacts = hasPrivateContacts,
            hasCallLogs = hasCallLogs,
            hasRecordings = hasRecordings,
            encryptionMode = mode,
        )
    }

    private fun isNonEmptyJsonArray(zip: ZipInputStream): Boolean {
        val reader = zip.bufferedReader(Charsets.UTF_8)
        val first = reader.read()
        if (first != '['.code) return false
        var c: Int
        while (reader.read().also { c = it } != -1) {
            if (c == ']'.code) return false
            if (!c.toChar().isWhitespace()) return true
        }
        return false
    }

    suspend fun restoreBackup(
        context: Context,
        backupFile: File,
        restoreSettings: Boolean = true,
        restoreCallBackgrounds: Boolean = true,
        restoreNotes: Boolean = true,
        restoreContacts: Boolean = true,
        restorePrivateContacts: Boolean = true,
        restoreCallLogs: Boolean = true,
        restoreRecordings: Boolean = false,
        encryptedHeader: BackupCrypto.BackupHeader? = null,
        dek: ByteArray? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            var restoredAny = false
            var backgroundsRestored = false
            var settingsRestored = false
            var recordingsRestoredCount = 0
            var restoredRecordingsMetaJson: String? = null

            // 1: Photos for keepsakes (map name -> bytes)
            val photos = mutableMapOf<String, ByteArray>()
            openZipInputStream(backupFile, encryptedHeader, dek).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name.startsWith("contacts/photos/") ||
                        entry.name.startsWith("contacts/private_photos/")) {
                        val name = entry.name.substringAfterLast('/')
                        photos[name] = zip.readBytes()
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }

            val safTargetDir: DocumentFile? = run {
                if (!restoreRecordings || !RecorderBridge.isAvailable) return@run null
                if (!RecorderBridge.isSafFolderMode(context)) return@run null
                val folderUri = RecorderBridge.folderUri(context) ?: return@run null
                try {
                    val dir = DocumentFile.fromTreeUri(context, folderUri)
                    if (dir != null && dir.exists() && dir.canWrite()) dir else null
                } catch (_: Exception) { null }
            }
            val useSaf = safTargetDir != null

            // 2: Everything else
            openZipInputStream(backupFile, encryptedHeader, dek).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    when {
                        name == "prefs.json" -> {
                            if (restoreSettings) {
                                val json = zip.readBytes().toString(Charsets.UTF_8)
                                restorePrefs(context, json)
                                settingsRestored = true
                                restoredAny = true
                            }
                        }
                        name == "custom_font.ttf" -> {
                            if (restoreSettings) {
                                val fontFile = File(context.filesDir, "custom_font.ttf")
                                fontFile.parentFile?.mkdirs()
                                FileOutputStream(fontFile).use { zip.copyTo(it) }
                                PreferenceManager(context)
                                    .setString(PreferenceManager.KEY_CUSTOM_FONT_PATH, fontFile.absolutePath)
                                restoredAny = true
                            }
                        }

                        name == "calling_cards.json" -> {
                            if (restoreCallBackgrounds) {
                                val json = zip.readBytes().toString(Charsets.UTF_8)
                                restorePrefs(context, json)
                                restoredAny = true
                            }
                        }
                        name.startsWith("call_backgrounds/") -> {
                            if (restoreCallBackgrounds) {
                                val fileName = entry.name.removePrefix("call_backgrounds/")
                                if (fileName.isNotEmpty()) {
                                    val ok = CallBackgroundStore.importBackgroundEntry(context, fileName, zip)
                                    if (ok) {
                                        backgroundsRestored = true
                                        restoredAny = true
                                    }
                                }
                            }
                        }

                        name.startsWith("notes/") -> {
                            if (restoreNotes) {
                                val fileName = name.removePrefix("notes/")
                                if (fileName.isNotEmpty()) {
                                    val notesDir = NoteManager.getNotesDir(context)
                                    val noteFile = File(notesDir, fileName)
                                    if (noteFile.canonicalPath.startsWith(notesDir.canonicalPath + File.separator)) {
                                        noteFile.parentFile?.mkdirs()
                                        FileOutputStream(noteFile).use { zip.copyTo(it) }
                                        restoredAny = true
                                    }
                                }
                            }
                        }

                        name == "contacts/contacts.json" -> {
                            if (restoreContacts) {
                                val json = zip.readBytes().toString(Charsets.UTF_8)
                                val ok = runCatching { restoreContactsFromJson(context, json, photos, isPrivate = false) }
                                    .onFailure { android.util.Log.e("BackupManager", "Failed to restore contacts", it) }
                                    .isSuccess
                                if (ok) restoredAny = true
                            }
                        }
                        name == "contacts/private_contacts.json" -> {
                            if (restorePrivateContacts) {
                                val json = zip.readBytes().toString(Charsets.UTF_8)
                                val ok = runCatching { restoreContactsFromJson(context, json, photos, isPrivate = true) }
                                    .onFailure { android.util.Log.e("BackupManager", "Failed to restore contacts", it) }
                                    .isSuccess
                                if (ok) restoredAny = true
                            }
                        }

                        name == "call_logs/call_logs.json" -> {
                            if (restoreCallLogs) {
                                try {
                                    val jsonStr = zip.readBytes().toString(Charsets.UTF_8)
                                    val jsonArray = JSONArray(jsonStr)

                                    val existingKeys = mutableSetOf<String>()
                                    try {
                                        val cursor = context.contentResolver.query(
                                            android.provider.CallLog.Calls.CONTENT_URI,
                                            arrayOf(
                                                android.provider.CallLog.Calls.NUMBER,
                                                android.provider.CallLog.Calls.DATE,
                                                android.provider.CallLog.Calls.TYPE
                                            ),
                                            null,
                                            null,
                                            null
                                        )
                                        cursor?.use { c ->
                                            val numIdx = c.getColumnIndex(android.provider.CallLog.Calls.NUMBER)
                                            val dateIdx = c.getColumnIndex(android.provider.CallLog.Calls.DATE)
                                            val typeIdx = c.getColumnIndex(android.provider.CallLog.Calls.TYPE)
                                            while (c.moveToNext()) {
                                                val num = if (numIdx >= 0) c.getString(numIdx) ?: "" else ""
                                                val date = if (dateIdx >= 0) c.getLong(dateIdx) else 0L
                                                val type = if (typeIdx >= 0) c.getInt(typeIdx) else 0
                                                existingKeys.add("$num|$date|$type")
                                            }
                                        }
                                    } catch (_: Exception) {}

                                    for (i in 0 until jsonArray.length()) {
                                        val obj = jsonArray.getJSONObject(i)
                                        val number = obj.optString("number", "")
                                        val date = obj.optLong("date", 0L)
                                        val type = obj.optInt("type", 1)
                                        val key = "$number|$date|$type"
                                        if (!existingKeys.contains(key)) {
                                            val values = android.content.ContentValues().apply {
                                                put(android.provider.CallLog.Calls.NUMBER, number)
                                                if (obj.has("cachedName")) {
                                                    put(android.provider.CallLog.Calls.CACHED_NAME, obj.getString("cachedName"))
                                                }
                                                put(android.provider.CallLog.Calls.TYPE, type)
                                                put(android.provider.CallLog.Calls.DATE, date)
                                                put(android.provider.CallLog.Calls.DURATION, obj.optLong("duration", 0L))
                                                if (obj.has("phoneAccountId")) {
                                                    put(android.provider.CallLog.Calls.PHONE_ACCOUNT_ID, obj.getString("phoneAccountId"))
                                                }
                                                if (obj.has("isRead")) {
                                                    put(android.provider.CallLog.Calls.IS_READ, obj.getInt("isRead"))
                                                }
                                                if (obj.has("isNew")) {
                                                    put(android.provider.CallLog.Calls.NEW, obj.getInt("isNew"))
                                                }
                                            }
                                            try {
                                                context.contentResolver.insert(android.provider.CallLog.Calls.CONTENT_URI, values)
                                                existingKeys.add(key)
                                            } catch (e: Exception) {
                                                android.util.Log.e("BackupManager", "Failed to insert call log entry", e)
                                            }
                                        }
                                    }
                                    restoredAny = true
                                } catch (e: Exception) {
                                    android.util.Log.e("BackupManager", "Failed to restore call logs", e)
                                }
                            }
                        }

                        name.startsWith("$DIR_RECORDER_PREFS/") && name.endsWith(".json") -> {
                            if (restoreRecordings) {
                                val prefName = name.removePrefix("$DIR_RECORDER_PREFS/").removeSuffix(".json")
                                val json = zip.readBytes().toString(Charsets.UTF_8)
                                restoreRawPrefs(context, prefName, json)
                                restoredAny = true
                            }
                        }
                        name == "$DIR_RECORDINGS/recordings_meta.json" -> {
                            if (restoreRecordings) {
                                restoredRecordingsMetaJson = zip.readBytes().toString(Charsets.UTF_8)
                                restoredAny = true
                            }
                        }
                        name.startsWith("$DIR_RECORDINGS/") -> {
                            if (restoreRecordings && RecorderBridge.isAvailable) {
                                val fileName = name.removePrefix("$DIR_RECORDINGS/")
                                if (fileName.isNotEmpty() && !fileName.endsWith(".json") && !fileName.contains("..")) {
                                    val ok = if (useSaf) {
                                        restoreRecordingToSaf(context, safTargetDir, fileName, zip)
                                    } else {
                                        restoreRecordingToPrivate(context, fileName, zip)
                                    }
                                    if (ok) {
                                        recordingsRestoredCount++
                                        restoredAny = true
                                    }
                                }
                            }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }

            // 1. Set to PRIVATE mode, since the entries have been restored to the private folder
            if (recordingsRestoredCount > 0 && restoreRecordings && !useSaf) {
                RecorderBridge.forcePrivateMode(context)
            }

            // 2. Re-linking favorites/notes to current URIs
            if (!restoredRecordingsMetaJson.isNullOrBlank() && restoreRecordings && RecorderBridge.isAvailable) {
                runCatching {
                    val metaArray = JSONArray(restoredRecordingsMetaJson)
                    val favPrefs = context.getSharedPreferences(PREF_RECORDER_FAV, Context.MODE_PRIVATE)
                    val notesPrefs = context.getSharedPreferences(PREF_RECORDER_NOTES, Context.MODE_PRIVATE)
                    val favEd = favPrefs.edit()
                    val notesEd = notesPrefs.edit()
                    val authority = RecorderBridge.authority(context)
                    val privateDir = RecorderBridge.privateDir(context)

                    for (i in 0 until metaArray.length()) {
                        val item = metaArray.getJSONObject(i)
                        val fileName = item.optString("fileName", "")
                        if (fileName.isEmpty() || fileName.contains("..")) continue

                        val uri: String? = if (useSaf) {
                            safTargetDir.findFile(fileName)?.uri?.toString()
                        } else {
                            val localFile = File(privateDir, fileName)
                            if (localFile.exists())
                                androidx.core.content.FileProvider
                                    .getUriForFile(context, authority, localFile).toString()
                            else null
                        }

                        if (uri.isNullOrEmpty()) continue
                        if (item.optBoolean("isFavourite", false)) favEd.putBoolean(uri, true)
                        val note = item.optString("noteText", "")
                        if (note.isNotEmpty()) notesEd.putString(uri, note)
                    }
                    favEd.apply()
                    notesEd.apply()
                }
            }

            if (settingsRestored) {
                val manager = PreferenceManager(context)
                try {
                    val enabled = manager.getBoolean(PreferenceManager.KEY_CONTACTS_LAUNCHER_ICON_ENABLED, true)
                    setExtraLauncherAliasEnabled(context, enabled)
                } catch (e: Exception) {
                    android.util.Log.e("BackupManager", "Failed to apply contacts alias", e)
                }
            }

            if (backgroundsRestored) remapBackgroundPaths(context)
            restoredAny
        } catch (_: Exception) { false }
    }

    private fun restoreRecordingToPrivate(
        context: Context,
        fileName: String,
        zip: ZipInputStream
    ): Boolean {
        return try {
            val privateDir = RecorderBridge.privateDir(context)
            val target = File(privateDir, fileName)
            target.parentFile?.mkdirs()
            FileOutputStream(target).use { zip.copyTo(it) }
            true
        } catch (_: Exception) { false }
    }

    private fun restoreRecordingToSaf(
        context: Context,
        safDir: DocumentFile,
        fileName: String,
        zip: ZipInputStream
    ): Boolean {
        return try {
            // Удаляем существующий файл — иначе createFile сделает "name (1).ext"
            safDir.findFile(fileName)?.delete()

            val newDoc = safDir.createFile(mimeFromExtension(fileName), fileName) ?: return false
            context.contentResolver.openOutputStream(newDoc.uri)?.use { out ->
                zip.copyTo(out)
            } ?: return false
            true
        } catch (_: Exception) { false }
    }

    private fun mimeFromExtension(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "m4a"  -> "audio/mp4"
            "aac"  -> "audio/aac"
            "mp3"  -> "audio/mpeg"
            "opus" -> "audio/opus"
            "ogg"  -> "audio/ogg"
            "flac" -> "audio/flac"
            "wav"  -> "audio/wav"
            "amr"  -> "audio/amr"
            "3gp"  -> "audio/3gpp"
            "webm" -> "audio/webm"
            else   -> "audio/*"
        }
    }

    private fun restoreRawPrefs(context: Context, prefName: String, json: String) {
        try {
            val prefs = context.getSharedPreferences(prefName, Context.MODE_PRIVATE)
            val raw = JSONObject(json)
            val jsonObj = if (raw.has("data")) raw.getJSONObject("data") else raw
            val meta = if (raw.has("meta")) raw.getJSONObject("meta") else JSONObject()

            val excluded: Set<String> = if (prefName == PREF_RECORDER_MAIN) {
                setOf(
                    "storage_mode",
                    "recording_folder_uri",
                    "shizuku_auth_key",
                    "disclaimer_accepted",
                    "welcome_shown"
                )
            } else emptySet()

            val incomingKeys: Set<String> = jsonObj.keys().asSequence().toSet()

            val existingKeys: Set<String> = prefs.all.keys.toSet()
            val keysToRemove: Set<String> = existingKeys - incomingKeys - excluded

            prefs.edit {
                for (key in keysToRemove) remove(key)

                for (key in incomingKeys) {
                    if (key in excluded) continue
                    val type = meta.optString(key, "")
                    when (type) {
                        "boolean" -> putBoolean(key, jsonObj.getBoolean(key))
                        "int"     -> putInt(key, jsonObj.getInt(key))
                        "long"    -> putLong(key, jsonObj.getLong(key))
                        "float"   -> putFloat(key, jsonObj.getDouble(key).toFloat())
                        "string"  -> putString(key, jsonObj.optString(key, ""))
                        "string_set" -> {
                            val arr = jsonObj.optJSONArray(key)
                            if (arr != null) {
                                val set = mutableSetOf<String>()
                                for (i in 0 until arr.length()) set.add(arr.getString(i))
                                putStringSet(key, set)
                            }
                        }
                        else -> {
                            when (val v = jsonObj.get(key)) {
                                is Boolean -> putBoolean(key, v)
                                is Int     -> putInt(key, v)
                                is Long    -> putLong(key, v)
                                is Double  -> putFloat(key, v.toFloat())
                                is String  -> putString(key, v)
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private suspend fun restoreContactsFromJson(
        context: Context,
        json: String,
        photos: Map<String, ByteArray>,
        isPrivate: Boolean,
    ) {
        val contactsList: List<Contact> = backupJson.decodeFromString(json)
        val contactsRepo = runCatching { GlobalContext.get().get<IContactsRepository>() }.getOrNull()
            ?: return

        val existing = contactsRepo.getContactsFull(includePrivate = true, includeHidden = true).toMutableList()

        contactsList.forEach { c ->
            // 1. Restoring Photos: photoUri = "photo:<name>" -> filesDir/<name>
            val localPhotoUri = c.photoUri?.takeIf { it.startsWith("photo:") }?.let { marker ->
                val fileName = marker.removePrefix("photo:")
                val bytes = photos[fileName] ?: return@let null
                val target = File(context.filesDir, "restored_contacts/$fileName")
                target.parentFile?.mkdirs()
                target.writeBytes(bytes)
                target.toUri().toString()
            } ?: c.photoUri

            val contactToSave = c.copy(id = "", photoUri = localPhotoUri, isPrivate = isPrivate)

            // 2. Checking for duplicates (for private accounts—by number)
            val alreadyExists = existing.any { ec ->
                ec.displayName.equals(c.displayName, ignoreCase = true) &&
                        (c.phoneNumbers.isEmpty() ||
                                ec.phoneNumbers.any { ep -> c.phoneNumbers.any { numbersLikelyMatch(ep, it) } })
            }
            if (alreadyExists || (c.displayName.isBlank() && c.phoneNumbers.isEmpty())) return@forEach

            // 3. Save
            contactsRepo.saveContact(contactToSave)
            val newId = c.phoneNumbers.firstNotNullOfOrNull { number ->
                contactsRepo.getContactByNumber(number)?.id
            }
            if (newId != null) {
                contactsRepo.toggleFavorite(newId, c.isFavorite)
                if (c.customRingtone != null) contactsRepo.setCustomRingtone(newId, c.customRingtone)
                contactsRepo.getContactById(newId)?.let { existing.add(it) }
            } else {
                // Contact without a phone number—search by displayName
                contactsRepo.getContactsFull(includePrivate = true, includeHidden = true)
                    .firstOrNull { it.displayName == c.displayName }?.let { existing.add(it) }
            }

            // 4. Transferring backgrounds/styles from the old ID to the new one
            if (isPrivate && c.id.startsWith("p")) {
                val newId = c.phoneNumbers.firstNotNullOfOrNull { number ->
                    contactsRepo.getContactByNumber(number)?.id?.takeIf { it.startsWith("p") }
                }
                if (newId != null && newId != c.id) {
                    CallBackgroundStore.carryBlocking(context, c.id, newId, c.phoneNumbers)
                    CallingCardStore.carryBlocking(context, c.id, newId, c.phoneNumbers)
                }
            }
        }
    }

    private fun prefsToJson(prefsData: Map<String, Any>): String {
        val json = JSONObject()
        val meta = JSONObject() // store type hints for ambiguous types
        prefsData.forEach { (key, value) ->
            when (value) {
                is Boolean -> {
                    json.put(key, value)
                    meta.put(key, "boolean")
                }
                is Int -> {
                    json.put(key, value)
                    meta.put(key, "int")
                }
                is Long -> {
                    json.put(key, value)
                    meta.put(key, "long")
                }
                is Float -> {
                    json.put(key, value.toDouble())
                    meta.put(key, "float")
                }
                is String -> {
                    json.put(key, value)
                    meta.put(key, "string")
                }
                is Set<*> -> {
                    val arr = JSONArray()
                    value.forEach { if (it != null) arr.put(it.toString()) }
                    json.put(key, arr)
                    meta.put(key, "string_set")
                }
            }
        }
        val wrapper = JSONObject()
        wrapper.put("data", json)
        wrapper.put("meta", meta)
        return wrapper.toString()
    }

    suspend fun restorePrefs(context: Context, json: String) {
        try {
            val manager = PreferenceManager(context)
            val restoredMap = mutableMapOf<String, Any>()

            // Support both new wrapper format and legacy flat format
            val raw = JSONObject(json)
            val jsonObj = if (raw.has("data")) raw.getJSONObject("data") else raw
            val meta = if (raw.has("meta")) raw.getJSONObject("meta") else JSONObject()

            jsonObj.keys().forEach { key ->
                val value = jsonObj.get(key)
                when (meta.optString(key, "")) {
                    "boolean" -> (value as? Boolean)?.let { restoredMap[key] = it }
                    "int" -> (value as? Number)?.let { restoredMap[key] = it.toInt() }
                    "long" -> (value as? Number)?.let { restoredMap[key] = it.toLong() }
                    "float" -> (value as? Number)?.let { restoredMap[key] = it.toFloat() }
                    "string" -> restoredMap[key] = value.toString()
                    "string_set" -> {
                        val arr = jsonObj.optJSONArray(key)
                        if (arr != null) {
                            val set = mutableSetOf<String>()
                            for (i in 0 until arr.length()) set.add(arr.getString(i))
                            restoredMap[key] = set
                        }
                    }
                    else -> {
                        // Fallback for old backups without metadata
                        when (value) {
                            is Boolean -> restoredMap[key] = value
                            is Int -> restoredMap[key] = value
                            is Long -> restoredMap[key] = value
                            is Double -> restoredMap[key] = value.toFloat()
                            is String -> restoredMap[key] = value
                            is JSONArray -> {
                                val arr = jsonObj.optJSONArray(key)
                                if (arr != null) {
                                    val set = mutableSetOf<String>()
                                    for (i in 0 until arr.length()) set.add(arr.getString(i))
                                    restoredMap[key] = set
                                }
                            }
                            else -> restoredMap[key] = value
                        }
                    }
                }
            }
            manager.restoreAllPreferences(restoredMap)
        } catch (e: Exception) {
            android.util.Log.e("BackupManager", "Failed to restore prefs", e)
        }
    }

    private suspend fun remapBackgroundPaths(context: Context) {
        val manager = PreferenceManager(context)
        val dir = CallBackgroundStore.storageDirForRestore(context) ?: return
        val entries = manager.getAllPreferencesSuspend()
            .filterKeys { it.startsWith(PreferenceManager.CONTACT_BACKGROUND_PREFIX) }
            .mapNotNull { (k, v) -> (v as? String)?.let { k to it } }
        val updates = mutableMapOf<String, String?>()
        entries.forEach { (key, stored) ->
            if (!stored.startsWith("/")) return@forEach
            val file = File(stored)
            if (file.exists()) return@forEach
            val candidate = File(dir, file.name)
            updates[key] = if (candidate.exists() && candidate.length() > 0) candidate.absolutePath else null
        }
        if (updates.isNotEmpty()) manager.updateContactBackgroundEntriesSuspend(updates)
    }

    fun getManualBackupEncryptionMode(prefs: PreferenceManager): BackupEncryptionMode =
        BackupEncryptionMode.fromPrefValue(prefs.getString(PreferenceManager.KEY_MANUAL_BACKUP_ENCRYPTION_MODE, BackupEncryptionMode.NONE.prefValue))

    fun setManualBackupEncryptionMode(mode: BackupEncryptionMode, prefs: PreferenceManager) =
        prefs.setString(PreferenceManager.KEY_MANUAL_BACKUP_ENCRYPTION_MODE, mode.prefValue)

    fun getAutoBackupEncryptionMode(prefs: PreferenceManager): BackupEncryptionMode =
        BackupEncryptionMode.fromPrefValue(prefs.getString(PreferenceManager.KEY_AUTO_BACKUP_ENCRYPTION_MODE, BackupEncryptionMode.NONE.prefValue))

    fun setAutoBackupEncryptionMode(mode: BackupEncryptionMode, prefs: PreferenceManager) =
        prefs.setString(PreferenceManager.KEY_AUTO_BACKUP_ENCRYPTION_MODE, mode.prefValue)
}