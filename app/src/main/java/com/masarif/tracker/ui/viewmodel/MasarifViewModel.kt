package com.masarif.tracker.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.masarif.tracker.data.repository.MasarifRepository
import com.masarif.tracker.domain.model.AccountBalance
import com.masarif.tracker.domain.model.AppLanguage
import com.masarif.tracker.domain.model.BankTransaction
import com.masarif.tracker.domain.model.BudgetAlert
import com.masarif.tracker.domain.model.CategoryBreakdown
import com.masarif.tracker.domain.model.CyclePeriod
import com.masarif.tracker.domain.model.DailySpend
import com.masarif.tracker.domain.model.MerchantRule
import com.masarif.tracker.domain.model.MerchantSummary
import com.masarif.tracker.domain.model.PaydayCycleConfig
import com.masarif.tracker.domain.model.PeriodSummary
import com.masarif.tracker.domain.model.RecurringCharge
import com.masarif.tracker.domain.model.SmsSender
import com.masarif.tracker.domain.model.SpendingCategory
import com.masarif.tracker.domain.model.TransactionType
import com.masarif.tracker.domain.parser.AnalyticsEngine
import com.masarif.tracker.domain.parser.BankSmsParser
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TransactionFilters(
    val searchQuery: String = "",
    val category: SpendingCategory? = null,
    val type: TransactionType? = null,
    val bank: String? = null
)

data class UncategorizedMerchantGroup(
    val merchantKey: String,
    val displayName: String,
    val totalSar: Double,
    val count: Int,
    val sampleSms: String
)

data class IncomingSourceCandidate(
    val key: String,
    val displayName: String,
    val signature: String,
    val totalSar: Double,
    val count: Int,
    val latestDayOfMonth: Int,
    val sampleSms: String,
    val currentType: TransactionType,
    val isSalary: Boolean,
    val isIncomeRule: Boolean
)

data class MasarifUiState(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val paydayConfig: PaydayCycleConfig = PaydayCycleConfig(),
    val hasSmsPermission: Boolean = false,
    val isSyncing: Boolean = false,
    val selectedPeriod: CyclePeriod? = null, // null = All Periods
    val availablePeriods: List<CyclePeriod> = emptyList(),
    val allTransactions: List<BankTransaction> = emptyList(),
    val scopedTransactions: List<BankTransaction> = emptyList(),
    val filteredTransactions: List<BankTransaction> = emptyList(),
    val availableBanks: List<String> = emptyList(),
    val filters: TransactionFilters = TransactionFilters(),
    val totalSpentSar: Double = 0.0,
    val totalIncomeSar: Double = 0.0,
    val totalTransfersSar: Double = 0.0, // Real outgoing transfers sent to others
    val totalInternalMovesSar: Double = 0.0, // Internal moves between user's own accounts (never deducted)
    val netCashflowSar: Double = 0.0,
    val savingsRatePercent: Int? = null,
    val spendDeltaPercent: Int? = null,
    val expenseCount: Int = 0,
    val categoryBreakdown: List<CategoryBreakdown> = emptyList(),
    val topMerchants: List<MerchantSummary> = emptyList(),
    val periodSummaries: List<PeriodSummary> = emptyList(),
    val dailySpend: List<DailySpend> = emptyList(),
    val recurringCharges: List<RecurringCharge> = emptyList(),
    val accountBalances: List<AccountBalance> = emptyList(),
    val budgets: Map<String, Double> = emptyMap(),
    val budgetAlerts: List<BudgetAlert> = emptyList(),
    val merchantRules: List<MerchantRule> = emptyList(),
    val smsSenders: List<SmsSender> = emptyList(),
    val uncategorizedMerchants: List<UncategorizedMerchantGroup> = emptyList(),
    val incomingSourceCandidates: List<IncomingSourceCandidate> = emptyList(),
    val recognizedSalaryCount: Int = 0,
    val tutorialSeen: Boolean = false
)

