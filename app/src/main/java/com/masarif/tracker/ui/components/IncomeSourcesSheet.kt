package com.masarif.tracker.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masarif.tracker.domain.model.AppLanguage
import com.masarif.tracker.domain.model.MerchantRule
import com.masarif.tracker.domain.model.SpendingCategory
import com.masarif.tracker.domain.model.TransactionType
import com.masarif.tracker.domain.parser.BankSmsParser
import com.masarif.tracker.ui.theme.LocalAppLanguage
import com.masarif.tracker.ui.theme.SuccessGreen
import com.masarif.tracker.ui.theme.WarningAmber
import com.masarif.tracker.ui.theme.stringsFor
import com.masarif.tracker.ui.viewmodel.IncomingSourceCandidate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun IncomeSourcesSheet(
    salaryPatterns: List<String>,
    recognizedSalaryCount: Int,
    merchantRules: List<MerchantRule>,
    candidates: List<IncomingSourceCandidate>,
    onDismiss: () -> Unit,
    onAddSalaryPattern: (String, Int?) -> Unit,
    onRemoveSalaryPattern: (String) -> Unit,
    onAddIncomeSource: (String) -> Unit,
    onMarkAsTransfer: (String) -> Unit,
    onDeleteMerchantRule: (Long) -> Unit
) {
    val lang = LocalAppLanguage.current
    val s = stringsFor(lang)
    var salaryInput by remember { mutableStateOf("") }
    var businessInput by remember { mutableStateOf("") }

    val salaryNormSet = remember(salaryPatterns) {
        salaryPatterns.map { BankSmsParser.normalizeForMatching(it).trim().lowercase() }.toSet()
    }
    val businessIncomeRules = remember(merchantRules, salaryNormSet) {
        merchantRules.filter { rule ->
            rule.category == SpendingCategory.INCOME &&
                BankSmsParser.normalizeForMatching(rule.pattern).trim().lowercase() !in salaryNormSet
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = s.incomeSourcesTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = s.incomeSourcesSub,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = s.cancelBtn)
                    }
                }
            }

            // Section 1: Auto-Recognized Salary SMS
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(s.salarySmsSectionTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(s.salarySmsSectionSub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        if (salaryPatterns.isEmpty()) {
                            Text(
                                text = s.noSalarySmsSet,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                salaryPatterns.forEach { pat ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = SuccessGreen.copy(alpha = 0.16f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = pat,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = SuccessGreen,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = s.deleteBtn,
                                                tint = SuccessGreen,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .clickable { onRemoveSalaryPattern(pat) }
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = if (lang == AppLanguage.ARABIC) {
                                    "تم التعرف تلقائياً على $recognizedSalaryCount رسالة راتب في سجلك"
                                } else {
                                    "Auto-matched $recognizedSalaryCount salary SMS in your history"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = SuccessGreen,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        OutlinedTextField(
                            value = salaryInput,
                            onValueChange = { salaryInput = it },
                            placeholder = { Text(s.addSalaryKeywordPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = salaryInput.isNotBlank(),
                            onClick = {
                                onAddSalaryPattern(salaryInput.trim(), null)
                                salaryInput = ""
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.setAsSalaryBtn)
                        }
                    }
                }
            }

            // Section 2: Business / Merchant / Client / Person Income Sources
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(s.businessIncomeSectionTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(s.businessIncomeSectionSub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        if (businessIncomeRules.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                businessIncomeRules.forEach { rule ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = rule.pattern,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = s.deleteBtn,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .clickable { onDeleteMerchantRule(rule.id) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = businessInput,
                            onValueChange = { businessInput = it },
                            placeholder = { Text(s.addIncomeSourcePlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = businessInput.isNotBlank(),
                            onClick = {
                                onAddIncomeSource(businessInput.trim())
                                businessInput = ""
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.setAsIncomeBtn)
                        }
                    }
                }
            }

            // Section 3: Pick directly from your real incoming/transfer SMS
            item {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(4.dp))
                Text(s.pickFromIncomingTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(s.pickFromIncomingSub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (candidates.isEmpty()) {
                item {
                    Text(
                        text = s.noIncomingYet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            } else {
                items(candidates, key = { it.key }) { item ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.sampleSms,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "\u200E${Formatters.sar(item.totalSar, 0)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (item.currentType == TransactionType.INCOME) SuccessGreen else WarningAmber
                                    )
                                    Text(
                                        text = "${item.count}×",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // 1. Set as My Salary
                                SourceActionChip(
                                    label = s.setAsSalaryBtn,
                                    selected = item.isSalary,
                                    selectedColor = SuccessGreen,
                                    icon = if (item.isSalary) Icons.Default.Check else Icons.Default.Payments,
                                    onClick = {
                                        if (item.isSalary) {
                                            onRemoveSalaryPattern(item.signature)
                                        } else {
                                            onAddSalaryPattern(item.signature, item.latestDayOfMonth)
                                        }
                                    }
                                )
                                // 2. Set as Business / Client / Store Income Source
                                val isOtherIncome = !item.isSalary && (item.isIncomeRule || item.currentType == TransactionType.INCOME)
                                SourceActionChip(
                                    label = s.setAsIncomeBtn,
                                    selected = isOtherIncome,
                                    selectedColor = MaterialTheme.colorScheme.primary,
                                    icon = if (isOtherIncome) Icons.Default.Check else Icons.Default.AccountBalanceWallet,
                                    onClick = {
                                        if (item.isSalary) {
                                            onRemoveSalaryPattern(item.signature)
                                        }
                                        onAddIncomeSource(item.signature)
                                    }
                                )
                                // 3. Mark as Personal Transfer Only (excluded from Income)
                                val isTransfer = item.currentType == TransactionType.TRANSFER
                                SourceActionChip(
                                    label = s.setAsTransferBtn,
                                    selected = isTransfer,
                                    selectedColor = WarningAmber,
                                    icon = if (isTransfer) Icons.Default.Check else Icons.Default.SwapHoriz,
                                    onClick = { onMarkAsTransfer(item.signature) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceActionChip(
    label: String,
    selected: Boolean,
    selectedColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) selectedColor else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else selectedColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
