package com.masarif.tracker.data.repository

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.masarif.tracker.data.local.BudgetEntity
import com.masarif.tracker.data.local.MasarifDatabase
import com.masarif.tracker.data.local.MerchantRuleEntity
import com.masarif.tracker.data.local.toDomain
import com.masarif.tracker.data.local.toEntity
import com.masarif.tracker.data.sms.BudgetNotifier
import com.masarif.tracker.data.sms.SampleSmsSeeder
import com.masarif.tracker.data.sms.SmsInboxReader
import com.masarif.tracker.domain.model.BankTransaction
import com.masarif.tracker.domain.model.MerchantRule
import com.masarif.tracker.domain.model.SpendingCategory
import com.masarif.tracker.domain.model.SyncReport
import com.masarif.tracker.domain.model.TransactionType
import com.masarif.tracker.domain.parser.AnalyticsEngine
import com.masarif.tracker.domain.parser.BankSmsParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MasarifRepository(
    private val context: Context,
    private val db: MasarifDatabase,
    private val inboxReader: SmsInboxReader,
    private val notifier: BudgetNotifier
) {
    private val txDao = db.transactionDao()
    private val budgetDao = db.budgetDao()
    private val ruleDao = db.merchantRuleDao()
    private val senderDao = db.smsSenderDao()
    private val prefs = context.getSharedPreferences("masarif_prefs", Context.MODE_PRIVATE)

    private val _language = kotlinx.coroutines.flow.MutableStateFlow(
        com.masarif.tracker.domain.model.AppLanguage.fromCode(prefs.getString("app_language", "en"))
    )
    val language: kotlinx.coroutines.flow.StateFlow<com.masarif.tracker.domain.model.AppLanguage> = _language

    private val _paydayConfig = kotlinx.coroutines.flow.MutableStateFlow(
        com.masarif.tracker.domain.model.PaydayCycleConfig(
            enabled = prefs.getBoolean("payday_enabled", false),
            startDay = prefs.getInt("payday_start_day", 27).coerceIn(1, 31),
            snapToSalaryWindow = prefs.getBoolean("payday_snap_window", true),
            salaryPatterns = (prefs.getStringSet("payday_salary_patterns", emptySet()) ?: emptySet())
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .sorted()
        )
    )
    val paydayConfig: kotlinx.coroutines.flow.StateFlow<com.masarif.tracker.domain.model.PaydayCycleConfig> = _paydayConfig

    private val _tutorialSeen = kotlinx.coroutines.flow.MutableStateFlow(
        prefs.getBoolean("tutorial_seen", false)
    )
    val tutorialSeen: kotlinx.coroutines.flow.StateFlow<Boolean> = _tutorialSeen

    fun markTutorialSeen() {
        prefs.edit().putBoolean("tutorial_seen", true).apply()
        _tutorialSeen.value = true
    }

    fun setLanguage(lang: com.masarif.tracker.domain.model.AppLanguage) {
        prefs.edit().putString("app_language", lang.code).apply()
        _language.value = lang
    }

    fun updatePaydayConfig(config: com.masarif.tracker.domain.model.PaydayCycleConfig) {
        val cleanPatterns = config.salaryPatterns
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { BankSmsParser.normalizeForMatching(it).lowercase() }
        val safe = config.copy(
            startDay = config.startDay.coerceIn(1, 31),
            salaryPatterns = cleanPatterns
        )
        prefs.edit()
            .putBoolean("payday_enabled", safe.enabled)
            .putInt("payday_start_day", safe.startDay)
            .putBoolean("payday_snap_window", safe.snapToSalaryWindow)
            .putStringSet("payday_salary_patterns", cleanPatterns.toSet())
            .apply()
        _paydayConfig.value = safe
    }

    suspend fun addSalaryPatternAndApply(pattern: String, detectedDayOfMonth: Int? = null): Int =
        withContext(Dispatchers.IO) {
            val cleaned = pattern.trim()
            if (cleaned.isEmpty()) return@withContext 0
            val current = _paydayConfig.value
            val isFirstSalaryPattern = current.salaryPatterns.isEmpty()
            val updatedDay = if (isFirstSalaryPattern && detectedDayOfMonth != null) {
                detectedDayOfMonth.coerceIn(1, 31)
            } else {
                current.startDay
            }
            updatePaydayConfig(
                current.copy(
                    startDay = updatedDay,
                    salaryPatterns = current.salaryPatterns + cleaned
                )
            )
            // Also persist as a permanent INCOME rule so all past and future matching SMS are classified as Income
            addRuleAndApply(cleaned, SpendingCategory.INCOME)
        }

    fun removeSalaryPattern(pattern: String) {
        val normTarget = BankSmsParser.normalizeForMatching(pattern).trim().lowercase()
        val current = _paydayConfig.value
        val filtered = current.salaryPatterns.filterNot {
            BankSmsParser.normalizeForMatching(it).trim().lowercase() == normTarget
        }
        updatePaydayConfig(current.copy(salaryPatterns = filtered))
    }

    val transactions: Flow<List<BankTransaction>> =
        txDao.observeAll().map { list -> list.map { it.toDomain() } }

    val budgets: Flow<Map<String, Double>> =
        budgetDao.observeAll().map { list -> list.associate { it.categoryId to it.monthlyLimitSar } }

    val merchantRules: Flow<List<MerchantRule>> =
        ruleDao.observeAll().map { list -> list.map { it.toDomain() } }

    val smsSenders: Flow<List<com.masarif.tracker.domain.model.SmsSender>> =
        senderDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun hasReadSmsPermission(): Boolean = inboxReader.hasReadSmsPermission()

    suspend fun ensureDefaultBudgets() = withContext(Dispatchers.IO) {
        if (budgetDao.getAllOnce().isEmpty()) {
            budgetDao.upsertAll(
                SampleSmsSeeder.defaultBudgets.map { (k, v) -> BudgetEntity(k, v) }
            )
        }
    }

    /**
     * Scans the inbox for unique financial SMS senders and merges them into Room
     * while preserving every toggle the user has already set.
     */
    suspend fun refreshDiscoveredSenders(): List<com.masarif.tracker.domain.model.SmsSender> =
        withContext(Dispatchers.IO) {
            val existingByLower = senderDao.getAllOnce().associateBy { it.senderId.lowercase() }
            val discovered = inboxReader.discoverFinancialSenders()
            val merged = discovered.map { item ->
                val prev = existingByLower[item.senderId.lowercase()]
                if (prev != null) {
                    item.copy(
                        senderId = prev.senderId,
                        isEnabled = prev.isEnabled,
                        recognizedBankName = item.recognizedBankName ?: prev.recognizedBankName
                    )
                } else {
                    item
                }
            }
            if (merged.isNotEmpty()) {
                senderDao.upsertAll(merged.map { it.toEntity() })
            }
            senderDao.getAllOnce().map { it.toDomain() }
        }

    suspend fun addCustomSender(rawSenderId: String): Boolean = withContext(Dispatchers.IO) {
        val cleaned = rawSenderId.trim()
        if (cleaned.isEmpty()) return@withContext false
        val recognized = BankSmsParser.detectKnownBankName(cleaned)
        senderDao.upsert(
            com.masarif.tracker.data.local.SmsSenderEntity(
                senderId = cleaned,
                recognizedBankName = recognized,
                isEnabled = true,
                messageCount = 0,
                samplePreview = "Added manually",
                lastSeenMillis = System.currentTimeMillis()
            )
        )
        true
    }

    /**
     * Applies the user's selected SMS providers, removes transactions from unchecked providers,
     * and rescans the inbox strictly for the selected providers.
     */
    suspend fun applySelectedSenders(enabledSenderIds: Set<String>): SyncReport =
        withContext(Dispatchers.IO) {
            val enabledLower = enabledSenderIds.map { it.trim().lowercase() }.toSet()
            val all = senderDao.getAllOnce()
            val updated = all.map { entity ->
                entity.copy(isEnabled = entity.senderId.lowercase() in enabledLower)
            }
            if (updated.isNotEmpty()) {
                senderDao.upsertAll(updated)
            }
            if (enabledLower.isEmpty()) {
                txDao.deleteAllSmsTransactions()
            } else {
                txDao.deleteSmsTransactionsNotInSenders(enabledLower.toList())
            }
            syncFromSmsInbox()
        }

    /**
     * Scans the Android SMS Inbox directly, honoring the user's selected SMS providers,
     * and inserts new transactions deduplicated by fingerprint and cross-sender window.
     */
    suspend fun syncFromSmsInbox(): SyncReport = withContext(Dispatchers.IO) {
        val senders = refreshDiscoveredSenders()
        val enabledLower: Set<String>? = if (senders.isNotEmpty()) {
            senders.filter { it.isEnabled }.map { it.senderId.lowercase() }.toSet()
        } else {
            null
        }

        if (enabledLower != null) {
            if (enabledLower.isEmpty()) {
                txDao.deleteAllSmsTransactions()
                return@withContext SyncReport(0, 0, 0, 0)
            } else {
                txDao.deleteSmsTransactionsNotInSenders(enabledLower.toList())
            }
        }

        val rules = ruleDao.getAllOnce().map { it.toDomain() }
        val scan = inboxReader.scanInbox(
            customRules = rules,
            allowedSendersLower = enabledLower
        )
        val existing = txDao.getAllOnce().map { it.toDomain() }

        // Always process richest transactions first (named recipient + recognized bank + card)
        // so generic duplicates like "تحويل داخلي - التطبيق" or biller receipts never displace them.
        val prioritized = scan.parsedTransactions.sortedByDescending {
            BankSmsParser.transactionRichnessScore(it)
        }

        val accepted = mutableListOf<BankTransaction>()
        var extraDupes = 0
        for (candidate in prioritized) {
            if (isDuplicateOfAny(candidate, existing) || isDuplicateOfAny(candidate, accepted)) {
                extraDupes++
                continue
            }
            accepted.add(candidate)
        }

        val entities = accepted.map { it.toEntity() }
        val rowIds = txDao.insertAllIgnore(entities)
        val inserted = rowIds.count { it != -1L }
        val dupes = (entities.size - inserted) + extraDupes
        SyncReport(
            scannedMessages = scan.scannedCount,
            importedCount = inserted,
            skippedDuplicates = dupes,
            ignoredNonBank = scan.ignoredCount
        )
    }

    /**
     * Called by BankSmsBroadcastReceiver whenever a live SMS arrives on the phone.
     * Respects the user's enabled/disabled SMS provider choices.
     */
    suspend fun ingestIncomingLiveSms(
        rawBody: String,
        sender: String,
        timestampMillis: Long
    ): Boolean = withContext(Dispatchers.IO) {
        val trimmedSender = sender.trim()
        val allSenders = senderDao.getAllOnce()
        val existingSender = allSenders.firstOrNull { it.senderId.equals(trimmedSender, ignoreCase = true) }

        val trusted: Boolean
        if (existingSender != null) {
            // Update preview/count; respect user's enabled toggle
            senderDao.upsert(
                existingSender.copy(
                    messageCount = existingSender.messageCount + 1,
                    samplePreview = rawBody.replace(Regex("\\s+"), " ").trim().take(90),
                    lastSeenMillis = timestampMillis
                )
            )
            if (!existingSender.isEnabled) return@withContext false
            trusted = true
        } else {
            val recognized = BankSmsParser.detectKnownBankName(trimmedSender, rawBody)
            val isBankDefault = recognized != null && !BankSmsParser.isBlockedNonBankSender(trimmedSender)
            if (trimmedSender.isNotEmpty() && (recognized != null || BankSmsParser.containsCurrencyAmount(rawBody))) {
                senderDao.upsert(
                    com.masarif.tracker.data.local.SmsSenderEntity(
                        senderId = trimmedSender,
                        recognizedBankName = recognized,
                        isEnabled = isBankDefault,
                        messageCount = 1,
                        samplePreview = rawBody.replace(Regex("\\s+"), " ").trim().take(90),
                        lastSeenMillis = timestampMillis
                    )
                )
            }
            if (allSenders.isNotEmpty() && !isBankDefault) return@withContext false
            trusted = isBankDefault
        }

        val rules = ruleDao.getAllOnce().map { it.toDomain() }
        val tx = BankSmsParser.parseSingleSms(
            rawBody = rawBody,
            sender = trimmedSender,
            smsTimestampMillis = timestampMillis,
            customRules = rules,
            requireFinancialContext = true,
            trustedSender = trusted
        ) ?: return@withContext false

        val recent = txDao.getInRange(timestampMillis - 900_000L, timestampMillis + 900_000L)
            .map { it.toDomain() }
        val existingDup = recent.firstOrNull { BankSmsParser.isDuplicateOf(tx, it) }
        if (existingDup != null) {
            // If a richer bank alert (e.g. named recipient) arrives seconds after a generic
            // "تحويل داخلي - التطبيق" alert, upgrade the existing row instead of duplicating!
            if (!existingDup.isManualCategory &&
                BankSmsParser.transactionRichnessScore(tx) > BankSmsParser.transactionRichnessScore(existingDup)
            ) {
                txDao.update(
                    tx.copy(id = existingDup.id, fingerprint = existingDup.fingerprint, note = existingDup.note).toEntity()
                )
            }
            return@withContext false
        }

        val rowId = txDao.insertIgnore(tx.toEntity())
        if (rowId == -1L) return@withContext false

        notifier.notifyTransactionCaptured(tx)

        if (tx.type == TransactionType.EXPENSE) {
            checkAndNotifyBudgetsForMonth(tx.yearMonth(), tx.category)
        }
        true
    }

    private fun isDuplicateOfAny(
        candidate: BankTransaction,
        existingList: List<BankTransaction>
    ): Boolean = existingList.any { BankSmsParser.isDuplicateOf(candidate, it) }

    private suspend fun checkAndNotifyBudgetsForMonth(month: YearMonth, category: SpendingCategory) {
        val zone = ZoneId.systemDefault()
        val start = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val monthTxs = txDao.getInRange(start, end).map { it.toDomain() }
        val budgetMap = budgetDao.getAllOnce().associate { it.categoryId to it.monthlyLimitSar }
        val alerts = AnalyticsEngine.computeBudgetAlerts(monthTxs, budgetMap)
        alerts.filter { it.id == "overall" || it.id == category.id }
            .forEach { notifier.notifyBudgetAlert(it) }
    }

    suspend fun importPastedSms(rawText: String): SyncReport = withContext(Dispatchers.IO) {
        val rules = ruleDao.getAllOnce().map { it.toDomain() }
        val blocks = BankSmsParser.splitBulkMessages(rawText)
        val parsed = blocks.mapNotNull {
            BankSmsParser.parseSingleSms(rawBody = it, customRules = rules, requireFinancialContext = false)
        }
        val rowIds = txDao.insertAllIgnore(parsed.map { it.toEntity() })
        val inserted = rowIds.count { it != -1L }
        SyncReport(
            scannedMessages = blocks.size,
            importedCount = inserted,
            skippedDuplicates = parsed.size - inserted,
            ignoredNonBank = blocks.size - parsed.size
        )
    }

    suspend fun loadSampleDemoData(): Int = withContext(Dispatchers.IO) {
        ensureDefaultBudgets()
        val rules = ruleDao.getAllOnce().map { it.toDomain() }
        val parsed = SampleSmsSeeder.sampleSaudiMessages.mapNotNull { (sender, body) ->
            BankSmsParser.parseSingleSms(rawBody = body, sender = sender, customRules = rules)
        }
        val ids = txDao.insertAllIgnore(parsed.map { it.toEntity() })
        ids.count { it != -1L }
    }

    suspend fun updateTransaction(tx: BankTransaction) = withContext(Dispatchers.IO) {
        txDao.update(tx.toEntity())
    }

    suspend fun updateTransactionCategory(id: Long, category: SpendingCategory) = withContext(Dispatchers.IO) {
        txDao.updateCategory(id, category.id)
    }

    suspend fun deleteTransaction(id: Long) = withContext(Dispatchers.IO) {
        txDao.deleteById(id)
    }

    suspend fun clearAllTransactions() = withContext(Dispatchers.IO) {
        txDao.deleteAll()
    }

    suspend fun setBudget(categoryId: String, limitSar: Double) = withContext(Dispatchers.IO) {
        budgetDao.upsert(BudgetEntity(categoryId, limitSar.coerceAtLeast(0.0)))
    }

    suspend fun addRuleAndApply(pattern: String, category: SpendingCategory): Int = withContext(Dispatchers.IO) {
        val cleaned = pattern.trim()
        if (cleaned.isEmpty()) return@withContext 0
        ruleDao.upsert(MerchantRuleEntity(pattern = cleaned, categoryId = category.id))

        val normPat = BankSmsParser.normalizeForMatching(cleaned).lowercase()
        val keyPat = BankSmsParser.normalizeMerchantKey(cleaned)
        val all = txDao.getAllOnce()
        var updated = 0

        for (entity in all) {
            val normMerch = BankSmsParser.normalizeForMatching(entity.merchant).lowercase()
            val normRaw = BankSmsParser.normalizeForMatching(entity.rawSms).lowercase()
            val keyMerch = BankSmsParser.normalizeMerchantKey(entity.merchant)

            val matches = normMerch.contains(normPat) ||
                normRaw.contains(normPat) ||
                (keyPat.length >= 3 && keyMerch == keyPat)

            if (matches) {
                val targetType = when (category) {
                    SpendingCategory.INCOME -> TransactionType.INCOME.name
                    SpendingCategory.TRANSFERS -> TransactionType.TRANSFER.name
                    else -> if (entity.type == TransactionType.EXPENSE.name) entity.type else TransactionType.EXPENSE.name
                }
                if (entity.category != category.id || entity.type != targetType || !entity.isManualCategory) {
                    txDao.update(
                        entity.copy(
                            category = category.id,
                            type = targetType,
                            isManualCategory = true
                        )
                    )
                    updated++
                }
            }
        }
        updated
    }

    suspend fun deleteRule(id: Long) = withContext(Dispatchers.IO) {
        ruleDao.deleteById(id)
    }

    suspend fun recategorizeOnRulesetUpgrade(): Int = withContext(Dispatchers.IO) {
        val currentRulesetVersion = 10
        val savedVersion = prefs.getInt("parser_ruleset_version", 0)
        if (savedVersion >= currentRulesetVersion) return@withContext 0

        val updated = reapplyAllRules(respectManual = true)
        prefs.edit().putInt("parser_ruleset_version", currentRulesetVersion).apply()
        updated
    }

    suspend fun reapplyAllRules(respectManual: Boolean = false): Int = withContext(Dispatchers.IO) {
        val rules = ruleDao.getAllOnce().map { it.toDomain() }
        val all = txDao.getAllOnce()
        var updated = 0
        for (entity in all) {
            // Remove previously mis-imported OTP/verification SMS (unless manually edited by user)
            if (!entity.isManualCategory && BankSmsParser.isOtpSms(entity.rawSms)) {
                txDao.deleteById(entity.id)
                updated++
                continue
            }
            if (respectManual && entity.isManualCategory) continue
            val domain = entity.toDomain()
            val normRaw = BankSmsParser.normalizeForMatching(domain.rawSms)
            val detectedType = BankSmsParser.detectType(normRaw)
            val refreshedMerchant = if (entity.merchant.equals("Unknown Merchant", ignoreCase = true) ||
                entity.merchant.equals("Bank Transfer", ignoreCase = true) ||
                entity.merchant.equals("Incoming Deposit", ignoreCase = true)
            ) {
                BankSmsParser.extractMerchant(BankSmsParser.normalizeArabicDigits(domain.rawSms), detectedType)
            } else {
                domain.merchant
            }
            val matchedRule = BankSmsParser.findMatchingRule(refreshedMerchant, normRaw, rules)
            val isRefund = BankSmsParser.isRefundSms(normRaw)
            val newType = when {
                matchedRule?.category == SpendingCategory.INCOME -> TransactionType.INCOME
                matchedRule?.category == SpendingCategory.TRANSFERS -> TransactionType.TRANSFER
                matchedRule != null && !isRefund -> TransactionType.EXPENSE
                else -> detectedType
            }
            val newCat = when {
                isRefund && matchedRule?.category != SpendingCategory.INCOME && matchedRule?.category != SpendingCategory.TRANSFERS -> SpendingCategory.INCOME
                matchedRule != null -> matchedRule.category
                else -> BankSmsParser.categorize(refreshedMerchant, normRaw, newType, emptyList())
            }
            val extractedBal = BankSmsParser.extractAmounts(normRaw).balanceSar ?: entity.balanceSar
            if (newType != domain.type ||
                newCat != domain.category ||
                refreshedMerchant != domain.merchant ||
                extractedBal != entity.balanceSar ||
                entity.category == "coffee"
            ) {
                txDao.update(
                    entity.copy(
                        merchant = refreshedMerchant,
                        type = newType.name,
                        category = newCat.id,
                        balanceSar = extractedBal
                    )
                )
                updated++
            }
        }
        updated += deduplicateExistingTransactions()
        updated
    }

    /**
     * Losslessly removes duplicate bank alerts already stored in Room (e.g. duplicate
     * "تحويل داخلي - التطبيق" alerts or paired "حوالة واردة/صادرة بين حساباتك" alerts),
     * always preserving manual edits and the richest recipient details.
     */
    suspend fun deduplicateExistingTransactions(): Int = withContext(Dispatchers.IO) {
        val all = txDao.getAllOnce().map { it.toDomain() }
        if (all.size < 2) return@withContext 0

        val prioritized = all.sortedWith(
            compareByDescending<BankTransaction> { BankSmsParser.transactionRichnessScore(it) }
                .thenBy { it.id }
        )
        val kept = mutableListOf<BankTransaction>()
        var removed = 0
        for (tx in prioritized) {
            if (kept.any { BankSmsParser.isDuplicateOf(tx, it) }) {
                txDao.deleteById(tx.id)
                removed++
            } else {
                kept.add(tx)
            }
        }
        removed
    }

    suspend fun exportCsvToCacheUri(): Uri = withContext(Dispatchers.IO) {
        val all = txDao.getAllOnce().map { it.toDomain() }
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val dateStr = Instant.now().atZone(ZoneId.systemDefault()).toLocalDate().toString()
        val file = File(exportDir, "masarif-transactions-$dateStr.csv")
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        val zone = ZoneId.systemDefault()

        val sb = StringBuilder()
        sb.append('\uFEFF') // UTF-8 BOM for Arabic Excel compatibility
        sb.appendLine("Date,Type,Merchant,Category,AmountSAR,OriginalAmount,Currency,Bank,Card,Note")
        for (tx in all) {
            val dt = Instant.ofEpochMilli(tx.timestampMillis).atZone(zone).format(fmt)
            val cols = listOf(
                dt,
                tx.type.label,
                tx.merchant,
                tx.category.displayName,
                tx.amountSar.toString(),
                tx.originalAmount.toString(),
                tx.currency,
                tx.bank,
                tx.cardLast4.orEmpty(),
                tx.note
            )
            sb.appendLine(cols.joinToString(",") { "\"" + it.replace("\"", "\"\"") + "\"" })
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun buildBackupJson(): String = withContext(Dispatchers.IO) {
        val rules = ruleDao.getAllOnce().map { it.toDomain() }
        val budgetMap = budgetDao.getAllOnce().associate { it.categoryId to it.monthlyLimitSar }
        val senders = senderDao.getAllOnce().map {
            com.masarif.tracker.domain.parser.BackupSmsSender(
                senderId = it.senderId,
                recognizedBankName = it.recognizedBankName,
                isEnabled = it.isEnabled
            )
        }
        val manualOverrides = txDao.getAllOnce()
            .filter { it.isManualCategory }
            .map {
                com.masarif.tracker.domain.parser.BackupManualOverride(
                    fingerprint = it.fingerprint,
                    merchant = it.merchant,
                    categoryId = it.category,
                    type = it.type,
                    note = it.note
                )
            }
        val data = com.masarif.tracker.domain.parser.MasarifBackupData(
            schemaVersion = 1,
            exportedAtMillis = System.currentTimeMillis(),
            language = _language.value,
            paydayConfig = _paydayConfig.value,
            merchantRules = rules,
            budgets = budgetMap,
            smsSenders = senders,
            manualOverrides = manualOverrides
        )
        com.masarif.tracker.domain.parser.BackupCodec.encode(data)
    }

    suspend fun exportBackupToUri(uri: Uri) = withContext(Dispatchers.IO) {
        val json = buildBackupJson()
        val out = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Unable to open destination file")
        out.use { stream ->
            stream.write(json.toByteArray(Charsets.UTF_8))
            stream.flush()
        }
    }

    suspend fun exportBackupToCacheUri(): Uri = withContext(Dispatchers.IO) {
        val json = buildBackupJson()
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val dateStr = Instant.now().atZone(ZoneId.systemDefault()).toLocalDate().toString()
        val file = File(exportDir, "masarif-backup-$dateStr.json")
        file.writeText(json, Charsets.UTF_8)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun importBackupFromUri(uri: Uri): com.masarif.tracker.domain.parser.BackupImportReport =
        withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Unable to read selected backup file")
            val jsonText = input.use { it.bufferedReader(Charsets.UTF_8).readText() }
            val data = com.masarif.tracker.domain.parser.BackupCodec.decode(jsonText)

            // 1. Restore Language & Payday / Salary Patterns
            setLanguage(data.language)
            updatePaydayConfig(data.paydayConfig)

            // 2. Restore Budgets
            if (data.budgets.isNotEmpty()) {
                budgetDao.upsertAll(
                    data.budgets.map { (catId, limit) -> BudgetEntity(catId, limit.coerceAtLeast(0.0)) }
                )
            }

            // 3. Merge SMS Providers (preserve existing message counts & previews if already discovered)
            if (data.smsSenders.isNotEmpty()) {
                val existingByLower = senderDao.getAllOnce().associateBy { it.senderId.lowercase() }
                val mergedSenders = data.smsSenders.map { s ->
                    val prev = existingByLower[s.senderId.lowercase()]
                    if (prev != null) {
                        prev.copy(
                            isEnabled = s.isEnabled,
                            recognizedBankName = s.recognizedBankName ?: prev.recognizedBankName
                        )
                    } else {
                        com.masarif.tracker.data.local.SmsSenderEntity(
                            senderId = s.senderId,
                            recognizedBankName = s.recognizedBankName ?: BankSmsParser.detectKnownBankName(s.senderId),
                            isEnabled = s.isEnabled,
                            messageCount = 0,
                            samplePreview = "Restored from backup",
                            lastSeenMillis = System.currentTimeMillis()
                        )
                    }
                }
                senderDao.upsertAll(mergedSenders)
            }

            // 4. Upsert all learned Merchant Rules
            for (rule in data.merchantRules) {
                ruleDao.upsert(MerchantRuleEntity(pattern = rule.pattern.trim(), categoryId = rule.category.id))
            }

            // 5. Apply exact manual overrides by fingerprint + apply all rules across existing transactions
            val overridesByFp = data.manualOverrides.associateBy { it.fingerprint }
            val allRules = ruleDao.getAllOnce().map { it.toDomain() }
            val allTxs = txDao.getAllOnce()
            var overridesApplied = 0
            var txUpdated = 0

            for (entity in allTxs) {
                val ov = overridesByFp[entity.fingerprint]
                if (ov != null) {
                    val safeCat = SpendingCategory.fromId(ov.categoryId).id
                    val safeType = TransactionType.fromString(ov.type).name
                    val newMerch = ov.merchant.ifBlank { entity.merchant }
                    if (entity.merchant != newMerch ||
                        entity.category != safeCat ||
                        entity.type != safeType ||
                        entity.note != ov.note ||
                        !entity.isManualCategory
                    ) {
                        txDao.update(
                            entity.copy(
                                merchant = newMerch,
                                category = safeCat,
                                type = safeType,
                                note = ov.note,
                                isManualCategory = true
                            )
                        )
                        txUpdated++
                    }
                    overridesApplied++
                    continue
                }

                val matchedRule = BankSmsParser.findMatchingRule(entity.merchant, entity.rawSms, allRules)
                if (matchedRule != null) {
                    val isRefund = BankSmsParser.isRefundSms(entity.rawSms)
                    val targetType = when {
                        matchedRule.category == SpendingCategory.INCOME -> TransactionType.INCOME.name
                        matchedRule.category == SpendingCategory.TRANSFERS -> TransactionType.TRANSFER.name
                        !isRefund -> TransactionType.EXPENSE.name
                        else -> entity.type
                    }
                    val targetCat = if (isRefund && matchedRule.category != SpendingCategory.INCOME && matchedRule.category != SpendingCategory.TRANSFERS) {
                        SpendingCategory.INCOME.id
                    } else {
                        matchedRule.category.id
                    }
                    if (entity.category != targetCat || entity.type != targetType || !entity.isManualCategory) {
                        txDao.update(
                            entity.copy(
                                category = targetCat,
                                type = targetType,
                                isManualCategory = true
                            )
                        )
                        txUpdated++
                    }
                }
            }

            com.masarif.tracker.domain.parser.BackupImportReport(
                rulesImported = data.merchantRules.size,
                budgetsImported = data.budgets.size,
                sendersImported = data.smsSenders.size,
                manualOverridesApplied = overridesApplied,
                transactionsUpdated = txUpdated
            )
        }
}
