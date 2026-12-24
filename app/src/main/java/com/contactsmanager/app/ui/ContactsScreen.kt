package com.contactsmanager.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.contactsmanager.app.data.ContactItem
import com.contactsmanager.app.data.DuplicateGroup
import com.contactsmanager.app.data.DuplicateReasonType
import com.contactsmanager.app.data.TrashedContact
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val AvatarPalette = listOf(
    Color(0xFF1A73E8),
    Color(0xFF188038),
    Color(0xFFE37400),
    Color(0xFF9334E6),
    Color(0xFFD93025),
    Color(0xFF00897B),
    Color(0xFF3949AB),
    Color(0xFFC2185B),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
    uiState: ContactsUiState,
    hasPermissions: Boolean,
    showSettingsHint: Boolean,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onTabSelected: (AppTab) -> Unit,
    onRefresh: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onTrashSearchQueryChange: (String) -> Unit,
    onFilterChange: (ContactFilter) -> Unit,
    onToggleSelection: (Long) -> Unit,
    onToggleSelectAllVisible: () -> Unit,
    onToggleSelectRecommendedDuplicates: () -> Unit,
    onClearSelection: () -> Unit,
    onRequestDelete: () -> Unit,
    onDismissDeleteDialog: () -> Unit,
    onConfirmDelete: () -> Unit,
    onRestoreTrashed: (TrashedContact) -> Unit,
    onRestoreAllTrashed: () -> Unit,
    onPermanentlyDeleteTrashed: (String) -> Unit,
    onRequestClearTrash: () -> Unit,
    onDismissClearTrashDialog: () -> Unit,
    onConfirmClearTrash: () -> Unit,
    onSnackbarShown: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(
        enabled = hasPermissions &&
            uiState.activeTab != AppTab.TRASH &&
            uiState.selectedCount > 0 &&
            !uiState.isOperationRunning
    ) {
        onClearSelection()
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onSnackbarShown()
        }
    }

    val showSelectionBar = hasPermissions &&
        uiState.activeTab != AppTab.TRASH &&
        uiState.selectedCount > 0

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            if (showSelectionBar) {
                SelectionTopBar(
                    selectedCount = uiState.selectedCount,
                    isContactsTab = uiState.activeTab == AppTab.CONTACTS,
                    allVisibleSelected = uiState.areAllVisibleSelected,
                    onClearSelection = onClearSelection,
                    onToggleSelectAllVisible = onToggleSelectAllVisible,
                    onDeleteClick = onRequestDelete,
                )
            } else {
                DefaultTopBar(
                    uiState = uiState,
                    hasPermissions = hasPermissions,
                    onToggleSelectAllVisible = onToggleSelectAllVisible,
                    onRefresh = onRefresh,
                )
            }
        },
        bottomBar = {
            if (hasPermissions) {
                NavigationBar {
                    NavigationBarItem(
                        selected = uiState.activeTab == AppTab.CONTACTS,
                        onClick = { onTabSelected(AppTab.CONTACTS) },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Contacts,
                                contentDescription = "Контакти",
                            )
                        },
                        label = { Text("Контакти") },
                    )
                    NavigationBarItem(
                        selected = uiState.activeTab == AppTab.DUPLICATES,
                        onClick = { onTabSelected(AppTab.DUPLICATES) },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (uiState.recommendedDuplicateIds.isNotEmpty()) {
                                        Badge {
                                            Text(
                                                text = uiState.recommendedDuplicateIds.size.coerceAtMost(99).toString()
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Дублікати",
                                )
                            }
                        },
                        label = { Text("Дублікати") },
                    )
                    NavigationBarItem(
                        selected = uiState.activeTab == AppTab.TRASH,
                        onClick = { onTabSelected(AppTab.TRASH) },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (uiState.trashedContacts.isNotEmpty()) {
                                        Badge {
                                            Text(
                                                text = uiState.trashedContacts.size.coerceAtMost(99).toString()
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RestoreFromTrash,
                                    contentDescription = "Кошик",
                                )
                            }
                        },
                        label = { Text("Кошик") },
                    )
                }
            }
        },
        floatingActionButton = {
            if (showSelectionBar && !uiState.isOperationRunning) {
                ExtendedFloatingActionButton(
                    onClick = onRequestDelete,
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                        )
                    },
                    text = {
                        Text(text = "Видалити (${uiState.selectedCount})")
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!hasPermissions) {
                PermissionRequiredContent(
                    showSettingsHint = showSettingsHint,
                    onRequestPermissions = onRequestPermissions,
                    onOpenAppSettings = onOpenAppSettings,
                )
            } else {
                when (uiState.activeTab) {
                    AppTab.CONTACTS -> ContactsTabContent(
                        uiState = uiState,
                        onSearchQueryChange = onSearchQueryChange,
                        onFilterChange = onFilterChange,
                        onToggleSelection = onToggleSelection,
                        onRetry = onRefresh,
                    )

                    AppTab.DUPLICATES -> DuplicatesTabContent(
                        uiState = uiState,
                        onToggleSelection = onToggleSelection,
                        onToggleSelectRecommended = onToggleSelectRecommendedDuplicates,
                        onRefresh = onRefresh,
                    )

                    AppTab.TRASH -> TrashTabContent(
                        uiState = uiState,
                        onSearchQueryChange = onTrashSearchQueryChange,
                        onRestoreSingle = onRestoreTrashed,
                        onRestoreAll = onRestoreAllTrashed,
                        onPermanentlyDelete = onPermanentlyDeleteTrashed,
                        onRequestClearTrash = onRequestClearTrash,
                    )
                }
            }
        }
    }

    if (uiState.showDeleteConfirmation) {
        DeleteConfirmationDialog(
            selectedContacts = uiState.selectedContacts,
            onDismiss = onDismissDeleteDialog,
            onConfirm = onConfirmDelete,
        )
    }

    if (uiState.showClearTrashConfirmation) {
        ClearTrashConfirmationDialog(
            trashCount = uiState.trashedContacts.size,
            onDismiss = onDismissClearTrashDialog,
            onConfirm = onConfirmClearTrash,
        )
    }

    val progress = uiState.operationProgress
    if (progress != null) {
        OperationProgressDialog(progress = progress)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DefaultTopBar(
    uiState: ContactsUiState,
    hasPermissions: Boolean,
    onToggleSelectAllVisible: () -> Unit,
    onRefresh: () -> Unit,
) {
    val title = when (uiState.activeTab) {
        AppTab.CONTACTS -> "Контакти"
        AppTab.DUPLICATES -> "Дублікати"
        AppTab.TRASH -> "Кошик (бекап)"
    }
    val subtitle = when {
        !hasPermissions -> null
        uiState.isLoading -> "Завантаження..."
        uiState.activeTab == AppTab.CONTACTS ->
            "Всього: ${formatContactsCountUk(uiState.allContacts.size)}"
        uiState.activeTab == AppTab.DUPLICATES ->
            if (uiState.duplicateGroups.isEmpty()) {
                "Дублікатів не знайдено"
            } else {
                "${formatGroupsCountUk(uiState.duplicateGroups.size)} • зайвих: ${uiState.recommendedDuplicateIds.size}"
            }
        else ->
            "Збережено: ${formatContactsCountUk(uiState.trashedContacts.size)}"
    }

    TopAppBar(
        title = {
            Column {
                Text(
                    text = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        actions = {
            if (hasPermissions) {
                if (uiState.activeTab == AppTab.CONTACTS && uiState.filteredContacts.isNotEmpty()) {
                    IconButton(onClick = onToggleSelectAllVisible) {
                        Icon(
                            imageVector = Icons.Default.SelectAll,
                            contentDescription = "Вибрати всі",
                        )
                    }
                }
                IconButton(onClick = onRefresh, enabled = !uiState.isLoading) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Оновити список",
                    )
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(
    selectedCount: Int,
    isContactsTab: Boolean,
    allVisibleSelected: Boolean,
    onClearSelection: () -> Unit,
    onToggleSelectAllVisible: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        navigationIcon = {
            IconButton(onClick = onClearSelection) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Зняти вибір",
                )
            }
        },
        title = {
            Text(
                text = "Вибрано: $selectedCount",
                fontWeight = FontWeight.SemiBold,
            )
        },
        actions = {
            if (isContactsTab) {
                IconButton(onClick = onToggleSelectAllVisible) {
                    Icon(
                        imageVector = if (allVisibleSelected) Icons.Default.Deselect else Icons.Default.SelectAll,
                        contentDescription = if (allVisibleSelected) "Зняти вибір з усіх" else "Вибрати всі видимі",
                    )
                }
            }
            IconButton(onClick = onDeleteClick) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Видалити вибрані",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        },
    )
}

@Composable
private fun ContactsTabContent(
    uiState: ContactsUiState,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (ContactFilter) -> Unit,
    onToggleSelection: (Long) -> Unit,
    onRetry: () -> Unit,
) {
    val visibleContacts = uiState.filteredContacts

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("Пошук за ім'ям або номером...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                )
            },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Очистити пошук",
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 8.dp),
        ) {
            item {
                FilterChip(
                    selected = uiState.activeFilter == ContactFilter.ALL,
                    onClick = { onFilterChange(ContactFilter.ALL) },
                    label = { Text("Усі (${uiState.allContacts.size})") },
                )
            }
            item {
                FilterChip(
                    selected = uiState.activeFilter == ContactFilter.NO_PHONE,
                    onClick = { onFilterChange(ContactFilter.NO_PHONE) },
                    label = { Text("Без номера (${uiState.noPhoneCount})") },
                )
            }
            if (uiState.selectedCount > 0) {
                item {
                    FilterChip(
                        selected = uiState.activeFilter == ContactFilter.SELECTED,
                        onClick = { onFilterChange(ContactFilter.SELECTED) },
                        label = { Text("Вибрані (${uiState.selectedCount})") },
                    )
                }
            }
        }

        HorizontalDivider()

        when {
            uiState.isLoading && uiState.allContacts.isEmpty() -> {
                LoadingIndicator("Завантажуємо контакти...")
            }

            uiState.errorMessage != null && uiState.allContacts.isEmpty() -> {
                EmptyStateMessage(
                    icon = Icons.Outlined.PersonOff,
                    title = "Помилка завантаження",
                    subtitle = uiState.errorMessage,
                    actionLabel = "Спробувати знову",
                    onAction = onRetry,
                )
            }

            uiState.allContacts.isEmpty() -> {
                EmptyStateMessage(
                    icon = Icons.Default.Contacts,
                    title = "Контактів не знайдено",
                    subtitle = "На телефоні поки що немає збережених контактів.",
                    actionLabel = "Оновити",
                    onAction = onRetry,
                )
            }

            visibleContacts.isEmpty() -> {
                EmptyStateMessage(
                    icon = Icons.Default.Search,
                    title = "Нічого не знайдено",
                    subtitle = "Спробуйте змінити пошуковий запит або фільтр.",
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    items(
                        items = visibleContacts,
                        key = { it.id },
                    ) { contact ->
                        ContactRow(
                            contact = contact,
                            isSelected = contact.id in uiState.selectedIds,
                            onToggle = { onToggleSelection(contact.id) },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 72.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DuplicatesTabContent(
    uiState: ContactsUiState,
    onToggleSelection: (Long) -> Unit,
    onToggleSelectRecommended: () -> Unit,
    onRefresh: () -> Unit,
) {
    when {
        uiState.isLoading && uiState.allContacts.isEmpty() -> {
            LoadingIndicator("Шукаємо дублікати...")
        }

        uiState.duplicateGroups.isEmpty() -> {
            EmptyStateMessage(
                icon = Icons.Default.CheckCircle,
                title = "Дублікатів не знайдено",
                subtitle = "Усі контакти мають унікальні номери телефонів та імена.",
                actionLabel = "Перевірити знову",
                onAction = onRefresh,
            )
        }

        else -> {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Знайдено ${formatGroupsCountUk(uiState.duplicateGroups.size)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Один найкращий контакт у кожній групі позначено «Залишити»",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        FilledTonalButton(
                            onClick = onToggleSelectRecommended,
                            enabled = uiState.recommendedDuplicateIds.isNotEmpty(),
                        ) {
                            Text(
                                text = if (uiState.areRecommendedDuplicatesSelected) {
                                    "Зняти вибір"
                                } else {
                                    "Вибрати зайві (${uiState.recommendedDuplicateIds.size})"
                                }
                            )
                        }
                    }
                }

                HorizontalDivider()

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = 96.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = uiState.duplicateGroups,
                        key = { it.key },
                    ) { group ->
                        DuplicateGroupCard(
                            group = group,
                            selectedIds = uiState.selectedIds,
                            onToggleSelection = onToggleSelection,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicateGroup,
    selectedIds: Set<Long>,
    onToggleSelection: (Long) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = when (group.reasonType) {
                        DuplicateReasonType.SAME_PHONE -> Icons.Default.Phone
                        DuplicateReasonType.SAME_NAME -> Icons.Default.Person
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when (group.reasonType) {
                        DuplicateReasonType.SAME_PHONE -> "Спільний номер: ${group.matchLabel}"
                        DuplicateReasonType.SAME_NAME -> "Однакове ім'я: ${group.matchLabel}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${group.contacts.size} шт.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            group.contacts.forEachIndexed { index, contact ->
                val isPrimary = index == 0
                ContactRow(
                    contact = contact,
                    isSelected = contact.id in selectedIds,
                    badgeLabel = if (isPrimary) "Залишити" else null,
                    onToggle = { onToggleSelection(contact.id) },
                )
                if (index < group.contacts.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 56.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    )
                }
            }
        }
    }
}

@Composable
private fun TrashTabContent(
    uiState: ContactsUiState,
    onSearchQueryChange: (String) -> Unit,
    onRestoreSingle: (TrashedContact) -> Unit,
    onRestoreAll: () -> Unit,
    onPermanentlyDelete: (String) -> Unit,
    onRequestClearTrash: () -> Unit,
) {
    if (uiState.trashedContacts.isEmpty()) {
        EmptyStateMessage(
            icon = Icons.Default.RestoreFromTrash,
            title = "Кошик порожній",
            subtitle = "Усі видалені контакти автоматично зберігаються тут як резервна копія, щоб ви могли повернути будь-який номер.",
        )
        return
    }

    val visibleTrashed = uiState.filteredTrashedContacts

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onRestoreAll,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Default.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Відновити всі")
                }
                OutlinedButton(
                    onClick = onRequestClearTrash,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteForever,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Очистити")
                }
            }
        }

        if (uiState.trashedContacts.size > 3 || uiState.trashSearchQuery.isNotEmpty()) {
            OutlinedTextField(
                value = uiState.trashSearchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Пошук у кошику...") },
                leadingIcon = {
                    Icon(imageVector = Icons.Default.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (uiState.trashSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Очистити")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
            )
        }

        HorizontalDivider()

        if (visibleTrashed.isEmpty()) {
            EmptyStateMessage(
                icon = Icons.Default.Search,
                title = "У кошику нічого не знайдено",
                subtitle = "Спробуйте змінити пошуковий запит.",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(
                    items = visibleTrashed,
                    key = { it.backupId },
                ) { trashed ->
                    TrashedContactCard(
                        item = trashed,
                        onRestore = { onRestoreSingle(trashed) },
                        onDeleteForever = { onPermanentlyDelete(trashed.backupId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TrashedContactCard(
    item: TrashedContact,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val avatarColor = remember(item.backupId) {
        AvatarPalette[abs(item.backupId.hashCode()) % AvatarPalette.size]
    }
    val formattedDate = remember(item.deletedAtMillis) {
        if (item.deletedAtMillis > 0L) {
            SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(item.deletedAtMillis))
        } else {
            ""
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(avatarColor.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = item.initial,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = when {
                        item.phoneNumbers.isNotEmpty() -> item.phoneNumbers.joinToString(" • ")
                        item.emails.isNotEmpty() -> item.emails.joinToString(" • ")
                        else -> "Без номера"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (formattedDate.isNotEmpty()) {
                        Text(
                            text = "Видалено: $formattedDate",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDeleteForever,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteForever,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Назавжди")
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(onClick = onRestore) {
                    Icon(
                        imageVector = Icons.Default.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Відновити")
                }
            }
        }
    }
}

@Composable
private fun ContactRow(
    contact: ContactItem,
    isSelected: Boolean,
    badgeLabel: String? = null,
    onToggle: () -> Unit,
) {
    val rowBackground = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
        Color.Transparent
    }

    val avatarColor = remember(contact.id) {
        AvatarPalette[abs(contact.id.hashCode()) % AvatarPalette.size]
    }

    Surface(
        color = rowBackground,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggle() },
            )

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(avatarColor),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = contact.initial,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = contact.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (badgeLabel != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                val subtitle = when {
                    contact.phoneNumbers.size > 1 ->
                        "${contact.primaryPhone} (+${contact.phoneNumbers.size - 1})"
                    contact.primaryPhone != null -> contact.primaryPhone!!
                    !contact.email.isNullOrBlank() -> contact.email!!
                    else -> "Без номера"
                }

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LoadingIndicator(message: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PermissionRequiredContent(
    showSettingsHint: Boolean,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Потрібен доступ до контактів",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Щоб показати список контактів, знаходити дублікати, видаляти та відновлювати їх із кошика, надайте дозволи на читання та зміну контактів.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onRequestPermissions) {
            Text("Надати доступ")
        }
        if (showSettingsHint) {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(onClick = onOpenAppSettings) {
                Text("Відкрити налаштування")
            }
        }
    }
}

@Composable
private fun EmptyStateMessage(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(20.dp))
            OutlinedButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun DeleteConfirmationDialog(
    selectedContacts: List<ContactItem>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val previewNames = selectedContacts.take(5).map { it.displayName }
    val remaining = (selectedContacts.size - previewNames.size).coerceAtLeast(0)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = {
            Text("Видалити ${formatContactsCountUk(selectedContacts.size)}?")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Вибрані контакти будуть видалені з телефону, а їх резервна копія збережеться у вкладці «Кошик» — ви зможете відновити їх у будь-який момент.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (previewNames.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        previewNames.forEach { name ->
                            Text(
                                text = "• $name",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (remaining > 0) {
                            Text(
                                text = "та ще $remaining...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text("Видалити у кошик")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Скасувати")
            }
        },
    )
}

@Composable
private fun ClearTrashConfirmationDialog(
    trashCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.DeleteForever,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text("Очистити кошик?") },
        text = {
            Text(
                text = "Усі резервні копії (${formatContactsCountUk(trashCount)}) будуть видалені назавжди без можливості відновлення.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text("Очистити назавжди")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Скасувати")
            }
        },
    )
}

@Composable
private fun OperationProgressDialog(progress: OperationProgress) {
    val fraction = if (progress.total > 0) {
        progress.processed.toFloat() / progress.total.toFloat()
    } else {
        0f
    }

    val title = when (progress.kind) {
        OperationKind.DELETING -> "Видалення контактів"
        OperationKind.RESTORING -> "Відновлення контактів"
    }

    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Оброблено ${progress.processed} з ${progress.total}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                LinearProgressIndicator(
                    progress = { fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {},
    )
}
