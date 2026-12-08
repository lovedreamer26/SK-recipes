package com.sk.app.data.import

import com.sk.app.domain.Marketplace
import com.sk.app.domain.PurchaseLink
import com.sk.app.domain.PurchasePrice
import com.sk.app.domain.PurchasePriceKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal

/**
 * Разбор объявления Авито.
 *
 * Данные объявления лежат в `window.__initialData__`: оттуда берутся
 * название, цена, описание, все фотографии, характеристики, состояние,
 * город, продавец, дата публикации и возможность доставки.
 *
 * Если данных нет, используются мета-теги Open Graph: у Авито они заполнены
 * даже тогда, когда основной блок недоступен.
 *
 * Контактные данные продавца не читаются: по требованиям приложение их не
 * собирает.
 *
 * Разбор чистый: проверяется обычными тестами на сохранённых страницах.
 */
object AvitoParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val META_TAG = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val TITLE_TAG = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val H1_TAG = Regex("<h1[^>]*>(.*?)</h1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    /**
     * Признаки того, что объявление удалено, скрыто или закрыто.
     *
     * Проверяются по заголовку страницы и по отдельным фразам в тексте: у
     * недоступного объявления Авито показывает свою служебную страницу.
     */
    private val REMOVED_TITLE_MARKERS = listOf(
        "объявление не посмотреть",
        "объявление не найдено",
        "объявление больше не существует",
        "объявление закрыто",
        "объявление удалено",
        "страница не найдена"
    )

    private val REMOVED_TEXT_MARKERS = listOf(
        "объявление больше не существует",
        "страница не найдена",
        "вы не можете посмотреть это объявление"
    )

    /** Данные объявления в исходном HTML страницы. */
    private val INITIAL_DATA = Regex(
        """window\.__initialData__\s*=\s*"((?:[^"\\]|\\.)*)";""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    /**
     * Данные объявления из блока `window.__initialData__`.
     *
     * Блок лежит в исходном HTML страницы: строковое значение разворачивается
     * в JSON. Это запасной путь на случай, если разбор не удался на странице.
     */
    fun extractInitialData(html: String): JsonObject? {
        if (html.isBlank()) return null
        val match = INITIAL_DATA.find(html) ?: return null
        val text = unescapeJs(match.groupValues[1])
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null
        val item = root["item"] as? JsonObject ?: return null
        val data = item["item"] as? JsonObject ?: return null
        return normalize(data)
    }

    /**
     * Приведение сырого блока объявления к компактному виду.
     *
     * В исходных данных поля лежат по уровням вложенности: цена — внутри
     * `price`, продавец — внутри `seller`. Здесь они собираются в один
     * объект, одинаковый для всех источников.
     */
    fun normalize(item: JsonObject): JsonObject {
        val out = linkedMapOf<String, JsonElement>()
        out["title"] = item["title"] ?: JsonPrimitive("")
        out["description"] = item["description"] ?: JsonPrimitive("")
        out["address"] = item["address"] ?: JsonPrimitive("")
        out["userType"] = item["userType"] ?: JsonPrimitive("")
        out["time"] = item["time"] ?: JsonPrimitive(0)
        out["id"] = item["id"] ?: JsonPrimitive(0)

        val price = item["price"] as? JsonObject
        out["priceValue"] = price?.get("value") ?: JsonPrimitive("")
        out["priceOld"] = price?.get("value_old") ?: JsonPrimitive("")

        val breadcrumbs = item["breadcrumbs"] as? JsonArray
        out["cats"] = JsonArray(
            (breadcrumbs ?: JsonArray(emptyList())).map { element ->
                val crumb = element as? JsonObject
                JsonArray(
                    listOf(
                        JsonPrimitive((crumb?.get("name") as? JsonPrimitive)?.content.orEmpty()),
                        JsonPrimitive((crumb?.get("url") as? JsonPrimitive)?.content.orEmpty())
                    )
                )
            }
        )

        out["images"] = item["images"] ?: JsonArray(emptyList())
        val parameters = item["parameters"] as? JsonObject
        out["params"] = parameters?.get("flat") ?: JsonArray(emptyList())

        val seller = item["seller"] as? JsonObject
        out["sellerName"] = seller?.get("name") ?: JsonPrimitive("")
        out["sellerProfile"] = seller?.get("profileType") ?: JsonPrimitive("")
        val rating = seller?.get("rating") as? JsonObject
        out["sellerScore"] = rating?.get("score") ?: JsonPrimitive("")
        out["sellerRatingText"] = rating?.get("text") ?: JsonPrimitive("")

        val sellerAddress = item["sellerAddressInfo"] as? JsonObject
        out["delivery"] = sellerAddress?.get("isWithDelivery") ?: JsonPrimitive("")
        return JsonObject(out)
    }

    /** Разворачивание строковых escape-последовательностей JavaScript. */
    private fun unescapeJs(text: String): String {
        val out = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            val char = text[index]
            if (char != '\\' || index + 1 >= text.length) {
                out.append(char)
                index++
                continue
            }
            when (val next = text[index + 1]) {
                '"' -> { out.append('"'); index += 2 }
                '\\' -> { out.append('\\'); index += 2 }
                '/' -> { out.append('/'); index += 2 }
                'n' -> { out.append('\n'); index += 2 }
                'r' -> { out.append('\r'); index += 2 }
                't' -> { out.append('\t'); index += 2 }
                'u' -> {
                    val code = text.substring(index + 2, minOf(index + 6, text.length)).toIntOrNull(16)
                    if (code != null) {
                        out.append(code.toChar())
                        index += 6
                    } else {
                        out.append(char)
                        index++
                    }
                }

                else -> { out.append(char); index++ }
            }
        }
        return out.toString()
    }

    /**
     * Разбор объявления.
     *
     * @param html отрисованный HTML страницы.
     * @param pageText видимый текст страницы.
     * @param finalUrl адрес, на котором страница оказалась.
     * @param sourceUrl исходная ссылка.
     * @param metas мета-теги страницы.
     * @param avito блок данных объявления из `window.__initialData__`.
     * @param images фотографии, собранные из отрисованной страницы.
     */
    fun parse(
        html: String = "",
        pageText: String = "",
        finalUrl: String = "",
        sourceUrl: String = "",
        metas: Map<String, String> = emptyMap(),
        avito: JsonObject? = null,
        images: List<String> = emptyList()
    ): ImportedProduct {
        val pageTitle = TITLE_TAG.find(html)?.groupValues?.get(1)?.let(::decodeEntities)?.trim().orEmpty()
        val h1 = H1_TAG.find(html)?.groupValues?.get(1)?.let(::stripTags)?.let(::decodeEntities)?.trim().orEmpty()

        // Мета-теги страницы — запасной источник, если подсказки не собрались.
        val allMetas = HtmlMetas.extract(html) + metas

        val ogTitle = allMetas["og:title"]?.let(::decodeEntities)
        val ogImage = allMetas["og:image"]
        val ogDescription = allMetas["og:description"]?.let(::decodeEntities)
        val ogSiteName = allMetas["og:site_name"]?.takeIf { it.isNotBlank() }
        val ogPrice = allMetas["product:price:amount"]?.toBigDecimalOrNull()
        val ogCurrency = allMetas["product:price:currency"]?.takeIf { it.isNotBlank() }

        // Данные объявления: сначала из отрисованной страницы, затем из её
        // исходного HTML — там блок `window.__initialData__` лежит строкой.
        val fromPage = avito?.takeIf { it.isNotEmpty() }
        val fromHtml = if (fromPage == null) extractInitialData(html) else null
        val data = fromPage ?: fromHtml
        var title = data?.string("title").orEmpty()
        var source = if (title.isNotBlank()) {
            if (fromPage != null) "initial-data" else "html-initial-data"
        } else {
            ""
        }
        if (title.isBlank()) {
            val candidate = when {
                h1.isNotBlank() -> h1
                !ogTitle.isNullOrBlank() -> ogTitle
                else -> ""
            }
            if (candidate.isNotBlank()) {
                title = decodeEntities(candidate)
                source = if (h1.isNotBlank()) "h1" else "open-graph"
            }
        }
        if (title.isBlank() && pageTitle.isNotBlank()) {
            title = pageTitle
            source = "page-title"
        }

        val description = data?.string("description").orEmpty()
            .ifBlank { ogDescription.orEmpty() }

        val priceAmount = data?.string("priceValue")?.toPriceAmount() ?: ogPrice
        val oldAmount = data?.string("priceOld")?.toPriceAmount()
        val currency = ogCurrency ?: "RUB"
        // Цена со скидкой — та, что была до скидки: она больше актуальной.
        val discountAmount = oldAmount?.takeIf { priceAmount != null && it > priceAmount }

        val params = data?.pairs("params").orEmpty()
        val characteristics = params
            .filter { it.first.isNotBlank() && it.second.isNotBlank() }
            .associate { it.first to it.second }

        val photoList = data?.stringList("images").orEmpty()
            .ifEmpty { images.filter { it.startsWith("http") } }
        val mainImage = photoList.firstOrNull()
            ?: ogImage?.takeIf { !it.contains("logo", ignoreCase = true) }

        val address = data?.string("address").orEmpty()
        val city = address.substringBefore(',').trim().takeIf { it.isNotBlank() }
        val category = data?.pairs("cats")
            ?.mapNotNull { (name, url) ->
                if (url.contains("params%5B") || url.contains("params[")) null else name
            }
            ?.filter { it.isNotBlank() }
            ?.joinToString(" → ")
            ?.takeIf { it.isNotBlank() }

        val condition = characteristics.entries
            .firstOrNull { it.key.trim().equals("Состояние", ignoreCase = true) }
            ?.value?.takeIf { it.isNotBlank() }

        val sellerType = when (data?.string("userType")?.trim()?.lowercase()) {
            "company" -> "Компания"
            "private", "person" -> "Частное лицо"
            else -> when (data?.string("sellerProfile")?.trim()?.lowercase()) {
                "company" -> "Компания"
                "private", "person" -> "Частное лицо"
                else -> null
            }
        }

        val delivery = when (data?.string("delivery")?.trim()?.lowercase()) {
            "true" -> "Доставка доступна"
            "false" -> "Без доставки"
            else -> null
        }

        val publishedAt = data?.long("time")?.takeIf { it > 0 }?.times(1000L)
        val listingId = data?.long("id")?.takeIf { it > 0 }?.toString()
            ?: PurchaseLink.sku(sourceUrl.ifBlank { finalUrl })

        val rating = data?.string("sellerScore")?.replace(',', '.')?.toDoubleOrNull()
        val reviewCount = parseReviews(data?.string("sellerRatingText"))

        val removed = REMOVED_TITLE_MARKERS.any { title.contains(it, ignoreCase = true) } ||
            REMOVED_TEXT_MARKERS.any { pageText.contains(it, ignoreCase = true) }

        return ImportedProduct(
            title = title,
            shopName = ogSiteName ?: "Авито",
            marketplace = Marketplace.AVITO.id,
            url = sourceUrl.ifBlank { finalUrl },
            finalUrl = finalUrl.ifBlank { sourceUrl },
            sku = listingId,
            price = PurchasePrice(priceAmount, currency, PurchasePriceKind.NORMAL),
            discountPrice = PurchasePrice(discountAmount, currency, PurchasePriceKind.DISCOUNT),
            cardPrice = PurchasePrice.unknown(currency = currency, kind = PurchasePriceKind.CARD),
            mainImageUrl = mainImage,
            extraImageUrls = photoList.drop(1).filter { it.startsWith("http") }.distinct(),
            description = description,
            characteristics = characteristics,
            category = category,
            manufacturer = characteristics.entries
                .firstOrNull { it.key.trim().equals("Производитель", ignoreCase = true) }
                ?.value?.takeIf { it.isNotBlank() },
            sellerName = data?.string("sellerName")?.takeIf { it.isNotBlank() },
            rating = rating,
            reviewCount = reviewCount,
            condition = condition,
            city = city,
            sellerType = sellerType,
            publishedAt = publishedAt,
            delivery = delivery,
            listingStatus = if (removed) "Объявление удалено" else null,
            source = source.ifBlank { "html" }
        )
    }

    /** Число отзывов из подписи продавца: «388 отзывов», «1,4k отзывов». */
    fun parseReviews(text: String?): Int? {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val match = Regex("""([\d.,\s]+)\s*(k|м|тыс)?\s*отзыв""", RegexOption.IGNORE_CASE).find(raw)
            ?: return null
        val digits = match.groupValues[1].replace(",", ".").replace(" ", "").trim()
        val suffix = match.groupValues[2].lowercase()
        val value = digits.toDoubleOrNull() ?: return null
        val number = when (suffix) {
            "k", "м", "тыс" -> value * 1000
            else -> value
        }
        return number.toInt()
    }

    // ---------------------------------------------------------------- служебное

    private fun JsonObject.string(key: String): String? {
        val value = this[key] ?: return null
        if (value is JsonNull) return null
        if (value is JsonPrimitive) return value.content.takeIf { it.isNotBlank() }
        return null
    }

    private fun JsonObject.long(key: String): Long? {
        val value = this[key] ?: return null
        if (value is JsonPrimitive) return value.content.trim().toLongOrNull()
        return null
    }

    private fun JsonObject.stringList(key: String): List<String> {
        val value = this[key] ?: return emptyList()
        if (value !is JsonArray) return emptyList()
        return value.mapNotNull { element ->
            when (element) {
                is JsonPrimitive -> element.content.takeIf { it.isNotBlank() }
                // Фотографии приходят картой «размер — адрес»: берём самый крупный.
                is JsonObject -> element.values
                    .filterIsInstance<JsonPrimitive>()
                    .maxByOrNull { sizeOf(it.content) }
                    ?.content
                    ?.takeIf { it.isNotBlank() }

                else -> null
            }
        }
    }

    /** Ширина фотографии из её адреса: «…/1280x413/…» или «…_1280x413.…». */
    private fun sizeOf(url: String): Int =
        Regex("""(\d{2,5})x(\d{2,5})""").find(url)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    /** Пары «значение — подпись» из массива пар или массива объектов. */
    private fun JsonObject.pairs(key: String): List<Pair<String, String>> {
        val value = this[key] ?: return emptyList()
        if (value !is JsonArray) return emptyList()
        return value.mapNotNull { element ->
            when (element) {
                is JsonArray -> {
                    val first = (element.getOrNull(0) as? JsonPrimitive)?.content.orEmpty()
                    val second = (element.getOrNull(1) as? JsonPrimitive)?.content.orEmpty()
                    first to second
                }

                is JsonObject -> {
                    val first = (element["title"] as? JsonPrimitive)?.content
                        ?: (element["name"] as? JsonPrimitive)?.content
                        ?: ""
                    val second = (element["description"] as? JsonPrimitive)?.content
                        ?: (element["value"] as? JsonPrimitive)?.content
                        ?: ""
                    first to second
                }

                else -> null
            }
        }
    }

    /**
     * Число из строки цены.
     *
     * У объявления цена может быть диапазоном («12 750 — 15 000»): берётся
     * нижняя граница — именно её показывают как цену товара.
     */
    private fun String.toPriceAmount(): BigDecimal? {
        val match = Regex("""\d[\d\s\u00A0\u2009]*""").find(this) ?: return null
        val digits = match.value.filter { it.isDigit() }
        if (digits.isEmpty()) return null
        return digits.toBigDecimalOrNull()
    }

    private fun stripTags(html: String): String =
        html.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ")

    private fun decodeEntities(value: String): String = value
        .replace("&quot;", "\"")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
        .replace("&#160;", " ")
        .replace("&laquo;", "«")
        .replace("&raquo;", "»")
        .replace("&mdash;", "—")
}
