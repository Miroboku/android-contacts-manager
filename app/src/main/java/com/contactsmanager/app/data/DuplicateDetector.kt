package com.contactsmanager.app.data

enum class DuplicateReasonType {
    SAME_PHONE,
    SAME_NAME,
}

data class DuplicateGroup(
    val key: String,
    val reasonType: DuplicateReasonType,
    val matchLabel: String,
    val contacts: List<ContactItem>,
) {
    val primaryContact: ContactItem
        get() = contacts.first()

    val extraContacts: List<ContactItem>
        get() = contacts.drop(1)
}

object DuplicateDetector {

    fun findDuplicateGroups(contacts: List<ContactItem>): List<DuplicateGroup> {
        if (contacts.size < 2) return emptyList()

        val groups = mutableListOf<DuplicateGroup>()
        val phoneCoveredMemberSets = mutableSetOf<Set<Long>>()

        // 1. Group by matching phone number key
        val byPhoneKey = LinkedHashMap<String, MutableList<ContactItem>>()
        val phoneDisplaySample = HashMap<String, String>()

        for (contact in contacts) {
            val seenKeysForContact = HashSet<String>()
            for (phone in contact.phoneNumbers) {
                val key = phoneMatchKey(phone)
                if (key.isEmpty() || !seenKeysForContact.add(key)) continue
                byPhoneKey.getOrPut(key) { mutableListOf() }.add(contact)
                phoneDisplaySample.putIfAbsent(key, phone)
            }
        }

        for ((phoneKey, members) in byPhoneKey) {
            val distinctMembers = members.distinctBy { it.id }
            if (distinctMembers.size >= 2) {
                val ranked = rankContacts(distinctMembers)
                val memberIds = ranked.map { it.id }.toSet()
                if (phoneCoveredMemberSets.add(memberIds)) {
                    groups.add(
                        DuplicateGroup(
                            key = "phone:$phoneKey",
                            reasonType = DuplicateReasonType.SAME_PHONE,
                            matchLabel = phoneDisplaySample[phoneKey] ?: phoneKey,
                            contacts = ranked,
                        )
                    )
                }
            }
        }

        // 2. Group by exact normalized display name (excluding unnamed contacts)
        val byNameKey = LinkedHashMap<String, MutableList<ContactItem>>()
        for (contact in contacts) {
            val trimmed = contact.displayName.trim()
            if (trimmed.isEmpty() || trimmed == AndroidContactsRepository.DEFAULT_UNNAMED_CONTACT) {
                continue
            }
            val normalizedName = trimmed.lowercase()
            byNameKey.getOrPut(normalizedName) { mutableListOf() }.add(contact)
        }

        for ((nameKey, members) in byNameKey) {
            val distinctMembers = members.distinctBy { it.id }
            if (distinctMembers.size >= 2) {
                val memberIds = distinctMembers.map { it.id }.toSet()
                // Skip if every contact in this name group is already grouped together by phone
                val alreadyCovered = phoneCoveredMemberSets.any { covered ->
                    memberIds.all { it in covered }
                }
                if (!alreadyCovered) {
                    val ranked = rankContacts(distinctMembers)
                    groups.add(
                        DuplicateGroup(
                            key = "name:$nameKey",
                            reasonType = DuplicateReasonType.SAME_NAME,
                            matchLabel = ranked.first().displayName,
                            contacts = ranked,
                        )
                    )
                }
            }
        }

        return groups.sortedWith(
            compareBy<DuplicateGroup> { it.reasonType.ordinal }
                .thenByDescending { it.contacts.size }
                .thenBy { it.matchLabel.lowercase() }
        )
    }

    /**
     * Returns contact IDs of extra duplicates that can be safely selected for deletion
     * while guaranteeing at least one primary contact is preserved in every group.
     */
    fun recommendedExtraIds(groups: List<DuplicateGroup>): Set<Long> {
        if (groups.isEmpty()) return emptySet()
        val primaryIds = groups.mapTo(HashSet()) { it.primaryContact.id }
        val extras = LinkedHashSet<Long>()
        for (group in groups) {
            for (contact in group.extraContacts) {
                if (contact.id !in primaryIds) {
                    extras.add(contact.id)
                }
            }
        }
        return extras
    }

    private fun rankContacts(contacts: List<ContactItem>): List<ContactItem> {
        return contacts.sortedWith(
            compareByDescending<ContactItem> { it.phoneNumbers.size }
                .thenByDescending { it.emails.size }
                .thenByDescending { it.displayName != AndroidContactsRepository.DEFAULT_UNNAMED_CONTACT }
                .thenByDescending { it.displayName.length }
                .thenBy { it.id }
        )
    }
}
