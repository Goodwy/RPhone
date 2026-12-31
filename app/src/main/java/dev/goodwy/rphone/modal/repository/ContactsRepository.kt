package dev.goodwy.rphone.modal.repository

import android.Manifest
import android.accounts.Account
import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds
import android.provider.ContactsContract.RawContacts.DefaultAccount
import android.provider.ContactsContract.RawContacts.DefaultAccount.DefaultAccountAndState
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import dev.goodwy.rphone.modal.data.Contact
import dev.goodwy.rphone.modal.data.ContactAddress
import dev.goodwy.rphone.modal.data.ContactEmail
import dev.goodwy.rphone.modal.data.ContactEvent
import dev.goodwy.rphone.modal.data.ContactPhoneDetail
import dev.goodwy.rphone.modal.db.PrivateContactDao
import dev.goodwy.rphone.modal.`interface`.IContactsRepository
import androidx.core.net.toUri
import androidx.core.graphics.scale
import dev.goodwy.rphone.controller.util.CallBackgroundStore
import dev.goodwy.rphone.controller.util.CallingCardStore
import dev.goodwy.rphone.controller.util.ContactDumpUtils
import dev.goodwy.rphone.controller.util.areNumbersEqual
import dev.goodwy.rphone.controller.util.deduplicateNumbers
import dev.goodwy.rphone.controller.util.deduplicatePhoneDetails
import dev.goodwy.rphone.device_only
import dev.goodwy.rphone.modal.data.accountSourceKey
import dev.goodwy.rphone.modal.db.PrivateContactEntity
import dev.goodwy.rphone.modal.db.TrashedContactDao
import dev.goodwy.rphone.modal.db.TrashedContactEntity
import dev.goodwy.rphone.private_only
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.collections.distinct
import kotlin.collections.plus
import kotlin.time.Duration.Companion.milliseconds

class ContactsRepository(
    private val context: Context,
    private val privateContactDao: PrivateContactDao,
    private val trashedContactDao: TrashedContactDao
) : IContactsRepository {

    private val contentResolver: ContentResolver = context.contentResolver

    override suspend fun getContacts(includePrivate: Boolean, includeHidden: Boolean): List<Contact> = withContext(Dispatchers.IO) {
        val contactsMap = mutableMapOf<String, Contact>()
        val rawContactsMap = mutableMapOf<String, MutableList<String>>()
        val accountMap = mutableMapOf<String, Pair<String?, String?>>()
        val sourceAccountKeysMap = mutableMapOf<String, MutableSet<String>>()

        if (includePrivate) {
            privateContactDao.getAll().forEach {
                val contact = it.toContact()
                if (!contact.isHidden || includeHidden) {
                    contactsMap[contact.id] = contact
                }
            }
        }

        // 1. ALL contacts from Contacts table - one row per contact, basic info only.
        //    This guarantees no contact is missed, even if it has no
        //    Phone / StructuredName / Email data rows.
        try {
            contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.Contacts._ID,
                    ContactsContract.Contacts.DISPLAY_NAME,
                    ContactsContract.Contacts.PHOTO_URI,
                    ContactsContract.Contacts.STARRED
                ),
                null, null,
                "${ContactsContract.Contacts.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                val photoIdx = cursor.getColumnIndex(ContactsContract.Contacts.PHOTO_URI)
                val starredIdx = cursor.getColumnIndex(ContactsContract.Contacts.STARRED)

                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    // Don't overwrite private contacts (different ID format: "p1" vs "123")
                    if (contactsMap.containsKey(id)) continue
                    contactsMap[id] = Contact(
                        id = id,
                        givenName = cursor.getString(nameIdx) ?: "",
                        photoUri = cursor.getString(photoIdx),
                        isFavorite = cursor.getInt(starredIdx) == 1
                    )
                }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }

        // 2. RawContacts - build accountMap and rawContactsMap in one pass
        val rawProjection = arrayOf(
            ContactsContract.RawContacts.CONTACT_ID,
            ContactsContract.RawContacts._ID,
            ContactsContract.RawContacts.ACCOUNT_NAME,
            ContactsContract.RawContacts.ACCOUNT_TYPE
        )
        try {
            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                rawProjection,
                null, null,
                "${ContactsContract.RawContacts.CONTACT_ID} ASC, ${ContactsContract.RawContacts._ID} ASC"
            )?.use { cursor ->
                val contactIdIdx = cursor.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)
                val rawIdIdx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
                val accNameIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                val accTypeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)

                while (cursor.moveToNext()) {
                    val contactId = cursor.getString(contactIdIdx)
                    val rawId = cursor.getString(rawIdIdx)
                    if (contactId != null && rawId != null) {
                        rawContactsMap.getOrPut(contactId) { mutableListOf() }.add(rawId)
                        val name = if (accNameIdx != -1) cursor.getString(accNameIdx) else null
                        val type = if (accTypeIdx != -1) cursor.getString(accTypeIdx) else null
                        // Retain the original account for edit/move operations, but
                        // retain every account for visibility of aggregated contacts.
                        if (accountMap[contactId] == null) {
                            accountMap[contactId] = Pair(name, type)
                        }
                        sourceAccountKeysMap.getOrPut(contactId) { mutableSetOf() }
                            .add(accountSourceKey(type, name))
                    }
                }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }

        // Enrich existing contacts with account info and rawContactIds
        contactsMap.keys.toList().forEach { id ->
            if (id.startsWith("p")) return@forEach  // Skip private contacts
            val acc = accountMap[id]
            val rawIds = rawContactsMap[id] ?: emptyList()
            val existing = contactsMap[id] ?: return@forEach
            val sourceKeys = sourceAccountKeysMap[id]?.toSet() ?: emptySet()
            contactsMap[id] = existing.copy(
                accountName = acc?.first,
                accountType = acc?.second,
                rawContactIds = rawIds,
                hasMultipleSources = rawIds.size > 1,
                sourceAccountKeys = sourceKeys,
                isReadOnly = isReadOnlyAccountType(acc?.second)
            )
        }

        // 3. Data - enrich with Phone, StructuredName, Email only (filtered for speed)
        val selection = "${ContactsContract.Data.MIMETYPE} IN (?, ?, ?)"
        val selectionArgs = arrayOf(
            CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
            CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
            CommonDataKinds.Email.CONTENT_ITEM_TYPE
        )

        val projection = arrayOf(
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.Data.DISPLAY_NAME_PRIMARY,
            ContactsContract.Data.PHOTO_URI,
            ContactsContract.Data.MIMETYPE,
            ContactsContract.Data.DATA1,
            ContactsContract.Data.DATA2,
            ContactsContract.Data.DATA3,
            ContactsContract.Data.STARRED,
            ContactsContract.Data.IS_PRIMARY,
            ContactsContract.Data.IS_SUPER_PRIMARY,
            CommonDataKinds.StructuredName.PREFIX,
            CommonDataKinds.StructuredName.GIVEN_NAME,
            CommonDataKinds.StructuredName.MIDDLE_NAME,
            CommonDataKinds.StructuredName.FAMILY_NAME,
            CommonDataKinds.StructuredName.SUFFIX
        )

        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${ContactsContract.Data.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.Data.DISPLAY_NAME_PRIMARY)
                val photoIdx = cursor.getColumnIndex(ContactsContract.Data.PHOTO_URI)
                val mimeIdx = cursor.getColumnIndex(ContactsContract.Data.MIMETYPE)
                val data1Idx = cursor.getColumnIndex(ContactsContract.Data.DATA1)
                val data2Idx = cursor.getColumnIndex(ContactsContract.Data.DATA2)
                val data3Idx = cursor.getColumnIndex(ContactsContract.Data.DATA3)
                val starredIdx = cursor.getColumnIndex(ContactsContract.Data.STARRED)
                val isPrimaryIdx = cursor.getColumnIndex(ContactsContract.Data.IS_PRIMARY)
                val isSuperPrimaryIdx = cursor.getColumnIndex(ContactsContract.Data.IS_SUPER_PRIMARY)

                val prefixIdx = cursor.getColumnIndex(CommonDataKinds.StructuredName.PREFIX)
                val givenNameIdx = cursor.getColumnIndex(CommonDataKinds.StructuredName.GIVEN_NAME)
                val middleNameIdx = cursor.getColumnIndex(CommonDataKinds.StructuredName.MIDDLE_NAME)
                val familyNameIdx = cursor.getColumnIndex(CommonDataKinds.StructuredName.FAMILY_NAME)
                val suffixIdx = cursor.getColumnIndex(CommonDataKinds.StructuredName.SUFFIX)

                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    val mimeType = cursor.getString(mimeIdx)
                    val data1 = cursor.getString(data1Idx) ?: ""
                    val isStarred = cursor.getInt(starredIdx) == 1
                    val currentName = cursor.getString(nameIdx) ?: ""
                    val currentPhoto = cursor.getString(photoIdx)

                    // Get existing contact or create fallback.
                    // Fallback should rarely trigger - only in race conditions
                    // when a contact is added between the Contacts query and this Data query.
                    val current = contactsMap[id] ?: run {
                        val accInfo = accountMap[id]
                        Contact(
                            id = id,
                            givenName = currentName,
                            photoUri = currentPhoto,
                            isFavorite = isStarred,
                            accountName = accInfo?.first,
                            accountType = accInfo?.second,
                            rawContactIds = rawContactsMap[id] ?: emptyList(),
                            hasMultipleSources = (rawContactsMap[id]?.size ?: 0) > 1,
                            sourceAccountKeys = sourceAccountKeysMap[id]?.toSet() ?: emptySet(),
                            isReadOnly = isReadOnlyAccountType(accInfo?.second)
                        )
                    }

                    fun getStringSafely(idx: Int): String = if (idx != -1) cursor.getString(idx) ?: "" else ""

                    val updatedContact = when (mimeType) {
                        CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                            if (data1.isNotBlank()) {
                                val type = if (data2Idx != -1) cursor.getInt(data2Idx) else CommonDataKinds.Phone.TYPE_MOBILE
                                val label = if (data3Idx != -1) cursor.getString(data3Idx) else null
                                val isPrimary = cursor.getInt(isPrimaryIdx) == 1 || cursor.getInt(isSuperPrimaryIdx) == 1

                                current.copy(
                                    phoneNumbers = deduplicateNumbers(current.phoneNumbers + data1),
                                    phoneDetails = deduplicatePhoneDetails(current.phoneDetails + ContactPhoneDetail(
                                        type = type,
                                        label = label,
                                        number = data1,
                                        isPrimary = isPrimary
                                    ))
                                )
                            } else current
                        }
                        CommonDataKinds.Email.CONTENT_ITEM_TYPE -> {
                            val type = if (data2Idx != -1) cursor.getInt(data2Idx) else CommonDataKinds.Email.TYPE_HOME
                            val label = if (data3Idx != -1) cursor.getString(data3Idx) else null
                            val email = ContactEmail(type = type, label = label, value = data1)
                            if (data1.isNotBlank() && current.emails.none { it == email }) {
                                current.copy(emails = current.emails + email)
                            } else current
                        }
                        CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> {
                            val prefix = getStringSafely(prefixIdx)
                            val givenName = getStringSafely(givenNameIdx)
                            val middleName = getStringSafely(middleNameIdx)
                            val familyName = getStringSafely(familyNameIdx)
                            val suffix = getStringSafely(suffixIdx)

                            if (prefix.isNotBlank() || givenName.isNotBlank() || middleName.isNotBlank() || familyName.isNotBlank() || suffix.isNotBlank()) {
                                current.copy(
                                    givenName = givenName,
                                    namePrefix = prefix,
                                    middleName = middleName,
                                    familyName = familyName,
                                    nameSuffix = suffix
                                )
                            } else {
                                current.copy(givenName = currentName)
                            }
                        }
                        else -> current
                    }

                    contactsMap[id] = updatedContact
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return@withContext contactsMap.values.toList().sortedBy { it.displayName.lowercase() }
    }

    override suspend fun getContactsFull(includePrivate: Boolean, includeHidden: Boolean): List<Contact> = withContext(Dispatchers.IO) {
        val contactsMap = mutableMapOf<String, Contact>()
        val rawContactsMap = mutableMapOf<String, MutableList<String>>()
        val accountMap = mutableMapOf<String, Pair<String?, String?>>()
        val sourceAccountKeysMap = mutableMapOf<String, MutableSet<String>>()

        if (includePrivate) {
            privateContactDao.getAll().forEach {
                val contact = it.toContact()
                if (!contact.isHidden || includeHidden) {
                    contactsMap[contact.id] = contact
                }
            }
        }

        // Get all RawContacts for each contact
        val rawProjection = arrayOf(
            ContactsContract.RawContacts.CONTACT_ID,
            ContactsContract.RawContacts._ID,
            ContactsContract.RawContacts.ACCOUNT_NAME,
            ContactsContract.RawContacts.ACCOUNT_TYPE
        )

        try {
            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                rawProjection,
                null,
                null,
                "${ContactsContract.RawContacts.CONTACT_ID} ASC, ${ContactsContract.RawContacts._ID} ASC"
            )?.use { cursor ->
                val contactIdIdx = cursor.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)
                val rawIdIdx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
                val accNameIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                val accTypeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)

                while (cursor.moveToNext()) {
                    val contactId = cursor.getString(contactIdIdx)
                    val rawId = cursor.getString(rawIdIdx)

                    if (contactId != null && rawId != null) {
                        rawContactsMap.getOrPut(contactId) { mutableListOf() }.add(rawId)
                        val name = if (accNameIdx != -1) cursor.getString(accNameIdx) else null
                        val type = if (accTypeIdx != -1) cursor.getString(accTypeIdx) else null
                        if (accountMap[contactId] == null) {
                            accountMap[contactId] = Pair(name, type)
                        }
                        sourceAccountKeysMap.getOrPut(contactId) { mutableSetOf() }
                            .add(accountSourceKey(type, name))
                    }
                }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }

        val projection = arrayOf(
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.Data.DISPLAY_NAME_PRIMARY,
            ContactsContract.Data.PHOTO_URI,
            ContactsContract.Data.MIMETYPE,
            ContactsContract.Data.DATA1,
            ContactsContract.Data.DATA2,
            ContactsContract.Data.DATA3,
            ContactsContract.Data.DATA4,
            ContactsContract.Data.IS_PRIMARY,
            ContactsContract.Data.IS_SUPER_PRIMARY,
            ContactsContract.Data.STARRED,
            ContactsContract.Data.RAW_CONTACT_ID,
            CommonDataKinds.StructuredName.PREFIX,
            CommonDataKinds.StructuredName.GIVEN_NAME,
            CommonDataKinds.StructuredName.MIDDLE_NAME,
            CommonDataKinds.StructuredName.FAMILY_NAME,
            CommonDataKinds.StructuredName.SUFFIX,
            CommonDataKinds.Organization.COMPANY,
            CommonDataKinds.Organization.TITLE
        )

        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.Data.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val photoIdx = cursor.getColumnIndex(ContactsContract.Data.PHOTO_URI)
                val mimeIdx = cursor.getColumnIndex(ContactsContract.Data.MIMETYPE)
                val data1Idx = cursor.getColumnIndex(ContactsContract.Data.DATA1)
                val data2Idx = cursor.getColumnIndex(ContactsContract.Data.DATA2)
                val data3Idx = cursor.getColumnIndex(ContactsContract.Data.DATA3)
                val isPrimaryIdx = cursor.getColumnIndex(ContactsContract.Data.IS_PRIMARY)
                val isSuperPrimaryIdx = cursor.getColumnIndex(ContactsContract.Data.IS_SUPER_PRIMARY)
                val starredIdx = cursor.getColumnIndex(ContactsContract.Data.STARRED)
