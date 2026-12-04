package com.sk.app.data.share

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.util.Base64

/**
 * Формат обмена контентом между пользователями приложения.
 *
 * Сообщение с данными — обычный текст: его можно отправить в любой мессенджер
 * (Telegram, WhatsApp, Signal), вставить в чат или сохранить в заметки.
 * Внутри — одна строка маркера и код в Base64: так содержимое не ломается
 * форматированием мессенджера (умные кавычки, переносы строк, автоссылки).
 *
 * Человекочитаемая часть сообщения (список покупок, рецепт, цены) идёт
 * перед маркером — её читает человек, а разбирает приложение только код
 * после маркера.
 */
object ShareFormat {
    const val FORMAT = "sk-share"
    const val VERSION = 1

    /** Маркер начала машинной части сообщения. */
    const val MARKER = "SK-SHARE/1"

    /** Список покупок. */
    const val KIND_SHOPPING = "shopping"

    /** Рецепт или несколько рецептов. */
    const val KIND_RECIPE = "recipe"

    /** Цены на продукты. */
    const val KIND_PRICES = "prices"

    /**
     * Предел длины сообщения.
     *
     * Некоторые мессенджеры делят длинные сообщения на части, поэтому
     * текст должен оставаться небольшим: фотография рецепта попадает
     * в сообщение только если пакет после кодирования укладывается в предел.
     */
    const val MAX_TEXT_LENGTH = 16_000

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
}

/** Ошибка разбора сообщения — с понятным текстом для пользователя. */
class ShareFormatException(message: String) : Exception(message)

/** Что именно передаётся. */
enum class ShareKind(val code: String) {
    SHOPPING(ShareFormat.KIND_SHOPPING),
    RECIPE(ShareFormat.KIND_RECIPE),
    PRICES(ShareFormat.KIND_PRICES);

    companion object {
        fun from(code: String?): ShareKind? = entries.firstOrNull { it.code == code }
    }
}

/** Пакет данных: список покупок, рецепты или цены. */
@Serializable
data class SharePacket(
    val format: String = ShareFormat.FORMAT,
    val version: Int = ShareFormat.VERSION,
    val kind: String = ShareFormat.KIND_SHOPPING,
    /** Заголовок для предпросмотра: название списка или рецепта. */
    val title: String = "",
    val createdAt: Long = 0,
    val shopping: ShareShopping? = null,
    val recipes: List<ShareRecipe> = emptyList(),
    val prices: List<SharePrice> = emptyList()
) {
    val kindValue: ShareKind? get() = ShareKind.from(kind)
}

/** Список покупок. */
@Serializable
data class ShareShopping(
    val name: String = "",
    val items: List<ShareItem> = emptyList(),
    /** Рецепты, из которых собран список: в приложении они показываются рядом. */
    val recipes: List<ShareShoppingRecipe> = emptyList()
)

/** Позиция списка покупок. */
@Serializable
data class ShareItem(
    val name: String = "",
    /** Количество строкой: так decimal не теряет точность при переносе. */
    val quantity: String = "0",
    val unit: String = "g",
    val note: String = "",
    /** Сколько продукта уже есть дома. */
    val atHome: String = "0",
    val bought: Boolean = false,
    val packQuantity: String? = null,
    val packUnit: String? = null,
    val packPrice: String? = null,
    val actualPrice: String? = null,
    val category: String? = null
)

/** Рецепт, из которого собран список покупок. */
@Serializable
data class ShareShoppingRecipe(
    val name: String = "",
    val servings: Int = 0
)

/** Рецепт. */
@Serializable
data class ShareRecipe(
    val name: String = "",
    val description: String = "",
    val category: String? = null,
    val servings: Int = 2,
    val prepMinutes: Int = 0,
    val cookMinutes: Int = 0,
    val difficulty: String = "easy",
    val tags: List<String> = emptyList(),
    val tips: List<String> = emptyList(),
    val notes: String = "",
    val ingredients: List<ShareIngredient> = emptyList(),
    val steps: List<ShareStep> = emptyList(),
    /** Фотография рецепта в Base64 (уменьшенная копия). */
    val photo: String? = null
)

