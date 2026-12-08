package com.sk.app.data.import

import android.util.Log
import com.sk.app.domain.Marketplace

/**
 * Адаптер DNS.
 *
 * Карточка читается через браузерный движок: обычный HTTP-запрос к DNS
 * возвращает отказ, а не карточку товара.
 *
 * Полные технические характеристики DNS лежат на отдельной подстранице,
 * которая подключается к карточке скриптом страницы. Подстраница открывается
 * тем же браузерным движком — это обычная публичная страница товара.
 */
class DnsAdapter(private val renderer: BrowserPageRenderer) : MarketplaceAdapter {

    override val marketplace: Marketplace = Marketplace.DNS

    override suspend fun fetch(url: String): ImportedProduct {
        val page = renderer.render(url, desktop = false)
        if (PageLimits.isLimited(page, Marketplace.DNS)) {
            throw RateLimitException(
                "DNS временно ограничивает количество запросов. " +
                    "Подождите несколько минут и повторите импорт."
            )
        }

        val characteristics = loadCharacteristics(page)
        return DnsParser.parse(
            html = page.html,
            pageText = page.pageText,
            finalUrl = page.finalUrl.ifBlank { url },
            sourceUrl = url,
            metas = page.metaTags(),
            jsonLdBlocks = page.hintList("jsonLd"),
            images = page.hintList("images"),
            priceText = page.hint("priceText").orEmpty(),
            warranty = page.hint("warranty")?.trim()?.takeIf { it.isNotBlank() },
            code = page.hint("code")?.trim()?.takeIf { it.isNotBlank() },
            characteristics = characteristics
        )
    }

    /**
     * Характеристики товара.
     *
     * DNS подгружает полный список характеристик отдельным запросом и вставляет
     * его в карточку. Если страница успела догрузить блок, он разбирается из
     * самой карточки — лишнего запроса не делается. Если блок не появился,
     * характеристики запрашиваются отдельно по адресу, который страница сама
     * указывает.
     *
     * Короткие характеристики из верхней части карточки («Процессор», «Память»)
     * доступны всегда: они дополняют полный список.
     */
    private suspend fun loadCharacteristics(page: RenderedPage): Map<String, String> {
        val result = linkedMapOf<String, String>()
        result.putAll(DnsCharacteristicsParser.keySpecs(page.html))

        val fromPage = page.hint("charsHtml").orEmpty()
            .takeIf { it.isNotBlank() }
            ?.let { DnsCharacteristicsParser.parseHtml(it) }
            .orEmpty()
        if (fromPage.isNotEmpty()) {
            result.putAll(fromPage)
            return result
        }

        result.putAll(loadCharacteristicsSubpage(page))
        return result
    }

    /**
     * Полные характеристики с подстраницы товара.
     *
     * Если подстраница недоступна, импорт не прерывается: карточка сохраняется
     * с теми данными, что есть.
     */
    private suspend fun loadCharacteristicsSubpage(page: RenderedPage): Map<String, String> {
        val path = page.hint("charsUrl")?.trim().orEmpty()
        if (path.isEmpty()) return emptyMap()
        val url = if (path.startsWith("http")) path else "https://www.dns-shop.ru$path"
        val charsPage = runCatching { renderer.render(url, desktop = false) }.getOrNull() ?: return emptyMap()
        if (PageLimits.isLimited(charsPage, Marketplace.DNS)) {
            Log.i(TAG, "Подстраница характеристик недоступна: $url")
            return emptyMap()
        }
        return DnsCharacteristicsParser.parseHtml(charsPage.html)
    }

    companion object {
        private const val TAG = "DnsAdapter"
    }
}

/**
 * Разбор характеристик DNS.
 *
 * Полный список страница отдаёт двумя способами: обычной разметкой
 * «название — значение» и данными в скрипте. Разбираются оба варианта.
 *
 * Короткие характеристики из верхней части карточки («Процессор», «Память»,
 * «Видеокарта») доступны всегда, даже когда полный список не загрузился.
 */
object DnsCharacteristicsParser {

