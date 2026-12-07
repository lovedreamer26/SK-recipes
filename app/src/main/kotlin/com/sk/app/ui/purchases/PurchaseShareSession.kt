package com.sk.app.ui.purchases

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Сессия обмена для раздела «Покупки».
 *
 * Ссылка, полученная из меню «Поделиться», кладётся сюда: экран импорта
 * забирает её при открытии. Ссылка может быть длинной, поэтому в маршрут
 * навигации она не помещается — передаётся через сеанс.
 */
class PurchaseShareSession {

    private val _pendingLink = MutableStateFlow<String?>(null)

    /** Ссылка, ожидающая импорта. */
    val pendingLink = _pendingLink.asStateFlow()

    fun setPendingLink(text: String?) {
        _pendingLink.value = text?.takeIf { it.isNotBlank() }
    }

    /** Забрать ссылку: повторное открытие экрана не должно импортировать её снова. */
    fun consumePendingLink(): String? {
        val text = _pendingLink.value
        _pendingLink.value = null
        return text
    }
}
