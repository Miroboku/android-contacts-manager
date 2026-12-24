package com.contactsmanager.app.ui

import com.contactsmanager.app.data.ContactItem
import com.contactsmanager.app.data.DuplicateGroup
import com.contactsmanager.app.data.TrashedContact
import com.contactsmanager.app.data.normalizePhone

enum class AppTab {
    CONTACTS,
    DUPLICATES,
    TRASH,
}

enum class ContactFilter {
    ALL,
    NO_PHONE,
    SELECTED,
}

enum class OperationKind {
    DELETING,
    RESTORING,
}

data class OperationProgress(
    val kind: OperationKind,
    val processed: Int,
    val total: Int,
)

data class ContactsUiState(
    val activeTab: AppTab = AppTab.CONTACTS,
    val allContacts: List<ContactItem> = emptyList(),
    val duplicateGroups: List<DuplicateGroup> = emptyList(),
    val recommendedDuplicateIds: Set<Long> = emptySet(),
    val trashedContacts: List<TrashedContact> = emptyList(),
    val selectedIds: Set<Long> = emptySet(),
    val searchQuery: String = "",
    val trashSearchQuery: String = "",
    val activeFilter: ContactFilter = ContactFilter.ALL,
    val isLoading: Boolean = false,
    val operationProgress: OperationProgress? = null,
    val showDeleteConfirmation: Boolean = false,
    val showClearTrashConfirmation: Boolean = false,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
) {
    val filteredContacts: List<ContactItem>
        get() {
            val trimmedQuery = searchQuery.trim()
            val lowerQuery = trimmedQuery.lowercase()
            val digitQuery = normalizePhone(trimmedQuery)

            return allContacts.filter { contact ->
                val matchesFilter = when (activeFilter) {
                    ContactFilter.ALL -> true
                    ContactFilter.NO_PHONE -> !contact.hasPhoneNumber
                    ContactFilter.SELECTED -> contact.id in selectedIds
                }
                if (!matchesFilter) return@filter false

                if (trimmedQuery.isEmpty()) return@filter true

                val nameMatches = contact.displayName.lowercase().contains(lowerQuery)
                val emailMatches = contact.emails.any { it.lowercase().contains(lowerQuery) }
                val rawPhoneMatches = contact.phoneNumbers.any { it.lowercase().contains(lowerQuery) }
                val normalizedPhoneMatches = digitQuery.isNotEmpty() &&
                    contact.normalizedPhones.any { it.contains(digitQuery) }

                nameMatches || emailMatches || rawPhoneMatches || normalizedPhoneMatches
            }
        }

    val filteredTrashedContacts: List<TrashedContact>
        get() {
            val trimmedQuery = trashSearchQuery.trim()
            if (trimmedQuery.isEmpty()) return trashedContacts
            val lowerQuery = trimmedQuery.lowercase()
            val digitQuery = normalizePhone(trimmedQuery)

            return trashedContacts.filter { item ->
                val nameMatches = item.displayName.lowercase().contains(lowerQuery)
                val emailMatches = item.emails.any { it.lowercase().contains(lowerQuery) }
                val phoneMatches = item.phoneNumbers.any { phone ->
                    phone.lowercase().contains(lowerQuery) ||
                        (digitQuery.isNotEmpty() && normalizePhone(phone).contains(digitQuery))
                }
                nameMatches || emailMatches || phoneMatches
            }
        }

    val selectedContacts: List<ContactItem>
        get() = allContacts.filter { it.id in selectedIds }

    val selectedCount: Int
        get() = selectedIds.size

    val noPhoneCount: Int
        get() = allContacts.count { !it.hasPhoneNumber }

    val isOperationRunning: Boolean
        get() = operationProgress != null

    val areAllVisibleSelected: Boolean
        get() {
            val visible = filteredContacts
            return visible.isNotEmpty() && visible.all { it.id in selectedIds }
        }

    val areRecommendedDuplicatesSelected: Boolean
        get() = recommendedDuplicateIds.isNotEmpty() &&
            recommendedDuplicateIds.all { it in selectedIds }
}

fun formatContactsCountUk(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val word = when {
        mod100 in 11..19 -> "контактів"
        mod10 == 1 -> "контакт"
        mod10 in 2..4 -> "контакти"
        else -> "контактів"
    }
    return "$count $word"
}

fun formatGroupsCountUk(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val word = when {
        mod100 in 11..19 -> "груп"
        mod10 == 1 -> "група"
        mod10 in 2..4 -> "групи"
        else -> "груп"
    }
    return "$count $word"
}
