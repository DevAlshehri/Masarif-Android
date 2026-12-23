package com.masarif.tracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masarif.tracker.domain.model.AppLanguage
import com.masarif.tracker.domain.model.BankTransaction
import com.masarif.tracker.domain.model.SpendingCategory
import com.masarif.tracker.domain.model.TransactionType
import com.masarif.tracker.domain.parser.BankSmsParser
import com.masarif.tracker.ui.components.CategoryIconBadge
import com.masarif.tracker.ui.components.Formatters
import com.masarif.tracker.ui.components.TransactionRowCard
import com.masarif.tracker.ui.theme.LocalAppLanguage
import com.masarif.tracker.ui.theme.stringsFor
import com.masarif.tracker.ui.viewmodel.MasarifUiState

@Composable
fun TransactionsScreen(
    state: MasarifUiState,
    onSearchChange: (String) -> Unit,
    onTypeSelect: (TransactionType?) -> Unit,
    onCategorySelect: (SpendingCategory?) -> Unit,
    onBankSelect: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onOpenIncomeSources: () -> Unit,
    onTransactionClick: (BankTransaction) -> Unit
) {
    val lang = LocalAppLanguage.current
    val s = stringsFor(lang)
    val filters = state.filters
    val hasActiveFilter = filters.searchQuery.isNotBlank() ||
        filters.category != null ||
        filters.type != null ||
        filters.bank != null

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compact single-line search bar (never expands to 3 tall lines on large system fonts)
            OutlinedTextField(
                value = filters.searchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        text = s.searchPlaceholder,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (filters.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = s.clearBtn)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    val isTrulyAll = filters.type == null && filters.category == null && filters.bank == null
                    FilterChip(
                        selected = isTrulyAll,
                        onClick = { onClearFilters() },
                        label = { Text(s.all, maxLines = 1) }
                    )
                }
                items(TransactionType.entries) { type ->
                    FilterChip(
                        selected = filters.type == type,
                        onClick = { onTypeSelect(if (filters.type == type) null else type) },
                        label = { Text(type.label(lang), maxLines = 1) }
                    )
                }
                items(state.availableBanks) { bank ->
                    FilterChip(
                        selected = filters.bank == bank,
                        onClick = { onBankSelect(if (filters.bank == bank) null else bank) },
                        label = { Text(bank, maxLines = 1) }
                    )
                }
            }

            // Always-visible banner whenever filtered by a specific category (e.g. tapped "Other" from Overview)
            // so the user never wonders why a recategorized transaction left a filtered category list!
            if (filters.category != null) {
                val catColor = Color(filters.category.colorHex)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = catColor.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            CategoryIconBadge(category = filters.category, size = 26.dp, iconSize = 14.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (lang == AppLanguage.ARABIC) {
                                    "تصفية الفئة: ${filters.category.label(lang)}"
                                } else {
                                    "Filtered category: ${filters.category.label(lang)}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = catColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = { onCategorySelect(null) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = if (lang == AppLanguage.ARABIC) "عرض الكل ×" else "Show All ×",
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val filteredExp = state.filteredTransactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountSar }
                val filteredInc = state.filteredTransactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountSar }
                val filteredExtTr = state.filteredTransactions.filter { BankSmsParser.isExternalOutgoingTransfer(it) }.sumOf { it.amountSar }
                val filteredOwnTr = state.filteredTransactions.filter { BankSmsParser.isInternalOwnAccountTransfer(it) }.sumOf { it.amountSar }
                val summaryText = when (filters.type) {
                    TransactionType.EXPENSE -> "${state.filteredTransactions.size} · ${s.spendTransfersLegend}: \u200E${Formatters.sar(filteredExp)}"
                    TransactionType.INCOME -> "${state.filteredTransactions.size} · ${s.incomeLegend}: \u200E${Formatters.sar(filteredInc)}"
                    TransactionType.TRANSFER -> if (filteredOwnTr > 0.0) {
                        if (lang == AppLanguage.ARABIC) {
                            "${state.filteredTransactions.size} · للغير \u200E${Formatters.compactSar(filteredExtTr)} · بين حساباتك \u200E${Formatters.compactSar(filteredOwnTr)}"
                        } else {
                            "${state.filteredTransactions.size} · Sent \u200E${Formatters.compactSar(filteredExtTr)} · Own \u200E${Formatters.compactSar(filteredOwnTr)}"
                        }
                    } else {
                        "${state.filteredTransactions.size} · ${s.transfersLabel}: \u200E${Formatters.sar(filteredExtTr)}"
                    }
                    null -> "${state.filteredTransactions.size} · ${s.incomeLegend} \u200E${Formatters.compactSar(filteredInc)} · ${s.spendTransfersLegend} \u200E${Formatters.compactSar(filteredExp)}"
                }
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (filters.type == TransactionType.INCOME || filters.type == TransactionType.TRANSFER) {
                    TextButton(onClick = onOpenIncomeSources, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                        Text(s.incomeSourcesTitle, maxLines = 1)
                    }
                } else if (hasActiveFilter) {
                    TextButton(onClick = onClearFilters, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                        Text(s.reset)
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (state.filteredTransactions.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.noMatchingTx, style = MaterialTheme.typography.titleSmall)
                    if (hasActiveFilter) {
                        TextButton(onClick = onClearFilters) { Text(s.clearFilters) }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(state.filteredTransactions, key = { it.id }) { tx ->
                    val isSal = BankSmsParser.matchesSalaryPattern(tx, state.paydayConfig.salaryPatterns)
                    TransactionRowCard(
                        tx = tx,
                        isSalary = isSal,
                        onClick = { onTransactionClick(tx) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}
