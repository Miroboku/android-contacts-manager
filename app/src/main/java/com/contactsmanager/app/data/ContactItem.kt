package com.contactsmanager.app.data

data class ContactItem(
    val id: Long,
    val lookupKey: String,
    val displayName: String,
    val phoneNumbers: List<String> = emptyList(),
    val emails: List<String> = emptyList(),
    val photoThumbnailUri: String? = null,
) {
    val primaryPhone: String?
        get() = phoneNumbers.firstOrNull()

    val email: String?
        get() = emails.firstOrNull()

    val hasPhoneNumber: Boolean
        get() = phoneNumbers.isNotEmpty()

    val normalizedPhones: List<String> = phoneNumbers.map { normalizePhone(it) }

    val initial: String
        get() {
            val trimmed = displayName.trim()
            val firstLetter = trimmed.firstOrNull { it.isLetterOrDigit() }
            return firstLetter?.uppercaseChar()?.toString() ?: "#"
        }
}

data class TrashedContact(
    val backupId: String,
    val originalContactId: Long,
    val displayName: String,
    val phoneNumbers: List<String> = emptyList(),
    val emails: List<String> = emptyList(),
    val deletedAtMillis: Long,
) {
    val primaryPhone: String?
        get() = phoneNumbers.firstOrNull()

    val email: String?
        get() = emails.firstOrNull()

    val initial: String
        get() {
            val trimmed = displayName.trim()
            val firstLetter = trimmed.firstOrNull { it.isLetterOrDigit() }
            return firstLetter?.uppercaseChar()?.toString() ?: "#"
        }
}

data class DeleteResult(
    val deletedContacts: List<ContactItem>,
    val failedCount: Int,
) {
    val deletedCount: Int
        get() = deletedContacts.size
}

data class RestoreResult(
    val restoredBackupIds: Set<String>,
    val failedCount: Int,
) {
    val restoredCount: Int
        get() = restoredBackupIds.size
}

fun normalizePhone(raw: String): String {
    val builder = StringBuilder(raw.length)
    for (ch in raw) {
        if (ch.isDigit() || (ch == '+' && builder.isEmpty())) {
            builder.append(ch)
        }
    }
    return builder.toString()
}

/**
 * Produces a comparable key for duplicate phone matching.
 * Strips formatting and compares the last 9 digits when a number has >= 9 digits
 * so "+380 (50) 123-45-67" and "0501234567" match reliably.
 */
fun phoneMatchKey(raw: String): String {
    val digitsOnly = raw.filter { it.isDigit() }
    if (digitsOnly.length < 3) return ""
    return if (digitsOnly.length >= 9) digitsOnly.takeLast(9) else digitsOnly
}