class MasarifViewModel(
    private val repository: MasarifRepository
) : ViewModel() {

    private val _hasSmsPermission = MutableStateFlow(repository.hasReadSmsPermission())
    private val _isSyncing = MutableStateFlow(false)
    private val _selectedPeriodId = MutableStateFlow<String?>(null)
    private val _userChoseAllPeriods = MutableStateFlow(false)
    private val _filters = MutableStateFlow(TransactionFilters())

    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    sealed class UiEvent {
        data class Message(val text: String) : UiEvent()
        data class ShareCsv(val uri: Uri) : UiEvent()
        data class ShareBackup(val uri: Uri) : UiEvent()
    }

    init {
        viewModelScope.launch {
            repository.ensureDefaultBudgets()
            repository.recategorizeOnRulesetUpgrade()
            if (repository.hasReadSmsPermission()) {
                syncSmsInbox(silentIfEmpty = true)
            }
        }
    }

    private data class CoreInputs(
        val txs: List<BankTransaction>,
        val budgets: Map<String, Double>,
        val rules: List<MerchantRule>,
        val senders: List<SmsSender>
    )

    private data class ControlInputs(
        val hasPerm: Boolean,
        val isSyncing: Boolean,
        val selectedPeriodId: String?,
        val choseAll: Boolean,
        val filters: TransactionFilters
    )

    private data class PrefInputs(
        val language: AppLanguage,
        val paydayConfig: PaydayCycleConfig,
        val tutorialSeen: Boolean
    )

    val uiState: StateFlow<MasarifUiState> = combine(
        combine(repository.transactions, repository.budgets, repository.merchantRules, repository.smsSenders, ::CoreInputs),
        combine(_hasSmsPermission, _isSyncing, _selectedPeriodId, _userChoseAllPeriods, _filters, ::ControlInputs),
        combine(repository.language, repository.paydayConfig, repository.tutorialSeen, ::PrefInputs)
    ) { core, ctrl, pref ->
        val periods = AnalyticsEngine.buildCyclePeriods(core.txs, pref.paydayConfig)
        val activePeriod: CyclePeriod? = when {
            ctrl.choseAll -> null
            ctrl.selectedPeriodId != null -> periods.firstOrNull { it.id == ctrl.selectedPeriodId } ?: periods.firstOrNull()
            else -> periods.firstOrNull()
        }

        val scoped = if (activePeriod == null) {
            core.txs
        } else {
            core.txs.filter { activePeriod.contains(it.localDate()) }
        }

        val q = ctrl.filters.searchQuery.trim().lowercase()
        val filtered = scoped.filter { tx ->
            (ctrl.filters.category == null || tx.category == ctrl.filters.category) &&
                (ctrl.filters.type == null || tx.type == ctrl.filters.type) &&
                (ctrl.filters.bank == null || tx.bank == ctrl.filters.bank) &&
                (q.isEmpty() ||
                    tx.merchant.lowercase().contains(q) ||
                    tx.bank.lowercase().contains(q) ||
                    tx.rawSms.lowercase().contains(q) ||
                    tx.note.lowercase().contains(q) ||
                    tx.category.displayName.lowercase().contains(q) ||
                    tx.category.displayNameAr.contains(q) ||
                    (tx.cardLast4?.contains(q) == true))
        }

        val spent = BankSmsParser.round2(scoped.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountSar })
        val income = BankSmsParser.round2(scoped.filter { it.type == TransactionType.INCOME }.sumOf { it.amountSar })
        val transfers = BankSmsParser.round2(scoped.filter { BankSmsParser.isExternalOutgoingTransfer(it) }.sumOf { it.amountSar })
        val internalMoves = BankSmsParser.round2(scoped.filter { BankSmsParser.isInternalOwnAccountTransfer(it) }.sumOf { it.amountSar })
        val net = BankSmsParser.round2(income - spent)
        val savingsRate = if (income > 0.0) ((net / income) * 100.0).toInt() else null

        val prevDelta = activePeriod?.let { active ->
            val idx = periods.indexOfFirst { it.id == active.id }
            val prevPeriod = if (idx >= 0 && idx + 1 < periods.size) periods[idx + 1] else null
            prevPeriod?.let { prev ->
                val prevSpent = core.txs
                    .filter { prev.contains(it.localDate()) && it.type == TransactionType.EXPENSE }
                    .sumOf { it.amountSar }
                if (prevSpent > 0.0) (((spent - prevSpent) / prevSpent) * 100.0).toInt() else null
            }
        }

        val alerts = if (activePeriod != null) {
            AnalyticsEngine.computeBudgetAlerts(scoped, core.budgets)
        } else {
            emptyList()
        }

        val otherGroups = scoped
            .filter { it.type == TransactionType.EXPENSE && it.category == SpendingCategory.OTHER }
            .groupBy { BankSmsParser.normalizeMerchantKey(it.merchant).ifEmpty { it.merchant.lowercase() } }
            .map { (key, list) ->
                val latest = list.maxBy { it.timestampMillis }
                UncategorizedMerchantGroup(
                    merchantKey = key,
                    displayName = latest.merchant,
                    totalSar = BankSmsParser.round2(list.sumOf { it.amountSar }),
                    count = list.size,
                    sampleSms = latest.rawSms.replace(Regex("\\s+"), " ").trim().take(120)
                )
            }
            .sortedByDescending { it.totalSar }

        val salaryPatterns = pref.paydayConfig.salaryPatterns
        val incomeRulePatternsLower = core.rules
            .filter { it.category == SpendingCategory.INCOME }
            .map { BankSmsParser.normalizeForMatching(it.pattern).trim().lowercase() }
            .toSet()

        val recognizedSalaryCount = core.txs.count { BankSmsParser.matchesSalaryPattern(it, salaryPatterns) }

        val incomingCandidates = core.txs
            .filter { it.type == TransactionType.INCOME || it.type == TransactionType.TRANSFER }
            .groupBy { tx ->
                val sig = BankSmsParser.extractSalarySignature(tx)
                BankSmsParser.normalizeForMatching(sig).trim().lowercase()
                    .ifEmpty { tx.merchant.trim().lowercase() }
            }
            .map { (key, list) ->
                val latest = list.maxBy { it.timestampMillis }
                val sig = BankSmsParser.extractSalarySignature(latest)
                val isSal = list.any { BankSmsParser.matchesSalaryPattern(it, salaryPatterns) }
                val isIncRule = key in incomeRulePatternsLower ||
                    incomeRulePatternsLower.any { pat -> pat.isNotEmpty() && key.contains(pat) }
                IncomingSourceCandidate(
                    key = key,
                    displayName = latest.merchant,
                    signature = sig,
                    totalSar = BankSmsParser.round2(list.sumOf { it.amountSar }),
                    count = list.size,
                    latestDayOfMonth = latest.localDate().dayOfMonth,
                    sampleSms = latest.rawSms.replace(Regex("\\s+"), " ").trim().take(120),
                    currentType = latest.type,
                    isSalary = isSal,
                    isIncomeRule = isIncRule
                )
            }
            .sortedWith(
                compareByDescending<IncomingSourceCandidate> { it.isSalary }
                    .thenByDescending { it.currentType == TransactionType.INCOME }
                    .thenByDescending { it.totalSar }
            )
            .take(40)

        MasarifUiState(
            language = pref.language,
            paydayConfig = pref.paydayConfig,
            hasSmsPermission = ctrl.hasPerm,
            isSyncing = ctrl.isSyncing,
            selectedPeriod = activePeriod,
            availablePeriods = periods,
            allTransactions = core.txs,
            scopedTransactions = scoped,
            filteredTransactions = filtered,
            availableBanks = core.txs.map { it.bank }.distinct().sorted(),
            filters = ctrl.filters,
            totalSpentSar = spent,
            totalIncomeSar = income,
            totalTransfersSar = transfers,
            totalInternalMovesSar = internalMoves,
            netCashflowSar = net,
            savingsRatePercent = savingsRate,
            spendDeltaPercent = prevDelta,
            expenseCount = scoped.count { it.type == TransactionType.EXPENSE },
            categoryBreakdown = AnalyticsEngine.computeCategoryBreakdown(scoped),
            topMerchants = AnalyticsEngine.computeTopMerchants(scoped),
            periodSummaries = AnalyticsEngine.computePeriodSummaries(core.txs, periods.take(6)),
            dailySpend = AnalyticsEngine.computeDailySpend(scoped),
            recurringCharges = AnalyticsEngine.detectRecurringCharges(core.txs),
            accountBalances = AnalyticsEngine.computeLatestBalances(core.txs),
            budgets = core.budgets,
            budgetAlerts = alerts,
            merchantRules = core.rules,
            smsSenders = core.senders,
            uncategorizedMerchants = otherGroups,
            incomingSourceCandidates = incomingCandidates,
            recognizedSalaryCount = recognizedSalaryCount,
            tutorialSeen = pref.tutorialSeen
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MasarifUiState(
            language = repository.language.value,
            paydayConfig = repository.paydayConfig.value,
            hasSmsPermission = repository.hasReadSmsPermission(),
            tutorialSeen = repository.tutorialSeen.value
        )
    )

    fun markTutorialSeen() {
        repository.markTutorialSeen()
    }

    fun setLanguage(lang: AppLanguage) {
        repository.setLanguage(lang)
    }

    fun updatePaydayConfig(config: PaydayCycleConfig) {
        repository.updatePaydayConfig(config)
        _selectedPeriodId.value = null
        _userChoseAllPeriods.value = false
    }

    fun refreshPermissionState(autoSyncIfGranted: Boolean = false) {
        val granted = repository.hasReadSmsPermission()
        _hasSmsPermission.value = granted
        if (granted && autoSyncIfGranted) {
            syncSmsInbox(silentIfEmpty = false)
        }
    }

    fun syncSmsInbox(silentIfEmpty: Boolean = false) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val report = repository.syncFromSmsInbox()
                if (!silentIfEmpty || report.importedCount > 0) {
                    val isAr = repository.language.value == AppLanguage.ARABIC
                    val msg = when {
                        report.importedCount > 0 ->
                            if (isAr) "تمت مزامنة ${report.importedCount} رسالة بنكية جديدة"
                            else "Synced ${report.importedCount} new bank SMS (scanned ${report.scannedMessages})"
                        report.scannedMessages == 0 ->
                            if (isAr) "لم يتم العثور على رسائل بنكية" else "No SMS messages found in inbox"
                        else ->
                            if (isAr) "كل الرسائل محدثة (${report.scannedMessages} رسالة)"
                            else "Up to date — scanned ${report.scannedMessages} SMS"
                    }
                    _events.emit(UiEvent.Message(msg))
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun refreshSmsSenders() {
        viewModelScope.launch {
            if (!repository.hasReadSmsPermission()) return@launch
            _isSyncing.value = true
            try {
                val list = repository.refreshDiscoveredSenders()
                val isAr = repository.language.value == AppLanguage.ARABIC
                _events.emit(
                    UiEvent.Message(
                        if (isAr) "تم العثور على ${list.size} مصدر رسائل" else "Found ${list.size} SMS provider(s)"
                    )
                )
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun applySelectedSenders(enabledSenderIds: Set<String>) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val report = repository.applySelectedSenders(enabledSenderIds)
                val isAr = repository.language.value == AppLanguage.ARABIC
                _events.emit(
                    UiEvent.Message(
                        if (isAr) "تم تفعيل ${enabledSenderIds.size} مصدر · ${report.importedCount} جديد"
                        else "Using ${enabledSenderIds.size} provider(s) · ${report.importedCount} new synced"
                    )
                )
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun addCustomSender(senderId: String) {
        viewModelScope.launch {
            if (repository.addCustomSender(senderId)) {
                _events.emit(UiEvent.Message("Added \"${senderId.trim()}\""))
            }
        }
    }

    fun selectPeriod(period: CyclePeriod?) {
        _userChoseAllPeriods.value = (period == null)
        _selectedPeriodId.value = period?.id
    }

    fun updateSearch(query: String) {
        _filters.value = _filters.value.copy(searchQuery = query)
    }

    fun filterByCategory(category: SpendingCategory?) {
        _filters.value = _filters.value.copy(category = category)
    }

    fun filterByType(type: TransactionType?) {
        _filters.value = _filters.value.copy(type = type)
    }

    fun filterByBank(bank: String?) {
        _filters.value = _filters.value.copy(bank = bank)
    }

    fun clearFilters() {
        _filters.value = TransactionFilters()
    }

    fun importPastedSms(rawText: String) {
        viewModelScope.launch {
            val report = repository.importPastedSms(rawText)
            val msg = if (report.importedCount > 0) {
                "Imported ${report.importedCount} bank SMS" +
                    if (report.skippedDuplicates > 0) " (${report.skippedDuplicates} duplicates skipped)" else ""
            } else {
                "No new bank transactions found in pasted text"
            }
            _events.emit(UiEvent.Message(msg))
        }
    }

    fun loadSampleData() {
        viewModelScope.launch {
            val count = repository.loadSampleDemoData()
            _userChoseAllPeriods.value = false
            _selectedPeriodId.value = null
            _events.emit(UiEvent.Message("Loaded $count sample Saudi bank SMS"))
        }
    }

    fun clearAllTransactions() {
        viewModelScope.launch {
            repository.clearAllTransactions()
            _events.emit(UiEvent.Message("Cleared all stored transactions"))
        }
    }

    fun updateTransaction(
        tx: BankTransaction,
        saveAsMerchantRule: Boolean,
        markAsSalary: Boolean = false,
        removeFromSalary: Boolean = false
    ) {
        viewModelScope.launch {
            val isAr = repository.language.value == AppLanguage.ARABIC
            val finalTx = if (markAsSalary) {
                tx.copy(
                    type = TransactionType.INCOME,
                    category = SpendingCategory.INCOME,
                    isManualCategory = true
                )
            } else {
                tx.copy(isManualCategory = true)
            }
            repository.updateTransaction(finalTx)

            if (markAsSalary) {
                val sig = BankSmsParser.extractSalarySignature(finalTx)
                val updated = repository.addSalaryPatternAndApply(sig, finalTx.localDate().dayOfMonth)
                _selectedPeriodId.value = null
                _userChoseAllPeriods.value = false
                _events.emit(
                    UiEvent.Message(
                        if (isAr) "تم تعيين «$sig» كرسالة راتب تلقائية ($updated معاملة)"
                        else "Set \"$sig\" as automatic Salary SMS ($updated updated)"
                    )
                )
            } else {
                if (removeFromSalary) {
                    val sig = BankSmsParser.extractSalarySignature(finalTx)
                    repository.removeSalaryPattern(sig)
                    repository.removeSalaryPattern(finalTx.merchant)
                }
                if (saveAsMerchantRule) {
                    val updated = repository.addRuleAndApply(finalTx.merchant, finalTx.category)
                    _events.emit(
                        UiEvent.Message(
                            if (isAr) "تم حفظ القاعدة لـ «${finalTx.merchant}» ($updated معاملة)"
                            else "Saved rule for \"${finalTx.merchant}\" ($updated updated)"
                        )
                    )
                } else {
                    _events.emit(
                        UiEvent.Message(if (isAr) "تم تحديث المعاملة" else "Transaction updated")
                    )
                }
            }
        }
    }

    fun markAsSalarySource(pattern: String, detectedDayOfMonth: Int? = null) {
        viewModelScope.launch {
            val cleaned = pattern.trim()
            if (cleaned.isEmpty()) return@launch
            val updated = repository.addSalaryPatternAndApply(cleaned, detectedDayOfMonth)
            _selectedPeriodId.value = null
            _userChoseAllPeriods.value = false
            val isAr = repository.language.value == AppLanguage.ARABIC
            _events.emit(
                UiEvent.Message(
                    if (isAr) "تم اعتماد «$cleaned» كرسالة راتب تلقائية ($updated معاملة)"
                    else "Saved \"$cleaned\" as Salary SMS ($updated updated)"
                )
            )
        }
    }

    fun removeSalarySource(pattern: String) {
        viewModelScope.launch {
            repository.removeSalaryPattern(pattern)
            _selectedPeriodId.value = null
            _userChoseAllPeriods.value = false
            val isAr = repository.language.value == AppLanguage.ARABIC
            _events.emit(
                UiEvent.Message(
                    if (isAr) "تمت إزالة «$pattern» من رسائل الراتب"
                    else "Removed \"$pattern\" from Salary SMS"
                )
            )
        }
    }

    fun markAsIncomeSource(pattern: String) {
        viewModelScope.launch {
            val cleaned = pattern.trim()
            if (cleaned.isEmpty()) return@launch
            val updated = repository.addRuleAndApply(cleaned, SpendingCategory.INCOME)
            val isAr = repository.language.value == AppLanguage.ARABIC
            _events.emit(
                UiEvent.Message(
                    if (isAr) "تم اعتماد «$cleaned» كمصدر دخل دائم ($updated معاملة)"
                    else "Saved \"$cleaned\" as permanent Income Source ($updated updated)"
                )
            )
        }
    }

    fun markAsTransferSource(pattern: String) {
        viewModelScope.launch {
            val cleaned = pattern.trim()
            if (cleaned.isEmpty()) return@launch
            repository.removeSalaryPattern(cleaned)
            val updated = repository.addRuleAndApply(cleaned, SpendingCategory.TRANSFERS)
            val isAr = repository.language.value == AppLanguage.ARABIC
            _events.emit(
                UiEvent.Message(
                    if (isAr) "تم تحويل «$cleaned» إلى تحويل شخصي ($updated معاملة)"
                    else "Marked \"$cleaned\" as Transfer ($updated updated)"
                )
            )
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
            _events.emit(UiEvent.Message("Transaction deleted"))
        }
    }

    fun setBudget(categoryId: String, limitSar: Double) {
        viewModelScope.launch {
            repository.setBudget(categoryId, limitSar)
        }
    }

    fun addMerchantRule(pattern: String, category: SpendingCategory) {
        viewModelScope.launch {
            val updated = repository.addRuleAndApply(pattern, category)
            _events.emit(UiEvent.Message("Rule saved ($updated updated)"))
        }
    }

    fun quickCategorizeMerchant(merchantName: String, category: SpendingCategory) {
        viewModelScope.launch {
            val updated = repository.addRuleAndApply(merchantName, category)
            val lang = repository.language.value
            _events.emit(
                UiEvent.Message("\"$merchantName\" → ${category.label(lang)} ($updated)")
            )
        }
    }

    fun deleteMerchantRule(id: Long) {
        viewModelScope.launch {
            repository.deleteRule(id)
        }
    }

    fun reapplyAllRules() {
        viewModelScope.launch {
            val count = repository.reapplyAllRules()
            _events.emit(UiEvent.Message("Re-applied rules ($count updated)"))
        }
    }

    fun exportCsv() {
        viewModelScope.launch {
            val uri = repository.exportCsvToCacheUri()
            _events.emit(UiEvent.ShareCsv(uri))
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            val isAr = repository.language.value == AppLanguage.ARABIC
            runCatching {
                repository.exportBackupToUri(uri)
            }.onSuccess {
                _events.emit(
                    UiEvent.Message(
                        if (isAr) "تم حفظ النسخة الاحتياطية بنجاح (كل المتاجر والإعدادات)"
                        else "Backup saved successfully (all merchants & settings)"
                    )
                )
            }.onFailure { err ->
                _events.emit(
                    UiEvent.Message(
                        if (isAr) "تعذر حفظ النسخة الاحتياطية: ${err.message.orEmpty()}"
                        else "Backup export failed: ${err.message.orEmpty()}"
                    )
                )
            }
        }
    }

    fun shareBackupJson() {
        viewModelScope.launch {
            val isAr = repository.language.value == AppLanguage.ARABIC
            runCatching {
                repository.exportBackupToCacheUri()
            }.onSuccess { uri ->
                _events.emit(UiEvent.ShareBackup(uri))
            }.onFailure { err ->
                _events.emit(
                    UiEvent.Message(
                        if (isAr) "تعذر مشاركة النسخة الاحتياطية: ${err.message.orEmpty()}"
                        else "Backup share failed: ${err.message.orEmpty()}"
                    )
                )
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            val isAr = repository.language.value == AppLanguage.ARABIC
            runCatching {
                repository.importBackupFromUri(uri)
            }.onSuccess { report ->
                _selectedPeriodId.value = null
                _userChoseAllPeriods.value = false
                _events.emit(
                    UiEvent.Message(
                        if (isAr) {
                            "تمت الاستعادة: ${report.rulesImported} قاعدة متجر · ${report.transactionsUpdated} معاملة محدّثة"
                        } else {
                            "Restored ${report.rulesImported} merchant rule(s) · ${report.transactionsUpdated} transaction(s) updated"
                        }
                    )
                )
            }.onFailure { err ->
                _events.emit(
                    UiEvent.Message(
                        if (isAr) "ملف النسخة الاحتياطية غير صالح: ${err.message.orEmpty()}"
                        else "Invalid backup file: ${err.message.orEmpty()}"
                    )
                )
            }
        }
    }

    class Factory(private val repository: MasarifRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MasarifViewModel(repository) as T
        }
    }
}
