package com.sk.app.cooking

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import com.sk.app.MainActivity
import com.sk.app.R
import com.sk.app.SkApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Срабатывание таймера в фоне. Проверяет фактическое время окончания,
 * чтобы устаревшее срабатывание не помечало неверный таймер.
 */
class TimerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val timerId = intent.getLongExtra(EXTRA_TIMER_ID, -1L)
        if (timerId <= 0) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val container = (appContext as? SkApplication)?.container ?: return
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val timer = container.cooking.timerById(timerId)
                if (timer != null && timer.state == "running") {
                    val endsAt = timer.endsAt
                    val due = endsAt == null || endsAt <= System.currentTimeMillis() + 1_000L
                    if (due) {
                        container.cooking.stopTimer(timerId)
                        notifyFinished(appContext, container, timer.name, timer.sessionId)
                    } else {
                        TimerScheduler.schedule(appContext, timerId, endsAt ?: System.currentTimeMillis())
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun notifyFinished(
        context: Context,
        container: com.sk.app.AppContainer,
        timerName: String,
        sessionId: Long?
    ) {
        val settings = container.settings.snapshot()

        if (settings.timerNotifications && Notifications.notificationsEnabled(context)) {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_TIMER_FINISHED, timerName)
                putExtra(MainActivity.EXTRA_SESSION_ID, sessionId ?: -1L)
            }
            val pending = PendingIntent.getActivity(
                context,
                timerName.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, Notifications.CHANNEL_TIMERS)
                .setSmallIcon(R.drawable.ic_notification_timer)
                .setContentTitle("Таймер завершён")
                .setContentText(timerName)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build()
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.notify(timerName.hashCode(), notification)
        }

        if (settings.timerSound) playSound(context)
        if (settings.timerVibration) vibrate(context)
    }

    private fun playSound(context: Context) {
        val uri: Uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: return
        try {
            val player = android.media.MediaPlayer()
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .build()
            )
            player.setDataSource(context, uri)
            player.setOnPreparedListener { it.start() }
            player.setOnErrorListener { _, _, _ -> true }
            player.prepareAsync()
        } catch (_: Exception) {
            // Звук не критичен для работы таймера.
        }
    }

    private fun vibrate(context: Context) {
        val vibrator = context.getSystemService(Vibrator::class.java) ?: return
        if (!vibrator.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400), 0)
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 400, 200, 400), 0)
            }
        } catch (_: Exception) {
            // Вибрация не критична.
        }
    }

    companion object {
        const val EXTRA_TIMER_ID = "timer_id"
    }
}
