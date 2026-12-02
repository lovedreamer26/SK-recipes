package com.sk.app.cooking

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.sk.app.SkApplication

/**
 * Планирование кухонных таймеров через AlarmManager.
 * Хранится абсолютное время окончания — отсчёт корректен после перезапуска процесса.
 */
object TimerScheduler {

    private const val ACTION = "com.sk.app.TIMER_ALARM"

    fun schedule(context: Context, timerId: Long, endsAt: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
            action = ACTION
            putExtra(TimerAlarmReceiver.EXTRA_TIMER_ID, timerId)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            timerId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = endsAt
        try {
            if (canScheduleExact(alarmManager)) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                // Без разрешения на точные будильники — приблизительное срабатывание.
                alarmManager.setWindow(AlarmManager.RTC_WAKEUP, triggerAt, 60_000L, pending)
            }
        } catch (_: SecurityException) {
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, triggerAt, 60_000L, pending)
        }
    }

    fun cancel(context: Context, timerId: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
            action = ACTION
            putExtra(TimerAlarmReceiver.EXTRA_TIMER_ID, timerId)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            timerId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pending)
    }

    /** Есть ли право на точные будильники (Android 12+). */
    fun canScheduleExact(alarmManager: AlarmManager): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

    fun canScheduleExact(context: Context): Boolean {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        return canScheduleExact(alarmManager)
    }

    /** Перепланирование всех активных таймеров (после перезагрузки или обновления приложения). */
    suspend fun rescheduleAll(context: Context) {
        val container = (context.applicationContext as? SkApplication)?.container ?: return
        container.cooking.runningTimers().forEach { timer ->
            timer.endsAt?.let { schedule(context, timer.id, it) }
        }
    }
}