/** Ингредиент рецепта. */
@Serializable
data class ShareIngredient(
    val name: String = "",
    val quantity: String = "0",
    val unit: String = "g",
    val note: String = "",
    val optional: Boolean = false,
    val toTaste: Boolean = false
)

/** Шаг приготовления. */
@Serializable
data class ShareStep(
    val title: String = "",
    val description: String = "",
    val seconds: Int? = null,
    /** Индексы ингредиентов рецепта, используемых на этом шаге. */
    val ingredients: List<Int> = emptyList(),
    val timers: List<ShareTimer> = emptyList()
)

/** Таймер шага. */
@Serializable
data class ShareTimer(
    val name: String = "",
    val seconds: Int = 0
)

/** Цена на продукт. */
@Serializable
data class SharePrice(
    val name: String = "",
    val manufacturer: String? = null,
    val store: String? = null,
    val packQuantity: String = "1",
    val packUnit: String = "g",
    val packPrice: String? = null,
    val currency: String = "RUB"
)

/**
 * Кодирование и разбор сообщений.
 *
 * Код не зависит от Android — проверяется обычным модульным тестом.
 */
object ShareCodec {

    /** Готовит машинную часть сообщения: маркер и код. */
    fun encode(packet: SharePacket): String {
        val json = ShareFormat.json.encodeToString(SharePacket.serializer(), packet)
        val payload = Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))
        return "${ShareFormat.MARKER}\n$payload"
    }

    /** Разбирает сообщение. Возвращает null, если это не сообщение SK Recipes. */
    fun decode(text: String): SharePacket? = try {
        decodeOrThrow(text)
    } catch (_: ShareFormatException) {
        null
    }

    /**
     * Разбирает сообщение с понятной ошибкой.
     *
     * Код ищется по маркеру, поэтому перед ним может быть любой текст:
     * пересланное сообщение или превью остаются нетронутыми.
     */
    fun decodeOrThrow(text: String): SharePacket {
        val index = text.indexOf(ShareFormat.MARKER)
        if (index < 0) {
            throw ShareFormatException("В сообщении нет данных SK Recipes")
        }
        // Переносы строк убираются: мессенджер мог разбить код на строки.
        val tail = text.substring(index + ShareFormat.MARKER.length).filterNot { it.isWhitespace() }
        val packet = decodeTail(tail)
            ?: throw ShareFormatException("В сообщении нет данных SK Recipes")
        if (packet.format != ShareFormat.FORMAT) {
            throw ShareFormatException("Это не сообщение SK Recipes")
        }
        if (packet.version > ShareFormat.VERSION) {
            throw ShareFormatException(
                "Сообщение создано более новой версией приложения. Обновите приложение."
            )
        }
        if (packet.version < 1) {
            throw ShareFormatException("Неподдерживаемая версия сообщения: ${packet.version}")
        }
        return packet
    }

    /**
     * Ищет код в хвосте сообщения.
     *
     * Код идёт сразу после маркера, но мессенджер мог добавить после него
     * свой текст. Поэтому перебираются варианты длины: от самого длинного
     * к самому короткому, кратно четырём (длина блока Base64).
     */
    private fun decodeTail(tail: String): SharePacket? {
        val runs = tail.split(Regex("[^A-Za-z0-9+/=]+"))
            .filter { it.isNotEmpty() }
            .sortedByDescending { it.length }
        for (run in runs) {
            var length = (run.length / 4) * 4
            while (length >= 4) {
                val candidate = run.substring(0, length)
                val bytes = try {
                    Base64.getDecoder().decode(candidate)
                } catch (_: IllegalArgumentException) {
                    null
                }
                if (bytes != null) {
                    val json = String(bytes, Charsets.UTF_8)
                    if (json.trimStart().startsWith("{")) {
                        val packet = try {
                            ShareFormat.json.decodeFromString(SharePacket.serializer(), json)
                        } catch (_: Exception) {
                            null
                        }
                        if (packet != null) return packet
                    }
                }
                length -= 4
            }
        }
        return null
    }

    /** Количество как точное десятичное число. */
    fun parseQuantity(raw: String?): BigDecimal? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        return runCatching { BigDecimal(text.replace(',', '.')) }.getOrNull()
    }

    /** То же число строкой — без потери точности. */
    fun formatQuantity(value: BigDecimal?): String = value?.toPlainString() ?: "0"
}
