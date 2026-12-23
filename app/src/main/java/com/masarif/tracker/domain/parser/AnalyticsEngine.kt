package com.masarif.tracker.domain.parser

import com.masarif.tracker.domain.model.AccountBalance
import com.masarif.tracker.domain.model.BankTransaction
import com.masarif.tracker.domain.model.BudgetAlert
import com.masarif.tracker.domain.model.CategoryBreakdown
import com.masarif.tracker.domain.model.CyclePeriod
import com.masarif.tracker.domain.model.DailySpend
import com.masarif.tracker.domain.model.MerchantSummary
import com.masarif.tracker.domain.model.PaydayCycleConfig
import com.masarif.tracker.domain.model.PeriodSummary
import com.masarif.tracker.domain.model.RecurringCharge
import com.masarif.tracker.domain.model.SpendingCategory
import com.masarif.tracker.domain.model.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Pure Kotlin analytics & salary-cycle engine powering all dashboard charts,
 * payday cycle period slicing (fixed day 1..31 or auto-snapped to 25th–30th salary deposits),
 * latest account balances, merchant leaderboards, recurring detection, and budget alerts.
 */
object AnalyticsEngine {

    private val nonSubscriptionCategories = setOf(
        SpendingCategory.GROCERIES,
        SpendingCategory.FOOD,
        SpendingCategory.FUEL,
        SpendingCategory.SHOPPING,
        SpendingCategory.ENTERTAINMENT,
        SpendingCategory.HEALTH,
        SpendingCategory.CASH
    )

    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    private val monthEnFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)
    private val shortMonthEnFmt = DateTimeFormatter.ofPattern("MMM", Locale.US)
    private val dayMonEnFmt = DateTimeFormatter.ofPattern("d MMM", Locale.US)

    private val arabicMonths = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    private fun monthAr(ym: YearMonth): String = "${arabicMonths[ym.monthValue - 1]} ${ym.year}"
    private fun dayMonAr(date: LocalDate): String = "${date.dayOfMonth} ${arabicMonths[date.monthValue - 1]}"

    /**
     * Builds ordered CyclePeriods (newest first) covering all transactions, supporting:
     * 1. Calendar Months (1st → last day of month) when Salary Cycle is disabled (default / optional)
     * 2. Exact User-Designated Salary SMS Anchoring: when enabled and salaryPatterns are set,
     *    each cycle starts on the exact day a matching Salary SMS arrived (works for any payday 1..31!)
     * 3. Fallback Custom Payday Cycles (startDay 1..31 + optional Auto-Snap to salary window)
     */
    fun buildCyclePeriods(
        allTransactions: List<BankTransaction>,
        config: PaydayCycleConfig,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<CyclePeriod> {
        if (allTransactions.isEmpty()) return emptyList()

        // Optional Salary Cycle OFF -> standard Calendar Month (ideal for business owners/freelancers)
        if (!config.enabled || (config.salaryPatterns.isEmpty() && config.startDay <= 1)) {
            return allTransactions
                .map { it.yearMonth(zoneId) }
                .distinct()
                .sortedDescending()
                .map { ym ->
                    CyclePeriod(
                        id = ym.toString(),
                        startDate = ym.atDay(1),
                        endDate = ym.atEndOfMonth(),
                        labelEn = ym.format(monthEnFmt),
                        labelAr = monthAr(ym),
                        shortLabel = ym.format(shortMonthEnFmt),
                        shortLabelAr = arabicMonths[ym.monthValue - 1]
                    )
                }
        }

        val dates = allTransactions.map { it.localDate(zoneId) }
        val minDate = dates.min()
        val maxDate = dates.max()

        // Priority 1: Exact user-designated Salary SMS dates (works on ANY payday 1..31!)
        if (config.salaryPatterns.isNotEmpty()) {
            val matchedSalaryDates = allTransactions
                .filter { BankSmsParser.matchesSalaryPattern(it, config.salaryPatterns) }
                .map { it.localDate(zoneId) }
                .distinct()
                .sorted()

            if (matchedSalaryDates.isNotEmpty()) {
                // Cluster split-salary/allowance deposits within 12 days into a single cycle anchor (earliest date)
                val exactAnchors = mutableListOf<LocalDate>()
                for (d in matchedSalaryDates) {
                    if (exactAnchors.isEmpty() || java.time.temporal.ChronoUnit.DAYS.between(exactAnchors.last(), d) > 12) {
                        exactAnchors.add(d)
                    }
                }

                val fallbackDay = config.startDay.coerceIn(1, 31)
                val timeline = mutableListOf<LocalDate>()

                // Fill backward before earliest known salary so older transactions still fall into a cycle
                var first = exactAnchors.first()
                var guard = 0
                while (first.isAfter(minDate) && guard < 120) {
                    guard++
                    var prevYm = YearMonth.from(first).minusMonths(1)
                    var prevDate = prevYm.atDay(fallbackDay.coerceIn(1, prevYm.lengthOfMonth()))
                    if (java.time.temporal.ChronoUnit.DAYS.between(prevDate, first) < 15) {
                        prevYm = prevYm.minusMonths(1)
                        prevDate = prevYm.atDay(fallbackDay.coerceIn(1, prevYm.lengthOfMonth()))
                    }
                    timeline.add(0, prevDate)
                    first = prevDate
                }

                // Add exact salary anchors and fill any large multi-month gaps (> 45 days)
                for (anchor in exactAnchors) {
                    if (timeline.isNotEmpty()) {
                        var cursor = timeline.last()
                        var gapGuard = 0
                        while (java.time.temporal.ChronoUnit.DAYS.between(cursor, anchor) > 45 && gapGuard < 60) {
                            gapGuard++
                            val nextYm = YearMonth.from(cursor).plusMonths(1)
                            val candidate = nextYm.atDay(fallbackDay.coerceIn(1, nextYm.lengthOfMonth()))
                            if (java.time.temporal.ChronoUnit.DAYS.between(candidate, anchor) < 15) break
                            timeline.add(candidate)
                            cursor = candidate
                        }
                    }
                    timeline.add(anchor)
                }

                // Fill forward past maxDate so the newest cycle has a proper endDate
                var last = timeline.last()
                var fwdGuard = 0
                while (!last.isAfter(maxDate) && fwdGuard < 120) {
                    fwdGuard++
                    val sameYm = YearMonth.from(last)
                    val sameMonthCandidate = sameYm.atDay(fallbackDay.coerceIn(1, sameYm.lengthOfMonth()))
                    val nextDate = if (java.time.temporal.ChronoUnit.DAYS.between(last, sameMonthCandidate) >= 20) {
                        sameMonthCandidate
                    } else {
                        val nextYm = sameYm.plusMonths(1)
                        val c = nextYm.atDay(fallbackDay.coerceIn(1, nextYm.lengthOfMonth()))
                        if (java.time.temporal.ChronoUnit.DAYS.between(last, c) < 15) {
                            val next2 = nextYm.plusMonths(1)
                            next2.atDay(fallbackDay.coerceIn(1, next2.lengthOfMonth()))
                        } else {
                            c
                        }
                    }
                    timeline.add(nextDate)
                    last = nextDate
                }

                val periods = mutableListOf<CyclePeriod>()
                for (i in 0 until timeline.size - 1) {
                    val start = timeline[i]
                    val end = timeline[i + 1].minusDays(1)
                    if (end.isBefore(start)) continue
                    val hasTx = dates.any { !it.isBefore(start) && !it.isAfter(end) }
                    if (!hasTx) continue

                    val labelYm = if (start.dayOfMonth >= 20) YearMonth.from(start).plusMonths(1) else YearMonth.from(start)
                    periods.add(
                        CyclePeriod(
                            id = "sal_${start}",
                            startDate = start,
                            endDate = end,
                            labelEn = "${start.format(dayMonEnFmt)} – ${end.format(dayMonEnFmt)}",
                            labelAr = "${dayMonAr(start)} – ${dayMonAr(end)}",
                            shortLabel = labelYm.format(shortMonthEnFmt),
                            shortLabelAr = arabicMonths[labelYm.monthValue - 1]
                        )
                    )
                }
                return periods.sortedByDescending { it.startDate }
            }
        }

        // Priority 2: Fallback fixed startDay (1..31) + optional auto-snap to salary window
        val firstAnchorYm = YearMonth.from(minDate).minusMonths(1)
        val lastAnchorYm = YearMonth.from(maxDate).plusMonths(1)

        val salaryAnchorByMonth: Map<YearMonth, LocalDate> = if (config.snapToSalaryWindow) {
            allTransactions
                .filter { tx ->
                    if (tx.type != TransactionType.INCOME || tx.amountSar < 3_000.0) return@filter false
                    val d = tx.localDate(zoneId)
                    if (config.startDay >= 24) {
                        d.dayOfMonth in 24..31
                    } else {
                        val low = (config.startDay - 3).coerceAtLeast(1)
                        val high = (config.startDay + 3).coerceAtMost(31)
                        d.dayOfMonth in low..high
                    }
                }
                .groupBy { it.yearMonth(zoneId) }
                .mapValues { (_, list) ->
                    list.maxBy { it.amountSar }.localDate(zoneId)
                }
        } else {
            emptyMap()
        }

        val anchors = mutableListOf<Pair<YearMonth, LocalDate>>()
        var cur = firstAnchorYm
        while (!cur.isAfter(lastAnchorYm)) {
            val defaultDay = config.startDay.coerceIn(1, cur.lengthOfMonth())
            val anchorDate = salaryAnchorByMonth[cur] ?: cur.atDay(defaultDay)
            anchors.add(cur to anchorDate)
            cur = cur.plusMonths(1)
        }

        val periods = mutableListOf<CyclePeriod>()
        for (i in 0 until anchors.size - 1) {
            val (anchorYm, start) = anchors[i]
            val nextStart = anchors[i + 1].second
            val end = nextStart.minusDays(1)
            if (end.isBefore(start)) continue
            val hasTx = dates.any { !it.isBefore(start) && !it.isAfter(end) }
            if (!hasTx) continue

            val cycleNameYm = if (start.dayOfMonth >= 20) anchorYm.plusMonths(1) else anchorYm
            periods.add(
                CyclePeriod(
                    id = "pay_${start}",
                    startDate = start,
                    endDate = end,
                    labelEn = "${start.format(dayMonEnFmt)} – ${end.format(dayMonEnFmt)}",
                    labelAr = "${dayMonAr(start)} – ${dayMonAr(end)}",
                    shortLabel = cycleNameYm.format(shortMonthEnFmt),
                    shortLabelAr = arabicMonths[cycleNameYm.monthValue - 1]
                )
            )
        }

        return periods.sortedByDescending { it.startDate }
    }

    fun computePeriodSummaries(
        allTransactions: List<BankTransaction>,
        periods: List<CyclePeriod>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<PeriodSummary> {
        return periods.sortedBy { it.startDate }.map { period ->
            val items = allTransactions.filter { period.contains(it.localDate(zoneId)) }
            PeriodSummary(
                period = period,
                incomeSar = BankSmsParser.round2(items.filter { it.type == TransactionType.INCOME }.sumOf { it.amountSar }),
                spentSar = BankSmsParser.round2(items.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountSar }),
                transfersSar = BankSmsParser.round2(items.filter { BankSmsParser.isExternalOutgoingTransfer(it) }.sumOf { it.amountSar }),
                internalMovesSar = BankSmsParser.round2(items.filter { BankSmsParser.isInternalOwnAccountTransfer(it) }.sumOf { it.amountSar })
            )
        }
    }

    fun computeLatestBalances(allTransactions: List<BankTransaction>): List<AccountBalance> {
        return allTransactions
            .filter { it.balanceSar != null }
            .groupBy { "${it.bank.lowercase()}|${it.cardLast4.orEmpty()}" }
            .map { (key, list) ->
                val latest = list.maxBy { it.timestampMillis }
                AccountBalance(
                    key = key,
                    bank = latest.bank,
                    cardLast4 = latest.cardLast4,
                    balanceSar = latest.balanceSar!!,
                    updatedAtMillis = latest.timestampMillis
                )
            }
            .sortedByDescending { it.updatedAtMillis }
    }

    fun computeCategoryBreakdown(transactions: List<BankTransaction>): List<CategoryBreakdown> {
        val expenses = transactions.filter { it.type == TransactionType.EXPENSE }
        val totalSpent = expenses.sumOf { it.amountSar }
        if (totalSpent <= 0.0) return emptyList()

        return expenses
            .groupBy { it.category }
            .map { (cat, list) ->
                val sum = BankSmsParser.round2(list.sumOf { it.amountSar })
                CategoryBreakdown(
                    category = cat,
                    totalSar = sum,
                    percentage = (sum / totalSpent) * 100.0,
                    transactionCount = list.size
                )
            }
            .sortedByDescending { it.totalSar }
    }

    fun computeTopMerchants(transactions: List<BankTransaction>): List<MerchantSummary> {
        val expenses = transactions.filter { it.type == TransactionType.EXPENSE }
        return expenses
            .groupBy { BankSmsParser.normalizeMerchantKey(it.merchant) }
            .filterKeys { it.isNotBlank() && it != "unknown merchant" }
            .map { (key, items) ->
                val latest = items.maxBy { it.timestampMillis }
                val total = BankSmsParser.round2(items.sumOf { it.amountSar })
                MerchantSummary(
                    merchantKey = key,
                    displayName = latest.merchant,
                    category = latest.category,
                    totalSar = total,
                    averageSar = BankSmsParser.round2(total / items.size),
                    count = items.size
                )
            }
            .sortedByDescending { it.totalSar }
    }

    fun computeDailySpend(
        transactions: List<BankTransaction>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<DailySpend> {
        val expenses = transactions.filter { it.type == TransactionType.EXPENSE }
        return expenses
            .groupBy { Instant.ofEpochMilli(it.timestampMillis).atZone(zoneId).toLocalDate() }
            .map { (date, list) ->
                DailySpend(
                    dayOfMonth = date.dayOfMonth,
                    dateLabel = date.format(dateFormatter),
                    totalSar = BankSmsParser.round2(list.sumOf { it.amountSar }),
                    count = list.size
                )
            }
            .sortedBy { it.dateLabel }
            .takeLast(21)
    }

    fun detectRecurringCharges(
        allTransactions: List<BankTransaction>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<RecurringCharge> {
        val expenses = allTransactions.filter { it.type == TransactionType.EXPENSE }
        val grouped = expenses.groupBy { BankSmsParser.normalizeMerchantKey(it.merchant) }
        val result = mutableListOf<RecurringCharge>()

        for ((key, items) in grouped) {
            if (key.isBlank() || key == "unknown merchant") continue
            val sorted = items.sortedBy { it.timestampMillis }
            val distinctMonths = sorted.map { it.yearMonth(zoneId) }.toSet().size
            val avg = sorted.map { it.amountSar }.average()
            val maxDev = sorted.maxOf { abs(it.amountSar - avg) }
            val isFixedAmount = avg > 0.0 && (maxDev / avg) <= 0.05
            val isConsistentAmount = avg > 0.0 && (maxDev / avg) <= 0.25

            val latest = sorted.last()
            val isKnownSub = latest.category == SpendingCategory.SUBSCRIPTIONS ||
                BankSmsParser.knownSubscriptionKeywords.any { key.contains(it) }
            val isRecurringBillOrHousing =
                (latest.category == SpendingCategory.BILLS || latest.category == SpendingCategory.HOUSING) &&
                    distinctMonths >= 2
            val isOtherRecurring = latest.category !in nonSubscriptionCategories &&
                distinctMonths >= 2 && isConsistentAmount
            val isStrictFixedPlan = distinctMonths >= 3 && isFixedAmount

            if (isKnownSub || isRecurringBillOrHousing || isOtherRecurring || isStrictFixedPlan) {
                val nextDate = Instant.ofEpochMilli(latest.timestampMillis)
                    .atZone(zoneId)
                    .toLocalDate()
                    .plusMonths(1)
                    .format(dateFormatter)

                result.add(
                    RecurringCharge(
                        merchantKey = key,
                        merchant = latest.merchant,
                        category = latest.category,
                        avgAmountSar = BankSmsParser.round2(avg),
                        lastAmountSar = latest.amountSar,
                        annualEstimateSar = BankSmsParser.round2(avg * 12.0),
                        occurrenceCount = sorted.size,
                        distinctMonths = distinctMonths,
                        lastTimestampMillis = latest.timestampMillis,
                        nextExpectedDateLabel = nextDate
                    )
                )
            }
        }
        return result.sortedByDescending { it.avgAmountSar }
    }

    fun computeBudgetAlerts(
        periodTransactions: List<BankTransaction>,
        budgets: Map<String, Double>
    ): List<BudgetAlert> {
        val expenses = periodTransactions.filter { it.type == TransactionType.EXPENSE }
        val totalSpent = BankSmsParser.round2(expenses.sumOf { it.amountSar })
        val byCat = expenses.groupBy { it.category.id }
            .mapValues { (_, list) -> BankSmsParser.round2(list.sumOf { it.amountSar }) }

        val alerts = mutableListOf<BudgetAlert>()
        val overallLimit = budgets["overall"] ?: 0.0
        if (overallLimit > 0.0) {
            val pct = ((totalSpent / overallLimit) * 100.0).toInt()
            if (pct >= 80) {
                alerts.add(
                    BudgetAlert(
                        id = "overall",
                        title = "Overall Spending Cap",
                        spentSar = totalSpent,
                        limitSar = overallLimit,
                        percentUsed = pct,
                        isOverBudget = pct >= 100
                    )
                )
            }
        }

        for ((catId, limit) in budgets) {
            if (catId == "overall" || limit <= 0.0) continue
            val spent = byCat[catId] ?: 0.0
            val pct = ((spent / limit) * 100.0).toInt()
            if (pct >= 80) {
                alerts.add(
                    BudgetAlert(
                        id = catId,
                        title = SpendingCategory.fromId(catId).displayName,
                        spentSar = spent,
                        limitSar = limit,
                        percentUsed = pct,
                        isOverBudget = pct >= 100
                    )
                )
            }
        }

        return alerts.sortedByDescending { it.percentUsed }
    }
}
