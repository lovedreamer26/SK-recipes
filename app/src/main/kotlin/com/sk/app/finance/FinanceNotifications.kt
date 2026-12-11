package com.sk.app.finance

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.sk.app.R
import com.sk.app.domain.FinanceMoney

/**
 * Локальные уведомления об обязательных платежах.
 *
 * Никаких сетевых сервисов: напоминание приходит через AlarmManager и
 * показывается системой, когда приложение не запущено.
 */
object FinanceNotifications {

    const val CHANNEL_PAYMENTS = "sk_finance_payments"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_PAYMENTS,
            context.getString(R.string.notification_channel_finance_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_finance_desc)
        }
        manager.createNotificationChannel(channel)
    }

    /** Разрешены ли уведомления пользователем. */
    fun notificationsEnabled(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.areNotificationsEnabled()
    }

    /**
     * Уведомление о платеже.
     *
     * Одно уведомление на платёж: идентификатор совпадает с идентификатором
     * платежа, поэтому повторная проверка не создаёт дубликатов.
     */
    fun notifyPayment(context: Context, instanceId: Long, name: String, amountMinor: Long, dueTitle: String) {
        if (!notificationsEnabled(context)) return
        val intent = Intent(context, com.sk.app.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("finance_payment_id", instanceId)
        }
        val pending = PendingIntent.getActivity(
            context,
            instanceId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_PAYMENTS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.notification_finance_payment_title))
            .setContentText("$name · ${FinanceMoney.format(amountMinor, "RUB")} · $dueTitle")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "$name\n${FinanceMoney.format(amountMinor, "RUB")} — оплатить $dueTitle"
                )
            )
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(instanceId.toInt(), notification)
        }
    }
}
