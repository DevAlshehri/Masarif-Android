package com.masarif.tracker

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.masarif.tracker.domain.model.AppLanguage
import com.masarif.tracker.domain.model.BankTransaction
import com.masarif.tracker.domain.model.SpendingCategory
import com.masarif.tracker.ui.components.IncomeSourcesSheet
import com.masarif.tracker.ui.components.ManualSmsPasteDialog
import com.masarif.tracker.ui.components.QuickSortOtherSheet
import com.masarif.tracker.ui.components.QuickTutorialSheet
import com.masarif.tracker.ui.components.SmsProvidersSheet
import com.masarif.tracker.ui.components.TransactionInspectorSheet
import com.masarif.tracker.ui.screens.BudgetsScreen
import com.masarif.tracker.ui.screens.InsightsScreen
import com.masarif.tracker.ui.screens.OverviewScreen
import com.masarif.tracker.ui.screens.TransactionsScreen
import com.masarif.tracker.ui.theme.BrandFontFamily
import com.masarif.tracker.ui.theme.LocalAppLanguage
import com.masarif.tracker.ui.theme.MasarifTheme
import com.masarif.tracker.ui.theme.stringsFor
import com.masarif.tracker.ui.viewmodel.MasarifViewModel
import kotlinx.coroutines.delay
import java.time.LocalDate