//                val rawIdIdx = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)

                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    val mimeType = cursor.getString(mimeIdx)
                    val data1 = cursor.getString(data1Idx) ?: ""
                    val isStarred = cursor.getInt(starredIdx) == 1

                    val acc = accountMap[id]
                    val contact = contactsMap.getOrPut(id) {
                        Contact(
                            id = id,
                            photoUri = cursor.getString(photoIdx),
                            isFavorite = isStarred,
                            accountName = acc?.first,
                            accountType = acc?.second,
                            rawContactIds = rawContactsMap[id] ?: emptyList(),
                            hasMultipleSources = (rawContactsMap[id]?.size ?: 0) > 1,
                            sourceAccountKeys = sourceAccountKeysMap[id]?.toSet() ?: emptySet(),
                            isReadOnly = isReadOnlyAccountType(acc?.second)
                        )
                    }

                    when (mimeType) {
                        CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> {
                            val prefixIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.PREFIX)
                            val givenNameIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.GIVEN_NAME)
                            val middleNameIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.MIDDLE_NAME)
                            val familyNameIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.FAMILY_NAME)
                            val suffixIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.SUFFIX)

                            val prefix = if (prefixIndex >= 0) cursor.getString(prefixIndex) ?: "" else ""
                            val givenName = if (givenNameIndex >= 0) cursor.getString(givenNameIndex) ?: "" else ""
                            val middleName = if (middleNameIndex >= 0) cursor.getString(middleNameIndex) ?: "" else ""
                            val familyName = if (familyNameIndex >= 0) cursor.getString(familyNameIndex) ?: "" else ""
                            val suffix = if (suffixIndex >= 0) cursor.getString(suffixIndex) ?: "" else ""

                            contactsMap[id] = contact.copy(
                                namePrefix = prefix,
                                givenName = givenName,
                                middleName = middleName,
                                familyName = familyName,
                                nameSuffix = suffix
                            )
                        }
                        CommonDataKinds.Nickname.CONTENT_ITEM_TYPE -> {
                            contactsMap[id] = contact.copy(
                                nickname = data1
                            )
                        }
                        CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                            val type = cursor.getInt(data2Idx)
                            val label = cursor.getString(data3Idx)
                            // We consider it primary if at least one of the flags is set (typically, IS_SUPER_PRIMARY == 1 implies IS_PRIMARY == 1)
                            val isPrimary = cursor.getInt(isPrimaryIdx) == 1 || cursor.getInt(isSuperPrimaryIdx) == 1

                            val phoneDetail = ContactPhoneDetail(
                                number = data1,
                                type = type,
                                label = label,
                                isPrimary = isPrimary
                            )

                            contactsMap[id] = contact.copy(
                                phoneNumbers = deduplicateNumbers(contact.phoneNumbers + data1),
                                phoneDetails = deduplicatePhoneDetails(contact.phoneDetails + phoneDetail)
                            )
                        }
                        CommonDataKinds.Email.CONTENT_ITEM_TYPE -> {
                            val type = cursor.getInt(data2Idx)
                            val label = cursor.getString(data3Idx)
                            val email = ContactEmail(type, label, data1)
                            contactsMap[id] = contact.copy(emails = (contact.emails + email).distinct())
                        }
                        CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE -> {
                            val type = cursor.getInt(data2Idx)
                            val label = cursor.getString(data3Idx)
                            val address = ContactAddress(type, label, data1)
                            contactsMap[id] = contact.copy(addresses = (contact.addresses + address).distinct())
                        }
                        CommonDataKinds.Event.CONTENT_ITEM_TYPE -> {
                            val type = cursor.getInt(data2Idx)
                            val label = cursor.getString(data3Idx)
                            val event = ContactEvent(type, label, data1)
                            contactsMap[id] = contact.copy(events = (contact.events + event).distinct())
                        }
                        CommonDataKinds.Note.CONTENT_ITEM_TYPE -> {
                            contactsMap[id] = contact.copy(notes = data1)
                        }
                        CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> {
                            val companyIndex = cursor.getColumnIndex(CommonDataKinds.Organization.COMPANY)
                            val titleIndex = cursor.getColumnIndex(CommonDataKinds.Organization.TITLE)

                            val company = if (companyIndex >= 0) cursor.getString(companyIndex) ?: "" else ""
                            val jobTitle = if (titleIndex >= 0) cursor.getString(titleIndex) ?: "" else ""

                            contactsMap[id] = contact.copy(
                                company = company,
                                jobTitle = jobTitle
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return@withContext contactsMap.values.toList()
//            .filter { it.phoneNumbers.isNotEmpty() || it.emails.isNotEmpty() }
            .sortedBy { it.displayName.lowercase() }
    }

    private fun resolveLookupKey(lookupKey: String): String? {
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.Contacts.CONTENT_LOOKUP_URI,
                Uri.encode(lookupKey)
            )
            var resolved: String? = null
            contentResolver.query(
                uri,
                arrayOf(ContactsContract.Contacts._ID),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) resolved = cursor.getString(0)
            }
            resolved
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun getContactById(contactId: String): Contact? = withContext(Dispatchers.IO) {
        if (contactId.startsWith("p")) {
            val id = contactId.substring(1).toLongOrNull() ?: return@withContext null
            return@withContext privateContactDao.getById(id)?.toContact()
        }
        val resolvedId = if (contactId.toLongOrNull() != null) {
            contactId
        } else {
            resolveLookupKey(contactId) ?: return@withContext null
        }

        var firstAccountName: String? = null
        var firstAccountType: String? = null
        val sourceKeys = mutableSetOf<String>()
        var isReadOnly = true
        var hasAnyRaw = false
        var rawCount = 0
        try {
            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.RawContacts.ACCOUNT_NAME,
                    ContactsContract.RawContacts.ACCOUNT_TYPE
                ),
                "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                arrayOf(resolvedId),
                "${ContactsContract.RawContacts._ID} ASC"
            )?.use { c ->
                val n = c.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                val t = c.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                var isFirst = true
                while (c.moveToNext()) {
                    val name = if (n != -1) c.getString(n) else null
                    val type = if (t != -1) c.getString(t) else null
                    if (isFirst) {
                        firstAccountName = name
                        firstAccountType = type
                        isFirst = false
                    }
                    sourceKeys.add(accountSourceKey(type, name))
                    hasAnyRaw = true
                    rawCount++
                    if (!isReadOnlyAccountType(type)) isReadOnly = false
                }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }

        val projection = arrayOf(
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.Data.DISPLAY_NAME_PRIMARY,
            ContactsContract.Data.PHOTO_URI,
            ContactsContract.Data.MIMETYPE,
            ContactsContract.Data.DATA1,
            ContactsContract.Data.DATA2,
            ContactsContract.Data.DATA3,
            ContactsContract.Data.DATA4,
            ContactsContract.Data.IS_PRIMARY,
            ContactsContract.Data.IS_SUPER_PRIMARY,
            ContactsContract.Data.STARRED,
            ContactsContract.Data.CUSTOM_RINGTONE,
            ContactsContract.Data.RAW_CONTACT_ID,
            CommonDataKinds.StructuredName.PREFIX,
            CommonDataKinds.StructuredName.GIVEN_NAME,
            CommonDataKinds.StructuredName.MIDDLE_NAME,
            CommonDataKinds.StructuredName.FAMILY_NAME,
            CommonDataKinds.StructuredName.SUFFIX,
            CommonDataKinds.Organization.COMPANY,
            CommonDataKinds.Organization.TITLE
        )

        var contact: Contact? = null

        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                "${ContactsContract.Data.CONTACT_ID} = ?",
                arrayOf(resolvedId),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val photoIdx = cursor.getColumnIndex(ContactsContract.Data.PHOTO_URI)
                val mimeIdx = cursor.getColumnIndex(ContactsContract.Data.MIMETYPE)
                val data1Idx = cursor.getColumnIndex(ContactsContract.Data.DATA1)
                val data2Idx = cursor.getColumnIndex(ContactsContract.Data.DATA2)
                val data3Idx = cursor.getColumnIndex(ContactsContract.Data.DATA3)
                val isPrimaryIdx = cursor.getColumnIndex(ContactsContract.Data.IS_PRIMARY)
                val isSuperPrimaryIdx = cursor.getColumnIndex(ContactsContract.Data.IS_SUPER_PRIMARY)
                val starredIdx = cursor.getColumnIndex(ContactsContract.Data.STARRED)
                val ringtoneIdx = cursor.getColumnIndex(ContactsContract.Data.CUSTOM_RINGTONE)

                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    val mimeType = cursor.getString(mimeIdx)
                    val data1 = cursor.getString(data1Idx)
                    val isStarred = cursor.getInt(starredIdx) == 1
                    val ringtone = cursor.getString(ringtoneIdx)

                    val currentContact = contact ?: Contact(
                        id = id,
                        photoUri = cursor.getString(photoIdx),
                        isFavorite = isStarred,
                        customRingtone = ringtone,
                        accountName = firstAccountName,
                        accountType = firstAccountType
                    )

                    contact = when (mimeType) {
                        CommonDataKinds.Photo.CONTENT_ITEM_TYPE -> {
                            val uri = cursor.getString(photoIdx)
                            if (currentContact.photoUri == null && !uri.isNullOrBlank()) {
                                currentContact.copy(photoUri = uri)
                            } else currentContact
                        }
                        CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> {
                            val prefixIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.PREFIX)
                            val givenNameIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.GIVEN_NAME)
                            val middleNameIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.MIDDLE_NAME)
                            val familyNameIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.FAMILY_NAME)
                            val suffixIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.SUFFIX)

                            val prefix = if (prefixIndex >= 0) cursor.getString(prefixIndex) ?: "" else ""
                            val givenName = if (givenNameIndex >= 0) cursor.getString(givenNameIndex) ?: "" else ""
                            val middleName = if (middleNameIndex >= 0) cursor.getString(middleNameIndex) ?: "" else ""
                            val familyName = if (familyNameIndex >= 0) cursor.getString(familyNameIndex) ?: "" else ""
                            val suffix = if (suffixIndex >= 0) cursor.getString(suffixIndex) ?: "" else ""

                            currentContact.copy(
                                namePrefix = prefix,
                                givenName = givenName,
                                middleName = middleName,
                                familyName = familyName,
                                nameSuffix = suffix
                            )
                        }
                        CommonDataKinds.Nickname.CONTENT_ITEM_TYPE -> {
                            if (data1 != null) currentContact.copy(nickname = data1) else currentContact
                        }
                        CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                            if (data1 != null) {
                                val type = cursor.getInt(data2Idx)
                                val label = cursor.getString(data3Idx)
                                val isPrimary = cursor.getInt(isPrimaryIdx) == 1 || cursor.getInt(isSuperPrimaryIdx) == 1

                                val phoneDetail = ContactPhoneDetail(
                                    number = data1,
                                    type = type,
                                    label = label,
                                    isPrimary = isPrimary
                                )

                                currentContact.copy(
                                    phoneNumbers = deduplicateNumbers(currentContact.phoneNumbers + data1),
                                    phoneDetails = deduplicatePhoneDetails(currentContact.phoneDetails + phoneDetail)
                                )
                            } else currentContact
                        }
                        CommonDataKinds.Email.CONTENT_ITEM_TYPE -> {
                            if (data1 != null) {
                                val type = cursor.getInt(data2Idx)
                                val label = cursor.getString(data3Idx)
                                val email = ContactEmail(type, label, data1)
                                currentContact.copy(emails = (currentContact.emails + email).distinct())
                            } else currentContact
                        }
                        CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE -> {
                            if (data1 != null) {
                                val type = cursor.getInt(data2Idx)
                                val label = cursor.getString(data3Idx)
                                val address = ContactAddress(type, label, data1)
                                currentContact.copy(addresses = (currentContact.addresses + address).distinct())
                            } else currentContact
                        }
                        CommonDataKinds.Event.CONTENT_ITEM_TYPE -> {
                            if (data1 != null) {
                                val type = cursor.getInt(data2Idx)
                                val label = cursor.getString(data3Idx)
                                val event = ContactEvent(type, label, data1)
                                currentContact.copy(events = (currentContact.events + event).distinct())
                            } else currentContact
                        }
                        CommonDataKinds.Note.CONTENT_ITEM_TYPE -> {
                            if (data1 != null) currentContact.copy(notes = data1) else currentContact
                        }
                        CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> {
                            val companyIndex = cursor.getColumnIndex(CommonDataKinds.Organization.COMPANY)
                            val titleIndex = cursor.getColumnIndex(CommonDataKinds.Organization.TITLE)

                            val company = if (companyIndex >= 0) cursor.getString(companyIndex) ?: "" else ""
                            val jobTitle = if (titleIndex >= 0) cursor.getString(titleIndex) ?: "" else ""

                            currentContact.copy(
                                company = company,
                                jobTitle = jobTitle
                            )
                        }
                        else -> currentContact
                    }
                }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }

        return@withContext contact?.copy(
            hasMultipleSources = rawCount > 1,
            sourceAccountKeys = sourceKeys,
            isReadOnly = hasAnyRaw && isReadOnly)
    }

    override suspend fun toggleFavorite(contactId: String, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        if (contactId.startsWith("p")) {
            val id = contactId.substring(1).toLongOrNull() ?: return@withContext
            privateContactDao.getById(id)?.let {
                privateContactDao.update(it.copy(isFavorite = isFavorite))
            }
            return@withContext
        }
        val contentValue = ContentValues().apply {
            put(ContactsContract.Contacts.STARRED, if (isFavorite) 1 else 0)
        }
        val updateUri = ContactsContract.Contacts.CONTENT_URI.buildUpon()
            .appendPath(contactId)
            .build()
        contentResolver.update(updateUri, contentValue, null, null)
        Unit
    }

    override suspend fun setDefaultPhoneNumber(contactId: String, phoneNumber: String, isPrimary: Boolean) = withContext(Dispatchers.IO) {
        if (contactId.startsWith("p")) return@withContext
        val ops = ArrayList<ContentProviderOperation>()

        // 1. Clear the flags for ALL contact numbers (all sources)
        ops.add(
            ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                .withSelection(
                    "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                    arrayOf(contactId, CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                )
                .withValue(CommonDataKinds.Phone.IS_PRIMARY, 0)
                .withValue(CommonDataKinds.Phone.IS_SUPER_PRIMARY, 0)
                .build()
        )

        // 2. Set flags for the selected number
        if (isPrimary) {
            ops.add(
                ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ? AND ${CommonDataKinds.Phone.NUMBER} = ?",
                        arrayOf(contactId, CommonDataKinds.Phone.CONTENT_ITEM_TYPE, phoneNumber)
                    )
                    .withValue(CommonDataKinds.Phone.IS_PRIMARY, 1)
                    .withValue(CommonDataKinds.Phone.IS_SUPER_PRIMARY, 1)
                    .build()
            )
        }

        try {
            contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun getPhotoBytes(uriString: String): ByteArray? {
        return try {
            val uri = uriString.toUri()
            val bitmap = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                BitmapFactory.decodeStream(inputStream)
            } ?: return null

            val maxSize = 720
            val width = bitmap.width
            val height = bitmap.height

            val finalBitmap = if (width > maxSize || height > maxSize) {
                val scale = maxSize.toFloat() / width.coerceAtLeast(height)
                bitmap.scale((width * scale).toInt(), (height * scale).toInt())
            } else {
                bitmap
            }

            val outputStream = java.io.ByteArrayOutputStream()
            finalBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, outputStream)
            val bytes = outputStream.toByteArray()

            if (finalBitmap != bitmap) {
                finalBitmap.recycle()
            }
            bitmap.recycle()

            bytes
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun getRawContactIds(contactId: String): List<String> {
        val ids = mutableListOf<String>()
        try {
            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts._ID),
                "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                arrayOf(contactId),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
                while (cursor.moveToNext()) {
                    ids.add(cursor.getString(idIdx))
                }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
        return ids
    }

    private fun getAccountInfo(contactId: String): Pair<String?, String?> {
        try {
            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts.ACCOUNT_NAME, ContactsContract.RawContacts.ACCOUNT_TYPE),
                "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                arrayOf(contactId),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                    val typeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                    val name = if (nameIdx != -1) cursor.getString(nameIdx) else null
                    val type = if (typeIdx != -1) cursor.getString(typeIdx) else null
                    return Pair(name, type)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return Pair(null, null)
    }

    override suspend fun saveContact(contact: Contact): String? = withContext(Dispatchers.IO) {
        if (contact.isPrivate) {
            val localIdParam = contact.id.removePrefix("p").toLongOrNull()
            val existingPrivate = if (contact.id.startsWith("p") && localIdParam != null && localIdParam > 0L) {
                privateContactDao.getById(localIdParam)
            } else {
                null
            }

            val entity = PrivateContactEntity.fromContact(contact)
            val savedLocalId = if (existingPrivate != null) {
                privateContactDao.update(entity.copy(localId = existingPrivate.localId))
                existingPrivate.localId
            } else if (entity.localId == 0L) {
                privateContactDao.insert(entity)
            } else {
                privateContactDao.update(entity)
                entity.localId
            }
            return@withContext "p$savedLocalId"
        }

        // Local contact (no account): guard against Android 16 restriction.
        // If the system default account for new contacts is Cloud/SIM, the
        // ContactsProvider will reject inserts with ACCOUNT_NAME = null.
        if (contact.accountName == null && contact.accountType == null &&
            (contact.id.isEmpty() || contact.id == "0") &&
            !canCreateLocalContacts()
        ) {
            android.util.Log.w(
                "ContactsRepository",
                "Refusing to create Local contact: default account for new contacts is not Local."
            )
            return@withContext null
        }

        if (contact.id.isNotBlank() && contact.id != "0" && !isContactEditable(contact.id)) {
            android.util.Log.w("ContactsRepository", "Refusing to save read-only contact ${contact.id}")
            return@withContext null
        }

        val ops = ArrayList<ContentProviderOperation>()
        val photoBytes = contact.photoUri?.let { getPhotoBytes(it) }
        val dedupPhoneDetails = deduplicatePhoneDetails(contact.phoneDetails)
        val dedupPhoneNumbers = deduplicateNumbers(contact.phoneNumbers)

        if (contact.id.isEmpty() || contact.id == "0") {
            // New Contact
            val rawContactIndex = ops.size
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, contact.accountType)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, contact.accountName)
                    .withValue(
                        ContactsContract.RawContacts.AGGREGATION_MODE,
                        ContactsContract.RawContacts.AGGREGATION_MODE_DISABLED
                    )
                    .build()
            )

            // Name with all components
            val nameBuilder = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                .withValue(CommonDataKinds.StructuredName.DISPLAY_NAME, contact.displayName)

            if (contact.namePrefix.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.PREFIX, contact.namePrefix)
            }
            if (contact.givenName.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.GIVEN_NAME, contact.givenName)
            }
            if (contact.middleName.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.MIDDLE_NAME, contact.middleName)
            }
            if (contact.familyName.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.FAMILY_NAME, contact.familyName)
            }
            if (contact.nameSuffix.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.SUFFIX, contact.nameSuffix)
            }
            ops.add(nameBuilder.build())

            // Nickname
            if (contact.nickname.isNotBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Nickname.CONTENT_ITEM_TYPE)
                        .withValue(CommonDataKinds.Nickname.NAME, contact.nickname)
                        .withValue(CommonDataKinds.Nickname.TYPE, CommonDataKinds.Nickname.TYPE_DEFAULT)
                        .build()
                )
            }

            // Organization
            if (contact.company.isNotBlank() || contact.jobTitle.isNotBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Organization.CONTENT_ITEM_TYPE)
                        .withValue(CommonDataKinds.Organization.COMPANY, contact.company)
                        .withValue(CommonDataKinds.Organization.TITLE, contact.jobTitle)
                        .build()
                )
            }

            // Photo
            if (photoBytes != null) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                        .withValue(CommonDataKinds.Photo.PHOTO, photoBytes)
                        .build()
                )
            }

            // Phone numbers with details
            if (dedupPhoneDetails.isNotEmpty()) {
                dedupPhoneDetails.forEach { phoneDetail ->
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValueBackReference(
                                ContactsContract.Data.RAW_CONTACT_ID,
                                rawContactIndex
                            )
                            .withValue(
                                ContactsContract.Data.MIMETYPE,
                                CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                            )
                            .withValue(CommonDataKinds.Phone.NUMBER, phoneDetail.number)
                            .withValue(CommonDataKinds.Phone.TYPE, phoneDetail.type)
                            .withValue(CommonDataKinds.Phone.LABEL, phoneDetail.label)
                            .withValue(
                                CommonDataKinds.Phone.IS_PRIMARY,
                                if (phoneDetail.isPrimary) 1 else 0
                            )
                            .build()
                    )
                }
            } else {
                // Private users don't have phoneDetails
                dedupPhoneNumbers.forEach { number ->
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                            .withValue(
                                ContactsContract.Data.MIMETYPE,
                                CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                            )
                            .withValue(CommonDataKinds.Phone.NUMBER, number)
                            .withValue(
                                CommonDataKinds.Phone.TYPE,
                                CommonDataKinds.Phone.TYPE_MOBILE
                            )
                            .build()
                    )
                }
            }

            // Emails
            contact.emails.forEach { email ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                        .withValue(CommonDataKinds.Email.ADDRESS, email.value)
                        .withValue(CommonDataKinds.Email.TYPE, email.type)
                        .withValue(CommonDataKinds.Email.LABEL, email.label)
                        .build()
                )
            }

            // Addresses
            contact.addresses.forEach { address ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE)
                        .withValue(CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS, address.formattedAddress)
                        .withValue(CommonDataKinds.StructuredPostal.TYPE, address.type)
                        .withValue(CommonDataKinds.StructuredPostal.LABEL, address.label)
                        .build()
                )
            }

            // Events
            contact.events.forEach { event ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Event.CONTENT_ITEM_TYPE)
                        .withValue(CommonDataKinds.Event.START_DATE, event.date)
                        .withValue(CommonDataKinds.Event.TYPE, event.type)
                        .withValue(CommonDataKinds.Event.LABEL, event.label)
                        .build()
                )
            }

            // Notes
            if (contact.notes != null) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                        .withValue(CommonDataKinds.Note.NOTE, contact.notes)
                        .build()
                )
            }
        } else {
            // Update existing contact
            val rawContactIds = getRawContactIds(contact.id)
            if (rawContactIds.isEmpty()) return@withContext null
            rawContactIds.forEach { rawContactId ->
                // 0. Move account
                ops.add(
                    ContentProviderOperation.newUpdate(ContactsContract.RawContacts.CONTENT_URI)
                        .withSelection("${ContactsContract.RawContacts._ID}=?", arrayOf(rawContactId))
                        .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, contact.accountType)
                        .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, contact.accountName)
                        .build()
                )

                // 1. StructuredName - update in place (preserves PHONETIC_*)
                val existingNameId = findDataRowId(rawContactId, CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                if (existingNameId != null) {
                    ops.add(
                        ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                            .withSelection("${ContactsContract.Data._ID}=?", arrayOf(existingNameId))
                            .withValue(CommonDataKinds.StructuredName.DISPLAY_NAME, contact.displayName)
                            .withValue(CommonDataKinds.StructuredName.PREFIX, contact.namePrefix)
                            .withValue(CommonDataKinds.StructuredName.GIVEN_NAME, contact.givenName)
                            .withValue(CommonDataKinds.StructuredName.MIDDLE_NAME, contact.middleName)
                            .withValue(CommonDataKinds.StructuredName.FAMILY_NAME, contact.familyName)
                            .withValue(CommonDataKinds.StructuredName.SUFFIX, contact.nameSuffix)
                            .build()
                    )
                } else {
                    val b = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                        .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                        .withValue(CommonDataKinds.StructuredName.DISPLAY_NAME, contact.displayName)
                    if (contact.namePrefix.isNotBlank()) b.withValue(CommonDataKinds.StructuredName.PREFIX, contact.namePrefix)
                    if (contact.givenName.isNotBlank()) b.withValue(CommonDataKinds.StructuredName.GIVEN_NAME, contact.givenName)
                    if (contact.middleName.isNotBlank()) b.withValue(CommonDataKinds.StructuredName.MIDDLE_NAME, contact.middleName)
                    if (contact.familyName.isNotBlank()) b.withValue(CommonDataKinds.StructuredName.FAMILY_NAME, contact.familyName)
                    if (contact.nameSuffix.isNotBlank()) b.withValue(CommonDataKinds.StructuredName.SUFFIX, contact.nameSuffix)
                    ops.add(b.build())
                }

                // 2. Nickname - delete+insert
                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                            arrayOf(rawContactId, CommonDataKinds.Nickname.CONTENT_ITEM_TYPE)
                        ).build()
                )
                if (contact.nickname.isNotBlank()) {
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                            .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Nickname.CONTENT_ITEM_TYPE)
                            .withValue(CommonDataKinds.Nickname.NAME, contact.nickname)
                            .withValue(CommonDataKinds.Nickname.TYPE, CommonDataKinds.Nickname.TYPE_DEFAULT)
                            .build()
                    )
                }

                // 3. Organization - update in place (сохраняет DEPARTMENT, JOB_DESCRIPTION, OFFICE_LOCATION, SYMBOL)
                val existingOrgId = findDataRowId(rawContactId, CommonDataKinds.Organization.CONTENT_ITEM_TYPE)
                if (existingOrgId != null) {
                    ops.add(
                        ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                            .withSelection("${ContactsContract.Data._ID}=?", arrayOf(existingOrgId))
                            .withValue(CommonDataKinds.Organization.COMPANY, contact.company)
                            .withValue(CommonDataKinds.Organization.TITLE, contact.jobTitle)
                            .build()
                    )
                } else if (contact.company.isNotBlank() || contact.jobTitle.isNotBlank()) {
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                            .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Organization.CONTENT_ITEM_TYPE)
                            .withValue(CommonDataKinds.Organization.COMPANY, contact.company)
                            .withValue(CommonDataKinds.Organization.TITLE, contact.jobTitle)
                            .build()
                    )
                }

                // 4. Photo - only if the model has a photo; leave the existing one as is
                if (photoBytes != null) {
                    val existingPhotoId = findDataRowId(rawContactId, CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                    if (existingPhotoId != null) {
                        ops.add(
                            ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                                .withSelection("${ContactsContract.Data._ID}=?", arrayOf(existingPhotoId))
                                .withValue(CommonDataKinds.Photo.PHOTO, photoBytes)
                                .build()
                        )
                    } else {
                        ops.add(
                            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                                .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                                .withValue(CommonDataKinds.Photo.PHOTO, photoBytes)
                                .build()
                        )
                    }
                }

                // 5. Phone - matches by number; update saves IS_SUPER_PRIMARY
                val existingPhones = getPhoneRowsForRawContact(rawContactId)
                val usedPhoneIds = mutableSetOf<String>()

                val phonesToWrite: List<ContactPhoneDetail> = when {
                    dedupPhoneDetails.isNotEmpty() -> dedupPhoneDetails
                    dedupPhoneNumbers.isNotEmpty() -> dedupPhoneNumbers.map {
                        ContactPhoneDetail(CommonDataKinds.Phone.TYPE_MOBILE, null, it)
                    }
                    else -> emptyList()
                }

                phonesToWrite.forEach { pd ->
                    val match = existingPhones.firstOrNull { it.id !in usedPhoneIds && areNumbersEqual(it.number, pd.number) }
                    if (match != null) {
                        usedPhoneIds.add(match.id)
                        ops.add(
                            ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                                .withSelection("${ContactsContract.Data._ID}=?", arrayOf(match.id))
                                .withValue(CommonDataKinds.Phone.NUMBER, pd.number)
                                .withValue(CommonDataKinds.Phone.TYPE, pd.type)
                                .withValue(CommonDataKinds.Phone.LABEL, pd.label)
                                .withValue(CommonDataKinds.Phone.IS_PRIMARY, if (pd.isPrimary) 1 else 0)
                                // IS_SUPER_PRIMARY намеренно не трогаем
                                .build()
                        )
                    } else {
                        ops.add(
                            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                                .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                                .withValue(CommonDataKinds.Phone.NUMBER, pd.number)
                                .withValue(CommonDataKinds.Phone.TYPE, pd.type)
                                .withValue(CommonDataKinds.Phone.LABEL, pd.label)
                                .withValue(CommonDataKinds.Phone.IS_PRIMARY, if (pd.isPrimary) 1 else 0)
                                .build()
                        )
                    }
                }
                existingPhones.filter { it.id !in usedPhoneIds }.forEach { row ->
                    ops.add(
                        ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                            .withSelection("${ContactsContract.Data._ID}=?", arrayOf(row.id))
                            .build()
                    )
                }

                // 6. Email - delete+insert
                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                            arrayOf(rawContactId, CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                        ).build()
                )
                contact.emails.forEach { email ->
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                            .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                            .withValue(CommonDataKinds.Email.ADDRESS, email.value)
                            .withValue(CommonDataKinds.Email.TYPE, email.type)
                            .withValue(CommonDataKinds.Email.LABEL, email.label)
                            .build()
                    )
                }

                // 7. StructuredPostal - match by formattedAddress; update saves city/state/ZIP/...
                val existingAddresses = getAddressRowsForRawContact(rawContactId)
                val usedAddressIds = mutableSetOf<String>()

                contact.addresses.forEach { address ->
                    val match = existingAddresses.firstOrNull {
                        it.id !in usedAddressIds && it.formatted == address.formattedAddress
                    }
                    if (match != null) {
                        usedAddressIds.add(match.id)
                        ops.add(
                            ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                                .withSelection("${ContactsContract.Data._ID}=?", arrayOf(match.id))
                                .withValue(CommonDataKinds.StructuredPostal.TYPE, address.type)
                                .withValue(CommonDataKinds.StructuredPostal.LABEL, address.label)
                                .build()
                        )
                    } else {
                        ops.add(
                            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                                .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE)
                                .withValue(CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS, address.formattedAddress)
                                .withValue(CommonDataKinds.StructuredPostal.TYPE, address.type)
                                .withValue(CommonDataKinds.StructuredPostal.LABEL, address.label)
                                .build()
                        )
                    }
                }
                existingAddresses.filter { it.id !in usedAddressIds }.forEach { row ->
                    ops.add(
                        ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                            .withSelection("${ContactsContract.Data._ID}=?", arrayOf(row.id))
                            .build()
                    )
                }

                // 8. Events - delete+insert
                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                            arrayOf(rawContactId, CommonDataKinds.Event.CONTENT_ITEM_TYPE)
                        ).build()
                )
                contact.events.forEach { event ->
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                            .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Event.CONTENT_ITEM_TYPE)
                            .withValue(CommonDataKinds.Event.START_DATE, event.date)
                            .withValue(CommonDataKinds.Event.TYPE, event.type)
                            .withValue(CommonDataKinds.Event.LABEL, event.label)
                            .build()
                    )
                }

                // 9. Note - delete+insert
                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                            arrayOf(rawContactId, CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                        ).build()
                )
                if (contact.notes != null) {
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                            .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                            .withValue(CommonDataKinds.Note.NOTE, contact.notes)
                            .build()
                    )
                }
            }
        }

        try {
            val results = contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)

            // Update favorite status
            if (contact.id.isNotEmpty() && contact.id != "0") {
                toggleFavorite(contact.id, contact.isFavorite)
                return@withContext contact.id
            } else {
                val insertedRawId = results.firstOrNull()?.uri?.lastPathSegment
                if (insertedRawId != null) {
                    var resolvedContactId: String? = null
                    contentResolver.query(
                        ContactsContract.RawContacts.CONTENT_URI,
                        arrayOf(ContactsContract.RawContacts.CONTACT_ID),
                        "${ContactsContract.RawContacts._ID} = ?",
                        arrayOf(insertedRawId),
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            resolvedContactId = cursor.getString(0)
                        }
                    }
                    if (!resolvedContactId.isNullOrBlank()) {
                        if (contact.isFavorite) {
                            toggleFavorite(resolvedContactId, true)
                        }
                        return@withContext resolvedContactId
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return@withContext null
    }

    private fun findDataRowId(rawContactId: String, mimeType: String): String? {
        var id: String? = null
        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data._ID),
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(rawContactId, mimeType),
                "${ContactsContract.Data._ID} ASC"
            )?.use { c -> if (c.moveToFirst()) id = c.getString(0) }
        } catch (_: Exception) {}
        return id
    }

    private data class RawPhoneRow(val id: String, val number: String)

    private fun getPhoneRowsForRawContact(rawContactId: String): List<RawPhoneRow> {
        val rows = mutableListOf<RawPhoneRow>()
        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data._ID, CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(rawContactId, CommonDataKinds.Phone.CONTENT_ITEM_TYPE),
                "${ContactsContract.Data._ID} ASC"
            )?.use { c ->
                val idIdx = c.getColumnIndex(ContactsContract.Data._ID)
                val numIdx = c.getColumnIndex(CommonDataKinds.Phone.NUMBER)
                while (c.moveToNext()) {
                    val id = c.getString(idIdx) ?: continue
                    rows.add(RawPhoneRow(id, c.getString(numIdx) ?: ""))
                }
            }
        } catch (_: Exception) {}
        return rows
    }

    private data class RawAddressRow(val id: String, val formatted: String)

    private fun getAddressRowsForRawContact(rawContactId: String): List<RawAddressRow> {
        val rows = mutableListOf<RawAddressRow>()
        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data._ID, CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS),
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(rawContactId, CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE),
                "${ContactsContract.Data._ID} ASC"
            )?.use { c ->
                val idIdx = c.getColumnIndex(ContactsContract.Data._ID)
                val fmtIdx = c.getColumnIndex(CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS)
                while (c.moveToNext()) {
                    val id = c.getString(idIdx) ?: continue
                    rows.add(RawAddressRow(id, c.getString(fmtIdx) ?: ""))
                }
            }
        } catch (_: Exception) {}
        return rows
    }

    private suspend fun clearCallBackground(contactId: String) {
        val numbers: List<String> = try {
            getContactById(contactId)?.phoneNumbers ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        CallBackgroundStore.clearBlocking(context, contactId, numbers)
        CallingCardStore.clearBlocking(context, contactId, numbers)
    }

    private suspend fun deleteContactInternal(contactId: String, clearBackground: Boolean) {
        if (clearBackground) clearCallBackground(contactId)
        if (contactId.startsWith("p")) {
            val id = contactId.substring(1).toLongOrNull() ?: return
            privateContactDao.deleteById(id)
            return
        }

        try {
            val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contactId)
            contentResolver.delete(uri, null, null)
        } catch (e: SecurityException) {
            e.printStackTrace()
        } catch (_: IllegalArgumentException) {
            // Invalid URI-ignore
        } catch (e: UnsupportedOperationException) {
            // The contact has already been deleted or is unavailable
            e.printStackTrace()
        }
    }

    override suspend fun deleteContact(contactId: String) = withContext(Dispatchers.IO) {
        deleteContactInternal(contactId, true)
    }

    override suspend fun deleteContactKeepBackground(contactId: String) = withContext(Dispatchers.IO) {
        deleteContactInternal(contactId, false)
    }

    override suspend fun deleteContacts(contactIds: List<String>) = withContext(Dispatchers.IO) {
        val ops = ArrayList<ContentProviderOperation>()
        contactIds.forEach { id ->
            clearCallBackground(id)
            if (id.startsWith("p")) {
                val lid = id.substring(1).toLongOrNull()
                if (lid != null) privateContactDao.deleteById(lid)
                return@forEach
            }
            val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, id)
            ops.add(ContentProviderOperation.newDelete(uri).build())
        }
        try {
            contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        Unit
    }

    override suspend fun moveContacts(
        contactIds: List<String>,
        accountName: String?,
        accountType: String?
    ): Map<String, String> = withContext(Dispatchers.IO) {
        val idMapping = mutableMapOf<String, String>()
        if (contactIds.isEmpty()) return@withContext idMapping

        // We separate private and public contacts
        val privateIds = contactIds.filter { it.startsWith("p") }
        val publicIds = contactIds.filter { !it.startsWith("p") }

        // 1. Processing private contacts - making them regular (non-private)
        if (privateIds.isNotEmpty()) {
            privateIds.forEach { id ->
                val contact = getContactById(id)
                if (contact != null) {
                    val publicContact = contact.copy(
                        id = "0",
                        isPrivate = false,
                        accountName = accountName,
                        accountType = accountType
                    )
                    saveContact(publicContact)
                    deleteContact(id)

                    // We're looking for a new ID for a private contact
                    val newId = contact.phoneNumbers.firstNotNullOfOrNull { number ->
                        getContactByNumber(number)?.id?.takeIf { it.isNotBlank() }
                    }
                    if (newId != null) {
                        idMapping[id] = newId
                    }
                }
            }
        }

        // 2. Transferring regular contacts between accounts
        if (publicIds.isNotEmpty()) {
            val originalNumbersById = publicIds.associateWith { id ->
                getContactById(id)?.phoneNumbers ?: emptyList()
            }
            val ops = ArrayList<ContentProviderOperation>()

            publicIds.forEach { id ->
                val rawContactIds = getRawContactIds(id)
                rawContactIds.forEach { rawId ->
                    ops.add(
                        ContentProviderOperation.newUpdate(ContactsContract.RawContacts.CONTENT_URI)
                            .withSelection("${ContactsContract.RawContacts._ID}=?", arrayOf(rawId))
                            .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, accountType)
                            .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, accountName)
                            .build()
                    )
                }
            }

            try {
                if (ops.isNotEmpty()) {
                    contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            // Give the Android system time to aggregate (recreate) the contact
            delay(300.milliseconds)

            // We're looking for new IDs for public contacts
            publicIds.forEach { oldId ->
                val numbers = originalNumbersById[oldId].orEmpty()
                val newId = numbers.firstNotNullOfOrNull { number ->
                    getContactByNumber(number)?.id?.takeIf { it.isNotBlank() && it != oldId }
                } ?: oldId // If the ID hasn't changed, keep the old one
                idMapping[oldId] = newId
            }
        }

        return@withContext idMapping
    }

    /** Returns true if local/device-only contacts can be created without an account (Android 16+ respects default account). */
    override fun canCreateLocalContacts(): Boolean {
        if (Build.VERSION.SDK_INT < 36) return true
        return try {
            val defaultAccount = DefaultAccount.getDefaultAccountForNewContacts(contentResolver)
            when (defaultAccount.state) {
                DefaultAccountAndState.DEFAULT_ACCOUNT_STATE_LOCAL,
                DefaultAccountAndState.DEFAULT_ACCOUNT_STATE_NOT_SET -> true
                else -> false
            }
        } catch (_: Throwable) {
            true
        }
    }

    override suspend fun getAvailableAccountsForMoving(): List<Account> = withContext(Dispatchers.IO) {
        val sources = LinkedHashSet<Account>()
        // Accounts
        try {
            AccountManager.get(context).accounts
                .filter { !isReadOnlyAccountType(it.type) }
                .forEach { sources.add(it) }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
        // SIM accounts
        try {
            val hasPhoneState =
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
            if (hasPhoneState) {
                val subManager = context.getSystemService(SubscriptionManager::class.java)
                val subs = subManager?.activeSubscriptionInfoList
                if (!subs.isNullOrEmpty()) {
                    subs.forEach { sub ->
                        val simName = sub.displayName?.toString()?.takeIf { it.isNotBlank() } ?: "SIM ${sub.simSlotIndex + 1}"
                        sources.add(Account(simName, "SIM_${sub.subscriptionId}"))
                    }
                } else {
                    sources.add(Account("sim_1", "SIM"))
                }
            } else {
                sources.add(Account("sim_1", "SIM"))
            }
        } catch (_: Exception) {
            sources.add(Account("sim_1", "SIM"))
        }

        sources.toList()
    }

    override suspend fun getAvailableAccounts(): List<Account> = withContext(Dispatchers.IO) {
        val sources = LinkedHashSet<Account>()
        try {
            // We retrieve all raw contacts along with account information
            val projection = arrayOf(
                ContactsContract.RawContacts.ACCOUNT_NAME,
                ContactsContract.RawContacts.ACCOUNT_TYPE
            )

            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val accountNameIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                val accountTypeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)

                while (cursor.moveToNext()) {
                    val accountName = cursor.getString(accountNameIdx)?.takeIf { it.isNotBlank() }
                    val accountType = cursor.getString(accountTypeIdx)?.takeIf { it.isNotBlank() }

                    // Device-only raw contacts (ACCOUNT_NAME/ACCOUNT_TYPE == null) are not a real
                    // account: they are already represented by the built-in "Local (Device Only)"
                    // source. Adding a pseudo account here would show a second, always empty
                    // "local" source in the UI.
                    if (accountName == null || accountType == null) continue
                    if (accountName == device_only && accountType == device_only) continue

                    sources.add(Account(accountName, accountType))
                }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }

        // SIM accounts
        try {
            val hasPhoneState =
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
            if (hasPhoneState) {
                val subManager = context.getSystemService(SubscriptionManager::class.java)
                val subs = subManager?.activeSubscriptionInfoList
                if (!subs.isNullOrEmpty()) {
                    subs.forEach { sub ->
                        val simName = sub.displayName?.toString()?.takeIf { it.isNotBlank() } ?: "SIM ${sub.simSlotIndex + 1}"
                        sources.add(Account(simName, "SIM_${sub.subscriptionId}"))
                    }
                } else {
                    sources.add(Account("sim_1", "SIM"))
                }
            } else {
                sources.add(Account("sim_1", "SIM"))
            }
        } catch (_: Exception) {
            sources.add(Account("sim_1", "SIM"))
        }

        sources.toList()
    }

    override suspend fun getContactByNumber(number: String): Contact? = withContext(Dispatchers.IO) {
        if (number.isBlank()) return@withContext null

//        if (isVoicemailNumber(context, number)) {
//            return@withContext Contact(
//                id = "voicemail",
//                givenName = context.getString(R.string.settings_voicemail_title),
//                photoUri = "voicemail://icon",
//                phoneNumbers = listOf(number),
//                phoneDetails = listOf(ContactPhoneDetail(7, null, number))
//            )
//        }

        privateContactDao.getAll().forEach {
            val contact = it.toContact()
            if (contact.phoneNumbers.any { num -> areNumbersEqual(num, number) }) {
                return@withContext contact
            }
        }

        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))

        val projection = arrayOf(ContactsContract.PhoneLookup.CONTACT_ID)
        var contactId: String? = null

        try {
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.CONTACT_ID)
                    contactId = if (idIdx != -1) cursor.getString(idIdx) else null
                }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }

        if (contactId == null) return@withContext null

        // We retrieve the full contact information, including all fields
        val fullContact = getContactById(contactId!!)

        // Add the number you were looking for if it's not on the list
        fullContact?.let {
            if (it.phoneNumbers.contains(number)) {
                it
            } else {
                it.copy(
                    phoneNumbers = it.phoneNumbers + number,
                    phoneDetails = it.phoneDetails + ContactPhoneDetail(
                        type = CommonDataKinds.Phone.TYPE_MOBILE,
                        label = null,
                        number = number,
                        isPrimary = false
                    )
                )
            }
        }
    }

    override suspend fun findDuplicates(): List<List<Contact>> = withContext(Dispatchers.IO) {
        val allContacts = getContacts()
        val allContactsFiltered = allContacts.filter { contact ->
            !contact.isPrivate && contact.rawContactIds.isNotEmpty()
        }
        val duplicates = mutableListOf<List<Contact>>()

        val byName = allContactsFiltered.groupBy { it.displayName.lowercase().trim() }
            .filter { it.value.size > 1 }

        val byNumber = mutableMapOf<String, MutableSet<Contact>>()
        allContactsFiltered.forEach { contact ->
            contact.phoneNumbers.forEach { number ->
                val normalized = number.replace(Regex("[^0-9+]"), "")
                if (normalized.length >= 7) {
                    byNumber.getOrPut(normalized) { mutableSetOf() }.add(contact)
                }
            }
        }
        val byNumberFiltered = byNumber.filter { it.value.size > 1 }

        val processedIds = mutableSetOf<String>()

        byName.values.forEach { group ->
            duplicates.add(group)
            processedIds.addAll(group.map { it.id })
        }

        byNumberFiltered.values.forEach { group ->
            val uniqueGroup = group.filter { it.id !in processedIds }
            if (uniqueGroup.size > 1) {
                duplicates.add(uniqueGroup)
            }
        }

        duplicates
    }

    override suspend fun setCustomRingtone(contactId: String, ringtoneUri: String?) = withContext(Dispatchers.IO) {
        if (contactId.startsWith("p")) {
            val id = contactId.substring(1).toLongOrNull() ?: return@withContext
            privateContactDao.getById(id)?.let {
                privateContactDao.update(it.copy(customRingtone = ringtoneUri))
            }
            return@withContext
        }
        val contentValue = ContentValues().apply {
            put(ContactsContract.Contacts.CUSTOM_RINGTONE, ringtoneUri)
        }
        val updateUri = ContactsContract.Contacts.CONTENT_URI.buildUpon()
            .appendPath(contactId)
            .build()
        contentResolver.update(updateUri, contentValue, null, null)
        Unit
    }

    override suspend fun formatAllPhoneNumbers(onProgress: ((current: Int, total: Int) -> Unit)?) = withContext(Dispatchers.IO) {
        val allContacts = getContacts(true)
        val ops = ArrayList<ContentProviderOperation>()
        val total = allContacts.size

        allContacts.forEachIndexed { index, contact ->
            onProgress?.invoke(index + 1, total)

            if (contact.isPrivate) {
                // For private contacts - update them in the local database
                val formattedPhoneNumbers = contact.phoneNumbers.map { it.replace(" ", "") }
                val formattedPhoneDetails = contact.phoneDetails.map {
                    it.copy(number = it.number.replace(" ", ""))
                }

                val phoneNumbersChanged = formattedPhoneNumbers != contact.phoneNumbers
                val phoneDetailsChanged = formattedPhoneDetails != contact.phoneDetails

                if (phoneNumbersChanged || phoneDetailsChanged) {
                    val id = contact.id.substring(1).toLongOrNull()
                    if (id != null) {
                        privateContactDao.getById(id)?.let { entity ->
                            val updatedEntity = entity.copy(
                                phoneNumbersJson = Json.encodeToString(formattedPhoneNumbers),
                                phoneDetailsJson = Json.encodeToString(formattedPhoneDetails)
                            )
                            privateContactDao.update(updatedEntity)
                        }
                    }
                }
            } else {
                // For regular contacts, we process each RawContact individually
                val rawContactIds = getRawContactIds(contact.id)

                rawContactIds.forEach { rawId ->
                    // Retrieving data for a specific RawContact
                    val rawContact = getRawContactData(rawId)
                    if (rawContact == null || rawContact.isReadOnly) return@forEach
                    else {
                        val formattedPhoneNumbers = rawContact.phoneNumbers.map { it.replace(" ", "") }
                        val formattedPhoneDetails = rawContact.phoneDetails.map {
                            it.copy(number = it.number.replace(" ", ""))
                        }

                        val phoneNumbersChanged = formattedPhoneNumbers != rawContact.phoneNumbers
                        val phoneDetailsChanged = formattedPhoneDetails != rawContact.phoneDetails

                        if (phoneNumbersChanged || phoneDetailsChanged) {
                            // Update the phone numbers in this RawContact
                            // First, delete the old phone numbers
                            ops.add(
                                ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                                    .withSelection(
                                        "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND " +
                                                "${ContactsContract.Data.MIMETYPE} = ?",
                                        arrayOf(rawId, CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                                    )
                                    .build()
                            )

                            // Add the formatted phone numbers
                            if (formattedPhoneDetails.isNotEmpty()) {
                                formattedPhoneDetails.forEach { phoneDetail ->
                                    ops.add(
                                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                            .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                                            .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                                            .withValue(CommonDataKinds.Phone.NUMBER, phoneDetail.number)
                                            .withValue(CommonDataKinds.Phone.TYPE, phoneDetail.type)
                                            .withValue(CommonDataKinds.Phone.LABEL, phoneDetail.label)
                                            .withValue(CommonDataKinds.Phone.IS_PRIMARY, if (phoneDetail.isPrimary) 1 else 0)
                                            .build()
                                    )
                                }
                            } else if (formattedPhoneNumbers.isNotEmpty()) {
                                formattedPhoneNumbers.forEach { number ->
                                    ops.add(
                                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                            .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                                            .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                                            .withValue(CommonDataKinds.Phone.NUMBER, number)
                                            .withValue(CommonDataKinds.Phone.TYPE, CommonDataKinds.Phone.TYPE_MOBILE)
                                            .build()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        try {
            if (ops.isNotEmpty()) {
                contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override suspend fun makeContactPrivate(contactId: String) = withContext(Dispatchers.IO) {
        val contact = getContactById(contactId) ?: return@withContext
        if (contact.isPrivate) return@withContext

        val privateContact = contact.copy(isPrivate = true)
        val localId = privateContactDao.insert(PrivateContactEntity.fromContact(privateContact))

        deleteContactInternal(contactId, false)

        CallBackgroundStore.carryBlocking(context, contactId, "p$localId", contact.phoneNumbers)
        CallingCardStore.carryBlocking(context, contactId, "p$localId", contact.phoneNumbers)
    }

    override suspend fun makeContactPublic(contactId: String) = withContext(Dispatchers.IO) {
        val contact = getContactById(contactId) ?: return@withContext
        if (!contact.isPrivate) return@withContext

        saveContact(contact.copy(id = "", isPrivate = false))

        deleteContactInternal(contactId, false)

        val newId = contact.phoneNumbers.firstNotNullOfOrNull { number ->
            getContactByNumber(number)?.id?.takeIf { it.isNotBlank() && !it.startsWith("p") }
        }
        CallBackgroundStore.carryBlocking(context, contactId, newId, contact.phoneNumbers)
        CallingCardStore.carryBlocking(context, contactId, newId, contact.phoneNumbers)
    }

    override suspend fun exportPrivateContacts(uri: Uri) = withContext(Dispatchers.IO) {
        val privateContacts = privateContactDao.getAll().map { it.toContact() }
        val vcfContent = buildString {
            privateContacts.forEach { contact ->
                append("BEGIN:VCARD\n")
                append("VERSION:3.0\n")
                append("FN:${contact.displayName}\n")

                val n = "${contact.familyName};${contact.givenName};${contact.middleName};${contact.namePrefix};${contact.nameSuffix}"
                append("N:$n\n")

                if (contact.nickname.isNotBlank()) {
                    append("NICKNAME:${contact.nickname}\n")
                }

                if (contact.company.isNotBlank()) {
                    append("ORG:${contact.company}\n")
                }
                if (contact.jobTitle.isNotBlank()) {
                    append("TITLE:${contact.jobTitle}\n")
                }

                contact.phoneDetails.forEach { phone ->
                    val types = mutableListOf<String>()
                    when (phone.type) {
                        CommonDataKinds.Phone.TYPE_HOME -> types.add("HOME")
                        CommonDataKinds.Phone.TYPE_WORK -> types.add("WORK")
                        CommonDataKinds.Phone.TYPE_MOBILE -> types.add("CELL")
                        CommonDataKinds.Phone.TYPE_FAX_WORK -> {
                            types.add("WORK")
                            types.add("FAX")
                        }
                        CommonDataKinds.Phone.TYPE_FAX_HOME -> {
                            types.add("HOME")
                            types.add("FAX")
                        }
                        CommonDataKinds.Phone.TYPE_PAGER -> types.add("PAGER")
                        CommonDataKinds.Phone.TYPE_OTHER -> types.add("OTHER")
                        CommonDataKinds.Phone.TYPE_CUSTOM -> {
                            val label = phone.label?.takeIf { it.isNotBlank() } ?: "OTHER"
                            types.add("X-$label")
                        }
                        else -> types.add("OTHER")
                    }

                    if (phone.isPrimary) {
                        types.add("PREF")
                    }

                    val typeStr = types.joinToString(";")
                    append("TEL;TYPE=$typeStr:${phone.number}\n")
                }

                contact.emails.forEach { email ->
                    val types = mutableListOf<String>()
                    when (email.type) {
                        CommonDataKinds.Email.TYPE_HOME -> types.add("HOME")
                        CommonDataKinds.Email.TYPE_WORK -> types.add("WORK")
                        CommonDataKinds.Email.TYPE_OTHER -> types.add("OTHER")
                        CommonDataKinds.Email.TYPE_CUSTOM -> {
                            val label = email.label?.takeIf { it.isNotBlank() } ?: "OTHER"
                            types.add("X-$label")
                        }
                        else -> types.add("OTHER")
                    }
                    val typeStr = types.joinToString(";")
                    append("EMAIL;TYPE=$typeStr:${email.value}\n")
                }

                contact.addresses.forEach { address ->
                    val types = mutableListOf<String>()
                    when (address.type) {
                        CommonDataKinds.StructuredPostal.TYPE_HOME -> types.add("HOME")
                        CommonDataKinds.StructuredPostal.TYPE_WORK -> types.add("WORK")
                        CommonDataKinds.StructuredPostal.TYPE_OTHER -> types.add("OTHER")
                        CommonDataKinds.StructuredPostal.TYPE_CUSTOM -> {
                            val label = address.label?.takeIf { it.isNotBlank() } ?: "OTHER"
                            types.add("X-$label")
                        }
                        else -> types.add("OTHER")
                    }
                    val typeStr = types.joinToString(";")
                    // ADR format: P.O. Box; street; city; region; ZIP code; country
                    append("ADR;TYPE=$typeStr:;;${address.formattedAddress};;;;\n")
                }

                contact.events.forEach { event ->
                    when (event.type) {
                        CommonDataKinds.Event.TYPE_BIRTHDAY -> {
                            val date = event.date.replace("-", "") // YYYYMMDD format
                            if (date.length == 8) {
                                append("BDAY:$date\n")
                            } else {
                                append("BDAY:${event.date}\n")
                            }
                        }
                        CommonDataKinds.Event.TYPE_ANNIVERSARY -> {
                            append("X-ANNIVERSARY:${event.date}\n")
                        }
                        else -> {
                            val label = event.label?.takeIf { it.isNotBlank() } ?: "OTHER"
                            append("X-EVENT-$label:${event.date}\n")
                        }
                    }
                }

                if (!contact.notes.isNullOrBlank()) {
                    append("NOTE:${contact.notes}\n")
                }

                if (contact.isFavorite) {
                    append("X-FAVORITE:TRUE\n")
                }

                if (contact.photoUri != null) {
                    try {
                        val bytes = getPhotoBytes(contact.photoUri)
                        if (bytes != null) {
                            val base64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                            append("PHOTO;ENCODING=B;TYPE=JPEG:$base64\n")
                        }
                    } catch (_: Exception) {
                    }
                }

                append("END:VCARD\n")
            }
        }
        try {
            context.contentResolver.openOutputStream(uri)?.use {
                it.write(vcfContent.toByteArray())
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        Unit
    }

    override suspend fun importPrivateContacts(uri: Uri) = withContext(Dispatchers.IO) {
        try {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return@withContext
            val vCards = content.split("BEGIN:VCARD")
            vCards.forEach { vCard ->
                if (vCard.isBlank()) return@forEach

                var namePrefix = ""
                var givenName = ""
                var middleName = ""
                var familyName = ""
                var nameSuffix = ""
                var nickname = ""
                var company = ""
                var jobTitle = ""
                val phoneDetails = mutableListOf<ContactPhoneDetail>()
                val emails = mutableListOf<ContactEmail>()
                val addresses = mutableListOf<ContactAddress>()
                val events = mutableListOf<ContactEvent>()
                var notes: String? = null
                var isFavorite = false
                var photoUri: String? = null

                vCard.lines().forEach { line ->
                    when {
                        line.startsWith("N:") -> {
                            val parts = line.substring(2).split(";")
                            if (parts.size >= 5) {
                                familyName = parts[0]
                                givenName = parts[1]
                                middleName = parts[2]
                                namePrefix = parts[3]
                                nameSuffix = parts[4]
                            }
                        }
                        line.startsWith("FN:") -> {
                            val fullName = line.substring(3)
                            if (familyName.isBlank() && givenName.isBlank()) {
                                val nameParts = fullName.trim().split(" ")
                                if (nameParts.isNotEmpty()) {
                                    givenName = nameParts.first()
                                    if (nameParts.size > 1) {
                                        familyName = nameParts.drop(1).joinToString(" ")
                                    }
                                }
                            }
                        }
                        line.startsWith("NICKNAME:") -> { nickname = line.substring(9) }
                        line.startsWith("ORG:") -> { company = line.substring(4) }
                        line.startsWith("TITLE:") -> { jobTitle = line.substring(6) }
                        line.startsWith("TEL") && line.contains(":") -> {
                            val colonIndex = line.indexOf(":")
                            if (colonIndex > 0) {
                                val number = line.substring(colonIndex + 1)
                                val paramsPart = line.substring(3, colonIndex).uppercase()

                                var type = CommonDataKinds.Phone.TYPE_OTHER
                                var label: String? = null
                                var isPrimary = false

                                if (paramsPart.contains("TYPE=")) {
                                    val typeStr = paramsPart.substringAfter("TYPE=")
                                    val typeParams = typeStr.split(";")

                                    typeParams.forEach { param ->
                                        when {
                                            param.contains("HOME") && !param.contains("FAX") ->
                                                type = CommonDataKinds.Phone.TYPE_HOME
                                            param.contains("WORK") && !param.contains("FAX") ->
                                                type = CommonDataKinds.Phone.TYPE_WORK
                                            param.contains("CELL") || param.contains("MOBILE") ->
                                                type = CommonDataKinds.Phone.TYPE_MOBILE
                                            param.contains("FAX") && param.contains("WORK") ->
                                                type = CommonDataKinds.Phone.TYPE_FAX_WORK
                                            param.contains("FAX") && param.contains("HOME") ->
                                                type = CommonDataKinds.Phone.TYPE_FAX_HOME
                                            param.contains("FAX") ->
                                                type = CommonDataKinds.Phone.TYPE_FAX_WORK
                                            param.contains("PAGER") ->
                                                type = CommonDataKinds.Phone.TYPE_PAGER
                                            param.startsWith("X-") -> {
                                                type = CommonDataKinds.Phone.TYPE_CUSTOM
                                                label = param.substring(2)
                                            }
                                            param.contains("PREF") -> isPrimary = true
                                        }
                                    }
                                } else {
                                    // The old format without TYPE=
                                    val typeParams = paramsPart.split(";")
                                    typeParams.forEach { param ->
                                        when {
                                            param.contains("HOME") -> type = CommonDataKinds.Phone.TYPE_HOME
                                            param.contains("WORK") -> type = CommonDataKinds.Phone.TYPE_WORK
                                            param.contains("CELL") -> type = CommonDataKinds.Phone.TYPE_MOBILE
                                            param.contains("FAX") -> type = CommonDataKinds.Phone.TYPE_FAX_WORK
                                            param.contains("PAGER") -> type = CommonDataKinds.Phone.TYPE_PAGER
                                            param.startsWith("X-") -> {
                                                type = CommonDataKinds.Phone.TYPE_CUSTOM
                                                label = param.substring(2)
                                            }
                                            param.contains("PREF") -> isPrimary = true
                                        }
                                    }
                                }

                                phoneDetails.add(ContactPhoneDetail(
                                    type = type,
                                    label = label,
                                    number = number,
                                    isPrimary = isPrimary
                                ))
                            }
                        }
                        line.startsWith("EMAIL") && line.contains(":") -> {
                            val colonIndex = line.indexOf(":")
                            if (colonIndex > 0) {
                                val emailValue = line.substring(colonIndex + 1)
                                val paramsPart = line.substring(5, colonIndex).uppercase()

                                var type = CommonDataKinds.Email.TYPE_OTHER
                                var label: String? = null

                                if (paramsPart.contains("TYPE=")) {
                                    val typeStr = paramsPart.substringAfter("TYPE=")
                                    val typeParams = typeStr.split(";")

                                    typeParams.forEach { param ->
                                        when {
                                            param.contains("HOME") -> type = CommonDataKinds.Email.TYPE_HOME
                                            param.contains("WORK") -> type = CommonDataKinds.Email.TYPE_WORK
                                            param.startsWith("X-") -> {
                                                type = CommonDataKinds.Email.TYPE_CUSTOM
                                                label = param.substring(2)
                                            }
                                        }
                                    }
                                } else {
                                    val typeParams = paramsPart.split(";")
                                    typeParams.forEach { param ->
                                        when {
                                            param.contains("HOME") -> type = CommonDataKinds.Email.TYPE_HOME
                                            param.contains("WORK") -> type = CommonDataKinds.Email.TYPE_WORK
                                            param.startsWith("X-") -> {
                                                type = CommonDataKinds.Email.TYPE_CUSTOM
                                                label = param.substring(2)
                                            }
                                        }
                                    }
                                }

                                emails.add(ContactEmail(
                                    type = type,
                                    label = label,
                                    value = emailValue
                                ))
                            }
                        }
                        line.startsWith("ADR") && line.contains(":") -> {
                            val colonIndex = line.indexOf(":")
                            if (colonIndex > 0) {
                                val addressParts = line.substring(colonIndex + 1).split(";")
                                // ADR format: P.O. Box; street; city; region; ZIP code; country
                                val formattedAddress = buildString {
                                    if (addressParts.size > 1 && addressParts[1].isNotBlank()) {
                                        append(addressParts[1]) // Street
                                    }
                                    if (addressParts.size > 2 && addressParts[2].isNotBlank()) {
                                        if (isNotEmpty()) append(", ")
                                        append(addressParts[2]) // City
                                    }
                                    if (addressParts.size > 3 && addressParts[3].isNotBlank()) {
                                        if (isNotEmpty()) append(", ")
                                        append(addressParts[3]) // Region
                                    }
                                    if (addressParts.size > 4 && addressParts[4].isNotBlank()) {
                                        if (isNotEmpty()) append(" ")
                                        append(addressParts[4]) // Index
                                    }
                                    if (addressParts.size > 5 && addressParts[5].isNotBlank()) {
                                        if (isNotEmpty()) append(", ")
                                        append(addressParts[5]) // Country
                                    }
                                }

                                val paramsPart = line.substring(3, colonIndex).uppercase()
                                var type = CommonDataKinds.StructuredPostal.TYPE_OTHER
                                var label: String? = null

                                if (paramsPart.contains("TYPE=")) {
                                    val typeStr = paramsPart.substringAfter("TYPE=")
                                    val typeParams = typeStr.split(";")

                                    typeParams.forEach { param ->
                                        when {
                                            param.contains("HOME") -> type = CommonDataKinds.StructuredPostal.TYPE_HOME
                                            param.contains("WORK") -> type = CommonDataKinds.StructuredPostal.TYPE_WORK
                                            param.startsWith("X-") -> {
                                                type = CommonDataKinds.StructuredPostal.TYPE_CUSTOM
                                                label = param.substring(2)
                                            }
                                        }
                                    }
                                } else {
                                    val typeParams = paramsPart.split(";")
                                    typeParams.forEach { param ->
                                        when {
                                            param.contains("HOME") -> type = CommonDataKinds.StructuredPostal.TYPE_HOME
                                            param.contains("WORK") -> type = CommonDataKinds.StructuredPostal.TYPE_WORK
                                            param.startsWith("X-") -> {
                                                type = CommonDataKinds.StructuredPostal.TYPE_CUSTOM
                                                label = param.substring(2)
                                            }
                                        }
                                    }
                                }

                                if (formattedAddress.isNotBlank()) {
                                    addresses.add(ContactAddress(
                                        type = type,
                                        label = label,
                                        formattedAddress = formattedAddress
                                    ))
                                }
                            }
                        }
                        line.startsWith("BDAY:") -> {
                            val date = line.substring(5)
                            if (date.isNotBlank()) {
                                var formattedDate = date
                                // If the date is in the YYYYMMDD format, add separators
                                if (formattedDate.matches(Regex("\\d{8}"))) {
                                    formattedDate = "${formattedDate.substring(0, 4)}-${formattedDate.substring(4, 6)}-${formattedDate.substring(6, 8)}"
                                }
                                events.add(ContactEvent(
                                    type = CommonDataKinds.Event.TYPE_BIRTHDAY,
                                    label = null,
                                    date = formattedDate
                                ))
                            }
                        }
                        line.startsWith("X-ANNIVERSARY:") -> {
                            val date = line.substring(14)
                            if (date.isNotBlank()) {
                                events.add(ContactEvent(
                                    type = CommonDataKinds.Event.TYPE_ANNIVERSARY,
                                    label = null,
                                    date = date
                                ))
                            }
                        }
                        line.startsWith("X-EVENT-") && line.contains(":") -> {
                            val colonIndex = line.indexOf(":")
                            if (colonIndex > 0) {
                                val date = line.substring(colonIndex + 1)
                                val label = if (colonIndex > 8) line.substring(8, colonIndex).ifBlank { "OTHER" } else "OTHER"
                                if (date.isNotBlank()) {
                                    events.add(ContactEvent(
                                        type = CommonDataKinds.Event.TYPE_CUSTOM,
                                        label = label,
                                        date = date
                                    ))
                                }
                            }
                        }
                        line.startsWith("NOTE:") -> {
                            notes = line.substring(5)
                        }
                        line.startsWith("PHOTO;") && line.contains(":") -> {
                            val colonIndex = line.indexOf(":")
                            if (colonIndex > 0 && line.contains("ENCODING=B")) {
                                val base64Data = line.substring(colonIndex + 1)
                                try {
                                    val bytes = android.util.Base64.decode(base64Data, android.util.Base64.DEFAULT)
                                    val fileName = "temp_contact_${System.currentTimeMillis()}.jpg"
                                    val file = java.io.File(context.filesDir, fileName)
                                    file.writeBytes(bytes)
                                    photoUri = file.toUri().toString()
                                } catch (_: Exception) {
                                }
                            }
                        }
                        line.startsWith("X-FAVORITE:TRUE") -> {
                            isFavorite = true
                        }
                    }
                }

                val displayName = buildString {
                    if (namePrefix.isNotBlank()) append("$namePrefix ")
                    if (givenName.isNotBlank()) append("$givenName ")
                    if (middleName.isNotBlank()) append("$middleName ")
                    if (familyName.isNotBlank()) append(familyName)
                    if (nameSuffix.isNotBlank()) append(", $nameSuffix")
                }.trim()

                val hasName = displayName.isNotBlank() || company.isNotBlank() || jobTitle.isNotBlank()
                val hasPhone = phoneDetails.isNotEmpty()

                if (hasName || hasPhone) {
                    saveContact(Contact(
                        id = "0",
                        namePrefix = namePrefix,
                        givenName = givenName,
                        middleName = middleName,
                        familyName = familyName,
                        nameSuffix = nameSuffix,
                        nickname = nickname,
                        company = company,
                        jobTitle = jobTitle,
                        phoneNumbers = phoneDetails.map { it.number },
                        phoneDetails = phoneDetails,
                        emails = emails,
                        addresses = addresses,
                        events = events,
                        photoUri = photoUri,
                        isFavorite = isFavorite,
                        isPrivate = true,
                        notes = notes,
                    ))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override suspend fun setContactHidden(contactId: String, isHidden: Boolean) = withContext(Dispatchers.IO) {
        if (contactId.startsWith("p")) {
            val id = contactId.substring(1).toLongOrNull() ?: return@withContext
            privateContactDao.setHidden(id, isHidden)
        }
    }

    override suspend fun getHiddenNumbers(): List<String> = withContext(Dispatchers.IO) {
        return@withContext try {
            privateContactDao.getAll()
                .filter { it.isHidden }
                .flatMap { entity ->
                    runCatching { Json.decodeFromString<List<String>>(entity.phoneNumbersJson) }
                        .getOrDefault(emptyList())
                }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun isNumberHidden(number: String): Boolean = withContext(Dispatchers.IO) {
        if (number.isBlank()) return@withContext false
        val clean = number.replace(" ", "")
        return@withContext getHiddenNumbers().any { areNumbersEqual(it, clean) }
    }

    override suspend fun getTrashedContacts(): List<TrashedContactEntity> = withContext(Dispatchers.IO) {
        pruneOldTrash()
        return@withContext try {
            trashedContactDao.getAll()
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun restoreTrashedContact(localId: Long): Boolean = withContext(Dispatchers.IO) {
        val entry = trashedContactDao.getById(localId) ?: return@withContext false
        val contact = entry.toContact() ?: return@withContext false
        saveContact(contact.copy(id = "0"))
        trashedContactDao.deleteById(localId)
        return@withContext true
    }

    override suspend fun permanentlyDeleteTrashedContact(localId: Long) = withContext(Dispatchers.IO) {
        trashedContactDao.deleteById(localId)
    }

    override suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        trashedContactDao.deleteAll()
    }

    override suspend fun pruneOldTrash() {
        val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000L)
        try {
            trashedContactDao.pruneOlderThan(thirtyDaysAgo)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // Goodwy
    data class ContactSource(
        val accountName: String?,
        val accountType: String?,
        val isPrimary: Boolean = false,
        val rawContactId: String,
        val isReadOnly: Boolean
    )

    data class RawContactInfo(
        val rawContactId: String,
        val accountName: String?,
        val accountType: String?,
        val contactId: String,
        val isReadOnly: Boolean
    )

    override suspend fun getRawContactsForContact(contactId: String): List<RawContactInfo> = withContext(Dispatchers.IO) {
        val rawContacts = mutableListOf<RawContactInfo>()

        val projection = arrayOf(
            ContactsContract.RawContacts._ID,
            ContactsContract.RawContacts.ACCOUNT_NAME,
            ContactsContract.RawContacts.ACCOUNT_TYPE,
            ContactsContract.RawContacts.SOURCE_ID,
            ContactsContract.RawContacts.VERSION,
            ContactsContract.RawContacts.CONTACT_ID,
            ContactsContract.RawContacts.DIRTY,
            ContactsContract.RawContacts.DELETED
        )

        try {
            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                projection,
                "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                arrayOf(contactId),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
                val accountNameIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                val accountTypeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                val contactIdIdx = cursor.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)

                while (cursor.moveToNext()) {
                    val rawId = cursor.getString(idIdx)
                    val accountName = cursor.getString(accountNameIdx)
                    val accountType = cursor.getString(accountTypeIdx)
                    val contactId = cursor.getString(contactIdIdx)

                    rawContacts.add(
                        RawContactInfo(
                            rawContactId = rawId,
                            accountName = accountName,
                            accountType = accountType,
                            contactId = contactId,
                            isReadOnly = isReadOnlyAccountType(accountType)
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }

        rawContacts
    }

    // We use Android's aggregation mechanism to avoid data loss.
    override suspend fun mergeContacts(targetContactId: String, sourceContactIds: List<String>) = withContext(Dispatchers.IO) {
        if (targetContactId.startsWith("p")) return@withContext

        val targetRawIds = getRawContactIds(targetContactId)
        if (targetRawIds.isEmpty()) return@withContext

        val ops = ArrayList<ContentProviderOperation>()

        sourceContactIds.forEach { sourceId ->
            if (sourceId == targetContactId || sourceId.startsWith("p")) return@forEach

            val sourceRawIds = getRawContactIds(sourceId)

            targetRawIds.forEach { tIdStr ->
                val tId = tIdStr.toLong()
                sourceRawIds.forEach { sIdStr ->
                    val sId = sIdStr.toLong()
                    if (tId == sId) return@forEach
                    val id1 = minOf(tId, sId)
                    val id2 = maxOf(tId, sId)

                    ops.add(
                        ContentProviderOperation.newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
                            .withValue(ContactsContract.AggregationExceptions.TYPE, ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER)
                            .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, id1)
                            .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, id2)
                            .build()
                    )
                }
            }

            CallBackgroundStore.clearBlocking(context, sourceId, emptyList())
            CallingCardStore.clearBlocking(context, sourceId, emptyList())
        }

        try {
            if (ops.isNotEmpty()) {
                context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override suspend fun unmergeAllSources(contactId: String) = withContext(Dispatchers.IO) {
        if (contactId.startsWith("p")) return@withContext

        val rawIds = getRawContactIds(contactId).map { it.toLong() }
        if (rawIds.size < 2) return@withContext

        val ops = ArrayList<ContentProviderOperation>()

        for ((i, element) in rawIds.withIndex()) {
            for (j in i + 1 until rawIds.size) {
                val id1 = minOf(element, rawIds[j])
                val id2 = maxOf(element, rawIds[j])

                ops.add(
                    ContentProviderOperation.newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
                        .withValue(ContactsContract.AggregationExceptions.TYPE, ContactsContract.AggregationExceptions.TYPE_KEEP_SEPARATE)
                        .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, id1)
                        .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, id2)
                        .build()
                )
            }
        }

        try {
            if (ops.isNotEmpty()) {
                context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override suspend fun getRawContactData(rawContactId: String): Contact? = withContext(Dispatchers.IO) {
        val (accName, accType) = getAccountInfoByRawId(rawContactId)
        val rawIsReadOnly = isReadOnlyAccountType(accType)

        val projection = arrayOf(
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.Data.DISPLAY_NAME_PRIMARY,
            ContactsContract.Data.PHOTO_URI,
            ContactsContract.Data.MIMETYPE,
            ContactsContract.Data.DATA1,
            ContactsContract.Data.DATA2,
            ContactsContract.Data.DATA3,
            ContactsContract.Data.DATA4,
            ContactsContract.Data.IS_PRIMARY,
            ContactsContract.Data.IS_SUPER_PRIMARY,
            ContactsContract.Data.STARRED,
            CommonDataKinds.StructuredName.PREFIX,
            CommonDataKinds.StructuredName.GIVEN_NAME,
            CommonDataKinds.StructuredName.MIDDLE_NAME,
            CommonDataKinds.StructuredName.FAMILY_NAME,
            CommonDataKinds.StructuredName.SUFFIX,
            CommonDataKinds.Organization.COMPANY,
            CommonDataKinds.Organization.TITLE,
            ContactsContract.Data.PHOTO_ID
        )

        var contact: Contact? = null
        var contactId: String? = null
        var photoUri: String? = null

        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                "${ContactsContract.Data.RAW_CONTACT_ID} = ?",
                arrayOf(rawContactId),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val photoIdx = cursor.getColumnIndex(ContactsContract.Data.PHOTO_URI)
                val mimeIdx = cursor.getColumnIndex(ContactsContract.Data.MIMETYPE)
                val data1Idx = cursor.getColumnIndex(ContactsContract.Data.DATA1)
                val data2Idx = cursor.getColumnIndex(ContactsContract.Data.DATA2)
                val data3Idx = cursor.getColumnIndex(ContactsContract.Data.DATA3)
                val isPrimaryIdx = cursor.getColumnIndex(ContactsContract.Data.IS_PRIMARY)
                val isSuperPrimaryIdx = cursor.getColumnIndex(ContactsContract.Data.IS_SUPER_PRIMARY)
                val starredIdx = cursor.getColumnIndex(ContactsContract.Data.STARRED)

                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx)
                    if (contactId == null) contactId = id
                    val mimeType = cursor.getString(mimeIdx)
                    val data1 = cursor.getString(data1Idx)
                    val isStarred = cursor.getInt(starredIdx) == 1

                    if (mimeType == CommonDataKinds.Photo.CONTENT_ITEM_TYPE) {
                        photoUri = cursor.getString(photoIdx)
                        continue
                    }

                    val currentContact = contact ?: Contact(
                        id = id ?: "",
                        photoUri = null,
                        isFavorite = isStarred,
                        accountName = accName,
                        accountType = accType,
                        isReadOnly = rawIsReadOnly
                    )

                    contact = when (mimeType) {
                        CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> {
                            val prefixIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.PREFIX)
                            val givenNameIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.GIVEN_NAME)
                            val middleNameIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.MIDDLE_NAME)
                            val familyNameIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.FAMILY_NAME)
                            val suffixIndex = cursor.getColumnIndex(CommonDataKinds.StructuredName.SUFFIX)

                            val prefix = if (prefixIndex >= 0) cursor.getString(prefixIndex) ?: "" else ""
                            val givenName = if (givenNameIndex >= 0) cursor.getString(givenNameIndex) ?: "" else ""
                            val middleName = if (middleNameIndex >= 0) cursor.getString(middleNameIndex) ?: "" else ""
                            val familyName = if (familyNameIndex >= 0) cursor.getString(familyNameIndex) ?: "" else ""
                            val suffix = if (suffixIndex >= 0) cursor.getString(suffixIndex) ?: "" else ""

                            currentContact.copy(
                                namePrefix = prefix,
                                givenName = givenName,
                                middleName = middleName,
                                familyName = familyName,
                                nameSuffix = suffix
                            )
                        }
                        CommonDataKinds.Nickname.CONTENT_ITEM_TYPE -> {
                            if (data1 != null) currentContact.copy(nickname = data1) else currentContact
                        }
                        CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                            if (data1 != null) {
                                val type = cursor.getInt(data2Idx)
                                val label = cursor.getString(data3Idx)
                                val isPrimary = cursor.getInt(isPrimaryIdx) == 1 || cursor.getInt(isSuperPrimaryIdx) == 1

                                val phoneDetail = ContactPhoneDetail(
                                    number = data1,
                                    type = type,
                                    label = label,
                                    isPrimary = isPrimary
                                )

                                currentContact.copy(
                                    phoneNumbers = deduplicateNumbers(currentContact.phoneNumbers + data1),
                                    phoneDetails = deduplicatePhoneDetails(currentContact.phoneDetails + phoneDetail)
                                )
                            } else currentContact
                        }
                        CommonDataKinds.Email.CONTENT_ITEM_TYPE -> {
                            if (data1 != null) {
                                val type = cursor.getInt(data2Idx)
                                val label = cursor.getString(data3Idx)
                                val email = ContactEmail(type, label, data1)
                                currentContact.copy(emails = (currentContact.emails + email).distinct())
                            } else currentContact
                        }
                        CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE -> {
                            if (data1 != null) {
                                val type = cursor.getInt(data2Idx)
                                val label = cursor.getString(data3Idx)
                                val address = ContactAddress(type, label, data1)
                                currentContact.copy(addresses = (currentContact.addresses + address).distinct())
                            } else currentContact
                        }
                        CommonDataKinds.Event.CONTENT_ITEM_TYPE -> {
                            if (data1 != null) {
                                val type = cursor.getInt(data2Idx)
                                val label = cursor.getString(data3Idx)
                                val event = ContactEvent(type, label, data1)
                                currentContact.copy(events = (currentContact.events + event).distinct())
                            } else currentContact
                        }
                        CommonDataKinds.Note.CONTENT_ITEM_TYPE -> {
                            if (data1 != null) currentContact.copy(notes = data1) else currentContact
                        }
                        CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> {
                            val companyIndex = cursor.getColumnIndex(CommonDataKinds.Organization.COMPANY)
                            val titleIndex = cursor.getColumnIndex(CommonDataKinds.Organization.TITLE)

                            val company = if (companyIndex >= 0) cursor.getString(companyIndex) ?: "" else ""
                            val jobTitle = if (titleIndex >= 0) cursor.getString(titleIndex) ?: "" else ""

                            currentContact.copy(
                                company = company,
                                jobTitle = jobTitle
                            )
                        }
                        else -> currentContact
                    }
                }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }

        return@withContext contact?.copy(photoUri = getPhotoUriForRawContact(rawContactId) ?: photoUri)
    }

    private fun getAccountInfoByRawId(rawContactId: String): Pair<String?, String?> {
        try {
            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.RawContacts.ACCOUNT_NAME,
                    ContactsContract.RawContacts.ACCOUNT_TYPE
                ),
                "${ContactsContract.RawContacts._ID} = ?",
                arrayOf(rawContactId),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                    val typeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                    val name = if (nameIdx != -1) cursor.getString(nameIdx) else null
                    val type = if (typeIdx != -1) cursor.getString(typeIdx) else null
                    return Pair(name, type)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return Pair(null, null)
    }

    // A method for retrieving a photo associated with a specific RawContact
    private fun getPhotoUriForRawContact(rawContactId: String): String? {
        var photoUri: String? = null

        try {
            val projection = arrayOf(
                ContactsContract.Data.PHOTO_URI,
                ContactsContract.Data._ID
            )

            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND " +
                        "${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(rawContactId, CommonDataKinds.Photo.CONTENT_ITEM_TYPE),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val photoUriIdx = cursor.getColumnIndex(ContactsContract.Data.PHOTO_URI)
                    photoUri = cursor.getString(photoUriIdx)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return photoUri
    }

    override suspend fun updateRawContact(rawContactId: String, contact: Contact) = withContext(Dispatchers.IO) {
        val (_, accType) = getAccountInfoByRawId(rawContactId)
        if (isReadOnlyAccountType(accType)) {
            android.util.Log.w("ContactsRepository", "Refusing to update read-only raw contact $rawContactId")
            return@withContext
        }

        val ops = ArrayList<ContentProviderOperation>()

        // 1. StructuredName
        val nameSelection = "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND " +
                "${ContactsContract.Data.MIMETYPE} = ?"
        val nameArgs = arrayOf(rawContactId, CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)

        // Check if a name already exists
        val hasName = checkIfDataExists(rawContactId, CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)

        if (hasName) {
            // Updating an existing name
            val nameBuilder = ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                .withSelection(nameSelection, nameArgs)
                .withValue(CommonDataKinds.StructuredName.DISPLAY_NAME, contact.displayName)

            if (contact.namePrefix.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.PREFIX, contact.namePrefix)
            }
            if (contact.givenName.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.GIVEN_NAME, contact.givenName)
            }
            if (contact.middleName.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.MIDDLE_NAME, contact.middleName)
            }
            if (contact.familyName.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.FAMILY_NAME, contact.familyName)
            }
            if (contact.nameSuffix.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.SUFFIX, contact.nameSuffix)
            }
            ops.add(nameBuilder.build())
        } else {
            // Let's create a new name
            val nameBuilder = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                .withValue(CommonDataKinds.StructuredName.DISPLAY_NAME, contact.displayName)

            if (contact.namePrefix.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.PREFIX, contact.namePrefix)
            }
            if (contact.givenName.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.GIVEN_NAME, contact.givenName)
            }
            if (contact.middleName.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.MIDDLE_NAME, contact.middleName)
            }
            if (contact.familyName.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.FAMILY_NAME, contact.familyName)
            }
            if (contact.nameSuffix.isNotBlank()) {
                nameBuilder.withValue(CommonDataKinds.StructuredName.SUFFIX, contact.nameSuffix)
            }
            ops.add(nameBuilder.build())
        }

        // 2. Nickname
        updateOrInsertData(
            ops = ops,
            rawContactId = rawContactId,
            mimeType = CommonDataKinds.Nickname.CONTENT_ITEM_TYPE,
            values = mapOf(
                CommonDataKinds.Nickname.NAME to contact.nickname,
                CommonDataKinds.Nickname.TYPE to CommonDataKinds.Nickname.TYPE_DEFAULT
            ),
            checkNotEmpty = { contact.nickname.isNotBlank() }
        )

        // 3. Organization
        if (contact.company.isNotBlank() || contact.jobTitle.isNotBlank()) {
            val values = mutableMapOf<String, Any>()
            if (contact.company.isNotBlank()) {
                values[CommonDataKinds.Organization.COMPANY] = contact.company
            }
            if (contact.jobTitle.isNotBlank()) {
                values[CommonDataKinds.Organization.TITLE] = contact.jobTitle
            }

            updateOrInsertData(
                ops = ops,
                rawContactId = rawContactId,
                mimeType = CommonDataKinds.Organization.CONTENT_ITEM_TYPE,
                values = values,
                checkNotEmpty = { true }
            )
        }

        // 4. Photo
        val photoBytes = contact.photoUri?.let { getPhotoBytes(it) }
        if (photoBytes != null) {
            updateOrInsertData(
                ops = ops,
                rawContactId = rawContactId,
                mimeType = CommonDataKinds.Photo.CONTENT_ITEM_TYPE,
                values = mapOf(CommonDataKinds.Photo.PHOTO to photoBytes),
                checkNotEmpty = { true }
            )
        }
//        else {
//            ops.add(
//                ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
//                    .withSelection(
//                        "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND " +
//                                "${ContactsContract.Data.MIMETYPE} = ?",
//                        arrayOf(rawContactId, CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
//                    )
//                    .build()
//            )
//        }

        // 5. Phone numbers
        ops.add(
            ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                .withSelection(
                    "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND " +
                            "${ContactsContract.Data.MIMETYPE} = ?",
                    arrayOf(rawContactId, CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                )
                .build()
        )

        val dedupPhoneDetails = deduplicatePhoneDetails(contact.phoneDetails)
        val dedupPhoneNumbers = deduplicateNumbers(contact.phoneNumbers)
        if (dedupPhoneDetails.isNotEmpty()) {
            dedupPhoneDetails.forEach { phoneDetail ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                        .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                        .withValue(CommonDataKinds.Phone.NUMBER, phoneDetail.number)
                        .withValue(CommonDataKinds.Phone.TYPE, phoneDetail.type)
                        .withValue(CommonDataKinds.Phone.LABEL, phoneDetail.label)
                        .withValue(CommonDataKinds.Phone.IS_PRIMARY, if (phoneDetail.isPrimary) 1 else 0)
                        .build()
                )
            }
        } else if (dedupPhoneNumbers.isNotEmpty()) {
            dedupPhoneNumbers.forEach { number ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                        .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                        .withValue(CommonDataKinds.Phone.NUMBER, number)
                        .withValue(CommonDataKinds.Phone.TYPE, CommonDataKinds.Phone.TYPE_MOBILE)
                        .build()
                )
            }
        }

        // 6. Email
        ops.add(
            ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                .withSelection(
                    "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND " +
                            "${ContactsContract.Data.MIMETYPE} = ?",
                    arrayOf(rawContactId, CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                )
                .build()
        )

        contact.emails.forEach { email ->
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                    .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                    .withValue(CommonDataKinds.Email.ADDRESS, email.value)
                    .withValue(CommonDataKinds.Email.TYPE, email.type)
                    .withValue(CommonDataKinds.Email.LABEL, email.label)
                    .build()
            )
        }

        // 7. Addresses
        ops.add(
            ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                .withSelection(
                    "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND " +
                            "${ContactsContract.Data.MIMETYPE} = ?",
                    arrayOf(rawContactId, CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE)
                )
                .build()
        )

        contact.addresses.forEach { address ->
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                    .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE)
                    .withValue(CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS, address.formattedAddress)
                    .withValue(CommonDataKinds.StructuredPostal.TYPE, address.type)
                    .withValue(CommonDataKinds.StructuredPostal.LABEL, address.label)
                    .build()
            )
        }

        // 8. Events
        ops.add(
            ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                .withSelection(
                    "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND " +
                            "${ContactsContract.Data.MIMETYPE} = ?",
                    arrayOf(rawContactId, CommonDataKinds.Event.CONTENT_ITEM_TYPE)
                )
                .build()
        )

        contact.events.forEach { event ->
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                    .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Event.CONTENT_ITEM_TYPE)
                    .withValue(CommonDataKinds.Event.START_DATE, event.date)
                    .withValue(CommonDataKinds.Event.TYPE, event.type)
                    .withValue(CommonDataKinds.Event.LABEL, event.label)
                    .build()
            )
        }

        // 9. Notes
        ops.add(
            ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                .withSelection(
                    "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND " +
                            "${ContactsContract.Data.MIMETYPE} = ?",
                    arrayOf(rawContactId, CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                )
                .build()
        )

        if (contact.notes != null) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                    .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                    .withValue(CommonDataKinds.Note.NOTE, contact.notes)
                    .build()
            )
        }

        try {
            contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)

            delay(300.milliseconds)
            val afterRawIds = if (contact.id.isNotEmpty() && !contact.id.startsWith("p")) {
                getRawContactIds(contact.id).map { it.toLong() }
            } else {
                emptyList()
            }

            if (afterRawIds.size <= 1) {
                // We're trying to restore aggregation
                findAndMergeByPhoneNumber(contact.id)
            }

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // A helper method for updating or inserting data
    private fun updateOrInsertData(
        ops: ArrayList<ContentProviderOperation>,
        rawContactId: String,
        mimeType: String,
        values: Map<String, Any>,
        checkNotEmpty: () -> Boolean
    ) {
        if (!checkNotEmpty()) return

        val hasData = checkIfDataExists(rawContactId, mimeType)

        if (hasData) {
            // Updating existing data
            val builder = ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                .withSelection(
                    "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                    arrayOf(rawContactId, mimeType)
                )

            values.forEach { (key, value) ->
                when (value) {
                    is String -> builder.withValue(key, value)
                    is Int -> builder.withValue(key, value)
                    is ByteArray -> builder.withValue(key, value)
                    else -> builder.withValue(key, value.toString())
                }
            }

            ops.add(builder.build())
        } else {
            // Enter the new data
            val builder = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                .withValue(ContactsContract.Data.MIMETYPE, mimeType)

            values.forEach { (key, value) ->
                when (value) {
                    is String -> builder.withValue(key, value)
                    is Int -> builder.withValue(key, value)
                    is ByteArray -> builder.withValue(key, value)
                    else -> builder.withValue(key, value.toString())
                }
            }

            ops.add(builder.build())
        }
    }

    // Checking Whether Data Exists
    private fun checkIfDataExists(rawContactId: String, mimeType: String): Boolean {
        var exists = false
        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data._ID),
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(rawContactId, mimeType),
                null
            )?.use { cursor ->
                exists = cursor.count > 0
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return exists
    }

    private suspend fun findAndMergeByPhoneNumber(contactId: String) {
        if (contactId.startsWith("p")) return

        val contact = getContactById(contactId) ?: return
        val phoneNumbers = contact.phoneNumbers.toSet()
        if (phoneNumbers.isEmpty()) return

        val allContacts = getContacts(false)
        val matchingContacts = allContacts.filter { other ->
            other.id != contactId &&
                    other.phoneNumbers.any { number -> phoneNumbers.contains(number) }
        }

        if (matchingContacts.isNotEmpty()) {
            val allRawIds = mutableListOf<Long>()
            allRawIds.addAll(getRawContactIds(contactId).map { it.toLong() })

            matchingContacts.forEach { other ->
                allRawIds.addAll(getRawContactIds(other.id).map { it.toLong() })
            }

            if (allRawIds.size > 1) {
                mergeRawContactsDirectly(allRawIds.distinct())
            }
        }
    }

    private fun mergeRawContactsDirectly(rawContactIds: List<Long>) {
        if (rawContactIds.size < 2) return

        val ops = ArrayList<ContentProviderOperation>()
        val sortedIds = rawContactIds.sorted()
        val primaryId = sortedIds.first()

        // First, delete the old rules
        for ((i, element) in sortedIds.withIndex()) {
            for (j in i + 1 until sortedIds.size) {
                val id1 = minOf(element, sortedIds[j])
                val id2 = maxOf(element, sortedIds[j])

                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.AggregationExceptions.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.AggregationExceptions.RAW_CONTACT_ID1}=? AND " +
                                    "${ContactsContract.AggregationExceptions.RAW_CONTACT_ID2}=?",
                            arrayOf(id1.toString(), id2.toString())
                        )
                        .build()
                )
            }
        }

        // Add KEEP_TOGETHER
        sortedIds.drop(1).forEach { otherId ->
            val id1 = minOf(primaryId, otherId)
            val id2 = maxOf(primaryId, otherId)

            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.AggregationExceptions.CONTENT_URI)
                    .withValue(
                        ContactsContract.AggregationExceptions.TYPE,
                        ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER
                    )
                    .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, id1)
                    .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, id2)
                    .build()
            )
        }

        try {
            if (ops.isNotEmpty()) {
                contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            }
        } catch (_: Exception) {
        }
    }

    override suspend fun dumpContact(contactId: String): String = withContext(Dispatchers.IO) {
        ContactDumpUtils.dumpFullContact(contentResolver, contactId)
    }

    override suspend fun getPrivateContacts(): List<Contact> = withContext(Dispatchers.IO) {
        privateContactDao.getAll().map { it.toContact() }
    }

    suspend fun isContactEditable(contactId: String): Boolean = withContext(Dispatchers.IO) {
        if (contactId.isBlank() || contactId.startsWith("p")) return@withContext true
        try {
            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.RawContacts.ACCOUNT_TYPE,
                    ContactsContract.RawContacts.DELETED
                ),
                "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                arrayOf(contactId),
                null
            )?.use { cursor ->
                val typeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                val deletedIdx = cursor.getColumnIndex(ContactsContract.RawContacts.DELETED)
                var hasAny = false
                while (cursor.moveToNext()) {
                    val isDeleted = if (deletedIdx != -1) cursor.getInt(deletedIdx) != 0 else false
                    if (isDeleted) continue
                    hasAny = true
                    val type = if (typeIdx != -1) cursor.getString(typeIdx) else null
                    if (!isReadOnlyAccountType(type)) {
                        return@withContext true
                    }
                }
                if (!hasAny) {
                    android.util.Log.w("ContactsRepository", "isContactEditable: no raw contacts for $contactId")
                    return@withContext true
                }
                return@withContext false
            }
        } catch (_: SecurityException) {
            return@withContext true
        }
        return@withContext true
    }

    companion object {
        // Account types whose raw contacts must be treated as read-only
        private val READ_ONLY_ACCOUNT_TYPES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "org.telegram.messenger",
            "org.telegram.plus",
            "org.telegram.messenger.web",
            "org.thoughtcrime.securesms",          // Signal
            "com.viber.voip",
            "com.google.android.apps.tachyon",     // Duo/Meet
            "com.facebook.katana",
            "com.facebook.orca",
            "com.instagram.android",
            "com.linkedin.android",
            "com.skype.raider",
            "com.tencent.mm",                      // WeChat
            "jp.naver.line.android",
            "com.imo.android.imoim",
            "com.twitter.android",
            "us.zoom.videomeetings",
            "com.microsoft.teams",
            "com.truecaller"
        )

        fun isReadOnlyAccountType(accountType: String?): Boolean {
            if (accountType.isNullOrBlank()) return false
            return accountType in READ_ONLY_ACCOUNT_TYPES ||
                    READ_ONLY_ACCOUNT_TYPES.any { accountType.startsWith(it, ignoreCase = true) }
        }
    }
}