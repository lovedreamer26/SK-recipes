package com.sk.app.data.import

import com.sk.app.domain.Marketplace
import com.sk.app.domain.PurchasePrice
import com.sk.app.domain.PurchasePriceKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.math.BigDecimal

/**
 * Разбор карточки товара Ozon.
 *
 * Данные берутся из отрисованной страницы (её отдаёт браузерный движок) и
 * разбираются в порядке убывания достоверности:
 *
 * 1. JSON-LD `Product` — название, цена, валюта, артикул, бренд, фото,
 *    описание, рейтинг, отзывы и характеристики (`additionalProperty`);
 * 2. Open Graph — запасной вариант для фото и описания;
 * 3. заголовок страницы Ozon и `h1` — если JSON-LD нет;
 * 4. текст страницы — цена по карте и цена со скидкой.
 *
 * Разбор чистый: проверяется обычными тестами на сохранённых страницах.
 */
object OzonParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val META_TAG = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val TITLE_TAG = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val H1_TAG = Regex("<h1[^>]*>(.*?)</h1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val JSON_LD = Regex(
        "<script[^>]*type\\s*=\\s*[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val OZON_TITLE_SUFFIX = Regex("""^(.*?)\s*купить\s+на\s+OZON.*$""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val TITLE_SKU = Regex("""\((\d{5,})\)""")
    private val PRICE_WITH_LABEL = Regex("""([0-9][0-9\s  ]?[0-9\s  ]*)\s*₽""")
    private val CARD_LABEL = Regex("""(с\s+Ozon\s+Карт|Картой|по\s+карте)""", RegexOption.IGNORE_CASE)
    private val DISCOUNT_LABEL = Regex("""(акци|скидк|Цена\s+по\s+акции|специальная\s+цена)""", RegexOption.IGNORE_CASE)

    /**
     * Разбор страницы товара.
     *
     * @param html отрисованный HTML страницы.
     * @param pageText видимый текст страницы — по нему ищутся цены по карте и со скидкой.
     * @param finalUrl адрес, на котором страница оказалась (после сокращённой ссылки).
     * @param liteTitle название из «облегчённой» карточки «товар отсутствует».
     * @param domImages фотографии, собранные из отрисованной страницы.
     */
    fun parse(
        html: String,
        pageText: String = "",
        finalUrl: String = "",
        liteTitle: String? = null,
        galleryImages: List<String> = emptyList(),
        liteImages: List<String> = emptyList(),
        sourceUrl: String = ""
    ): ImportedProduct {
        val metas = extractMetas(html)
        val pageTitle = TITLE_TAG.find(html)?.groupValues?.get(1)?.let(::decodeEntities)?.trim().orEmpty()
        val h1 = H1_TAG.find(html)?.groupValues?.get(1)?.let(::stripTags)?.let(::decodeEntities)?.trim().orEmpty()

        var title = ""
        var source = ""
        var sku: String? = null
        var description = ""
        var image: String? = null
        var images: List<String> = emptyList()
        var brand: String? = null
        var rating: Double? = null
        var reviewCount: Int? = null
        var characteristics: Map<String, String> = emptyMap()
        var jsonLdPrice: BigDecimal? = null
        var currency = "RUB"

        // 1. JSON-LD Product
        for (block in JSON_LD.findAll(html).map { it.groupValues[1] }) {
            val element = runCatching { json.parseToJsonElement(block.trim()) }.getOrNull() ?: continue
            val product = findProduct(element) ?: continue
            title = product.string("name")?.takeIf { it.isNotBlank() } ?: title
            if (title.isNotBlank()) source = "json-ld"
            sku = product.string("sku") ?: product.string("mpn") ?: sku
            description = product.string("description")?.let(::decodeEntities).orEmpty().ifBlank { description }
            brand = product.brandName() ?: brand

            val offers = product.objectValue("offers")
            if (offers != null) {
                val priceText = offers.string("price") ?: offers.string("lowPrice")
                jsonLdPrice = priceText?.toBigDecimalOrNull() ?: jsonLdPrice
                currency = offers.string("priceCurrency")?.takeIf { it.isNotBlank() } ?: currency
            }

            val ratingObject = product.objectValue("aggregateRating")
            if (ratingObject != null) {
                rating = ratingObject.string("ratingValue")?.replace(',', '.')?.toDoubleOrNull() ?: rating
                reviewCount = ratingObject.string("reviewCount")?.replace(" ", "")?.toIntOrNull() ?: reviewCount
            }

            val imageValues = product.stringList("image")
            if (imageValues.isNotEmpty()) {
                images = imageValues
                image = imageValues.firstOrNull { it.startsWith("http") }
            }

            characteristics = product.characteristics().ifEmpty { characteristics }
        }

        // 2. Open Graph
        val ogTitle = metas["og:title"]?.let(::decodeEntities)
        val ogImage = metas["og:image"]
        val ogDescription = metas["og:description"]?.let(::decodeEntities)
        val siteName = metas["og:site_name"]
        val ogPrice = metas["product:price:amount"]?.toBigDecimalOrNull()
        val ogCurrency = metas["product:price:currency"]

        if (title.isBlank()) {
            val fromTitle = OZON_TITLE_SUFFIX.find(pageTitle)?.groupValues?.get(1)?.trim().orEmpty()
            val candidate = when {
                !liteTitle.isNullOrBlank() -> liteTitle
                fromTitle.isNotBlank() -> fromTitle
                h1.isNotBlank() -> h1
                else -> ogTitle.orEmpty()
            }
            if (candidate.isNotBlank()) {
                title = decodeEntities(candidate)
                source = when {
                    !liteTitle.isNullOrBlank() -> "lite-card"
                    fromTitle.isNotBlank() -> "ozon-title"
                    h1.isNotBlank() -> "h1"
                    else -> "open-graph"
                }
            }
        }
        if (sku == null) {
            TITLE_SKU.find(pageTitle)?.groupValues?.get(1)?.let { sku = it }
        }
        // Артикул в скобках убирается из названия: он хранится отдельно.
        TITLE_SKU.find(title)?.let { match ->
            if (sku == null) sku = match.groupValues[1]
            title = title.replace(match.value, "").trim().trimEnd('(', ')', ' ').trim()
        }
        // Артикул есть и в самом адресе карточки — он точно принадлежит этому товару.
        if (sku == null) {
            com.sk.app.domain.PurchaseLink.sku(sourceUrl.ifBlank { finalUrl })?.let { sku = it }
        }
        if (description.isBlank() && !ogDescription.isNullOrBlank()) description = ogDescription
        // Общее SEO-описание Ozon («купите на OZON по выгодным ценам») к товару
        // отношения не имеет — в карточку оно не попадает.
        if (isGenericDescription(description)) description = ""
        if (image == null && !ogImage.isNullOrBlank() && !ogImage.contains("logo", ignoreCase = true)) {
            image = ogImage
            images = listOf(ogImage)
        }
        // Галерея карточки — фотографии самого товара; лёгкая карточка — её запасной вариант.
        val ownPhotos = (galleryImages + liteImages).distinct().filter { it.startsWith("http") }
        if (ownPhotos.isNotEmpty()) {
            if (image == null) image = ownPhotos.first()
            images = (listOfNotNull(image) + ownPhotos).distinct()
        }
        // Ozon уводит на страницу поиска, когда карточка недоступна. На ней
        // показывается товар, чей артикул совпадает с запрошенным, — его
        // фотографии и берутся первыми.
        val skuPhotos = images.filter { photo ->
            sku != null && photo.contains(sku) && !photo.contains("logo", ignoreCase = true)
        }
        if (skuPhotos.isNotEmpty()) {
            image = skuPhotos.first()
            images = (listOf(image) + skuPhotos + images).distinct()
        }
        if (image == null && images.isNotEmpty()) image = images.first()

        // 3. Цены: обычная, со скидкой и по карте — раздельно.
        val text = if (pageText.isBlank()) stripTags(html) else pageText
        val variants = parsePriceVariants(text)
        val normalAmount = jsonLdPrice ?: ogPrice ?: variants[PurchasePriceKind.NORMAL]
        val discountAmount = variants[PurchasePriceKind.DISCOUNT]
        val cardAmount = variants[PurchasePriceKind.CARD]

        val normal = PurchasePrice(normalAmount, ogCurrency ?: currency, PurchasePriceKind.NORMAL)
        val discount = PurchasePrice(discountAmount, ogCurrency ?: currency, PurchasePriceKind.DISCOUNT)
        val card = PurchasePrice(cardAmount, ogCurrency ?: currency, PurchasePriceKind.CARD)

        return ImportedProduct(
            title = title,
            shopName = siteName?.takeIf { it.isNotBlank() } ?: "Ozon",
            marketplace = Marketplace.OZON.id,
            url = sourceUrl.ifBlank { finalUrl },
            finalUrl = finalUrl.ifBlank { sourceUrl },
            sku = sku,
            price = normal,
            discountPrice = discount,
            cardPrice = card,
            mainImageUrl = image,
            extraImageUrls = images.drop(1).filter { it.startsWith("http") }.distinct(),
            description = description,
            characteristics = characteristics,
            category = metas["product:category"] ?: characteristics["Тип товара"],
            manufacturer = brand,
            sellerName = metas["og:site_name"],
            rating = rating,
            reviewCount = reviewCount,
            source = source.ifBlank { "html" }
        )
    }

    /**
     * Цены разных типов из видимого текста страницы.
     *
     * Разбираются по подписи рядом с числом: «с Ozon Картой» — цена по карте,
     * «акция»/«скидка» — цена со скидкой, всё остальное — обычная цена.
     */
    fun parsePriceVariants(text: String): Map<PurchasePriceKind, BigDecimal> {
        val result = mutableMapOf<PurchasePriceKind, BigDecimal>()
        if (text.isBlank()) return result
        var previousEnd = 0
        for (match in PRICE_WITH_LABEL.findAll(text)) {
            val amount = match.groupValues[1].filter { it.isDigit() }.toBigDecimalOrNull() ?: continue
            if (amount <= BigDecimal.ZERO) continue
            // Подпись берётся только из текста между предыдущей ценой и этой:
            // иначе цена со скидкой после «с Ozon Картой» была бы принята за карточную.
            val before = text.substring(previousEnd, match.range.first)
            previousEnd = match.range.last + 1
            val kind = when {
                CARD_LABEL.containsMatchIn(before) -> PurchasePriceKind.CARD
                DISCOUNT_LABEL.containsMatchIn(before) -> PurchasePriceKind.DISCOUNT
                else -> PurchasePriceKind.NORMAL
            }
            if (result[kind] == null) result[kind] = amount
            if (result.size >= 3) break
        }
        return result
    }

    // ---------------------------------------------------------------- служебное

    private fun extractMetas(html: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (tag in META_TAG.findAll(html).map { it.value }) {
            val key = attr(tag, "property") ?: attr(tag, "name") ?: continue
            val value = attr(tag, "content") ?: continue
            map.putIfAbsent(key.lowercase(), value)
        }
        return map
    }

    private fun attr(tag: String, name: String): String? {
        val pattern = Regex("""\b$name\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
        return pattern.find(tag)?.groupValues?.get(1)
    }

    private fun findProduct(element: JsonElement): JsonObject? {
        if (element is JsonObject) {
            val type = element["@type"]
            if (type is JsonPrimitive && type.content.contains("Product", ignoreCase = true)) return element
            if (type is JsonArray && type.any { it is JsonPrimitive && it.content.contains("Product", ignoreCase = true) }) {
                return element
            }
            element.values.forEach { value ->
                findProduct(value)?.let { return it }
            }
        } else if (element is JsonArray) {
            element.forEach { value ->
                findProduct(value)?.let { return it }
            }
        }
        return null
    }

    private fun JsonObject.string(key: String): String? {
        val value = this[key] ?: return null
        if (value is JsonNull) return null
        if (value is JsonPrimitive) return value.content.takeIf { it.isNotBlank() }
        return null
    }

    private fun JsonObject.objectValue(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.stringList(key: String): List<String> {
        val value = this[key] ?: return emptyList()
        return when (value) {
            is JsonPrimitive -> listOf(value.content)
            is JsonArray -> value.filterIsInstance<JsonPrimitive>().map { it.content }
            else -> emptyList()
        }
    }

    private fun JsonObject.brandName(): String? {
        val brand = this["brand"] ?: return null
        return when (brand) {
            is JsonPrimitive -> brand.content.takeIf { it.isNotBlank() }
            is JsonObject -> brand.string("name")
            else -> null
        }
    }

    /** Характеристики товара из `additionalProperty`. */
    private fun JsonObject.characteristics(): Map<String, String> {
        val list = this["additionalProperty"] as? JsonArray ?: return emptyMap()
        val out = linkedMapOf<String, String>()
        list.forEach { element ->
            val obj = element as? JsonObject ?: return@forEach
            val name = obj.string("name") ?: return@forEach
            val value = when (val raw = obj["value"]) {
                is JsonPrimitive -> raw.content
                is JsonArray -> raw.filterIsInstance<JsonPrimitive>().joinToString(", ") { it.content }
                else -> null
            } ?: return@forEach
            if (value.isNotBlank()) out[name] = value
        }
        return out
    }

    private fun stripTags(html: String): String =
        html.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ")

    /** Общее описание Ozon — одинаковое для всех карточек. */
    private fun isGenericDescription(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase()
        val mentionsOzon = lower.contains("ozon")
        val marketing = lower.contains("купить на ozon") ||
            lower.contains("купите на ozon") ||
            lower.contains("покупайте на ozon") ||
            lower.contains("по выгодным ценам") ||
            lower.contains("быстрая и бесплатная доставка")
        return mentionsOzon && marketing
    }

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
