package com.masarif.tracker.domain.parser

import com.masarif.tracker.domain.model.AppLanguage
import com.masarif.tracker.domain.model.MerchantRule
import com.masarif.tracker.domain.model.PaydayCycleConfig
import com.masarif.tracker.domain.model.SpendingCategory

data class BackupManualOverride(
    val fingerprint: String,
    val merchant: String,
    val categoryId: String,
    val type: String,
    val note: String
)

data class BackupSmsSender(
    val senderId: String,
    val recognizedBankName: String?,
    val isEnabled: Boolean
)

data class MasarifBackupData(
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val language: AppLanguage = AppLanguage.ENGLISH,
    val paydayConfig: PaydayCycleConfig = PaydayCycleConfig(),
    val merchantRules: List<MerchantRule> = emptyList(),
    val budgets: Map<String, Double> = emptyMap(),
    val smsSenders: List<BackupSmsSender> = emptyList(),
    val manualOverrides: List<BackupManualOverride> = emptyList()
)

data class BackupImportReport(
    val rulesImported: Int,
    val budgetsImported: Int,
    val sendersImported: Int,
    val manualOverridesApplied: Int,
    val transactionsUpdated: Int
)

/**
 * Pure Kotlin JSON serializer/deserializer for Masarif Settings, Merchant Rules,
 * Salary Patterns, Budgets, SMS Providers, and Manual Transaction Overrides.
 * Zero external or Android runtime dependencies so it works identically on Android & JVM tests.
 */
object BackupCodec {

    fun encode(data: MasarifBackupData): String {
        val sb = StringBuilder()
        sb.appendLine("{")
        sb.appendLine("  \"app\": \"Masarif\",")
        sb.appendLine("  \"schemaVersion\": ${data.schemaVersion},")
        sb.appendLine("  \"exportedAtMillis\": ${data.exportedAtMillis},")
        sb.appendLine("  \"settings\": {")
        sb.appendLine("    \"language\": ${q(data.language.code)},")
        sb.appendLine("    \"paydayEnabled\": ${data.paydayConfig.enabled},")
        sb.appendLine("    \"paydayStartDay\": ${data.paydayConfig.startDay},")
        sb.appendLine("    \"paydaySnapWindow\": ${data.paydayConfig.snapToSalaryWindow},")
        sb.append("    \"salaryPatterns\": [")
        sb.append(data.paydayConfig.salaryPatterns.joinToString(", ") { q(it) })
        sb.appendLine("]")
        sb.appendLine("  },")

        sb.appendLine("  \"merchantRules\": [")
        data.merchantRules.forEachIndexed { idx, rule ->
            val comma = if (idx < data.merchantRules.lastIndex) "," else ""
            sb.appendLine("    { \"pattern\": ${q(rule.pattern)}, \"categoryId\": ${q(rule.category.id)} }$comma")
        }
        sb.appendLine("  ],")

        sb.appendLine("  \"budgets\": {")
        val budgetEntries = data.budgets.entries.toList()
        budgetEntries.forEachIndexed { idx, (k, v) ->
            val comma = if (idx < budgetEntries.lastIndex) "," else ""
            sb.appendLine("    ${q(k)}: $v$comma")
        }
        sb.appendLine("  },")

        sb.appendLine("  \"smsSenders\": [")
        data.smsSenders.forEachIndexed { idx, sender ->
            val comma = if (idx < data.smsSenders.lastIndex) "," else ""
            val bankJson = sender.recognizedBankName?.let { q(it) } ?: "null"
            sb.appendLine("    { \"senderId\": ${q(sender.senderId)}, \"recognizedBankName\": $bankJson, \"isEnabled\": ${sender.isEnabled} }$comma")
        }
        sb.appendLine("  ],")

        sb.appendLine("  \"manualOverrides\": [")
        data.manualOverrides.forEachIndexed { idx, ov ->
            val comma = if (idx < data.manualOverrides.lastIndex) "," else ""
            sb.appendLine(
                "    { \"fingerprint\": ${q(ov.fingerprint)}, \"merchant\": ${q(ov.merchant)}, " +
                    "\"categoryId\": ${q(ov.categoryId)}, \"type\": ${q(ov.type)}, \"note\": ${q(ov.note)} }$comma"
            )
        }
        sb.appendLine("  ]")
        sb.append("}")
        return sb.toString()
    }

