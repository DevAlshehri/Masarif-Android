package com.masarif.tracker.data.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.masarif.tracker.MasarifApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Listens for real-time incoming SMS_RECEIVED broadcasts, reassembles multi-part bank SMS
 * messages, parses financial transactions on-device, saves them to Room, and fires budget alerts.
 */
class BankSmsBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        // Group multipart SMS PDUs by sender address and concatenate body parts in order
        val grouped = linkedMapOf<String, Pair<StringBuilder, Long>>()
        for (sms in messages) {
            val sender = sms.originatingAddress.orEmpty()
            val entry = grouped.getOrPut(sender) {
                StringBuilder() to sms.timestampMillis
            }
            entry.first.append(sms.messageBody.orEmpty())
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as? MasarifApplication
        if (app == null) {
            pendingResult.finish()
            return
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                for ((sender, pair) in grouped) {
                    val fullBody = pair.first.toString()
                    val ts = pair.second
                    app.repository.ingestIncomingLiveSms(
                        rawBody = fullBody,
                        sender = sender,
                        timestampMillis = ts
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