    private val ROW = Regex(
        """<div[^>]*class="[^"]*product-characteristic__title[^"]*"[^>]*>(.*?)</div>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    private val VALUE = Regex(
        """<div[^>]*class="[^"]*product-characteristic__value[^"]*"[^>]*>(.*?)</div>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    /** Короткие характеристики карточки: заголовок и значение рядом. */
    private val SPECS = Regex(
        """<div[^>]*class="[^"]*product-card-top__specs-item-title[^"]*"[^>]*>(.*?)</div>\s*""" +
            """<div[^>]*class="[^"]*product-card-top__specs-item-content[^"]*"[^>]*>(.*?)</div>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    /** Пары «название — значение» из скрипта страницы. */
    private val SCRIPT_PAIR = Regex(
        """\{\s*"title"\s*:\s*"([^"]{1,80})"\s*,\s*"value"\s*:\s*"([^"]{0,200})"\s*}"""
    )

    private val SCRIPT_PAIR_REVERSED = Regex(
        """\{\s*"name"\s*:\s*"([^"]{1,80})"\s*,\s*"value"\s*:\s*"([^"]{0,200})"\s*}"""
    )

    /** Разбор подстраницы характеристик. */
    fun parse(page: RenderedPage): Map<String, String> = parseHtml(page.html)

    /** Разбор HTML с характеристиками. */
    fun parseHtml(html: String): Map<String, String> {
        val result = linkedMapOf<String, String>()

        // 1. Разметка страницы: заголовок и значение идут рядом.
        val titles = ROW.findAll(html).map { stripTags(it.groupValues[1]).trim() }.toList()
        val values = VALUE.findAll(html).map { stripTags(it.groupValues[1]).trim() }.toList()
        if (titles.isNotEmpty() && titles.size == values.size) {
            titles.forEachIndexed { index, title ->
                val value = values[index]
                if (title.isNotEmpty() && value.isNotEmpty()) result[title] = value
            }
        }

        // 2. Данные в скрипте страницы.
        if (result.isEmpty()) {
            for (match in SCRIPT_PAIR.findAll(html)) {
                val title = decode(match.groupValues[1])
                val value = decode(match.groupValues[2])
                if (title.isNotBlank() && value.isNotBlank()) result[title] = value
            }
        }
        if (result.isEmpty()) {
            for (match in SCRIPT_PAIR_REVERSED.findAll(html)) {
                val title = decode(match.groupValues[1])
                val value = decode(match.groupValues[2])
                if (title.isNotBlank() && value.isNotBlank()) result[title] = value
            }
        }
        return result
    }

    /** Короткие характеристики из верхней части карточки. */
    fun keySpecs(html: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        if (html.isBlank()) return result
        for (match in SPECS.findAll(html)) {
            val title = decode(stripTags(match.groupValues[1]))
            val value = decode(stripTags(match.groupValues[2]))
            if (title.isNotBlank() && value.isNotBlank()) result[title] = value
        }
        return result
    }

    private fun stripTags(value: String): String =
        value.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()

    private fun decode(value: String): String = value
        .replace("\\u002F", "/")
        .replace("\\\"", "\"")
        .replace("&quot;", "\"")
        .replace("&amp;", "&")
        .replace("&nbsp;", " ")
        .trim()
}

/**
 * Адаптер Авито.
 *
 * Объявление читается через браузерный движок: обычный HTTP-запрос к Авито
 * возвращает отказ («Доступ ограничен: проблема с IP»).
 *
 * Данные объявления берутся из `window.__initialData__`. Контактные данные
 * продавца не собираются.
 */
class AvitoAdapter(private val renderer: BrowserPageRenderer) : MarketplaceAdapter {

    override val marketplace: Marketplace = Marketplace.AVITO

    override suspend fun fetch(url: String): ImportedProduct {
        val page = renderer.render(url, desktop = false)
        if (PageLimits.isLimited(page, Marketplace.AVITO)) {
            throw RateLimitException(
                "Авито временно ограничивает количество запросов с этого устройства. " +
                    "Подождите и повторите импорт."
            )
        }

        val data = page.hintObject("avito")
        return AvitoParser.parse(
            html = page.html,
            pageText = page.pageText,
            finalUrl = page.finalUrl.ifBlank { url },
            sourceUrl = url,
            metas = page.metaTags(),
            avito = data,
            images = page.hintList("images")
        )
    }
}

/**
 * Проверка того, что площадка ограничила доступ.
 *
 * Ограничение — часть правил площадки. Обходить его нельзя: приложение
 * сообщает о паузе и предлагает повторить позже.
 */
object PageLimits {

    private val DNS_MARKERS = listOf(
        "http 403",
        "доступ к сайту",
        "access denied",
        "antibot",
        "qrator",
        "запрещено"
    )

    private val AVITO_MARKERS = listOf(
        "доступ ограничен",
        "проблема с ip",
        "antibot",
        "вы не можете посмотреть",
        "подтвердите, что запросы настоящие"
    )

    /** Ограничила ли площадка доступ к странице. */
    fun isLimited(page: RenderedPage, marketplace: Marketplace): Boolean {
        val title = page.hint("title")?.lowercase().orEmpty()
        val text = page.pageText.lowercase()
        val html = page.html.take(4000).lowercase()
        val markers = when (marketplace) {
            Marketplace.DNS -> DNS_MARKERS
            Marketplace.AVITO -> AVITO_MARKERS
            else -> emptyList()
        }
        if (markers.any { title.startsWith(it) }) return true
        if (markers.any { text.contains(it) }) return true
        return markers.any { html.contains(it) }
    }
}
