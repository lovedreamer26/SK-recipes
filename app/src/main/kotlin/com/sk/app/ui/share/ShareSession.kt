package com.sk.app.ui.share

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Сообщение, полученное из мессенджера.
 *
 * Приложение может быть выбрано получателем прямо в мессенджере: тогда
 * текст приходит в намерении и попадает сюда, а экран импорта
 * подхватывает его при открытии.
 */
class ShareSession {

    private val _pending = MutableStateFlow<String?>(null)

    /** Текст, ожидающий разбора. */
    val pending: StateFlow<String?> = _pending.asStateFlow()

    fun setPendingText(text: String?) {
        _pending.value = text?.takeIf { it.isNotBlank() }
    }

    /** Забирает текст: после этого сообщение не показывается снова. */
    fun takePendingText(): String? {
        val text = _pending.value
        _pending.value = null
        return text
    }
}
