package dev.goodwy.rphone.controller.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.core.net.toUri
import dev.goodwy.core.controller.util.PreferenceManagerProvider
import dev.goodwy.rphone.controller.util.BackupManager.getAutoBackupEncryptionMode

object AutoBackupManager {

    const val ACTION_AUTO_BACKUP_TRIGGER = "dev.goodwy.rphone.AUTO_BACKUP_TRIGGER"
    private const val REQUEST_CODE_AUTO_BACKUP = 1890

    /**
     * Schedules the next automatic backup alarm based on the user's interval configuration.
     * Cancels existing scheduled alarms if auto backup is disabled.
     */
    fun scheduleAutoBackup(context: Context) {
        val prefs = PreferenceManagerProvider.get(context)
        if (!prefs.isAutoBackupEnabled()) {
            cancelAutoBackup(context)
            return
        }

        val intervalValue = prefs.getAutoBackupIntervalValue().coerceAtLeast(1)
        val intervalUnit = prefs.getAutoBackupIntervalUnit() // "minutes", "hours", "days"

        val durationMillis = when (intervalUnit.lowercase(Locale.ROOT)) {
            "minutes" -> intervalValue * 60 * 1000L
            "days" -> intervalValue * 24 * 60 * 60 * 1000L
            else -> intervalValue * 60 * 60 * 1000L // default hours
        }

        val triggerAt = System.currentTimeMillis() + durationMillis
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = getPendingIntent(context)

        // If the SCHEDULE_EXACT_ALARM permission is available, we try setting an exact alarm
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                return
            } catch (_: SecurityException) { }
        }

        // Otherwise, we'll use an imprecise timer; the system may defer execution but does not require permission.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
    }

    /**
     * Cancels any scheduled automatic backup.
     */
    fun cancelAutoBackup(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(getPendingIntent(context))
    }

    private fun getPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AutoBackupReceiver::class.java).apply {
            action = ACTION_AUTO_BACKUP_TRIGGER
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, REQUEST_CODE_AUTO_BACKUP, intent, flags)
    }

    /**
     * Executes the automatic backup process and triggers auto-delete.
     * Runs asynchronously on Dispatchers.IO.
     */
    fun performAutoBackup(context: Context, onComplete: (() -> Unit)? = null) {
        CoroutineScope(Dispatchers.IO).launch {
            var loadedPassphrase: CharArray? = null
            try {
                val prefs = PreferenceManagerProvider.get(context)
                if (!prefs.isAutoBackupEnabled()) return@launch

                val encryptionMode = getAutoBackupEncryptionMode(prefs)
                val encryptionConfig: BackupManager.BackupEncryptionConfig = when (encryptionMode) {
                    BackupEncryptionMode.NONE -> BackupManager.BackupEncryptionConfig.None
                    BackupEncryptionMode.PASSPHRASE -> {
                        val passphrase = BackupKeystoreManager.loadAutoBackupPassphrase(context)
                        if (passphrase == null || passphrase.isEmpty()) {
                            android.util.Log.e(
                                "AutoBackupManager",
                                "Auto-Backup passphrase unavailable; aborting without writing unencrypted backup"
                            )
                            scheduleAutoBackup(context)
                            return@launch
                        }
                        loadedPassphrase = passphrase
                        BackupManager.BackupEncryptionConfig.Passphrase(passphrase)
                    }
                    BackupEncryptionMode.KEYSTORE -> {
                        val keyReady = BackupKeystoreManager.getCurrentBackupKeyFingerprint() != null ||
                                BackupKeystoreManager.isDeviceLockAvailable(context)
                        if (!keyReady) {
                            android.util.Log.e(
                                "AutoBackupManager",
                                "Auto-Backup Keystore key unavailable; aborting without writing unencrypted backup"
                            )
                            scheduleAutoBackup(context)
                            return@launch
                        }
                        BackupManager.BackupEncryptionConfig.Keystore
                    }
                }

                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val fileName = "RPhone_AutoBackup_$timestamp.rphone"

                val folderUriStr = prefs.getAutoBackupFolderUri()
                var outputStream: OutputStream? = null
                var createdDoc: DocumentFile? = null
                var createdLocalFile: File? = null

                if (!folderUriStr.isNullOrBlank()) {
                    try {
                        val treeUri = folderUriStr.toUri()
                        val dir = DocumentFile.fromTreeUri(context, treeUri)
                        if (dir != null && dir.exists() && dir.canWrite()) {
                            val newDoc = dir.createFile("application/octet-stream", fileName)
                            if (newDoc != null) {
                                createdDoc = newDoc
                                outputStream = context.contentResolver.openOutputStream(newDoc.uri)
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }

                if (outputStream == null) {
                    val localDir = BackupManager.getBackupDir(context)
                    val targetFile = File(localDir, fileName)
                    createdLocalFile = targetFile
                    outputStream = targetFile.outputStream()
                }

                val ok = outputStream.use { out ->
                    BackupManager.writeBackup(
                        context = context,
                        outputStream = out,
                        backupSettings = prefs.isAutoBackupItemSettings(),
                        backupCallBackgrounds = prefs.isAutoBackupItemCallingCards(),
                        backupNotes = prefs.isAutoBackupItemNotes(),
                        backupContacts = prefs.isAutoBackupItemContacts(),
                        backupPrivateContacts = prefs.isAutoBackupItemPrivateContacts(),
                        backupCallLogs = prefs.isAutoBackupItemCallLogs(),
                        backupRecordings = prefs.isAutoBackupItemRecordings(),
                        encryption = encryptionConfig,
                    )
                }

                if (!ok) {
                    runCatching { createdDoc?.delete() }
                    runCatching { createdLocalFile?.delete() }
                } else {
                    // Perform auto delete for older backups only after a successful backup
                    performAutoDelete(context)
                }

                // Reschedule for next run
                scheduleAutoBackup(context)
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                loadedPassphrase?.fill('\u0000')
                onComplete?.invoke()
            }
        }
    }

    /**
     * Deletes backups based on age (time) and/or count limits configured by the user.
     */
    fun performAutoDelete(context: Context) {
        val prefs = PreferenceManagerProvider.get(context)
        val timeEnabled = prefs.isAutoDeleteBackupsTimeEnabled()
        val timeValue = prefs.getAutoDeleteBackupsTimeValue()
        val timeUnit = prefs.getAutoDeleteBackupsTimeUnit() // "hours", "days"

        val countEnabled = prefs.isAutoDeleteBackupsCountEnabled()
        val maxCount = prefs.getAutoDeleteBackupsCountValue()

        val shouldDeleteByTime = timeEnabled && timeValue > 0
        val shouldDeleteByCount = countEnabled && maxCount > 0
        if (!shouldDeleteByTime && !shouldDeleteByCount) return

        val now = System.currentTimeMillis()
        val timeThresholdMs = now - when (timeUnit.lowercase(Locale.ROOT)) {
            "hours" -> timeValue * 60 * 60 * 1000L
            else -> timeValue * 24 * 60 * 60 * 1000L
        }

        // Clean user's selected SAF directory if configured
        val folderUriStr = prefs.getAutoBackupFolderUri()
        if (!folderUriStr.isNullOrBlank()) {
            try {
                val treeUri = folderUriStr.toUri()
                val dir = DocumentFile.fromTreeUri(context, treeUri)
                if (dir != null && dir.exists()) {
                    val files = dir.listFiles().filter {
                        val name = it.name.orEmpty()
                        name.endsWith(".rphone", ignoreCase = true)
                    }

                    if (shouldDeleteByTime) {
                        files.filter { it.lastModified() in 1 until timeThresholdMs }.forEach {
                            it.delete()
                        }
                    }

                    if (shouldDeleteByCount) {
                        val remaining = dir.listFiles().filter {
                            it.name.orEmpty().endsWith(".rphone", ignoreCase = true)
                        }.sortedByDescending { it.lastModified() }

                        if (remaining.size > maxCount) {
                            remaining.drop(maxCount).forEach { it.delete() }
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // Clean local app backup dir (and legacy lowercase dir if present)
        val baseDir = context.getExternalFilesDir(null) ?: context.filesDir
        listOf(File(baseDir, "Backups"), File(baseDir, "backups")).distinctBy { it.absolutePath }.forEach { localDir ->
            try {
                if (localDir.exists() && localDir.isDirectory) {
                    val files = localDir.listFiles { file ->
                        file.isFile && file.name.endsWith(".rphone", ignoreCase = true)
                    } ?: emptyArray()

                    if (shouldDeleteByTime) {
                        files.filter { it.lastModified() in 1 until timeThresholdMs }.forEach {
                            it.delete()
                        }
                    }

                    if (shouldDeleteByCount) {
                        val remaining = localDir.listFiles { file ->
                            file.isFile && file.name.endsWith(".rphone", ignoreCase = true)
                        }?.sortedByDescending { it.lastModified() } ?: emptyList()

                        if (remaining.size > maxCount) {
                            remaining.drop(maxCount).forEach { it.delete() }
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
