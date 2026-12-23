package com.masarif.tracker.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masarif.tracker.domain.model.AppLanguage
import com.masarif.tracker.domain.model.BankTransaction
import com.masarif.tracker.domain.model.CategoryBreakdown
import com.masarif.tracker.domain.model.CyclePeriod
import com.masarif.tracker.domain.model.DailySpend
import com.masarif.tracker.domain.model.PeriodSummary
import com.masarif.tracker.domain.model.SpendingCategory
import com.masarif.tracker.domain.model.TransactionType
import com.masarif.tracker.domain.parser.BankSmsParser
import com.masarif.tracker.ui.theme.DangerRed
import com.masarif.tracker.ui.theme.LocalAppLanguage
import com.masarif.tracker.ui.theme.SuccessGreen
import com.masarif.tracker.ui.theme.WarningAmber
import com.masarif.tracker.ui.theme.stringsFor
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Formatters {
    private val dateTimeFmt = DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm", Locale.US)
    private val shortDateFmt = DateTimeFormatter.ofPattern("d MMM", Locale.US)

    fun sar(amount: Double, decimals: Int = 2): String {
        val nf = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = decimals
            maximumFractionDigits = decimals
        }
        return "SAR ${nf.format(amount)}"
    }

    fun compactSar(amount: Double): String {
        return if (amount >= 10_000.0) {
            String.format(Locale.US, "SAR %.1fk", amount / 1000.0)
        } else {
            sar(amount, 0)
        }
    }

    fun dateTime(millis: Long): String =
        "\u200E" + Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dateTimeFmt)

    fun shortDate(millis: Long): String =
        "\u200E" + Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(shortDateFmt)
}

fun categoryIcon(category: SpendingCategory): ImageVector = when (category) {
    SpendingCategory.FOOD -> Icons.Default.Restaurant
    SpendingCategory.GROCERIES -> Icons.Default.ShoppingCart
    SpendingCategory.HOUSING -> Icons.Default.Home
    SpendingCategory.BILLS -> Icons.Default.Bolt
    SpendingCategory.SHOPPING -> Icons.Default.ShoppingBag
    SpendingCategory.FUEL -> Icons.Default.DirectionsCar
    SpendingCategory.ENTERTAINMENT -> Icons.Default.Flight
    SpendingCategory.SUBSCRIPTIONS -> Icons.Default.Autorenew
    SpendingCategory.HEALTH -> Icons.Default.LocalHospital
    SpendingCategory.TRANSFERS -> Icons.Default.SwapHoriz
    SpendingCategory.CASH -> Icons.Default.Payments
    SpendingCategory.INCOME -> Icons.AutoMirrored.Filled.TrendingUp
    SpendingCategory.OTHER -> Icons.Default.Category
}

