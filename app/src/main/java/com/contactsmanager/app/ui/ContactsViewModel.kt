package com.contactsmanager.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.contactsmanager.app.data.ContactsRepository
import com.contactsmanager.app.data.DuplicateDetector
import com.contactsmanager.app.data.TrashBackupStore
import com.contactsmanager.app.data.TrashedContact
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ContactsViewModel(
    private val repository: ContactsRepository,
    private val trashStore: TrashBackupStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ContactsUiState())
    val uiState: StateFlow<ContactsUiState> = _uiState.asStateFlow()

    fun loadContacts() {
        if (_uiState.value.isLoading || _uiState.value.isOperationRunning) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val trashed = runCatching { trashStore.loadTrashed() }.getOrDefault(emptyList())
            try {
                val contacts = repository.loadContacts()
                val duplicateGroups = DuplicateDetector.findDuplicateGroups(contacts)
                val recommendedDuplicateIds = DuplicateDetector.recommendedExtraIds(duplicateGroups)
                val validIds = contacts.mapTo(HashSet()) { it.id }

                _uiState.update { state ->
                    val keptSelection = state.selectedIds.filterTo(HashSet()) { it in validIds }
                    val nextFilter = if (state.activeFilter == ContactFilter.SELECTED && keptSelection.isEmpty()) {
                        ContactFilter.ALL
                    } else {
                        state.activeFilter
                    }
                    state.copy(
                        allContacts = contacts,
                        duplicateGroups = duplicateGroups,
                        recommendedDuplicateIds = recommendedDuplicateIds,
                        trashedContacts = trashed,
                        selectedIds = keptSelection,
                        activeFilter = nextFilter,
                        isLoading = false,
                        errorMessage = null,
                    )
                }
            } catch (_: SecurityException) {
                _uiState.update {
                    it.copy(
                        trashedContacts = trashed,
                        isLoading = false,
                        errorMessage = "Немає дозволу на читання контактів.",
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        trashedContacts = trashed,
                        isLoading = false,
                        errorMessage = "Не вдалося завантажити контакти: ${e.localizedMessage ?: "невідома помилка"}",
                    )
                }
            }
        }
    }

    fun onTabSelected(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun onTrashSearchQueryChange(query: String) {
        _uiState.update { it.copy(trashSearchQuery = query) }
    }

    fun onFilterChange(filter: ContactFilter) {
        _uiState.update { it.copy(activeFilter = filter) }
    }

    fun toggleSelection(contactId: Long) {
        _uiState.update { state ->
            val updated = state.selectedIds.toMutableSet()
            if (!updated.add(contactId)) {
                updated.remove(contactId)
            }
            val nextFilter = if (state.activeFilter == ContactFilter.SELECTED && updated.isEmpty()) {
                ContactFilter.ALL
            } else {
                state.activeFilter
            }
            state.copy(selectedIds = updated, activeFilter = nextFilter)
        }
    }

    fun toggleSelectAllVisible() {
        _uiState.update { state ->
            val visibleIds = state.filteredContacts.map { it.id }
            if (visibleIds.isEmpty()) return@update state

            val updated = state.selectedIds.toMutableSet()
            val allSelected = visibleIds.all { it in updated }
            if (allSelected) {
                updated.removeAll(visibleIds.toSet())
            } else {
                updated.addAll(visibleIds)
            }

            val nextFilter = if (state.activeFilter == ContactFilter.SELECTED && updated.isEmpty()) {
                ContactFilter.ALL
            } else {
                state.activeFilter
            }
            state.copy(selectedIds = updated, activeFilter = nextFilter)
        }
    }

    fun toggleSelectRecommendedDuplicates() {
        _uiState.update { state ->
            val recommended = state.recommendedDuplicateIds
            if (recommended.isEmpty()) return@update state

            val updated = state.selectedIds.toMutableSet()
            if (recommended.all { it in updated }) {
                updated.removeAll(recommended)
            } else {
                updated.addAll(recommended)
            }
            state.copy(selectedIds = updated)
        }
    }

    fun clearSelection() {
        _uiState.update { state ->
            val nextFilter = if (state.activeFilter == ContactFilter.SELECTED) {
                ContactFilter.ALL
            } else {
                state.activeFilter
            }
            state.copy(
                selectedIds = emptySet(),
                activeFilter = nextFilter,
                showDeleteConfirmation = false,
            )
        }
    }

    fun requestDeleteConfirmation() {
        if (_uiState.value.selectedIds.isEmpty() || _uiState.value.isOperationRunning) return
        _uiState.update { it.copy(showDeleteConfirmation = true) }
    }

    fun dismissDeleteConfirmation() {
        _uiState.update { it.copy(showDeleteConfirmation = false) }
    }

    fun confirmDeleteSelected() {
        val state = _uiState.value
        val toDelete = state.selectedContacts
        if (toDelete.isEmpty() || state.isOperationRunning) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    showDeleteConfirmation = false,
                    operationProgress = OperationProgress(
                        kind = OperationKind.DELETING,
                        processed = 0,
                        total = toDelete.size,
                    ),
                    errorMessage = null,
                )
            }

            try {
                val result = repository.deleteContacts(toDelete) { processed, total ->
                    _uiState.update { current ->
                        current.copy(
                            operationProgress = OperationProgress(
                                kind = OperationKind.DELETING,
                                processed = processed,
                                total = total,
                            )
                        )
                    }
                }

                val updatedTrash = if (result.deletedContacts.isNotEmpty()) {
                    trashStore.addTrashed(result.deletedContacts)
                } else {
                    trashStore.loadTrashed()
                }

                val refreshedContacts = repository.loadContacts()
                val duplicateGroups = DuplicateDetector.findDuplicateGroups(refreshedContacts)
                val recommendedDuplicateIds = DuplicateDetector.recommendedExtraIds(duplicateGroups)

                val message = buildString {
                    if (result.deletedCount > 0) {
                        append("Переміщено у кошик: ${formatContactsCountUk(result.deletedCount)}")
                    } else {
                        append("Не вдалося видалити вибрані контакти")
                    }
                    if (result.failedCount > 0 && result.deletedCount > 0) {
                        append(" (не видалено: ${result.failedCount})")
                    }
                }

                _uiState.update { current ->
                    val nextFilter = if (current.activeFilter == ContactFilter.SELECTED) {
                        ContactFilter.ALL
                    } else {
                        current.activeFilter
                    }
                    current.copy(
                        allContacts = refreshedContacts,
                        duplicateGroups = duplicateGroups,
                        recommendedDuplicateIds = recommendedDuplicateIds,
                        trashedContacts = updatedTrash,
                        selectedIds = emptySet(),
                        activeFilter = nextFilter,
                        operationProgress = null,
                        snackbarMessage = message,
                    )
                }
            } catch (_: SecurityException) {
                _uiState.update {
                    it.copy(
                        operationProgress = null,
                        snackbarMessage = "Немає дозволу на зміну або видалення контактів.",
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        operationProgress = null,
                        snackbarMessage = "Помилка видалення: ${e.localizedMessage ?: "невідома помилка"}",
                    )
                }
            }
        }
    }

    fun restoreTrashedContact(trashed: TrashedContact) {
        restoreTrashedList(listOf(trashed))
    }

    fun restoreAllTrashed() {
        val all = _uiState.value.trashedContacts
        if (all.isEmpty()) return
        restoreTrashedList(all)
    }

    private fun restoreTrashedList(items: List<TrashedContact>) {
        if (items.isEmpty() || _uiState.value.isOperationRunning) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    operationProgress = OperationProgress(
                        kind = OperationKind.RESTORING,
                        processed = 0,
                        total = items.size,
                    )
                )
            }

            try {
                val result = repository.restoreContacts(items) { processed, total ->
                    _uiState.update { current ->
                        current.copy(
                            operationProgress = OperationProgress(
                                kind = OperationKind.RESTORING,
                                processed = processed,
                                total = total,
                            )
                        )
                    }
                }

                val updatedTrash = if (result.restoredBackupIds.isNotEmpty()) {
                    trashStore.removeByBackupIds(result.restoredBackupIds)
                } else {
                    trashStore.loadTrashed()
                }

                val refreshedContacts = repository.loadContacts()
                val duplicateGroups = DuplicateDetector.findDuplicateGroups(refreshedContacts)
                val recommendedDuplicateIds = DuplicateDetector.recommendedExtraIds(duplicateGroups)

                val message = when {
                    result.restoredCount == 1 && result.failedCount == 0 ->
                        "Відновлено: ${items.first().displayName}"
                    result.restoredCount > 0 && result.failedCount == 0 ->
                        "Відновлено ${formatContactsCountUk(result.restoredCount)}"
                    result.restoredCount > 0 ->
                        "Відновлено ${formatContactsCountUk(result.restoredCount)} (помилок: ${result.failedCount})"
                    else ->
                        "Не вдалося відновити контакти"
                }

                _uiState.update { current ->
                    current.copy(
                        allContacts = refreshedContacts,
                        duplicateGroups = duplicateGroups,
                        recommendedDuplicateIds = recommendedDuplicateIds,
                        trashedContacts = updatedTrash,
                        operationProgress = null,
                        snackbarMessage = message,
                    )
                }
            } catch (_: SecurityException) {
                _uiState.update {
                    it.copy(
                        operationProgress = null,
                        snackbarMessage = "Немає дозволу на запис контактів для відновлення.",
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        operationProgress = null,
                        snackbarMessage = "Помилка відновлення: ${e.localizedMessage ?: "невідома помилка"}",
                    )
                }
            }
        }
    }

    fun permanentlyDeleteTrashed(backupId: String) {
        if (_uiState.value.isOperationRunning) return
        viewModelScope.launch {
            val remaining = trashStore.removeByBackupIds(setOf(backupId))
            _uiState.update {
                it.copy(
                    trashedContacts = remaining,
                    snackbarMessage = "Контакт остаточно видалено з кошика",
                )
            }
        }
    }

    fun requestClearTrashConfirmation() {
        if (_uiState.value.trashedContacts.isEmpty() || _uiState.value.isOperationRunning) return
        _uiState.update { it.copy(showClearTrashConfirmation = true) }
    }

    fun dismissClearTrashConfirmation() {
        _uiState.update { it.copy(showClearTrashConfirmation = false) }
    }

    fun confirmClearTrash() {
        if (_uiState.value.isOperationRunning) return
        viewModelScope.launch {
            trashStore.clearAll()
            _uiState.update {
                it.copy(
                    trashedContacts = emptyList(),
                    trashSearchQuery = "",
                    showClearTrashConfirmation = false,
                    snackbarMessage = "Кошик очищено",
                )
            }
        }
    }

    fun consumeSnackbarMessage() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    companion object {
        fun factory(
            repository: ContactsRepository,
            trashStore: TrashBackupStore,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ContactsViewModel(repository, trashStore) as T
                }
            }
    }
}
