package com.masarif.tracker.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masarif.tracker.domain.model.AppLanguage
import com.masarif.tracker.domain.model.PaydayCycleConfig
import com.masarif.tracker.domain.model.SpendingCategory
import com.masarif.tracker.domain.model.TransactionType
import com.masarif.tracker.ui.components.CategoryIconBadge
import com.masarif.tracker.ui.components.Formatters
import com.masarif.tracker.ui.theme.DangerRed
import com.masarif.tracker.ui.theme.LocalAppLanguage
import com.masarif.tracker.ui.theme.SuccessGreen
import com.masarif.tracker.ui.theme.WarningAmber
import com.masarif.tracker.ui.theme.stringsFor
import com.masarif.tracker.ui.viewmodel.MasarifUiState
import kotlin.math.roundToInt

private enum class SettingsPage {
    ROOT,
    CYCLE,
    BUDGETS,
    RULES,
    SMS_SYNC,
    BACKUP,
    GENERAL
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BudgetsScreen(
    state: MasarifUiState,
    onSetLanguage: (AppLanguage) -> Unit,
    onUpdatePaydayConfig: (PaydayCycleConfig) -> Unit,
    onOpenIncomeSources: () -> Unit,
    onOpenTutorial: () -> Unit,
    onExportBackupToFile: () -> Unit,
    onShareBackupFile: () -> Unit,
    onImportBackupFile: () -> Unit,
    onSetBudget: (String, Double) -> Unit,
    onAddRule: (String, SpendingCategory) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onReapplyRules: () -> Unit,
    onOpenSmsProviders: () -> Unit,
    onSyncSmsInbox: () -> Unit,
    onRequestSmsPermission: () -> Unit,
    onOpenManualPaste: () -> Unit,
    onExportCsv: () -> Unit,
    onLoadSampleData: () -> Unit,
    onClearAllData: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val s = stringsFor(lang)
    val isAr = lang == AppLanguage.ARABIC
    val periodLabel = state.selectedPeriod?.label(lang) ?: s.allPeriods

    var currentPage by remember { mutableStateOf(SettingsPage.ROOT) }
    var editingBudgetKey by remember { mutableStateOf<Pair<String, String>?>(null) }
    var editingBudgetInput by remember { mutableStateOf("") }

    var newRulePattern by remember { mutableStateOf("") }
    var newRuleCategory by remember { mutableStateOf(SpendingCategory.FOOD) }
    var ruleCatExpanded by remember { mutableStateOf(false) }
    var rulesSearch by remember { mutableStateOf("") }

    BackHandler(enabled = currentPage != SettingsPage.ROOT) {
        currentPage = SettingsPage.ROOT
    }

    val spentByCat = remember(state.scopedTransactions) {
        state.scopedTransactions
            .filter { it.type == TransactionType.EXPENSE }
            .groupBy { it.category.id }
            .mapValues { (_, list) -> list.sumOf { it.amountSar } }
    }

    val incomeRulesCount = remember(state.merchantRules) {
        state.merchantRules.count { it.category == SpendingCategory.INCOME }
    }
    val manualEditsCount = remember(state.allTransactions) {
        state.allTransactions.count { it.isManualCategory }
    }
    val enabledSenders = remember(state.smsSenders) {
        state.smsSenders.filter { it.isEnabled }
    }

    when (currentPage) {
        SettingsPage.ROOT -> {
            val cfg = state.paydayConfig
            val cycleSub = if (cfg.enabled) {
                if (cfg.salaryPatterns.isNotEmpty()) {
                    if (isAr) "دورة الراتب · مرتبط بـ «${cfg.salaryPatterns.first()}»"
                    else "Salary Cycle · anchored to \"${cfg.salaryPatterns.first()}\""
                } else {
                    if (isAr) "دورة الراتب · يوم ${cfg.startDay}" else "Salary Cycle · Day ${cfg.startDay}"
                }
            } else {
                s.calendarMonthMode
            }

            val overallCap = state.budgets["overall"] ?: 0.0
            val budgetSub = if (overallCap > 0.0) {
                if (isAr) "السقف الإجمالي: \u200E${Formatters.sar(overallCap, 0)}" else "Overall cap: \u200E${Formatters.sar(overallCap, 0)}"
            } else {
                if (isAr) "اضغط لتحديد حدود الصرف الشهرية" else "Tap to set monthly SAR caps"
            }

            val incomeSub = if (cfg.salaryPatterns.isNotEmpty() || incomeRulesCount > 0) {
                if (isAr) "${cfg.salaryPatterns.size} راتب · $incomeRulesCount مصدر دخل"
                else "${cfg.salaryPatterns.size} salary · $incomeRulesCount income source(s)"
            } else {
                if (isAr) "حدد رسالة راتبك ومصادر دخلك" else "Set Salary SMS & business income"
            }

            val rulesSub = if (isAr) "${state.merchantRules.size} قاعدة محفوظة" else "${state.merchantRules.size} saved rule(s)"

            val providersSub = if (enabledSenders.isEmpty()) {
                if (isAr) "اختر مصادر الرسائل والمزامنة" else "Choose banks, sync & CSV export"
            } else {
                enabledSenders.take(2).joinToString(", ") { it.senderId } +
                    if (enabledSenders.size > 2) " +${enabledSenders.size - 2}" else ""
            }

            val backupSub = if (isAr) {
                "${state.merchantRules.size} قاعدة · $manualEditsCount تعديل يدوي"
            } else {
                "${state.merchantRules.size} rules · $manualEditsCount manual edits"
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Group 1: Finance & Cycle
                item {
                    SettingsSectionHeader(if (isAr) "الدخل والميزانية" else "Finance & Budgets")
                    Spacer(Modifier.height(6.dp))
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsMenuRow(
                                icon = Icons.Default.Payments,
                                iconColor = SuccessGreen,
                                title = s.incomeSourcesTitle,
                                subtitle = incomeSub,
                                onClick = onOpenIncomeSources
                            )
                            SettingsRowDivider()
                            SettingsMenuRow(
                                icon = Icons.Default.CalendarMonth,
                                iconColor = Color(0xFF2563EB),
                                title = s.paydayCycleTitle,
                                subtitle = cycleSub,
                                onClick = { currentPage = SettingsPage.CYCLE }
                            )
                            SettingsRowDivider()
                            SettingsMenuRow(
                                icon = Icons.Default.AccountBalanceWallet,
                                iconColor = Color(0xFF7C3AED),
                                title = s.monthlyBudgetsTitle,
                                subtitle = budgetSub,
                                onClick = { currentPage = SettingsPage.BUDGETS }
                            )
                        }
                    }
                }

                // Group 2: Rules & SMS
                item {
                    SettingsSectionHeader(if (isAr) "الرسائل والتصنيف التلقائي" else "SMS & Automation")
                    Spacer(Modifier.height(6.dp))
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsMenuRow(
                                icon = Icons.Default.AutoAwesome,
                                iconColor = Color(0xFFD97706),
                                title = s.customRulesTitle,
                                subtitle = rulesSub,
                                onClick = { currentPage = SettingsPage.RULES }
                            )
                            SettingsRowDivider()
                            SettingsMenuRow(
                                icon = Icons.Default.Sms,
                                iconColor = Color(0xFF0D9488),
                                title = s.syncExportTitle,
                                subtitle = providersSub,
                                onClick = { currentPage = SettingsPage.SMS_SYNC }
                            )
                        }
                    }
                }