@Composable
fun CategoryIconBadge(
    category: SpendingCategory,
    size: Dp = 34.dp,
    iconSize: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    val tint = Color(category.colorHex)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = categoryIcon(category),
            contentDescription = category.displayName,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun CategoryDonutChart(
    breakdown: List<CategoryBreakdown>,
    totalSpentSar: Double,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val s = stringsFor(lang)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier = modifier.size(180.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(170.dp)) {
            val strokePx = 22.dp.toPx()
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(strokePx / 2f, strokePx / 2f)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx)
            )

            if (totalSpentSar > 0.0 && breakdown.isNotEmpty()) {
                var startAngle = -90f
                for (item in breakdown) {
                    val sweep = ((item.totalSar / totalSpentSar) * 360.0).toFloat()
                    if (sweep >= 1f) {
                        drawArc(
                            color = Color(item.category.colorHex),
                            startAngle = startAngle,
                            sweepAngle = (sweep - 1.5f).coerceAtLeast(1f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                        )
                    }
                    startAngle += sweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = s.totalSpent,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = Formatters.compactSar(totalSpentSar),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun PeriodCashflowChart(
    summaries: List<PeriodSummary>,
    selectedPeriod: CyclePeriod?,
    onSelectPeriod: (CyclePeriod) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val s = stringsFor(lang)
    if (summaries.isEmpty()) {
        Box(
            modifier = modifier.fillMaxWidth().height(140.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = s.noExpensesPeriod,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val maxVal = summaries.maxOf { maxOf(it.incomeSar, it.spentSar) }.coerceAtLeast(1000.0)
    val expenseColor = Color(SpendingCategory.FOOD.colorHex)
    val activeSummary = summaries.firstOrNull { it.period.id == selectedPeriod?.id } ?: summaries.lastOrNull()

    Column(modifier = modifier.fillMaxWidth()) {
        if (activeSummary != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = s.incomeLegend,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "\u200E${Formatters.compactSar(activeSummary.incomeSar)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SuccessGreen,
                            maxLines = 1
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = s.spendTransfersLegend,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "\u200E${Formatters.compactSar(activeSummary.spentSar)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = expenseColor,
                            maxLines = 1
                        )
                    }
                    if (activeSummary.transfersSar > 0.0) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (lang == AppLanguage.ARABIC) "تحويل للغير" else "Sent Transfers",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "\u200E${Formatters.compactSar(activeSummary.transfersSar)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = WarningAmber,
                                maxLines = 1
                            )
                        }
                    }
                }
                if (activeSummary.internalMovesSar > 0.0) {
                    Text(
                        text = if (lang == AppLanguage.ARABIC) {
                            "بين حساباتك (لا يُحسم): \u200E${Formatters.compactSar(activeSummary.internalMovesSar)}"
                        } else {
                            "Own-account moves (not deducted): \u200E${Formatters.compactSar(activeSummary.internalMovesSar)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth().height(146.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            for (item in summaries) {
                val isSelected = item.period.id == selectedPeriod?.id
                val incFrac = (item.incomeSar / maxVal).toFloat().coerceIn(0.03f, 1f)
                val expFrac = (item.spentSar / maxVal).toFloat().coerceIn(0.03f, 1f)

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .clickable { onSelectPeriod(item.period) }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.height(102.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Box(
                            modifier = Modifier
                                .width(14.dp)
                                .height((100f * incFrac).dp)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(SuccessGreen)
                        )
                        Box(
                            modifier = Modifier
                                .width(14.dp)
                                .height((100f * expFrac).dp)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(expenseColor)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = item.period.shortLabel(lang),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LegendDot(color = SuccessGreen, label = s.incomeLegend)
                LegendDot(color = expenseColor, label = s.spendTransfersLegend)
            }
            Text(
                text = s.tapPeriod,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun DailySpendChart(
    dailySpend: List<DailySpend>,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val s = stringsFor(lang)
    if (dailySpend.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth().height(84.dp), contentAlignment = Alignment.Center) {
            Text(
                s.noExpensesPeriod,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    val maxVal = dailySpend.maxOf { it.totalSar }.coerceAtLeast(100.0)
    val peak = dailySpend.maxBy { it.totalSar }
    val barColor = MaterialTheme.colorScheme.primary

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
            val slotW = size.width / dailySpend.size
            val barW = (slotW * 0.62f).coerceIn(6.dp.toPx(), 18.dp.toPx())
            dailySpend.forEachIndexed { idx, d ->
                val h = ((d.totalSar / maxVal).toFloat() * (size.height - 8.dp.toPx())).coerceAtLeast(4.dp.toPx())
                val x = idx * slotW + (slotW - barW) / 2f
                val y = size.height - h
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, y),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${s.peakDay}: ${peak.dateLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = Formatters.sar(peak.totalSar),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
fun TransactionRowCard(
    tx: BankTransaction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSalary: Boolean = false
) {
    val lang = LocalAppLanguage.current
    val s = stringsFor(lang)
    val isInternalOwn = BankSmsParser.isInternalOwnAccountTransfer(tx)
    val isIncomingNonIncome = BankSmsParser.isIncomingNonIncomeTransfer(tx)
    val amtColor = when {
        tx.type == TransactionType.INCOME -> SuccessGreen
        isInternalOwn || isIncomingNonIncome -> MaterialTheme.colorScheme.onSurfaceVariant
        tx.type == TransactionType.TRANSFER -> WarningAmber
        else -> MaterialTheme.colorScheme.onSurface
    }
    val sign = when {
        tx.type == TransactionType.INCOME -> "+"
        isInternalOwn || isIncomingNonIncome -> "⇄ "
        else -> "-"
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIconBadge(category = tx.category, size = 38.dp, iconSize = 19.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = tx.merchant,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isSalary) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = SuccessGreen.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = s.salaryBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = SuccessGreen,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    } else if (isInternalOwn) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (lang == AppLanguage.ARABIC) "بين حساباتك" else "Own",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    } else if (isIncomingNonIncome) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (lang == AppLanguage.ARABIC) "وارد" else "In",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = tx.category.label(lang),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(tx.category.colorHex),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = buildString {
                            append(tx.bank)
                            if (!tx.cardLast4.isNullOrBlank()) append(" ••${tx.cardLast4}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = Formatters.dateTime(tx.timestampMillis) +
                        if (tx.currency != "SAR") " · ${tx.currency} ${tx.originalAmount}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "\u200E$sign${Formatters.sar(tx.amountSar)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = amtColor,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionInspectorSheet(
    tx: BankTransaction,
    salaryPatterns: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (BankTransaction, Boolean, Boolean, Boolean) -> Unit,
    onDelete: (Long) -> Unit
) {
    val lang = LocalAppLanguage.current
    val s = stringsFor(lang)
    val initiallySalary = remember(tx.id, salaryPatterns) {
        BankSmsParser.matchesSalaryPattern(tx, salaryPatterns)
    }
    var merchant by remember(tx.id) { mutableStateOf(tx.merchant) }
    var amountText by remember(tx.id) { mutableStateOf(String.format(Locale.US, "%.2f", tx.amountSar)) }
    var category by remember(tx.id) { mutableStateOf(tx.category) }
    var type by remember(tx.id) { mutableStateOf(tx.type) }
    var note by remember(tx.id) { mutableStateOf(tx.note) }
    var markAsSalary by remember(tx.id, initiallySalary) { mutableStateOf(initiallySalary) }
    var saveRule by remember(tx.id) {
        mutableStateOf(!BankSmsParser.isGenericMerchantName(tx.merchant))
    }

    val previewTx = tx.copy(merchant = merchant.trim().ifEmpty { tx.merchant })
    val salarySigPreview = remember(merchant, tx.rawSms) { BankSmsParser.extractSalarySignature(previewTx) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.txDetailsTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        buildString {
                            append(tx.bank)
                            if (tx.sender.isNotBlank() && !tx.sender.equals(tx.bank, ignoreCase = true)) {
                                append(" (${tx.sender})")
                            }
                            tx.cardLast4?.let { append(" · ••••$it") }
                            append(" · ")
                            append(Formatters.dateTime(tx.timestampMillis))
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = s.cancelBtn)
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(
                        text = s.originalSmsLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = tx.rawSms,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, lineHeight = 18.sp)
                    )
                }
            }

            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text(s.merchantLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text(s.amountSarLabel) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Directly tappable colorful Category chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = s.categoryLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SpendingCategory.entries.forEach { cat ->
                        val selected = cat == category
                        val catColor = Color(cat.colorHex)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (selected) catColor else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    category = cat
                                    type = when (cat) {
                                        SpendingCategory.INCOME -> TransactionType.INCOME
                                        SpendingCategory.TRANSFERS -> TransactionType.TRANSFER
                                        else -> TransactionType.EXPENSE
                                    }
                                    if (cat != SpendingCategory.INCOME) {
                                        markAsSalary = false
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = categoryIcon(cat),
                                    contentDescription = null,
                                    tint = if (selected) Color.White else catColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = cat.label(lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TransactionType.entries.forEach { t ->
                    val selected = t == type
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable {
                            type = t
                            if (t == TransactionType.INCOME) category = SpendingCategory.INCOME
                            else if (t == TransactionType.TRANSFER) {
                                category = SpendingCategory.TRANSFERS
                                markAsSalary = false
                            } else {
                                markAsSalary = false
                            }
                        }
                    ) {
                        Text(
                            text = t.label(lang),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            // 1-Tap Auto-Recognize as My Monthly Salary toggle (ideal for Income/Transfer SMS)
            if (type == TransactionType.INCOME || type == TransactionType.TRANSFER || initiallySalary) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (markAsSalary) SuccessGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = !markAsSalary
                                markAsSalary = next
                                if (next) {
                                    type = TransactionType.INCOME
                                    category = SpendingCategory.INCOME
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = s.markAsMySalaryTitle,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = if (markAsSalary) SuccessGreen else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${s.markAsMySalarySub} («$salarySigPreview»)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = markAsSalary,
                            onCheckedChange = { checked ->
                                markAsSalary = checked
                                if (checked) {
                                    type = TransactionType.INCOME
                                    category = SpendingCategory.INCOME
                                }
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(s.noteLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { saveRule = !saveRule }
            ) {
                Checkbox(checked = saveRule, onCheckedChange = { saveRule = it })
                Text(
                    text = "${s.alwaysCategorizePrefix} \"${merchant.trim()}\" → ${category.label(lang)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // Generous non-squeezed action buttons for larger phone font scales
            Button(
                onClick = {
                    val parsedAmt = amountText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: tx.amountSar
                    onSave(
                        tx.copy(
                            merchant = merchant.trim().ifEmpty { tx.merchant },
                            amountSar = BankSmsParser.round2(parsedAmt),
                            category = category,
                            type = type,
                            note = note.trim()
                        ),
                        saveRule,
                        markAsSalary,
                        initiallySalary && !markAsSalary
                    )
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(s.saveBtn)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { onDelete(tx.id) },
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = DangerRed, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s.deleteBtn, color = DangerRed)
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text(s.cancelBtn)
                }
            }
        }
    }
}

@Composable
fun ManualSmsPasteDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val s = stringsFor(lang)
    var text by remember { mutableStateOf("") }
    val preview = remember(text) { BankSmsParser.parseBulkText(text) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.pasteDialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    s.pasteDialogSub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("شراء انترنت بـSR 120.00...") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = if (text.isBlank()) "—"
                    else if (lang == AppLanguage.ARABIC) "تم التعرف على ${preview.size} معاملة"
                    else "Detected ${preview.size} transaction(s)",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (preview.isNotEmpty()) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                enabled = preview.isNotEmpty(),
                onClick = { onImport(text) },
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text("${s.importBtn} (${preview.size})")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text(s.cancelBtn)
            }
        }
    )
}
