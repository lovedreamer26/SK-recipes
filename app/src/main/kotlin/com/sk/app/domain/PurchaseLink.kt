package com.sk.app.domain

import java.util.Locale

/**
 * Работа со ссылками на товары: извлечение ссылки из текста, определение
 * площадки и нормализация для проверки дубликатов.
 *
 * Логика чистая и не зависит от Android — её можно проверить обычными
 * тестами.
 */
object PurchaseLink {

    /** Ссылка в произвольном тексте: сообщение «Поделиться», заметка, буфер обмена. */
    private val URL_PATTERN = Regex("""https?://[^\s<>"'`]+""", RegexOption.IGNORE_CASE)

    /** Адрес без схемы: «ozon.ru/product/…» — так его часто копируют. */
    private val BARE_URL_PATTERN = Regex(
        """(?<![\w@.])(?:[a-z0-9-]+\.)+[a-z]{2,}(?:/[^\s<>"'`]*)?(?:\?[^\s<>"'`]*)?(?:#[^\s<>"'`]*)?""",
        RegexOption.IGNORE_CASE
    )

    /** Параметры, которые не различают карточки одного товара. */
    private val NOISE_PARAMS = setOf(
        "from_sku", "oos_search", "from_global", "from_page", "from_widget", "sh",
        "__rr", "perehod", "short", "ref", "referrer", "source",
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id"
    )

    /**
     * Выделяет ссылку из текста.
     *
     * Возвращает `null`, если в тексте ссылок нет: выдумывать адрес нельзя.
     */
    fun extractUrl(text: String?): String? {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val match = URL_PATTERN.find(raw)
        if (match != null) {
            return match.value.trimEnd('.', ',', ';', '!', ':', ')', ']', '}', '"', '\'')
        }
        // Адрес без схемы — тоже ссылка: «ozon.ru/product/…».
        val bare = BARE_URL_PATTERN.find(raw) ?: return null
        val value = bare.value.trimEnd('.', ',', ';', '!', ':', ')', ']', '}', '"', '\'')
        return if (value.isEmpty()) null else "https://$value"
    }

    /** Площадка по адресу. */
    fun detect(url: String?): Marketplace? {
        val host = hostOf(url) ?: return null
        return when {
            host == "ozon.ru" || host.endsWith(".ozon.ru") -> Marketplace.OZON
            host == "wildberries.ru" || host.endsWith(".wildberries.ru") -> Marketplace.WILDBERRIES
            host == "market.yandex.ru" || host == "yandex.ru" || host.endsWith(".market.yandex.ru") ->
                Marketplace.YANDEX_MARKET
            host == "dns-shop.ru" || host.endsWith(".dns-shop.ru") -> Marketplace.DNS
            host == "avito.ru" || host.endsWith(".avito.ru") -> Marketplace.AVITO
            host == "mvideo.ru" || host.endsWith(".mvideo.ru") -> Marketplace.MVIDEO
            host == "aliexpress.ru" || host == "aliexpress.com" || host.endsWith(".aliexpress.com") ->
                Marketplace.ALIEXPRESS
            else -> null
        }
    }

    /**
     * Нормализованная ссылка — по ней определяются дубликаты.
     *
     * Убираются хост-префикс `www.`, пробелы, лишние параметры перехода и
     * завершающий слеш. Сокращённая ссылка `ozon.ru/t/…` нормализуется как
     * сама себя: её разворачивает в карточку только движок импорта.
     */
    fun normalize(url: String?): String {
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val withScheme = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
        val parts = runCatching { java.net.URI(withScheme) }.getOrNull() ?: return raw.lowercase(Locale.ROOT)
        var host = parts.host?.lowercase(Locale.ROOT).orEmpty()
        if (host.startsWith("www.")) host = host.removePrefix("www.")
        val path = parts.rawPath.orEmpty().trimEnd('/')
        val query = parts.rawQuery
            ?.split('&')
            ?.filter { it.isNotBlank() }
            ?.filterNot { param ->
                val key = param.substringBefore('=').lowercase(Locale.ROOT)
                key in NOISE_PARAMS
            }
            ?.sorted()
            ?.joinToString("&")
            .orEmpty()
        return buildString {
            append(host)
            append(path)
            if (query.isNotEmpty()) {
                append('?')
                append(query)
            }
        }
    }

    /**
     * Идентификатор товара из адреса.
     *
     * У Ozon это последние цифры адреса карточки, у Wildberries — набор цифр
     * в пути. Если ничего похожего нет, возвращается `null`.
     */
    fun sku(url: String?): String? {
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val withoutQuery = raw.substringBefore('?')
        val tail = Regex("""(\d{5,})/?$""").find(withoutQuery)
        if (tail != null) return tail.groupValues[1]
        val wild = Regex("""product/(\d{6,})""").find(withoutQuery)
        return wild?.groupValues?.get(1)
    }

    /** Короткая ссылка маркетплейса: `ozon.ru/t/…`. */
    fun isShortLink(url: String?): Boolean {
        val host = hostOf(url) ?: return false
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return false
        val withScheme = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
        val path = runCatching { java.net.URI(withScheme).path }.getOrNull().orEmpty()
        return host == "ozon.ru" && (path.startsWith("/t/") || path.startsWith("/link/"))
    }

    private fun hostOf(url: String?): String? {
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val withScheme = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
        return runCatching { java.net.URI(withScheme).host?.lowercase(Locale.ROOT) }.getOrNull()
    }
}
