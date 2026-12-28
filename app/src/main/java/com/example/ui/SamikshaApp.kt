package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.SamikshaBackupSerializer
import com.example.data.cloud.CloudSyncStatus
import com.example.data.cloud.GoogleAuthHelper
import com.example.ui.components.CategoryEditorDialog
import com.example.ui.components.ClearHistoryDialog
import com.example.ui.components.ImportMergeConfirmDialog
import com.example.ui.components.NoFutureDatePickerDialog
import com.example.ui.components.SettingsAndBackupSheet
import com.example.ui.components.SmartDeleteCategoryDialog
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.CheckInScreen
import com.example.ui.screens.TrendsScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SamikshaApp(
    viewModel: SamikshaViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var showCategoryEditor by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryItemUi?>(null) }
    var deletingCategory by remember { mutableStateOf<CategoryItemUi?>(null) }
    var clearingHistoryCategory by remember { mutableStateOf<CategoryItemUi?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showSettingsBackupSheet by remember { mutableStateOf(false) }

    // Zero-permission SAF JSON Export launcher
    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            try {
                val jsonPayload = viewModel.generateBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonPayload.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Unable to open output destination.")
                }
                showSettingsBackupSheet = false
                viewModel.notifyExportSuccess()
            } catch (e: Exception) {
                viewModel.notifyBackupError("Export failed: ${e.localizedMessage ?: "unable to write file"}")
            }
        }
    }

    // Zero-permission SAF JSON Import launcher with bounded streaming read
    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            try {
                val rawJson = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(8192)
                        val out = ByteArrayOutputStream()
                        var total = 0
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > SamikshaBackupSerializer.MAX_BACKUP_BYTES) {
                                error("Backup file exceeds the 5 MB safety limit.")
                            }
                            out.write(buffer, 0, read)
                        }
                        out.toString(Charsets.UTF_8.name())
                    } ?: error("Unable to read the selected file.")
                }
                showSettingsBackupSheet = false
                viewModel.stageImportJson(rawJson)
            } catch (e: Exception) {
                viewModel.notifyBackupError("Import failed: ${e.localizedMessage ?: "unable to read file"}")
            }
        }
    }

    LaunchedEffect(Unit) {
        GoogleAuthHelper.attemptAutoSignIn(context)
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeSnackbar()
        }
    }

    // System back from secondary tabs returns to Daily Check-In
    BackHandler(enabled = uiState.activeTab != SamikshaTab.CHECK_IN) {
        viewModel.selectTab(SamikshaTab.CHECK_IN)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isWideLayout = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column {
                    CenterAlignedTopAppBar(
                        navigationIcon = {
                            IconButton(
                                onClick = { showSettingsBackupSheet = true },
                                modifier = Modifier.testTag("settings_backup_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.cd_open_settings),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        },
                        title = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { showSettingsBackupSheet = true },
                                modifier = Modifier.testTag("cloud_sync_status_button")
                            ) {
                                val (cloudIcon, cloudTint) = when (uiState.cloudAccount.status) {
                                    CloudSyncStatus.SYNCED -> Icons.Outlined.CloudDone to MaterialTheme.colorScheme.secondary
                                    CloudSyncStatus.SYNCING -> Icons.Outlined.CloudSync to MaterialTheme.colorScheme.primary
                                    CloudSyncStatus.LOCKED -> Icons.Outlined.Lock to MaterialTheme.colorScheme.primary
                                    CloudSyncStatus.ERROR -> Icons.Outlined.CloudOff to MaterialTheme.colorScheme.error
                                    CloudSyncStatus.LOCAL_ONLY -> Icons.Outlined.CloudOff to MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Icon(
                                    imageVector = cloudIcon,
                                    contentDescription = stringResource(R.string.cd_cloud_sync_status),
                                    tint = cloudTint
                                )
                            }
                            IconButton(
                                onClick = { viewModel.toggleWarmDarkMode() },
                                modifier = Modifier.testTag("theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (uiState.isWarmDarkMode) {
                                        Icons.Rounded.LightMode
                                    } else {
                                        Icons.Rounded.DarkMode
                                    },
                                    contentDescription = stringResource(
                                        if (uiState.isWarmDarkMode) {
                                            R.string.cd_toggle_light_mode
                                        } else {
                                            R.string.cd_toggle_dark_mode
                                        }
                                    ),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            },
            bottomBar = {
                if (!isWideLayout) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            SamikshaTab.entries.forEach { tab ->
                                val selected = uiState.activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = null
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(tabLabelRes(tab)),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideLayout) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 12.dp)
                        ) {
                            SamikshaTab.entries.forEach { tab ->
                                val selected = uiState.activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = null
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(tabLabelRes(tab)),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    val contentModifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 920.dp)

                    when (uiState.activeTab) {
                        SamikshaTab.CHECK_IN -> CheckInScreen(
                            uiState = uiState,
                            isWideLayout = isWideLayout,
                            onSelectDate = { viewModel.selectDate(it) },
                            onJumpToToday = { viewModel.jumpToToday() },
                            onOpenDatePicker = { showDatePicker = true },
                            onSetScore = { catId, score -> viewModel.setScore(catId, score) },
                            onClearScore = { catId -> viewModel.clearScore(catId) },
                            onSaveCheckIn = { viewModel.saveDailyCheckIn() },
                            onNoteDraftChange = { note -> viewModel.updateDraftNote(note) },
                            onSaveReflection = { viewModel.saveDailyReflection() },
                            onOpenAddCustomCategory = {
                                editingCategory = null
                                showCategoryEditor = true
                            },
                            modifier = contentModifier
                        )

                        SamikshaTab.TRENDS -> TrendsScreen(
                            uiState = uiState,
                            isWideLayout = isWideLayout,
                            onSetPeriodType = { viewModel.setTrendPeriodType(it) },
                            onPreviousPeriod = { viewModel.goToPreviousPeriod() },
                            onNextPeriod = { viewModel.goToNextPeriod() },
                            onToggleChartCategory = { viewModel.toggleChartCategoryFilter(it) },
                            onShowAllChartCategories = { viewModel.showAllChartCategories() },
                            onOpenCategoryDetail = { viewModel.openCategoryDetail(it) },
                            onCloseCategoryDetail = { viewModel.closeCategoryDetail() },
                            onRequestClearHistory = { category -> clearingHistoryCategory = category },
                            modifier = contentModifier
                        )

                        SamikshaTab.CATEGORIES -> CategoriesScreen(
                            uiState = uiState,
                            onAddCategory = {
                                editingCategory = null
                                showCategoryEditor = true
                            },
                            onEditCategory = { cat ->
                                editingCategory = cat
                                showCategoryEditor = true
                            },
                            onArchiveCategory = { viewModel.archiveCustomCategory(it) },
                            onRestoreCategory = { viewModel.restoreCustomCategory(it) },
                            onRequestDeleteCategory = { deletingCategory = it },
                            onRequestClearHistory = { clearingHistoryCategory = it },
                            modifier = contentModifier
                        )
                    }
                }
            }
        }
    }

    if (showSettingsBackupSheet) {
        SettingsAndBackupSheet(
            isWarmDarkMode = uiState.isWarmDarkMode,
            totalCategoriesCount = uiState.totalCategoriesCount,
            totalScoresCount = uiState.totalScoresCount,
            totalNotesCount = uiState.totalNotesCount,
            cloudAccount = uiState.cloudAccount,
            isAuthInProgress = uiState.isAuthInProgress,
            onSignInWithGoogle = {
                coroutineScope.launch {
                    viewModel.setAuthInProgress(true)
                    val outcome = GoogleAuthHelper.signInWithGoogle(context)
                    viewModel.handleGoogleSignInOutcome(outcome)
                }
            },
            onSetupEncryptionPassphrase = { passphrase ->
                viewModel.setupEncryptionPassphrase(passphrase)
            },
            onUnlockEncryptionVault = { passphrase ->
                viewModel.unlockEncryptionVault(passphrase)
            },
            onSyncNow = { viewModel.triggerManualCloudSync() },
            onSignOut = {
                coroutineScope.launch {
                    viewModel.setAuthInProgress(true)
                    GoogleAuthHelper.signOut(context) {
                        viewModel.stopCloudSyncBeforeSignOut()
                    }
                    viewModel.onSignedOut()
                }
            },
            onToggleWarmDarkMode = { viewModel.toggleWarmDarkMode() },
            onExportBackup = {
                val fileName = "samiksha-backup-${uiState.today.toIsoString()}.json"
                exportDocumentLauncher.launch(fileName)
            },
            onImportBackup = {
                importDocumentLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            onDismiss = { showSettingsBackupSheet = false }
        )
    }

    uiState.pendingImportPayload?.let { payload ->
        ImportMergeConfirmDialog(
            payload = payload,
            onDismiss = { viewModel.dismissPendingImport() },
            onConfirmMerge = { applyTheme ->
                viewModel.confirmMergeImport(applyThemePreference = applyTheme)
            }
        )
    }

    if (showCategoryEditor) {
        CategoryEditorDialog(
            editingCategory = editingCategory,
            onDismiss = {
                showCategoryEditor = false
                editingCategory = null
            },
            onSave = { name, cue, hex ->
                val target = editingCategory
                if (target == null) {
                    viewModel.addCustomCategory(name, cue, hex)
                } else {
                    viewModel.updateCustomCategory(target.id, name, cue, hex)
                }
                showCategoryEditor = false
                editingCategory = null
            }
        )
    }

    deletingCategory?.let { target ->
        SmartDeleteCategoryDialog(
            category = target,
            onDismiss = { deletingCategory = null },
            onConfirmDelete = { removeHistory ->
                viewModel.deleteCustomCategory(target, removeHistoricalData = removeHistory)
                deletingCategory = null
            }
        )
    }

    clearingHistoryCategory?.let { target ->
        ClearHistoryDialog(
            category = target,
            onDismiss = { clearingHistoryCategory = null },
            onConfirmClear = {
                viewModel.clearCustomCategoryHistory(target)
                clearingHistoryCategory = null
            }
        )
    }

    if (showDatePicker) {
        NoFutureDatePickerDialog(
            selectedDate = uiState.selectedDate,
            today = uiState.today,
            onDismiss = { showDatePicker = false },
            onDateSelected = { viewModel.selectDate(it) }
        )
    }
}

private fun tabLabelRes(tab: SamikshaTab): Int = when (tab) {
    SamikshaTab.CHECK_IN -> R.string.nav_check_in
    SamikshaTab.TRENDS -> R.string.nav_trends
    SamikshaTab.CATEGORIES -> R.string.nav_categories
}

private fun tabIcon(tab: SamikshaTab, selected: Boolean) = when (tab) {
    SamikshaTab.CHECK_IN -> if (selected) Icons.Filled.EditCalendar else Icons.Outlined.EditCalendar
    SamikshaTab.TRENDS -> if (selected) Icons.Filled.ShowChart else Icons.Outlined.ShowChart
    SamikshaTab.CATEGORIES -> if (selected) Icons.Filled.Category else Icons.Outlined.Category
}
