package com.masarif.tracker.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TransactionEntity::class,
        BudgetEntity::class,
        MerchantRuleEntity::class,
        SmsSenderEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class MasarifDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun merchantRuleDao(): MerchantRuleDao
    abstract fun smsSenderDao(): SmsSenderDao

    companion object {
        @Volatile
        private var INSTANCE: MasarifDatabase? = null

        fun getInstance(context: Context): MasarifDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MasarifDatabase::class.java,
                    "masarif_bank_sms.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
