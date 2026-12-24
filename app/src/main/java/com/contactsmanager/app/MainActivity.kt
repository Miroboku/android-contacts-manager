package com.contactsmanager.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.contactsmanager.app.data.AndroidContactsRepository
import com.contactsmanager.app.data.FileTrashBackupStore
import com.contactsmanager.app.ui.ContactsScreen
import com.contactsmanager.app.ui.ContactsViewModel
import com.contactsmanager.app.ui.theme.ContactsManagerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ContactsViewModel by viewModels {
        ContactsViewModel.factory(
            repository = AndroidContactsRepository(applicationContext.contentResolver),
            trashStore = FileTrashBackupStore(applicationContext),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            ContactsManagerTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                var hasPermissions by remember { mutableStateOf(hasContactPermissions()) }
                var permissionRequestedOnce by remember { mutableStateOf(false) }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    permissionRequestedOnce = true
                    val granted = hasContactPermissions()
                    hasPermissions = granted
                    if (granted) {
                        viewModel.loadContacts()
                    }
                }

                // Re-check permissions when returning from App Settings
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            val granted = hasContactPermissions()
                            if (granted && !hasPermissions) {
                                hasPermissions = true
                                viewModel.loadContacts()
                            } else {
                                hasPermissions = granted
                            }
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                LaunchedEffect(Unit) {
                    if (hasPermissions) {
                        viewModel.loadContacts()
                    } else {
                        permissionLauncher.launch(REQUIRED_PERMISSIONS)
                    }
                }

                ContactsScreen(
                    uiState = uiState,
                    hasPermissions = hasPermissions,
                    showSettingsHint = permissionRequestedOnce && !hasPermissions,
                    onRequestPermissions = {
                        permissionLauncher.launch(REQUIRED_PERMISSIONS)
                    },
                    onOpenAppSettings = {
                        openAppSettings()
                    },
                    onTabSelected = viewModel::onTabSelected,
                    onRefresh = { viewModel.loadContacts() },
                    onSearchQueryChange = viewModel::onSearchQueryChange,
                    onTrashSearchQueryChange = viewModel::onTrashSearchQueryChange,
                    onFilterChange = viewModel::onFilterChange,
                    onToggleSelection = viewModel::toggleSelection,
                    onToggleSelectAllVisible = viewModel::toggleSelectAllVisible,
                    onToggleSelectRecommendedDuplicates = viewModel::toggleSelectRecommendedDuplicates,
                    onClearSelection = viewModel::clearSelection,
                    onRequestDelete = viewModel::requestDeleteConfirmation,
                    onDismissDeleteDialog = viewModel::dismissDeleteConfirmation,
                    onConfirmDelete = viewModel::confirmDeleteSelected,
                    onRestoreTrashed = viewModel::restoreTrashedContact,
                    onRestoreAllTrashed = viewModel::restoreAllTrashed,
                    onPermanentlyDeleteTrashed = viewModel::permanentlyDeleteTrashed,
                    onRequestClearTrash = viewModel::requestClearTrashConfirmation,
                    onDismissClearTrashDialog = viewModel::dismissClearTrashConfirmation,
                    onConfirmClearTrash = viewModel::confirmClearTrash,
                    onSnackbarShown = viewModel::consumeSnackbarMessage,
                )
            }
        }
    }

    private fun hasContactPermissions(): Boolean {
        return REQUIRED_PERMISSIONS.all { permission ->
            ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        )
        startActivity(intent)
    }

    companion object {
        private val REQUIRED_PERMISSIONS = arrayOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS,
        )
    }
}
