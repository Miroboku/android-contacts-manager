package com.contactsmanager.app

import com.contactsmanager.app.data.AndroidContactsRepository
import com.contactsmanager.app.data.ContactItem
import com.contactsmanager.app.data.ContactsRepository
import com.contactsmanager.app.data.DeleteResult
import com.contactsmanager.app.data.DuplicateDetector
import com.contactsmanager.app.data.DuplicateReasonType
import com.contactsmanager.app.data.RestoreResult
import com.contactsmanager.app.data.TrashBackupStore
import com.contactsmanager.app.data.TrashedContact
import com.contactsmanager.app.data.normalizePhone
import com.contactsmanager.app.data.phoneMatchKey
import com.contactsmanager.app.ui.ContactFilter
import com.contactsmanager.app.ui.ContactsViewModel
import com.contactsmanager.app.ui.formatContactsCountUk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class ContactsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val sampleContacts = listOf(
        ContactItem(
            id = 1L,
            lookupKey = "k1",
            displayName = "Андрій Коваленко",
            phoneNumbers = listOf("+380 (50) 123-45-67"),
        ),
        ContactItem(
            id = 2L,
            lookupKey = "k2",
            displayName = "Марія Шевченко",
            phoneNumbers = listOf("+380 67 999 88 77", "063-111-22-33"),
        ),
        ContactItem(
            id = 3L,
            lookupKey = "k3",
            displayName = "Олег Бондар",
            phoneNumbers = emptyList(),
            emails = listOf("oleg@example.com"),
        ),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadContactsPopulatesState() = runTest {
        val repo = FakeContactsRepository(sampleContacts)
        val trash = FakeTrashBackupStore()
        val viewModel = ContactsViewModel(repo, trash)

        viewModel.loadContacts()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(3, state.allContacts.size)
        assertEquals(1, state.noPhoneCount)
    }

    @Test
    fun searchMatchesNameEmailAndNormalizedPhone() = runTest {
        val repo = FakeContactsRepository(sampleContacts)
        val viewModel = ContactsViewModel(repo, FakeTrashBackupStore())
        viewModel.loadContacts()
        advanceUntilIdle()

        viewModel.onSearchQueryChange("0501234567")
        assertEquals(listOf(1L), viewModel.uiState.value.filteredContacts.map { it.id })

        viewModel.onSearchQueryChange("шевченко")
        assertEquals(listOf(2L), viewModel.uiState.value.filteredContacts.map { it.id })

        viewModel.onSearchQueryChange("oleg@")
        assertEquals(listOf(3L), viewModel.uiState.value.filteredContacts.map { it.id })
    }

    @Test
    fun filterNoPhoneAndSelectAllVisibleOnlySelectsFiltered() = runTest {
        val repo = FakeContactsRepository(sampleContacts)
        val viewModel = ContactsViewModel(repo, FakeTrashBackupStore())
        viewModel.loadContacts()
        advanceUntilIdle()

        viewModel.onFilterChange(ContactFilter.NO_PHONE)
        assertEquals(listOf(3L), viewModel.uiState.value.filteredContacts.map { it.id })

        viewModel.toggleSelectAllVisible()
        assertEquals(setOf(3L), viewModel.uiState.value.selectedIds)
        assertTrue(viewModel.uiState.value.areAllVisibleSelected)

        viewModel.toggleSelectAllVisible()
        assertTrue(viewModel.uiState.value.selectedIds.isEmpty())
    }

    @Test
    fun confirmDeleteMovesContactsToTrashAndRestoreBringsThemBack() = runTest {
        val repo = FakeContactsRepository(sampleContacts)
        val trash = FakeTrashBackupStore()
        val viewModel = ContactsViewModel(repo, trash)
        viewModel.loadContacts()
        advanceUntilIdle()

        viewModel.toggleSelection(1L)
        viewModel.toggleSelection(3L)
        viewModel.requestDeleteConfirmation()
        assertTrue(viewModel.uiState.value.showDeleteConfirmation)

        viewModel.confirmDeleteSelected()
        advanceUntilIdle()

        val afterDelete = viewModel.uiState.value
        assertFalse(afterDelete.showDeleteConfirmation)
        assertFalse(afterDelete.isOperationRunning)
        assertTrue(afterDelete.selectedIds.isEmpty())
        assertEquals(listOf(2L), afterDelete.allContacts.map { it.id })
        assertEquals(2, afterDelete.trashedContacts.size)
        assertEquals("Переміщено у кошик: 2 контакти", afterDelete.snackbarMessage)

        // Restore one contact from trash
        val trashedAndrii = afterDelete.trashedContacts.first { it.displayName == "Андрій Коваленко" }
        viewModel.restoreTrashedContact(trashedAndrii)
        advanceUntilIdle()

        val afterRestoreOne = viewModel.uiState.value
        assertEquals(2, afterRestoreOne.allContacts.size)
        assertTrue(afterRestoreOne.allContacts.any { it.displayName == "Андрій Коваленко" })
        assertEquals(1, afterRestoreOne.trashedContacts.size)
        assertEquals("Відновлено: Андрій Коваленко", afterRestoreOne.snackbarMessage)

        // Restore remaining contacts from trash
        viewModel.restoreAllTrashed()
        advanceUntilIdle()

        val afterRestoreAll = viewModel.uiState.value
        assertEquals(3, afterRestoreAll.allContacts.size)
        assertTrue(afterRestoreAll.trashedContacts.isEmpty())
    }

    @Test
    fun confirmDeleteOnlySavesActuallyDeletedContactsToTrashOnPartialFailure() = runTest {
        val repo = FakeContactsRepository(sampleContacts, failIds = setOf(2L))
        val trash = FakeTrashBackupStore()
        val viewModel = ContactsViewModel(repo, trash)
        viewModel.loadContacts()
        advanceUntilIdle()

        viewModel.toggleSelection(1L)
        viewModel.toggleSelection(2L)
        viewModel.confirmDeleteSelected()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf(2L, 3L), state.allContacts.map { it.id })
        assertEquals(1, state.trashedContacts.size)
        assertEquals("Андрій Коваленко", state.trashedContacts.first().displayName)
        assertEquals("Переміщено у кошик: 1 контакт (не видалено: 1)", state.snackbarMessage)
    }

    @Test
    fun clearTrashAndPermanentDeleteWorkCorrectly() = runTest {
        val repo = FakeContactsRepository(sampleContacts)
        val trash = FakeTrashBackupStore()
        val viewModel = ContactsViewModel(repo, trash)
        viewModel.loadContacts()
        advanceUntilIdle()

        viewModel.toggleSelection(1L)
        viewModel.toggleSelection(2L)
        viewModel.confirmDeleteSelected()
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.trashedContacts.size)

        val firstBackupId = viewModel.uiState.value.trashedContacts.first().backupId
        viewModel.permanentlyDeleteTrashed(firstBackupId)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.trashedContacts.size)

        viewModel.requestClearTrashConfirmation()
        assertTrue(viewModel.uiState.value.showClearTrashConfirmation)
        viewModel.confirmClearTrash()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showClearTrashConfirmation)
        assertTrue(viewModel.uiState.value.trashedContacts.isEmpty())
        assertEquals("Кошик очищено", viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun duplicateDetectorFindsPhoneAndNameDuplicatesAndSelectsSafeExtras() = runTest {
        val contactsWithDuplicates = listOf(
            ContactItem(
                id = 10L,
                lookupKey = "a",
                displayName = "Мама",
                phoneNumbers = listOf("+380 (50) 111-22-33", "+380 67 000 00 01"),
                emails = listOf("mama@example.com"),
            ),
            ContactItem(
                id = 11L,
                lookupKey = "b",
                displayName = "Мама (старий)",
                phoneNumbers = listOf("0501112233"),
            ),
            ContactItem(
                id = 20L,
                lookupKey = "c",
                displayName = "Іван",
                phoneNumbers = listOf("+380 93 222 33 44"),
            ),
            ContactItem(
                id = 21L,
                lookupKey = "d",
                displayName = "іван ",
                phoneNumbers = emptyList(),
            ),
            ContactItem(
                id = 30L,
                lookupKey = "e",
                displayName = AndroidContactsRepository.DEFAULT_UNNAMED_CONTACT,
                phoneNumbers = emptyList(),
            ),
            ContactItem(
                id = 31L,
                lookupKey = "f",
                displayName = AndroidContactsRepository.DEFAULT_UNNAMED_CONTACT,
                phoneNumbers = emptyList(),
            ),
        )

        val groups = DuplicateDetector.findDuplicateGroups(contactsWithDuplicates)
        assertEquals(2, groups.size)

        val phoneGroup = groups.first { it.reasonType == DuplicateReasonType.SAME_PHONE }
        assertEquals(10L, phoneGroup.primaryContact.id)
        assertEquals(listOf(11L), phoneGroup.extraContacts.map { it.id })

        val nameGroup = groups.first { it.reasonType == DuplicateReasonType.SAME_NAME }
        assertEquals(20L, nameGroup.primaryContact.id)
        assertEquals(listOf(21L), nameGroup.extraContacts.map { it.id })

        val extras = DuplicateDetector.recommendedExtraIds(groups)
        assertEquals(setOf(11L, 21L), extras)

        // Verify ViewModel one-tap selection of recommended duplicates
        val viewModel = ContactsViewModel(
            FakeContactsRepository(contactsWithDuplicates),
            FakeTrashBackupStore(),
        )
        viewModel.loadContacts()
        advanceUntilIdle()

        viewModel.toggleSelectRecommendedDuplicates()
        assertEquals(setOf(11L, 21L), viewModel.uiState.value.selectedIds)
        assertTrue(viewModel.uiState.value.areRecommendedDuplicatesSelected)

        viewModel.toggleSelectRecommendedDuplicates()
        assertTrue(viewModel.uiState.value.selectedIds.isEmpty())
    }

    @Test
    fun phoneNormalizationAndMatchKeyHandleUkrainianFormats() {
        assertEquals("+380501234567", normalizePhone("+380 (50) 123-45-67"))
        assertEquals("0671112233", normalizePhone("067 111-22-33"))

        assertEquals(phoneMatchKey("+380 (50) 123-45-67"), phoneMatchKey("050 123 45 67"))
        assertEquals("501234567", phoneMatchKey("380501234567"))
        assertEquals("102", phoneMatchKey("102"))
        assertEquals("", phoneMatchKey("12"))
    }

    @Test
    fun formatContactsCountUkUsesProperPluralForms() {
        assertEquals("0 контактів", formatContactsCountUk(0))
        assertEquals("1 контакт", formatContactsCountUk(1))
        assertEquals("2 контакти", formatContactsCountUk(2))
        assertEquals("4 контакти", formatContactsCountUk(4))
        assertEquals("5 контактів", formatContactsCountUk(5))
        assertEquals("11 контактів", formatContactsCountUk(11))
        assertEquals("14 контактів", formatContactsCountUk(14))
        assertEquals("21 контакт", formatContactsCountUk(21))
        assertEquals("22 контакти", formatContactsCountUk(22))
        assertEquals("25 контактів", formatContactsCountUk(25))
    }

    private class FakeContactsRepository(
        initial: List<ContactItem>,
        private val failIds: Set<Long> = emptySet(),
    ) : ContactsRepository {
        private val store = initial.toMutableList()
        private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 100L

        override suspend fun loadContacts(): List<ContactItem> = store.toList()

        override suspend fun deleteContacts(
            contacts: List<ContactItem>,
            onProgress: (processed: Int, total: Int) -> Unit,
        ): DeleteResult {
            val deleted = mutableListOf<ContactItem>()
            var failed = 0
            contacts.forEachIndexed { index, contact ->
                if (contact.id in failIds) {
                    failed++
                } else {
                    store.removeAll { it.id == contact.id }
                    deleted.add(contact)
                }
                onProgress(index + 1, contacts.size)
            }
            return DeleteResult(deletedContacts = deleted, failedCount = failed)
        }

        override suspend fun restoreContacts(
            trashedContacts: List<TrashedContact>,
            onProgress: (processed: Int, total: Int) -> Unit,
        ): RestoreResult {
            val restored = LinkedHashSet<String>()
            trashedContacts.forEachIndexed { index, item ->
                val newId = nextId++
                store.add(
                    ContactItem(
                        id = newId,
                        lookupKey = "restored-$newId",
                        displayName = item.displayName,
                        phoneNumbers = item.phoneNumbers,
                        emails = item.emails,
                    )
                )
                restored.add(item.backupId)
                onProgress(index + 1, trashedContacts.size)
            }
            return RestoreResult(restoredBackupIds = restored, failedCount = 0)
        }
    }

    private class FakeTrashBackupStore : TrashBackupStore {
        private val items = mutableListOf<TrashedContact>()

        override suspend fun loadTrashed(): List<TrashedContact> = items.toList()

        override suspend fun addTrashed(
            contacts: List<ContactItem>,
            deletedAtMillis: Long,
        ): List<TrashedContact> {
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
            items.addAll(0, added)
            return items.toList()
        }

        override suspend fun removeByBackupIds(backupIds: Set<String>): List<TrashedContact> {
            items.removeAll { it.backupId in backupIds }
            return items.toList()
        }

        override suspend fun clearAll() {
            items.clear()
        }
    }
}
