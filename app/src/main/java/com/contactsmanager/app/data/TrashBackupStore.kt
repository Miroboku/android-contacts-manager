package com.contactsmanager.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

interface TrashBackupStore {
    suspend fun loadTrashed(): List<TrashedContact>
    suspend fun addTrashed(contacts: List<ContactItem>, deletedAtMillis: Long = System.currentTimeMillis()): List<TrashedContact>
    suspend fun removeByBackupIds(backupIds: Set<String>): List<TrashedContact>
    suspend fun clearAll()
}

class FileTrashBackupStore(
    private val storageFile: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : TrashBackupStore {

    constructor(context: Context) : this(File(context.filesDir, FILE_NAME))

    private val mutex = Mutex()

    override suspend fun loadTrashed(): List<TrashedContact> = withContext(ioDispatcher) {
        mutex.withLock {
            readUnsafe().sortedByDescending { it.deletedAtMillis }
        }
    }

    override suspend fun addTrashed(
        contacts: List<ContactItem>,
        deletedAtMillis: Long,
    ): List<TrashedContact> = withContext(ioDispatcher) {
        mutex.withLock {
            val existing = readUnsafe().toMutableList()
            val added = contacts.map { contact ->
                TrashedContact(
                    backupId = UUID.randomUUID().toString(),
                    originalContactId = contact.id,
                    displayName = contact.displayName,
                    phoneNumbers = contact.phoneNumbers,
                    emails = contact.emails,
                    deletedAtMillis = deletedAtMillis,
                )
            }
            existing.addAll(0, added)
            val sorted = existing.sortedByDescending { it.deletedAtMillis }
            writeUnsafe(sorted)
            sorted
        }
    }

    override suspend fun removeByBackupIds(backupIds: Set<String>): List<TrashedContact> = withContext(ioDispatcher) {
        mutex.withLock {
            val remaining = readUnsafe()
                .filterNot { it.backupId in backupIds }
                .sortedByDescending { it.deletedAtMillis }
            writeUnsafe(remaining)
            remaining
        }
    }

    override suspend fun clearAll() = withContext(ioDispatcher) {
        mutex.withLock {
            if (storageFile.exists()) {
                storageFile.delete()
            }
        }
    }

    private fun readUnsafe(): List<TrashedContact> {
        if (!storageFile.exists()) return emptyList()
        return try {
            val raw = storageFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return emptyList()
            val array = JSONArray(raw)
            val list = ArrayList<TrashedContact>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val backupId = obj.optString("backupId").ifBlank { UUID.randomUUID().toString() }
                val originalId = obj.optLong("originalContactId", -1L)
                val displayName = obj.optString("displayName", AndroidContactsRepository.DEFAULT_UNNAMED_CONTACT)
                val deletedAt = obj.optLong("deletedAtMillis", 0L)
                val phones = obj.optJSONArray("phoneNumbers").toStringList()
                val emails = obj.optJSONArray("emails").toStringList()
                list.add(
                    TrashedContact(
                        backupId = backupId,
                        originalContactId = originalId,
                        displayName = displayName,
                        phoneNumbers = phones,
                        emails = emails,
                        deletedAtMillis = deletedAt,
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeUnsafe(items: List<TrashedContact>) {
        val array = JSONArray()
        for (item in items) {
            val obj = JSONObject().apply {
                put("backupId", item.backupId)
                put("originalContactId", item.originalContactId)
                put("displayName", item.displayName)
                put("deletedAtMillis", item.deletedAtMillis)
                put("phoneNumbers", JSONArray(item.phoneNumbers))
                put("emails", JSONArray(item.emails))
            }
            array.put(obj)
        }

        storageFile.parentFile?.mkdirs()
        val tempFile = File(storageFile.parentFile, "${storageFile.name}.tmp")
        tempFile.writeText(array.toString(), Charsets.UTF_8)
        if (!tempFile.renameTo(storageFile)) {
            storageFile.writeText(array.toString(), Charsets.UTF_8)
            tempFile.delete()
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        val result = ArrayList<String>(length())
        for (i in 0 until length()) {
            val value = optString(i).trim()
            if (value.isNotEmpty()) {
                result.add(value)
            }
        }
        return result
    }

    companion object {
        private const val FILE_NAME = "contacts_trash_backup.json"
    }
}
