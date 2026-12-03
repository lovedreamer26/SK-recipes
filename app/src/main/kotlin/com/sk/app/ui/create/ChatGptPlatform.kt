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
    // Сначала пробуем штатное разрешение ссылки системой.
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("chatgpt://")))
        return
    } catch (_: ActivityNotFoundException) {
        // Ссылка не обработана — пробуем известные пакеты вручную.
    }
    for (pkg in CHATGPT_PACKAGES) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("chatgpt://")).apply {
                setPackage(pkg)
            }
            context.startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
            // Приложение не установлено — пробуем следующий вариант.
        }
    }
    val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://chat.openai.com/"))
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