private enum class NavTab {
    OVERVIEW, TRANSACTIONS, INSIGHTS, BUDGETS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as MasarifApplication
        setContent {
            MasarifTheme {
                MasarifAppShell(
                    viewModel = viewModel(factory = MasarifViewModel.Factory(app.repository))
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MasarifAppShell(viewModel: MasarifViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val lang = state.language
    val s = stringsFor(lang)
    val layoutDir = if (lang == AppLanguage.ARABIC) LayoutDirection.Rtl else LayoutDirection.Ltr

    var activeTab by remember { mutableStateOf(NavTab.OVERVIEW) }
    var periodMenuOpen by remember { mutableStateOf(false) }
    var inspectingTx by remember { mutableStateOf<BankTransaction?>(null) }
    var showManualPaste by remember { mutableStateOf(false) }
    var showProvidersSheet by remember { mutableStateOf(false) }
    var showQuickSortOther by remember { mutableStateOf(false) }
    var showIncomeSourcesSheet by remember { mutableStateOf(false) }
    var showTutorial by remember { mutableStateOf(false) }

    // Auto-show 5-step tutorial once for brand-new users (after Room initial emission settles)
    LaunchedEffect(Unit) {
        delay(450)
        val current = viewModel.uiState.value
        if (!current.tutorialSeen && current.allTransactions.isEmpty()) {
            showTutorial = true
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionState(autoSyncIfGranted = true)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupToUri(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBackupFromUri(uri)
        }
    }

    val requestPermissions: () -> Unit = {
        val perms = buildList {
            add(Manifest.permission.READ_SMS)
            add(Manifest.permission.RECEIVE_SMS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionLauncher.launch(perms)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is MasarifViewModel.UiEvent.Message -> snackbarHostState.showSnackbar(event.text)
                is MasarifViewModel.UiEvent.ShareCsv -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_STREAM, event.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Export Masarif CSV"))
                }
                is MasarifViewModel.UiEvent.ShareBackup -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_STREAM, event.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Masarif Backup (JSON)"))
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDir,
        LocalAppLanguage provides lang
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = s.appName,
                                    fontFamily = BrandFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 23.sp,
                                    letterSpacing = if (lang == AppLanguage.ARABIC) 0.sp else 0.4.sp,
                                    maxLines = 1
                                )
                            }
                        },
                        actions = {
                            // Quick Paste SMS (+) and Sync actions (all settings live in the Settings tab)
                            IconButton(onClick = { showManualPaste = true }) {
                                Icon(Icons.Default.Add, contentDescription = s.pasteSmsBtn)
                            }

                            IconButton(
                                onClick = {
                                    if (state.hasSmsPermission) viewModel.syncSmsInbox() else requestPermissions()
                                },
                                enabled = !state.isSyncing
                            ) {
                                if (state.isSyncing) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = s.rescanSmsBtn)
                                }
                            }
                        }
                    )

                    // Sleek Period Picker strip right below the top bar so "مصاريف" always shows in full
                    if (activeTab != NavTab.BUDGETS) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { periodMenuOpen = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CalendarMonth,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = state.selectedPeriod?.label(lang) ?: s.allPeriods,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                DropdownMenu(expanded = periodMenuOpen, onDismissRequest = { periodMenuOpen = false }) {
                                    state.availablePeriods.forEach { period ->
                                        DropdownMenuItem(
                                            text = { Text(period.label(lang)) },
                                            onClick = {
                                                viewModel.selectPeriod(period)
                                                periodMenuOpen = false
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(s.allPeriods) },
                                        onClick = {
                                            viewModel.selectPeriod(null)
                                            periodMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            },
            bottomBar = {
                NavigationBar {
                    NavTab.entries.forEach { tab ->
                        val (icon, label) = when (tab) {
                            NavTab.OVERVIEW -> Icons.Default.PieChart to s.tabOverview
                            NavTab.TRANSACTIONS -> Icons.AutoMirrored.Filled.ReceiptLong to s.tabTransactions
                            NavTab.INSIGHTS -> Icons.Default.Autorenew to s.tabInsights
                            NavTab.BUDGETS -> Icons.Default.Settings to s.tabBudgets
                        }
                        NavigationBarItem(
                            selected = activeTab == tab,
                            onClick = {
                                if (tab == NavTab.TRANSACTIONS && activeTab != NavTab.TRANSACTIONS) {
                                    viewModel.filterByCategory(null)
                                }
                                activeTab = tab
                            },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                when (activeTab) {
                    NavTab.OVERVIEW -> OverviewScreen(
                        state = state,
                        onRequestSmsPermission = requestPermissions,
                        onSyncSmsNow = { viewModel.syncSmsInbox() },
                        onLoadSampleData = { viewModel.loadSampleData() },
                        onSelectPeriod = { viewModel.selectPeriod(it) },
                        onCategoryClick = { cat ->
                            viewModel.clearFilters()
                            viewModel.filterByCategory(cat)
                            activeTab = NavTab.TRANSACTIONS
                        },
                        onQuickSortOther = { showQuickSortOther = true },
                        onNavigateToBudgets = { activeTab = NavTab.BUDGETS },
                        onNavigateToInsights = { activeTab = NavTab.INSIGHTS }
                    )

                    NavTab.TRANSACTIONS -> TransactionsScreen(
                        state = state,
                        onSearchChange = viewModel::updateSearch,
                        onTypeSelect = viewModel::filterByType,
                        onCategorySelect = viewModel::filterByCategory,
                        onBankSelect = viewModel::filterByBank,
                        onClearFilters = viewModel::clearFilters,
                        onOpenIncomeSources = { showIncomeSourcesSheet = true },
                        onTransactionClick = { inspectingTx = it }
                    )

                    NavTab.INSIGHTS -> InsightsScreen(
                        state = state,
                        onMerchantClick = { merchant ->
                            viewModel.clearFilters()
                            viewModel.updateSearch(merchant)
                            activeTab = NavTab.TRANSACTIONS
                        }
                    )

                    NavTab.BUDGETS -> BudgetsScreen(
                        state = state,
                        onSetLanguage = viewModel::setLanguage,
                        onUpdatePaydayConfig = viewModel::updatePaydayConfig,
                        onOpenIncomeSources = { showIncomeSourcesSheet = true },
                        onOpenTutorial = { showTutorial = true },
                        onExportBackupToFile = {
                            val dateStr = LocalDate.now().toString()
                            exportBackupLauncher.launch("masarif-backup-$dateStr.json")
                        },
                        onShareBackupFile = viewModel::shareBackupJson,
                        onImportBackupFile = {
                            importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        onSetBudget = viewModel::setBudget,
                        onAddRule = viewModel::addMerchantRule,
                        onDeleteRule = viewModel::deleteMerchantRule,
                        onReapplyRules = viewModel::reapplyAllRules,
                        onOpenSmsProviders = {
                            if (state.hasSmsPermission && state.smsSenders.isEmpty()) {
                                viewModel.refreshSmsSenders()
                            }
                            showProvidersSheet = true
                        },
                        onSyncSmsInbox = { viewModel.syncSmsInbox() },
                        onRequestSmsPermission = requestPermissions,
                        onOpenManualPaste = { showManualPaste = true },
                        onExportCsv = viewModel::exportCsv,
                        onLoadSampleData = viewModel::loadSampleData,
                        onClearAllData = viewModel::clearAllTransactions
                    )
                }
            }
        }

        inspectingTx?.let { tx ->
            TransactionInspectorSheet(
                tx = tx,
                salaryPatterns = state.paydayConfig.salaryPatterns,
                onDismiss = { inspectingTx = null },
                onSave = { updated, saveRule, markAsSalary, removeFromSalary ->
                    viewModel.updateTransaction(
                        tx = updated,
                        saveAsMerchantRule = saveRule,
                        markAsSalary = markAsSalary,
                        removeFromSalary = removeFromSalary
                    )
                    inspectingTx = null
                },
                onDelete = { id ->
                    viewModel.deleteTransaction(id)
                    inspectingTx = null
                }
            )
        }

        if (showIncomeSourcesSheet) {
            IncomeSourcesSheet(
                salaryPatterns = state.paydayConfig.salaryPatterns,
                recognizedSalaryCount = state.recognizedSalaryCount,
                merchantRules = state.merchantRules,
                candidates = state.incomingSourceCandidates,
                onDismiss = { showIncomeSourcesSheet = false },
                onAddSalaryPattern = { pattern, day -> viewModel.markAsSalarySource(pattern, day) },
                onRemoveSalaryPattern = { pattern -> viewModel.removeSalarySource(pattern) },
                onAddIncomeSource = { pattern -> viewModel.markAsIncomeSource(pattern) },
                onMarkAsTransfer = { pattern -> viewModel.markAsTransferSource(pattern) },
                onDeleteMerchantRule = { id -> viewModel.deleteMerchantRule(id) }
            )
        }

        if (showManualPaste) {
            ManualSmsPasteDialog(
                onDismiss = { showManualPaste = false },
                onImport = { raw ->
                    viewModel.importPastedSms(raw)
                    showManualPaste = false
                }
            )
        }

        if (showProvidersSheet) {
            SmsProvidersSheet(
                senders = state.smsSenders,
                hasSmsPermission = state.hasSmsPermission,
                isSyncing = state.isSyncing,
                onDismiss = { showProvidersSheet = false },
                onRequestPermission = requestPermissions,
                onRefreshSenders = { viewModel.refreshSmsSenders() },
                onAddCustomSender = { viewModel.addCustomSender(it) },
                onSaveSelection = { selected ->
                    viewModel.applySelectedSenders(selected)
                    showProvidersSheet = false
                }
            )
        }

        if (showQuickSortOther) {
            QuickSortOtherSheet(
                groups = state.uncategorizedMerchants,
                onDismiss = { showQuickSortOther = false },
                onAssignCategory = { merchant, category ->
                    viewModel.quickCategorizeMerchant(merchant, category)
                },
                onInspectUnknownInTransactions = {
                    viewModel.clearFilters()
                    viewModel.filterByCategory(SpendingCategory.OTHER)
                    activeTab = NavTab.TRANSACTIONS
                }
            )
        }

        if (showTutorial) {
            QuickTutorialSheet(
                onDismiss = {
                    showTutorial = false
                    viewModel.markTutorialSeen()
                }
            )
        }
    }
}
