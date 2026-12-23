package com.masarif.tracker.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.masarif.tracker.domain.model.BankTransaction
import com.masarif.tracker.domain.model.MerchantRule
import com.masarif.tracker.domain.model.SpendingCategory
import com.masarif.tracker.domain.model.TransactionType

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["fingerprint"], unique = true),
        Index(value = ["timestampMillis"]),
        Index(value = ["category"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fingerprint: String,
    val smsId: Long? = null,
    val timestampMillis: Long,
    val amountSar: Double,
    val originalAmount: Double,
    val currency: String,
    val type: String,
    val merchant: String,
    val category: String,
    val bank: String,
    val cardLast4: String?,
    val balanceSar: Double?,
    val rawSms: String,
    val sender: String,
    val note: String,
    val isManualCategory: Boolean
)

@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val categoryId: String,
    val monthlyLimitSar: Double
)

@Entity(
    tableName = "merchant_rules",
    indices = [Index(value = ["pattern"], unique = true)]
)
data class MerchantRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val pattern: String,
    val categoryId: String
)

fun TransactionEntity.toDomain(): BankTransaction = BankTransaction(
    id = id,
    fingerprint = fingerprint,
    smsId = smsId,
    timestampMillis = timestampMillis,
    amountSar = amountSar,
    originalAmount = originalAmount,
    currency = currency,
    type = TransactionType.fromString(type),
    merchant = merchant,
    category = SpendingCategory.fromId(category),
    bank = bank,
    cardLast4 = cardLast4,
    balanceSar = balanceSar,
    rawSms = rawSms,
    sender = sender,
    note = note,
    isManualCategory = isManualCategory
)

fun BankTransaction.toEntity(): TransactionEntity = TransactionEntity(
    id = id,
    fingerprint = fingerprint,
    smsId = smsId,
    timestampMillis = timestampMillis,
    amountSar = amountSar,
    originalAmount = originalAmount,
    currency = currency,
    type = type.name,
    merchant = merchant,
    category = category.id,
    bank = bank,
    cardLast4 = cardLast4,
    balanceSar = balanceSar,
    rawSms = rawSms,
    sender = sender,
    note = note,
    isManualCategory = isManualCategory
)

fun MerchantRuleEntity.toDomain(): MerchantRule = MerchantRule(
    id = id,
    pattern = pattern,
    category = SpendingCategory.fromId(categoryId)
)

@Entity(tableName = "sms_senders")
data class SmsSenderEntity(
    @PrimaryKey val senderId: String,
    val recognizedBankName: String?,
    val isEnabled: Boolean,
    val messageCount: Int,
    val samplePreview: String,
    val lastSeenMillis: Long
)

fun SmsSenderEntity.toDomain(): com.masarif.tracker.domain.model.SmsSender =
    com.masarif.tracker.domain.model.SmsSender(
        senderId = senderId,
        recognizedBankName = recognizedBankName,
        isEnabled = isEnabled,
        messageCount = messageCount,
        samplePreview = samplePreview,
        lastSeenMillis = lastSeenMillis
    )

fun com.masarif.tracker.domain.model.SmsSender.toEntity(): SmsSenderEntity =
    SmsSenderEntity(
        senderId = senderId,
        recognizedBankName = recognizedBankName,
        isEnabled = isEnabled,
        messageCount = messageCount,
        samplePreview = samplePreview,
        lastSeenMillis = lastSeenMillis
    )