                // Group 3: Backup, App & Guide
                item {
                    SettingsSectionHeader(if (isAr) "النسخ الاحتياطي والتطبيق" else "Backup & App")
                    Spacer(Modifier.height(6.dp))
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsMenuRow(
                                icon = Icons.Default.Backup,
                                iconColor = MaterialTheme.colorScheme.primary,
                                title = s.backupRestoreTitle,
                                subtitle = backupSub,
                                onClick = { currentPage = SettingsPage.BACKUP }
                            )
                            SettingsRowDivider()
                            SettingsMenuRow(
                                icon = Icons.Default.Language,
                                iconColor = Color(0xFF0284C7),
                                title = if (isAr) "اللغة والبيانات" else "Language & Data",
                                subtitle = state.language.label,
                                onClick = { currentPage = SettingsPage.GENERAL }
                            )
                            SettingsRowDivider()
                            SettingsMenuRow(
                                icon = Icons.AutoMirrored.Filled.HelpOutline,
                                iconColor = Color(0xFFDB2777),
                                title = s.tutorialRowTitle,
                                subtitle = s.tutorialRowSub,
                                onClick = onOpenTutorial
                            )
                        }
                    }
                }
            }
        }

        SettingsPage.CYCLE -> {
            val cfg = state.paydayConfig
            SettingsSubPageScaffold(title = s.paydayCycleTitle, onBack = { currentPage = SettingsPage.ROOT }) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(s.paydayCycleSub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            // Mode 1: Calendar Month
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (!cfg.enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onUpdatePaydayConfig(cfg.copy(enabled = false)) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = s.calendarMonthMode,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (!cfg.enabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = s.calendarMonthModeSub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (!cfg.enabled) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!cfg.enabled) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }

                            // Mode 2: Optional Salary Cycle
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (cfg.enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onUpdatePaydayConfig(cfg.copy(enabled = true)) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = s.salaryCycleMode,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (cfg.enabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = s.salaryCycleModeSub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (cfg.enabled) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (cfg.enabled) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }

                            if (cfg.enabled) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                if (cfg.salaryPatterns.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = SuccessGreen.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = "${s.linkedToSalarySms}: «${cfg.salaryPatterns.joinToString("، ")}»",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = SuccessGreen,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = onOpenIncomeSources,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                                ) {
                                    Text(if (cfg.salaryPatterns.isEmpty()) s.pickSalarySmsBtn else s.manageIncomeSourcesBtn)
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(s.salaryStartDay, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                val next = if (cfg.startDay <= 1) 31 else cfg.startDay - 1
                                                onUpdatePaydayConfig(cfg.copy(startDay = next))
                                            },
                                            modifier = Modifier.heightIn(min = 44.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Icon(Icons.Default.Remove, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                        Text(
                                            text = if (isAr) "يوم ${cfg.startDay}" else "Day ${cfg.startDay}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                val next = if (cfg.startDay >= 31) 1 else cfg.startDay + 1
                                                onUpdatePaydayConfig(cfg.copy(startDay = next))
                                            },
                                            modifier = Modifier.heightIn(min = 44.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        listOf(1, 25, 26, 27, 28, 30).forEach { day ->
                                            FilterChip(
                                                selected = cfg.startDay == day,
                                                onClick = { onUpdatePaydayConfig(cfg.copy(startDay = day)) },
                                                label = { Text(if (isAr) "يوم $day" else "$day", maxLines = 1) }
                                            )
                                        }
                                    }
                                }

                                if (cfg.salaryPatterns.isEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(s.snapSalaryWindow, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                            Text(s.snapSalaryWindowSub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(
                                            checked = cfg.snapToSalaryWindow,
                                            onCheckedChange = { onUpdatePaydayConfig(cfg.copy(snapToSalaryWindow = it)) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        SettingsPage.BUDGETS -> {
            SettingsSubPageScaffold(title = "${s.monthlyBudgetsTitle} ($periodLabel)", onBack = { currentPage = SettingsPage.ROOT }) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(s.monthlyBudgetsSub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            val overallLimit = state.budgets["overall"] ?: 0.0
                            BudgetProgressRow(
                                category = null,
                                title = s.overallCap,
                                color = MaterialTheme.colorScheme.primary,
                                spent = state.totalSpentSar,
                                limit = overallLimit,
                                setCapLabel = s.setCap,
                                onClick = {
                                    editingBudgetKey = "overall" to s.overallCap
                                    editingBudgetInput = if (overallLimit > 0.0) overallLimit.roundToInt().toString() else ""
                                }
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            SpendingCategory.budgetable.forEach { cat ->
                                val limit = state.budgets[cat.id] ?: 0.0
                                val spent = spentByCat[cat.id] ?: 0.0
                                BudgetProgressRow(
                                    category = cat,
                                    title = cat.label(lang),
                                    color = Color(cat.colorHex),
                                    spent = spent,
                                    limit = limit,
                                    setCapLabel = s.setCap,
                                    onClick = {
                                        editingBudgetKey = cat.id to cat.label(lang)
                                        editingBudgetInput = if (limit > 0.0) limit.roundToInt().toString() else ""
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        SettingsPage.RULES -> {
            val q = rulesSearch.trim().lowercase()
            val filteredRules = remember(state.merchantRules, q) {
                if (q.isEmpty()) state.merchantRules
                else state.merchantRules.filter {
                    it.pattern.lowercase().contains(q) ||
                        it.category.displayName.lowercase().contains(q) ||
                        it.category.displayNameAr.contains(q)
                }
            }

            SettingsSubPageScaffold(title = "${s.customRulesTitle} (${state.merchantRules.size})", onBack = { currentPage = SettingsPage.ROOT }) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(s.customRulesSub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            OutlinedTextField(
                                value = newRulePattern,
                                onValueChange = { newRulePattern = it },
                                label = { Text(s.keywordLabel) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { ruleCatExpanded = true },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                                ) {
                                    Text("${s.categoryLabel}: ${newRuleCategory.label(lang)}")
                                }
                                DropdownMenu(expanded = ruleCatExpanded, onDismissRequest = { ruleCatExpanded = false }) {
                                    SpendingCategory.entries.forEach { cat ->
                                        DropdownMenuItem(
                                            leadingIcon = { CategoryIconBadge(cat, size = 26.dp, iconSize = 14.dp) },
                                            text = { Text(cat.label(lang)) },
                                            onClick = {
                                                newRuleCategory = cat
                                                ruleCatExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            Button(
                                enabled = newRulePattern.isNotBlank(),
                                onClick = {
                                    onAddRule(newRulePattern, newRuleCategory)
                                    newRulePattern = ""
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.addBtn)
                            }

                            OutlinedButton(
                                onClick = onReapplyRules,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                            ) {
                                Text(s.reapplyRulesBtn)
                            }
                        }
                    }
                }

                if (state.merchantRules.isNotEmpty()) {
                    item {
                        OutlinedTextField(
                            value = rulesSearch,
                            onValueChange = { rulesSearch = it },
                            placeholder = { Text(s.searchRulesPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (rulesSearch.isNotEmpty()) {
                                    IconButton(onClick = { rulesSearch = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = s.clearBtn)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    items(filteredRules, key = { it.id }) { rule ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    CategoryIconBadge(category = rule.category, size = 30.dp, iconSize = 15.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rule.pattern,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = rule.category.label(lang),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(rule.category.colorHex)
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteRule(rule.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = s.deleteBtn, tint = DangerRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        SettingsPage.SMS_SYNC -> {
            SettingsSubPageScaffold(title = s.syncExportTitle, onBack = { currentPage = SettingsPage.ROOT }) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(s.syncExportSub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            val providerSummary = if (enabledSenders.isEmpty()) "" else enabledSenders.take(4).joinToString(", ") { it.senderId } +
                                if (enabledSenders.size > 4) " +${enabledSenders.size - 4}" else ""

                            OutlinedButton(
                                onClick = onOpenSmsProviders,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                            ) {
                                Text("${s.chooseProvidersBtn} (${enabledSenders.size})")
                            }
                            if (providerSummary.isNotBlank()) {
                                Text(providerSummary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }

                            Button(
                                onClick = {
                                    if (state.hasSmsPermission) onSyncSmsInbox() else onRequestSmsPermission()
                                },
                                enabled = !state.isSyncing,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    when {
                                        state.isSyncing -> s.scanning
                                        state.hasSmsPermission -> s.rescanSmsBtn
                                        else -> s.enableSmsBtn
                                    }
                                )
                            }

                            OutlinedButton(
                                onClick = onOpenManualPaste,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                            ) {
                                Text(s.pasteSmsBtn)
                            }

                            OutlinedButton(
                                onClick = onExportCsv,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.exportCsvBtn)
                            }
                        }
                    }
                }
            }
        }

        SettingsPage.BACKUP -> {
            SettingsSubPageScaffold(title = s.backupRestoreTitle, onBack = { currentPage = SettingsPage.ROOT }) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(s.backupRestoreSub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = if (isAr) "القواعد المحفوظة: ${state.merchantRules.size}" else "Saved Rules: ${state.merchantRules.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                if (manualEditsCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = SuccessGreen.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = if (isAr) "تعديلات يدوية: $manualEditsCount" else "Manual Edits: $manualEditsCount",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SuccessGreen,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = onExportBackupToFile,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.exportBackupBtn)
                            }

                            OutlinedButton(
                                onClick = onShareBackupFile,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.shareBackupBtn)
                            }

                            OutlinedButton(
                                onClick = onImportBackupFile,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                            ) {
                                Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.importBackupBtn)
                            }
                        }
                    }
                }
            }
        }

        SettingsPage.GENERAL -> {
            SettingsSubPageScaffold(
                title = if (isAr) "اللغة والبيانات" else "Language & Data",
                onBack = { currentPage = SettingsPage.ROOT }
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(s.languageTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AppLanguage.entries.forEach { option ->
                                    FilterChip(
                                        selected = state.language == option,
                                        onClick = { onSetLanguage(option) },
                                        label = { Text(option.label, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = if (isAr) "إدارة البيانات" else "Data Management",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedButton(
                                onClick = onLoadSampleData,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                            ) {
                                Text(s.loadSampleBtn)
                            }
                            OutlinedButton(
                                onClick = onClearAllData,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.clearAllBtn, color = DangerRed)
                            }
                        }
                    }
                }
            }
        }
    }

    editingBudgetKey?.let { (catId, label) ->
        AlertDialog(
            onDismissRequest = { editingBudgetKey = null },
            title = { Text(s.monthlyBudgetsTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = editingBudgetInput,
                        onValueChange = { editingBudgetInput = it },
                        label = { Text(s.amountSarLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val value = editingBudgetInput.toDoubleOrNull() ?: 0.0
                        onSetBudget(catId, value)
                        editingBudgetKey = null
                    },
                    modifier = Modifier.heightIn(min = 44.dp)
                ) { Text(s.saveBtn) }
            },
            dismissButton = {
                TextButton(
                    onClick = { editingBudgetKey = null },
                    modifier = Modifier.heightIn(min = 44.dp)
                ) { Text(s.cancelBtn) }
            }
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun SettingsMenuRow(
    icon: ImageVector,
    iconColor: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsSubPageScaffold(
    title: String,
    onBack: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content
        )
    }
}

@Composable
private fun BudgetProgressRow(
    category: SpendingCategory?,
    title: String,
    color: Color,
    spent: Double,
    limit: Double,
    setCapLabel: String,
    onClick: () -> Unit
) {
    val pct = if (limit > 0.0) ((spent / limit) * 100.0).roundToInt() else 0
    val barColor = when {
        limit <= 0.0 -> color
        pct >= 100 -> DangerRed
        pct >= 80 -> WarningAmber
        else -> color
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (category != null) {
                    CategoryIconBadge(category = category, size = 28.dp, iconSize = 15.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (limit > 0.0) "${Formatters.sar(spent, 0)} / ${Formatters.sar(limit, 0)}" else "${Formatters.sar(spent, 0)} · $setCapLabel",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = if (limit > 0.0 && pct >= 100) DangerRed else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (limit > 0.0) {
            LinearProgressIndicator(
                progress = { (spent / limit).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                color = barColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}
