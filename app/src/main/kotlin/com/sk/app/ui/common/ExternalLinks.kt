package com.sk.app.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Открывает внешний адрес в браузере или в приложении, которое умеет его показать.
 *
 * Приложение не обязано уметь открывать ссылки: если подходящего обработчика
 * нет, действие тихо пропускается — данные пользователя при этом не теряются.
 *
 * @param context контекст, из которого открывается ссылка.
 * @param url адрес, который нужно показать.
 */
fun openExternalUrl(context: Context, url: String) {
    if (url.isBlank()) return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Ссылку некому открыть — тихо ничего не делаем.
    }
}
