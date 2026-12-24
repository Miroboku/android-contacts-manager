package com.contactsmanager.app.data

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.provider.ContactsContract
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

interface ContactsRepository {
    suspend fun loadContacts(): List<ContactItem>

    suspend fun deleteContacts(
        contacts: List<ContactItem>,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> },
    ): DeleteResult

    suspend fun restoreContacts(
        trashedContacts: List<TrashedContact>,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> },
    ): RestoreResult
}

class AndroidContactsRepository(
    private val contentResolver: ContentResolver,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ContactsRepository {

    override suspend fun loadContacts(): List<ContactItem> = withContext(ioDispatcher) {
        val phonesByContactId = loadPhoneNumbers()
        val emailsByContactId = loadEmails()
        val contacts = mutableListOf<ContactItem>()

        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.LOOKUP_KEY,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
        )

        contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC",
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
            val lookupIdx = cursor.getColumnIndex(ContactsContract.Contacts.LOOKUP_KEY)
            val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
            val photoIdx = cursor.getColumnIndex(ContactsContract.Contacts.PHOTO_THUMBNAIL_URI)

            while (cursor.moveToNext()) {
                if (idIdx < 0) continue
                val id = cursor.getLong(idIdx)
                val lookupKey = if (lookupIdx >= 0) cursor.getString(lookupIdx).orEmpty() else ""
                val rawName = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                val photoUri = if (photoIdx >= 0) cursor.getString(photoIdx) else null
                val phones = phonesByContactId[id].orEmpty()
                val emails = emailsByContactId[id].orEmpty()

                contacts.add(
                    ContactItem(
                        id = id,
                        lookupKey = lookupKey,
                        displayName = rawName.ifBlank { DEFAULT_UNNAMED_CONTACT },
                        phoneNumbers = phones,
                        emails = emails,
                        photoThumbnailUri = photoUri,
                    )
                )
            }
        }

        val collator = Collator.getInstance(Locale.getDefault()).apply {
            strength = Collator.PRIMARY
        }

        contacts.sortedWith(
            compareBy<ContactItem> { it.displayName == DEFAULT_UNNAMED_CONTACT }
                .thenComparator { a, b -> collator.compare(a.displayName, b.displayName) }
                .thenBy { it.id }
        )
    }

    override suspend fun deleteContacts(
        contacts: List<ContactItem>,
        onProgress: (processed: Int, total: Int) -> Unit,
    ): DeleteResult = withContext(ioDispatcher) {
        if (contacts.isEmpty()) {
            return@withContext DeleteResult(deletedContacts = emptyList(), failedCount = 0)
        }

        val total = contacts.size
        val deleted = mutableListOf<ContactItem>()
        var failedCount = 0
        var processed = 0

        onProgress(0, total)

        contacts.chunked(DELETE_BATCH_SIZE).forEach { batch ->
            val batchCounts = tryDeleteBatch(batch)
            if (batchCounts != null) {
                batch.forEachIndexed { index, contact ->
                    val rows = batchCounts.getOrNull(index) ?: 0
                    if (rows > 0 || deleteSingleContact(contact)) {
                        deleted.add(contact)
                    } else {
                        failedCount++
                    }
                    processed++
                }
                onProgress(processed, total)
            } else {
                // If batch failed (e.g. a read-only contact in the chunk), delete individually
                for (contact in batch) {
                    if (deleteSingleContact(contact)) {
                        deleted.add(contact)
                    } else {
                        failedCount++
                    }
                    processed++
                    onProgress(processed, total)
                }
            }
        }

        DeleteResult(deletedContacts = deleted, failedCount = failedCount)
    }

    override suspend fun restoreContacts(
        trashedContacts: List<TrashedContact>,
        onProgress: (processed: Int, total: Int) -> Unit,
    ): RestoreResult = withContext(ioDispatcher) {
        if (trashedContacts.isEmpty()) {
            return@withContext RestoreResult(restoredBackupIds = emptySet(), failedCount = 0)
        }

        val total = trashedContacts.size
        val restoredIds = LinkedHashSet<String>()
        var failedCount = 0

        onProgress(0, total)

        trashedContacts.forEachIndexed { index, trashed ->
            if (insertSingleContact(trashed)) {
                restoredIds.add(trashed.backupId)
            } else {
                failedCount++
            }
            onProgress(index + 1, total)
        }

        RestoreResult(restoredBackupIds = restoredIds, failedCount = failedCount)
    }

    private fun insertSingleContact(trashed: TrashedContact): Boolean {
        return try {
            val operations = ArrayList<ContentProviderOperation>()

            operations.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                    .build()
            )

            val nameToInsert = trashed.displayName.takeIf {
                it.isNotBlank() && it != DEFAULT_UNNAMED_CONTACT
            }
            if (nameToInsert != null) {
                operations.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
                        )
                        .withValue(
                            ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,
                            nameToInsert,
                        )
                        .build()
                )
            }

            for (phone in trashed.phoneNumbers) {
                if (phone.isBlank()) continue
                operations.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
                        )
                        .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
                        .withValue(
                            ContactsContract.CommonDataKinds.Phone.TYPE,
                            ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
                        )
                        .build()
                )
            }

            for (email in trashed.emails) {
                if (email.isBlank()) continue
                operations.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE,
                        )
                        .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email)
                        .withValue(
                            ContactsContract.CommonDataKinds.Email.TYPE,
                            ContactsContract.CommonDataKinds.Email.TYPE_OTHER,
                        )
                        .build()
                )
            }

            val results = contentResolver.applyBatch(ContactsContract.AUTHORITY, operations)
            results.firstOrNull()?.uri != null
        } catch (_: Exception) {
            false
        }
    }

    private fun tryDeleteBatch(batch: List<ContactItem>): List<Int>? {
        return try {
            val operations = ArrayList<ContentProviderOperation>(batch.size)
            for (contact in batch) {
                val uri = contactDeleteUri(contact)
                operations.add(ContentProviderOperation.newDelete(uri).build())
            }
            val results = contentResolver.applyBatch(ContactsContract.AUTHORITY, operations)
            results.map { it.count ?: 0 }
        } catch (_: Exception) {
            null
        }
    }

    private fun deleteSingleContact(contact: ContactItem): Boolean {
        return try {
            val uri = contactDeleteUri(contact)
            val deletedByLookup = contentResolver.delete(uri, null, null)
            if (deletedByLookup > 0) {
                true
            } else {
                val deletedRaw = contentResolver.delete(
                    ContactsContract.RawContacts.CONTENT_URI,
                    "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                    arrayOf(contact.id.toString()),
                )
                deletedRaw > 0
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun contactDeleteUri(contact: ContactItem): Uri {
        return if (contact.lookupKey.isNotBlank()) {
            ContactsContract.Contacts.getLookupUri(contact.id, contact.lookupKey)
        } else {
            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contact.id)
        }
    }

    private fun loadPhoneNumbers(): Map<Long, List<String>> {
        val map = HashMap<Long, MutableList<String>>()
        val seenNormalized = HashMap<Long, MutableSet<String>>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )

        contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            null,
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

            while (cursor.moveToNext()) {
                if (idIdx < 0 || numberIdx < 0) continue
                val contactId = cursor.getLong(idIdx)
                val number = cursor.getString(numberIdx)?.trim().orEmpty()
                if (number.isEmpty()) continue

                val normalized = normalizePhone(number).ifEmpty { number }
                val seen = seenNormalized.getOrPut(contactId) { LinkedHashSet() }
                if (seen.add(normalized)) {
                    map.getOrPut(contactId) { mutableListOf() }.add(number)
                }
            }
        }

        return map
    }

    private fun loadEmails(): Map<Long, List<String>> {
        val map = HashMap<Long, MutableList<String>>()
        val seenLower = HashMap<Long, MutableSet<String>>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Email.CONTACT_ID,
            ContactsContract.CommonDataKinds.Email.ADDRESS,
        )

        contentResolver.query(
            ContactsContract.CommonDataKinds.Email.CONTENT_URI,
            projection,
            null,
            null,
            null,
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.CONTACT_ID)
            val emailIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)

            while (cursor.moveToNext()) {
                if (idIdx < 0 || emailIdx < 0) continue
                val contactId = cursor.getLong(idIdx)
                val email = cursor.getString(emailIdx)?.trim().orEmpty()
                if (email.isEmpty()) continue

                val seen = seenLower.getOrPut(contactId) { LinkedHashSet() }
                if (seen.add(email.lowercase())) {
                    map.getOrPut(contactId) { mutableListOf() }.add(email)
                }
            }
        }

        return map
    }

    companion object {
        const val DEFAULT_UNNAMED_CONTACT = "Без імені"
        private const val DELETE_BATCH_SIZE = 50
    }
}
