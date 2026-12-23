package com.masarif.tracker.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

enum class AppLanguage(val code: String, val label: String) {
    ENGLISH("en", "English"),
    ARABIC("ar", "العربية");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
    }
}

enum class TransactionType(val labelEn: String, val labelAr: String) {
    EXPENSE("Expense", "مصروف"),
    INCOME("Income", "دخل"),
    TRANSFER("Transfer", "تحويل");

    val label: String get() = labelEn
    fun label(lang: AppLanguage): String = if (lang == AppLanguage.ARABIC) labelAr else labelEn

    companion object {
        fun fromString(value: String): TransactionType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: EXPENSE
    }
}

enum class SpendingCategory(
    val id: String,
    val displayName: String,
    val displayNameAr: String,
    val colorHex: Long
) {
    FOOD("food", "Food & Coffee", "المطاعم والقهوة", 0xFFE05A47),
    GROCERIES("groceries", "Groceries", "التموينات", 0xFF0D9488),
    HOUSING("housing", "Rent & Housing", "الإيجار والسكن", 0xFF7C3AED),
    BILLS("bills", "Bills & Utilities", "الفواتير والخدمات", 0xFF2563EB),
    SHOPPING("shopping", "Shopping", "التسوق", 0xFFD97706),
    FUEL("fuel", "Fuel & Transport", "الوقود والمواصلات", 0xFF0284C7),
    ENTERTAINMENT("entertainment", "Entertainment & Travel", "الترفيه والسفر", 0xFFDB2777),
    SUBSCRIPTIONS("subscriptions", "Subscriptions", "الاشتراكات", 0xFF059669),
    HEALTH("health", "Health & Pharmacy", "الصحة والصيدليات", 0xFF16A34A),
    TRANSFERS("transfers", "Transfers", "التحويلات", 0xFFCA8A04),
    CASH("cash", "Cash & ATM", "السحب النقدي", 0xFF64748B),
    INCOME("income", "Income & Salary", "الدخل والراتب", 0xFF10B981),
    OTHER("other", "Other", "أخرى", 0xFF71717A);

    fun label(lang: AppLanguage): String = if (lang == AppLanguage.ARABIC) displayNameAr else displayName

    companion object {
        fun fromId(id: String): SpendingCategory {
            if (id.equals("coffee", ignoreCase = true)) return FOOD
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: OTHER
        }

        val budgetable: List<SpendingCategory>
            get() = entries.filter { it != INCOME && it != TRANSFERS }
    }
}

data class BankTransaction(
    val id: Long = 0L,
    val fingerprint: String,
    val smsId: Long? = null,
    val timestampMillis: Long,
    val amountSar: Double,
    val originalAmount: Double,
    val currency: String = "SAR",
    val type: TransactionType,
    val merchant: String,
    val category: SpendingCategory,
    val bank: String,
    val cardLast4: String? = null,
    val balanceSar: Double? = null,
    val rawSms: String,
    val sender: String = "",
    val note: String = "",
    val isManualCategory: Boolean = false
) {
    fun localDate(zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(timestampMillis).atZone(zoneId).toLocalDate()

    fun yearMonth(zoneId: ZoneId = ZoneId.systemDefault()): YearMonth =
        YearMonth.from(localDate(zoneId))
}

data class PaydayCycleConfig(
    val enabled: Boolean = false, // Optional: false = Calendar Month (1..end of month), true = Salary Cycle
    val startDay: Int = 27, // Fallback payday day 1..31 (e.g. 25, 26, 27, 28)
    val snapToSalaryWindow: Boolean = true, // Auto-anchor to actual salary deposit when no exact salary pattern is matched
    val salaryPatterns: List<String> = emptyList() // User-designated salary SMS patterns/employer names for automatic recognition
)

data class CyclePeriod(
    val id: String, // e.g. "2026-12"
    val startDate: LocalDate,
    val endDate: LocalDate, // inclusive
    val labelEn: String,
    val labelAr: String,
    val shortLabel: String,
    val shortLabelAr: String = shortLabel
) {
    fun contains(date: LocalDate): Boolean = !date.isBefore(startDate) && !date.isAfter(endDate)
    fun label(lang: AppLanguage): String = if (lang == AppLanguage.ARABIC) labelAr else labelEn
    fun shortLabel(lang: AppLanguage): String = if (lang == AppLanguage.ARABIC) shortLabelAr else shortLabel
}

data class AccountBalance(
    val key: String,
    val bank: String,
    val cardLast4: String?,
    val balanceSar: Double,
    val updatedAtMillis: Long
)

data class MerchantRule(
    val id: Long = 0L,
    val pattern: String,
    val category: SpendingCategory
)

data class CategoryBreakdown(
    val category: SpendingCategory,
    val totalSar: Double,
    val percentage: Double,
    val transactionCount: Int
)

data class MerchantSummary(
    val merchantKey: String,
    val displayName: String,
    val category: SpendingCategory,
    val totalSar: Double,
    val averageSar: Double,
    val count: Int
)

data class PeriodSummary(
    val period: CyclePeriod,
    val incomeSar: Double,
    val spentSar: Double,
    val transfersSar: Double, // External outgoing transfers to others ONLY
    val internalMovesSar: Double = 0.0 // Own-account internal moves (not a deduction)
) {
    val totalOutflowSar: Double get() = spentSar + transfersSar
    val netSavedSar: Double get() = incomeSar - spentSar
    val savingsRatePercent: Int?
        get() = if (incomeSar > 0.0) ((netSavedSar / incomeSar) * 100.0).toInt() else null
}

data class DailySpend(
    val dayOfMonth: Int,
    val dateLabel: String,
    val totalSar: Double,
    val count: Int
)

data class RecurringCharge(
    val merchantKey: String,
    val merchant: String,
    val category: SpendingCategory,
    val avgAmountSar: Double,
    val lastAmountSar: Double,
    val annualEstimateSar: Double,
    val occurrenceCount: Int,
    val distinctMonths: Int,
    val lastTimestampMillis: Long,
    val nextExpectedDateLabel: String
)

data class BudgetAlert(
    val id: String,
    val title: String,
    val spentSar: Double,
    val limitSar: Double,
    val percentUsed: Int,
    val isOverBudget: Boolean
)

data class SyncReport(
    val scannedMessages: Int,
    val importedCount: Int,
    val skippedDuplicates: Int,
    val ignoredNonBank: Int
)

data class SmsSender(
    val senderId: String,
    val recognizedBankName: String? = null,
    val isEnabled: Boolean = false,
    val messageCount: Int = 0,
    val samplePreview: String = "",
    val lastSeenMillis: Long = 0L
)
