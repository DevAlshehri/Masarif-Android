package com.masarif.tracker.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masarif.tracker.domain.model.CyclePeriod
import com.masarif.tracker.domain.model.SpendingCategory
import com.masarif.tracker.ui.components.CategoryDonutChart
import com.masarif.tracker.ui.components.CategoryIconBadge
import com.masarif.tracker.ui.components.DailySpendChart
import com.masarif.tracker.ui.components.Formatters
import com.masarif.tracker.ui.components.PeriodCashflowChart
import com.masarif.tracker.ui.theme.DangerRed
import com.masarif.tracker.ui.theme.LocalAppLanguage
import com.masarif.tracker.ui.theme.SuccessGreen
import com.masarif.tracker.ui.theme.WarningAmber
import com.masarif.tracker.ui.theme.stringsFor
import com.masarif.tracker.ui.viewmodel.MasarifUiState
import kotlin.math.roundToInt

@Composable
fun OverviewScreen(
    state: MasarifUiState,
    onRequestSmsPermission: () -> Unit,
    onSyncSmsNow: () -> Unit,
    onLoadSampleData: () -> Unit,
    onSelectPeriod: (CyclePeriod) -> Unit,
    onCategoryClick: (SpendingCategory) -> Unit,
    onQuickSortOther: () -> Unit,
    onNavigateToBudgets: () -> Unit,
    onNavigateToInsights: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val s = stringsFor(lang)
    val periodLabel = state.selectedPeriod?.label(lang) ?: s.allPeriods

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // SMS Permission Onboarding / Sync Banner
        if (!state.hasSmsPermission) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(
                                text = s.enableSmsTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = s.enableSmsBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Button(
                            onClick = onRequestSmsPermission,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.enableSmsBtn)
                        }
                        if (state.allTransactions.isEmpty()) {
                            OutlinedButton(
                                onClick = onLoadSampleData,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                            ) {
                                Text(s.trySampleBtn)
                            }
                        }
                    }
                }
            }
        } else if (state.allTransactions.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(s.enableSmsTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Button(
                            onClick = onSyncSmsNow,
                            enabled = !state.isSyncing,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isSyncing) s.scanning else s.scanBankSms)
                        }
                        OutlinedButton(
                            onClick = onLoadSampleData,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                        ) {
                            Text(s.trySampleBtn)
                        }
                    }
                }
            }
        }

        // Budget Alerts Banner
        if (state.budgetAlerts.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (state.budgetAlerts.any { it.isOverBudget }) DangerRed else WarningAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(s.budgetAlerts, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = onNavigateToBudgets) { Text(s.manage) }
                        }
                        state.budgetAlerts.take(3).forEach { alert ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(alert.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${Formatters.sar(alert.spentSar, 0)} / ${Formatters.sar(alert.limitSar, 0)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (alert.isOverBudget) DangerRed.copy(alpha = 0.15f) else WarningAmber.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = "${alert.percentUsed}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (alert.isOverBudget) DangerRed else WarningAmber,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2x2 KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = s.totalSpent,
                        value = Formatters.sar(state.totalSpentSar),
                        subtitle = state.spendDeltaPercent?.let { d ->
                            "${if (d > 0) "+" else ""}$d% · ${state.expenseCount} tx"
                        } ?: "${state.expenseCount} tx",
                        subtitleColor = state.spendDeltaPercent?.let { if (it > 0) DangerRed else SuccessGreen },
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = s.totalIncome,
                        value = Formatters.sar(state.totalIncomeSar),
                        valueColor = SuccessGreen,
                        subtitle = "${s.transfersLabel}: ${Formatters.sar(state.totalTransfersSar, 0)}",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = s.netCashflow,
                        value = "${if (state.netCashflowSar >= 0) "+" else ""}${Formatters.sar(state.netCashflowSar)}",
                        valueColor = if (state.netCashflowSar >= 0) MaterialTheme.colorScheme.onSurface else DangerRed,
                        subtitle = state.savingsRatePercent?.let { "$it%" } ?: s.afterSpendTransfers,
                        modifier = Modifier.weight(1f)
                    )
                    val overallCap = state.budgets["overall"] ?: 0.0
                    val capPct = if (overallCap > 0.0 && state.selectedPeriod != null) {
                        ((state.totalSpentSar / overallCap) * 100.0).roundToInt()
                    } else null
                    val recMonthly = state.recurringCharges.sumOf { it.avgAmountSar }
                    KpiCard(
                        title = if (capPct != null) s.budgetLeft else s.recurringPerMo,
                        value = if (capPct != null) Formatters.sar((overallCap - state.totalSpentSar).coerceAtLeast(0.0), 0)
                        else Formatters.sar(recMonthly, 0),
                        subtitle = if (capPct != null) "$capPct% / ${Formatters.sar(overallCap, 0)}"
                        else "${state.recurringCharges.size} ${s.activeSubsCount}",
                        subtitleColor = capPct?.let {
                            when {
                                it >= 100 -> DangerRed
                                it >= 80 -> WarningAmber
                                else -> null
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Latest Account / Card Balances Card (auto-extracted from bank SMS containing Balance)
        if (state.accountBalances.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                Icons.Default.AccountBalance,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(s.latestBalances, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(s.fromBankSms, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        state.accountBalances.take(4).forEachIndexed { idx, bal ->
                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = buildString {
                                            append(bal.bank)
                                            if (!bal.cardLast4.isNullOrBlank()) append(" · ••••${bal.cardLast4}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = Formatters.shortDate(bal.updatedAtMillis),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = Formatters.sar(bal.balanceSar),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Where Your Money Goes — Donut + Icon-Backed Category Breakdown
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                s.whereMoneyGoes,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                periodLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            s.tapCategoryHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CategoryDonutChart(
                            breakdown = state.categoryBreakdown,
                            totalSpentSar = state.totalSpentSar
                        )
                    }

                    if (state.categoryBreakdown.isEmpty()) {
                        Text(
                            s.noExpensesPeriod,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            state.categoryBreakdown.forEach { item ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onCategoryClick(item.category) }
                                        .padding(vertical = 4.dp, horizontal = 2.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            CategoryIconBadge(category = item.category, size = 30.dp, iconSize = 16.dp)
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = item.category.label(lang),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "${item.percentage.roundToInt()}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = Formatters.sar(item.totalSar, 0),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { (item.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                                        color = Color(item.category.colorHex),
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (state.uncategorizedMerchants.isNotEmpty()) {
                        val otherTotal = state.uncategorizedMerchants.sumOf { it.totalSar }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${state.uncategorizedMerchants.size} ${s.uncategorizedMerchants}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${Formatters.sar(otherTotal, 0)} ${s.inOtherSortTap}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onQuickSortOther,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(s.quickSort)
                            }
                        }
                    }
                }
            }
        }

        // Period Income vs Outflow
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s.incomeVsOutflow, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    PeriodCashflowChart(
                        summaries = state.periodSummaries,
                        selectedPeriod = state.selectedPeriod,
                        onSelectPeriod = onSelectPeriod
                    )
                }
            }
        }

        // Daily Spending Pulse
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s.dailyPulse, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    DailySpendChart(dailySpend = state.dailySpend)
                }
            }
        }

        // Recurring Subscriptions Preview
        if (state.recurringCharges.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(s.detectedSubs, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            TextButton(onClick = onNavigateToInsights) { Text(s.viewAll) }
                        }
                        state.recurringCharges.take(4).forEachIndexed { idx, rec ->
                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    CategoryIconBadge(category = rec.category, size = 30.dp, iconSize = 15.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(rec.merchant, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${rec.nextExpectedDateLabel} · ${rec.occurrenceCount}×",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${Formatters.sar(rec.avgAmountSar)}/mo", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                    Text("${Formatters.sar(rec.annualEstimateSar, 0)}/yr", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color? = null
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
