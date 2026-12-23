package com.masarif.tracker.data.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.masarif.tracker.domain.model.BankTransaction
import com.masarif.tracker.domain.model.MerchantRule
import com.masarif.tracker.domain.model.SmsSender
import com.masarif.tracker.domain.parser.BankSmsParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InboxScanResult(
    val scannedCount: Int,
    val parsedTransactions: List<BankTransaction>,
    val ignoredCount: Int
)

/**
 * Reads bank SMS directly from Android's Telephony.Sms.Inbox content provider.
 * Supports discovering all financial SMS senders so the user can choose exactly
 * which SMS providers Masarif should read.
 */
class SmsInboxReader(private val context: Context) {

    fun hasReadSmsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Discovers all SMS senders in the inbox that have sent at least one message
     * containing a currency amount (SAR/SR/ريال/USD/etc.), along with message counts
     * and latest snippet preview.
     */
    suspend fun discoverFinancialSenders(): List<SmsSender> = withContext(Dispatchers.IO) {
        if (!hasReadSmsPermission()) return@withContext emptyList()

        val projection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )

        data class Acc(
            val senderId: String,
            var recognizedBank: String?,
            var count: Int,
            var latestPreview: String,
            var latestMillis: Long
        )

        val map = linkedMapOf<String, Acc>()

        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            null,
            null,
            "${Telephony.Sms.DATE} DESC"
        )?.use { cursor ->
            val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)

            while (cursor.moveToNext()) {
                val rawSender = cursor.getString(addrIdx)?.trim().orEmpty()
                if (rawSender.isEmpty()) continue
                val body = cursor.getString(bodyIdx).orEmpty()
                val dateMillis = cursor.getLong(dateIdx)

                val knownBySender = BankSmsParser.detectKnownBankName(rawSender)
                val hasMoney = BankSmsParser.containsCurrencyAmount(body)
                if (knownBySender == null && !hasMoney) continue

                val key = rawSender.lowercase()
                val existing = map[key]
                if (existing == null) {
                    val preview = body.replace(Regex("\\s+"), " ").trim().take(90)
                    val recognized = knownBySender ?: BankSmsParser.detectKnownBankName(rawSender, body)
                    map[key] = Acc(
                        senderId = rawSender,
                        recognizedBank = recognized,
                        count = 1,
                        latestPreview = preview,
                        latestMillis = dateMillis
                    )
                } else {
                    existing.count++
                    if (existing.recognizedBank == null) {
                        existing.recognizedBank = BankSmsParser.detectKnownBankName(rawSender, body)
                    }
                    if (dateMillis > existing.latestMillis) {
                        existing.latestMillis = dateMillis
                        existing.latestPreview = body.replace(Regex("\\s+"), " ").trim().take(90)
                    }
                }
            }
        }

        map.values.map { acc ->
            val isDefaultEnabled = acc.recognizedBank != null && !BankSmsParser.isBlockedNonBankSender(acc.senderId)
            SmsSender(
                senderId = acc.senderId,
                recognizedBankName = acc.recognizedBank,
                isEnabled = isDefaultEnabled,
                messageCount = acc.count,
                samplePreview = acc.latestPreview,
                lastSeenMillis = acc.latestMillis
            )
        }.sortedWith(
            compareByDescending<SmsSender> { it.recognizedBankName != null }
                .thenByDescending { it.messageCount }
                .thenBy { it.senderId.lowercase() }
        )
    }

    suspend fun scanInbox(
        customRules: List<MerchantRule>,
        allowedSendersLower: Set<String>? = null,
        sinceTimestampMillis: Long? = null
    ): InboxScanResult = withContext(Dispatchers.IO) {
        if (!hasReadSmsPermission()) {
            return@withContext InboxScanResult(0, emptyList(), 0)
        }
        if (allowedSendersLower != null && allowedSendersLower.isEmpty()) {
            return@withContext InboxScanResult(0, emptyList(), 0)
        }

        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )

        val selection = if (sinceTimestampMillis != null) "${Telephony.Sms.DATE} >= ?" else null
        val selectionArgs = if (sinceTimestampMillis != null) arrayOf(sinceTimestampMillis.toString()) else null
        val sortOrder = "${Telephony.Sms.DATE} DESC"

        val parsed = mutableListOf<BankTransaction>()
        var scanned = 0
        var ignored = 0

        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
            val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)

            while (cursor.moveToNext()) {
                scanned++
                val smsId = cursor.getLong(idIdx)
                val sender = cursor.getString(addrIdx)?.trim().orEmpty()
                if (allowedSendersLower != null && sender.lowercase() !in allowedSendersLower) {
                    ignored++
                    continue
                }
                val body = cursor.getString(bodyIdx).orEmpty()
                val dateMillis = cursor.getLong(dateIdx)

                val tx = BankSmsParser.parseSingleSms(
                    rawBody = body,
                    sender = sender,
                    smsTimestampMillis = dateMillis,
                    smsId = smsId,
                    customRules = customRules,
                    requireFinancialContext = true,
                    trustedSender = (allowedSendersLower != null)
                )
                if (tx != null) {
                    parsed.add(tx)
                } else {
                    ignored++
                }
            }
        }

        InboxScanResult(
            scannedCount = scanned,
            parsedTransactions = parsed,
            ignoredCount = ignored
        )
    }
}
