package com.masarif.tracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY timestampMillis DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY timestampMillis DESC")
    suspend fun getAllOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE timestampMillis >= :startMillis AND timestampMillis < :endMillis ORDER BY timestampMillis DESC")
    suspend fun getInRange(startMillis: Long, endMillis: Long): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<TransactionEntity>): List<Long>

    @Update
    suspend fun update(entity: TransactionEntity)

    @Query("UPDATE transactions SET category = :categoryId, isManualCategory = 1 WHERE id = :id")
    suspend fun updateCategory(id: Long, categoryId: String)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transactions WHERE sender != '' AND LOWER(sender) NOT IN (:enabledLowerSenders)")
    suspend fun deleteSmsTransactionsNotInSenders(enabledLowerSenders: List<String>)

    @Query("DELETE FROM transactions WHERE sender != ''")
    suspend fun deleteAllSmsTransactions()

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets")
    suspend fun getAllOnce(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: BudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(budgets: List<BudgetEntity>)
}

@Dao
interface MerchantRuleDao {
    @Query("SELECT * FROM merchant_rules ORDER BY id DESC")
    fun observeAll(): Flow<List<MerchantRuleEntity>>

    @Query("SELECT * FROM merchant_rules ORDER BY id DESC")
    suspend fun getAllOnce(): List<MerchantRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: MerchantRuleEntity): Long

    @Query("DELETE FROM merchant_rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SmsSenderDao {
    @Query("SELECT * FROM sms_senders ORDER BY isEnabled DESC, (recognizedBankName IS NOT NULL) DESC, messageCount DESC, senderId ASC")
    fun observeAll(): Flow<List<SmsSenderEntity>>

    @Query("SELECT * FROM sms_senders")
    suspend fun getAllOnce(): List<SmsSenderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(sender: SmsSenderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(senders: List<SmsSenderEntity>)

    @Query("UPDATE sms_senders SET isEnabled = :enabled WHERE senderId = :senderId")
    suspend fun setEnabled(senderId: String, enabled: Boolean)

    @Query("UPDATE sms_senders SET isEnabled = :enabled")
    suspend fun setAllEnabled(enabled: Boolean)
}
