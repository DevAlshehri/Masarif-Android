package com.masarif.tracker

import android.app.Application
import com.masarif.tracker.data.local.MasarifDatabase
import com.masarif.tracker.data.repository.MasarifRepository
import com.masarif.tracker.data.sms.BudgetNotifier
import com.masarif.tracker.data.sms.SmsInboxReader

class MasarifApplication : Application() {
    val database: MasarifDatabase by lazy { MasarifDatabase.getInstance(this) }
    val inboxReader: SmsInboxReader by lazy { SmsInboxReader(this) }
    val notifier: BudgetNotifier by lazy { BudgetNotifier(this) }
    val repository: MasarifRepository by lazy {
        MasarifRepository(
            context = this,
            db = database,
            inboxReader = inboxReader,
            notifier = notifier
        )
    }

    override fun onCreate() {
        super.onCreate()
        notifier.ensureChannels()
    }
}
