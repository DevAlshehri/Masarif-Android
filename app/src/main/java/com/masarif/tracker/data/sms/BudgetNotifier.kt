package com.masarif.tracker.data.sms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.masarif.tracker.MainActivity
import com.masarif.tracker.domain.model.BankTransaction
import com.masarif.tracker.domain.model.BudgetAlert
import java.util.Locale

class BudgetNotifier(private val context: Context) {

    companion object {
        private const val CHANNEL_ALERTS = "masarif_budget_alerts"
        private const val CHANNEL_CAPTURED = "masarif_captured_sms"
    }

    fun ensureChannels() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "Budget Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when monthly spending approaches or exceeds your budget"
        }
        val captureChannel = NotificationChannel(
            CHANNEL_CAPTURED,
            "Bank SMS Captured",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Quiet summary when a new bank SMS transaction is automatically recorded"
        }
        nm.createNotificationChannel(alertChannel)
        nm.createNotificationChannel(captureChannel)
    }

    private fun canNotify(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyTransactionCaptured(tx: BankTransaction) {
        if (!canNotify()) return
        ensureChannels()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val amountStr = String.format(Locale.US, "SAR %.2f", tx.amountSar)
        val notification = NotificationCompat.Builder(context, CHANNEL_CAPTURED)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("${tx.merchant} • $amountStr")
            .setContentText("Categorized under ${tx.category.displayName} (${tx.bank})")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(tx.fingerprint.hashCode(), notification)
    }

    fun notifyBudgetAlert(alert: BudgetAlert) {
        if (!canNotify()) return
        ensureChannels()

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context, 1, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (alert.isOverBudget) {
            "Over Budget: ${alert.title} (${alert.percentUsed}%)"
        } else {
            "Near Budget Limit: ${alert.title} (${alert.percentUsed}%)"
        }
        val body = String.format(
            Locale.US,
            "Spent SAR %.0f of your SAR %.0f monthly budget.",
            alert.spentSar,
            alert.limitSar
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(("alert_" + alert.id).hashCode(), notification)
    }
}
