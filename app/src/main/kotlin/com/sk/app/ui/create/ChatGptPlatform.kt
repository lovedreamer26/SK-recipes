package com.sk.app.ui.create

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/** Пакеты официальных приложений ChatGPT — на разных устройствах они различаются. */
private val CHATGPT_PACKAGES = listOf("com.openai.chatgpt", "com.openai.chat")

/** Открытие официального приложения или сайта ChatGPT. */
fun openChatGpt(context: Context) {
    for (pkg in CHATGPT_PACKAGES) {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: continue
        try {
            context.startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
            // Приложение могло быть удалено после получения intent.
        } catch (_: SecurityException) {
            // Если запуск ограничен, остаётся браузер.
        }
    }
    val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://chatgpt.com/"))
    try {
        context.startActivity(webIntent)
    } catch (_: ActivityNotFoundException) {
        // Браузера нет — сообщаем пользователю.
        Toast.makeText(
            context,
            "Не найдено приложение или браузер для открытия ChatGPT",
            Toast.LENGTH_LONG
        ).show()
    }
}

/**
 * Чтение буфера обмена. Вызывается только по явному действию пользователя —
 * буфер не читается автоматически при открытии экрана.
 */
fun readClipboard(context: Context): String? {
    val manager = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}
