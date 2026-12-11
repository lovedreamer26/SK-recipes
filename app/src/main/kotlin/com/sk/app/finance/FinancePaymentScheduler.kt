package com.sk.app.finance

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sk.app.SkApplication
import com.sk.app.domain.FinancePaymentStatus
import com.sk.app.domain.FinancePeriod
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Ежедневная проверка обязательных платежей.
 *
 * Один будильник на день вместо будильника на каждый платёж: так напоминания
 * не плодят лишнюю нагрузку, а срок наступает вовремя.
 */
object FinancePaymentScheduler {

    private const val ACTION = "com.sk.app.FINANCE_PAYMENT_CHECK"

    /** Идентификатор действия доступно проверяющему коду. */
    const val CHECK_ACTION = ACTION

    /** Уведомления приходят утром, в девять часов. */
    private const val CHECK_HOUR = 9

    fun schedule(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, FinancePaymentReceiver::class.java).apply {
            action = ACTION
        }
        val pending = PendingIntent.getBroadcast(
            context,
            10_001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val next = nextCheckTime()
        runCatching {
            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                next,
                AlarmManager.INTERVAL_DAY,
                pending
            )
        }
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, FinancePaymentReceiver::class.java).apply {
            action = ACTION
        }
        val pending = PendingIntent.getBroadcast(
            context,
            10_001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pending)
    }

    /** Следующая проверка: сегодня в девять, если ещё не поздно, иначе завтра. */
    fun nextCheckTime(now: LocalDate = FinancePeriod.today()): Long {
        val todayAtNine = now.atTime(CHECK_HOUR, 0)
        val target = if (todayAtNine.isAfter(java.time.LocalDateTime.now())) todayAtNine else todayAtNine.plusDays(1)
        return FinancePeriod.toMillis(target)
    }

    /** Перепланирование после перезагрузки или обновления приложения. */
    suspend fun rescheduleAll(context: Context) {
        val container = (context.applicationContext as? SkApplication)?.container ?: return
        val settings = container.finance.settings()
        if (settings.notificationsEnabled) schedule(context)
    }
}

/**
 * Проверяет наступление сроков и показывает уведомления.
 */
class FinancePaymentReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != FinancePaymentScheduler.CHECK_ACTION) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                checkDuePayments(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun checkDuePayments(context: Context) {
        val container = (context.applicationContext as? SkApplication)?.container ?: return
        val settings = container.finance.settings()
        if (!settings.notificationsEnabled) return
        if (!FinanceNotifications.notificationsEnabled(context)) return

        val today = FinancePeriod.today()
        val instances = container.financePayments.instancesBetween(
            FinancePeriod.startOfDay(
                today.minusDays(settings.remindDaysBefore.coerceAtLeast(0).toLong())
            ),
            FinancePeriod.endOfMonth(today)
        ).filter { it.status == FinancePaymentStatus.PENDING.key }

        instances.forEach { instance ->
            val due = FinancePeriod.toLocalDate(instance.dueDate)
            val remindFrom = due.minusDays(settings.remindDaysBefore.coerceAtLeast(0).toLong())
            if (today.isBefore(remindFrom) || today.isAfter(due)) return@forEach
            FinanceNotifications.notifyPayment(
                context = context,
                instanceId = instance.id,
                name = instance.name,
                amountMinor = instance.amountMinor,
                dueTitle = FinancePeriod.dayTitleShort(due)
            )
        }
    }
}
