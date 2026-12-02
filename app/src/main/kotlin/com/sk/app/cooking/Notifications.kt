package com.sk.app.cooking

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

object Notifications {

    const val CHANNEL_TIMERS = "sk_timers"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_TIMERS,
            context.getString(com.sk.app.R.string.notification_channel_timers_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(com.sk.app.R.string.notification_channel_timers_desc)
            enableVibration(true)
            setSound(null, null) // звук воспроизводится настройками приложения
        }
        manager.createNotificationChannel(channel)
    }

    /** Разрешены ли уведомления пользователем. */
    fun notificationsEnabled(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.areNotificationsEnabled()
    }
}