    @Suppress("UNCHECKED_CAST")
    fun decode(json: String): MasarifBackupData {
        val cleaned = json.trimStart('\uFEFF').trim()
        if (cleaned.isEmpty()) throw IllegalArgumentException("Empty backup file")
        val root = JsonReader(cleaned).parseValue() as? Map<String, Any?>
            ?: throw IllegalArgumentException("Invalid JSON backup root")

        val schemaVersion = (root["schemaVersion"] as? Number)?.toInt() ?: 1
        val exportedAtMillis = (root["exportedAtMillis"] as? Number)?.toLong() ?: System.currentTimeMillis()

        val settingsMap = root["settings"] as? Map<String, Any?> ?: emptyMap()
        val lang = AppLanguage.fromCode(settingsMap["language"] as? String)
        val salaryPatterns = (settingsMap["salaryPatterns"] as? List<Any?>)
            .orEmpty()
            .mapNotNull { it as? String }
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val paydayConfig = PaydayCycleConfig(
            enabled = settingsMap["paydayEnabled"] as? Boolean ?: false,
            startDay = ((settingsMap["paydayStartDay"] as? Number)?.toInt() ?: 27).coerceIn(1, 31),
            snapToSalaryWindow = settingsMap["paydaySnapWindow"] as? Boolean ?: true,
            salaryPatterns = salaryPatterns
        )

        val rules = (root["merchantRules"] as? List<Any?>)
            .orEmpty()
            .mapNotNull { item ->
                val obj = item as? Map<String, Any?> ?: return@mapNotNull null
                val pat = (obj["pattern"] as? String)?.trim().orEmpty()
                val catId = (obj["categoryId"] as? String)?.trim().orEmpty()
                if (pat.isEmpty() || catId.isEmpty()) return@mapNotNull null
                MerchantRule(pattern = pat, category = SpendingCategory.fromId(catId))
            }

        val budgets = (root["budgets"] as? Map<String, Any?>)
            .orEmpty()
            .mapNotNull { (k, v) ->
                val num = (v as? Number)?.toDouble() ?: return@mapNotNull null
                if (num < 0.0) return@mapNotNull null
                k to num
            }
            .toMap()

        val senders = (root["smsSenders"] as? List<Any?>)
            .orEmpty()
            .mapNotNull { item ->
                val obj = item as? Map<String, Any?> ?: return@mapNotNull null
                val id = (obj["senderId"] as? String)?.trim().orEmpty()
                if (id.isEmpty()) return@mapNotNull null
                BackupSmsSender(
                    senderId = id,
                    recognizedBankName = obj["recognizedBankName"] as? String,
                    isEnabled = obj["isEnabled"] as? Boolean ?: false
                )
            }

        val overrides = (root["manualOverrides"] as? List<Any?>)
            .orEmpty()
            .mapNotNull { item ->
                val obj = item as? Map<String, Any?> ?: return@mapNotNull null
                val fp = (obj["fingerprint"] as? String)?.trim().orEmpty()
                val merch = (obj["merchant"] as? String)?.trim().orEmpty()
                val catId = (obj["categoryId"] as? String)?.trim().orEmpty()
                val type = (obj["type"] as? String)?.trim().orEmpty()
                val note = (obj["note"] as? String) ?: ""
                if (fp.isEmpty() || catId.isEmpty() || type.isEmpty()) return@mapNotNull null
                BackupManualOverride(
                    fingerprint = fp,
                    merchant = merch,
                    categoryId = catId,
                    type = type,
                    note = note
                )
            }

        val hasAnySection = root.containsKey("merchantRules") ||
            root.containsKey("settings") ||
            root.containsKey("budgets") ||
            root.containsKey("smsSenders") ||
            root.containsKey("manualOverrides")
        if (!hasAnySection) {
            throw IllegalArgumentException("Not a valid Masarif backup file")
        }

        return MasarifBackupData(
            schemaVersion = schemaVersion,
            exportedAtMillis = exportedAtMillis,
            language = lang,
            paydayConfig = paydayConfig,
            merchantRules = rules,
            budgets = budgets,
            smsSenders = senders,
            manualOverrides = overrides
        )
    }

    private fun q(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format("\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private class JsonReader(private val input: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= input.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (input[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (pos < input.length && input[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                if (pos >= input.length || input[pos] != '"') {
                    throw IllegalArgumentException("Expected string key at $pos")
                }
                val key = parseString()
                skipWs()
                if (pos >= input.length || input[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' at $pos")
                }
                pos++
                val value = parseValue()
                map[key] = value
                skipWs()
                if (pos >= input.length) throw IllegalArgumentException("Unterminated object")
                when (input[pos]) {
                    ',' -> pos++
                    '}' -> { pos++; return map }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = ArrayList<Any?>()
            skipWs()
            if (pos < input.length && input[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWs()
                if (pos >= input.length) throw IllegalArgumentException("Unterminated array")
                when (input[pos]) {
                    ',' -> pos++
                    ']' -> { pos++; return list }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // opening '"'
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = input[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > input.length) throw IllegalArgumentException("Invalid unicode escape")
                                val hex = input.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (input[pos] == '-') pos++
            while (pos < input.length && input[pos].isDigit()) pos++
            var isFloat = false
            if (pos < input.length && input[pos] == '.') {
                isFloat = true
                pos++
                while (pos < input.length && input[pos].isDigit()) pos++
            }
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                while (pos < input.length && input[pos].isDigit()) pos++
            }
            val token = input.substring(start, pos)
            return if (isFloat) {
                token.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid number: $token")
            } else {
                token.toLongOrNull() ?: token.toDoubleOrNull()
                    ?: throw IllegalArgumentException("Invalid number: $token")
            }
        }

        private fun expect(literal: String) {
            if (!input.startsWith(literal, pos)) {
                throw IllegalArgumentException("Expected $literal at $pos")
            }
            pos += literal.length
        }

        private fun skipWs() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }
    }
}
