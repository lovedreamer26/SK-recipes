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
 * Разбор карточки товара DNS.
 *
 * Данные берутся из отрисованной страницы и разбираются в порядке убывания
 * достоверности:
 *
 * 1. JSON-LD `Product` — название, цена, валюта, артикул, бренд, фотографии,
 *    описание, рейтинг, отзывы и наличие;
 * 2. Open Graph — запасной вариант для фото, описания и цены;
 * 3. `h1` и заголовок страницы — если JSON-LD нет;
 * 4. видимый текст — цена, категория, регион и статус предложения.
 *
 * Разбор чистый: проверяется обычными тестами на сохранённых страницах.
 */
object DnsParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val META_TAG = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val TITLE_TAG = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val H1_TAG = Regex("<h1[^>]*>(.*?)</h1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val JSON_LD = Regex(
        "<script[^>]*type\\s*=\\s*[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    /** Элемент хлебных крошек страницы. */
    private val BREADCRUMB_ITEM = Regex(
        """<li[^>]*itemprop="itemListElement"[^>]*>(.*?)</li>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    /** Название раздела в хлебных крошках. */
    private val BREADCRUMB_NAME = Regex(
        """<span[^>]*itemprop="name"[^>]*>(.*?)</span>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    /** Цена вместе с символом валюты; пробелы внутри числа — обычные и неразрывные. */
    private val PRICE_WITH_RUB = Regex("""(\d[\d\s\u00A0\u2009]{0,15})\s*₽""")

    /** Строки, которые не являются ценой товара. */
    private val PRICE_NOISE = listOf("мес", "рассрочк", "в месяц")

    /** Служебные слова в начале текста страницы. */
    private val TEXT_NOISE = setOf("Открыть в приложении", "Открыть", "Каталог", "Меню")

    /**
     * Разбор страницы товара DNS.
     *
     * @param html отрисованный HTML страницы.
     * @param pageText видимый текст страницы.
     * @param finalUrl адрес, на котором страница оказалась.
     * @param sourceUrl исходная ссылка.
     * @param metas мета-теги страницы.
     * @param jsonLdBlocks блоки JSON-LD страницы.
     * @param images фотографии, собранные из отрисованной страницы.
     * @param priceText цена, показанная на странице.
     * @param warranty гарантия, показанная на странице.
     * @param code код товара, показанный на странице.
     * @param characteristics полные технические характеристики товара.
     */
    fun parse(
        html: String = "",
        pageText: String = "",
        finalUrl: String = "",
        sourceUrl: String = "",
        metas: Map<String, String> = emptyMap(),
        jsonLdBlocks: List<String> = emptyList(),
        images: List<String> = emptyList(),
        priceText: String = "",
        warranty: String? = null,
        code: String? = null,
        characteristics: Map<String, String> = emptyMap()
    ): ImportedProduct {
        val pageTitle = TITLE_TAG.find(html)?.groupValues?.get(1)?.let(::decodeEntities)?.trim().orEmpty()
        val h1 = H1_TAG.find(html)?.groupValues?.get(1)?.let(::stripTags)?.let(::decodeEntities)?.trim().orEmpty()

        // Мета-теги страницы — запасной источник, если подсказки не собрались.
        val allMetas = HtmlMetas.extract(html) + metas

        var title = ""
        var source = ""
        var sku: String? = null
        var description = ""
        var image: String? = null
        var photoList: List<String> = emptyList()
        var brand: String? = null
        var rating: Double? = null
        var reviewCount: Int? = null
        var jsonLdPrice: BigDecimal? = null
        var currency = "RUB"
        var availability: String? = null

        // 1. JSON-LD Product
        for (block in jsonLdBlocks.ifEmpty { JSON_LD.findAll(html).map { it.groupValues[1] }.toList() }) {
            val element = runCatching { json.parseToJsonElement(block.trim()) }.getOrNull() ?: continue
            val product = findProduct(element) ?: continue
            title = product.string("name")?.takeIf { it.isNotBlank() } ?: title
            if (title.isNotBlank()) source = "json-ld"
            sku = product.string("sku") ?: product.string("mpn") ?: sku
            description = product.string("description")?.let(::decodeEntities).orEmpty().ifBlank { description }
            brand = product.brandName() ?: brand

            val offers = product.objectValue("offers")
            if (offers != null) {
                val priceTextLd = offers.string("price") ?: offers.string("lowPrice")
                jsonLdPrice = priceTextLd?.toBigDecimalOrNull() ?: jsonLdPrice
                currency = offers.string("priceCurrency")?.takeIf { it.isNotBlank() } ?: currency
                availability = availabilityText(offers.string("availability")) ?: availability
            }

            val ratingObject = product.objectValue("aggregateRating")
            if (ratingObject != null) {
                rating = ratingObject.string("ratingValue")?.replace(',', '.')?.toDoubleOrNull() ?: rating
                reviewCount = ratingObject.string("reviewCount")?.replace(" ", "")?.toIntOrNull() ?: reviewCount
            }

            val imageValues = product.stringList("image")
            if (imageValues.isNotEmpty()) {
                photoList = imageValues
                image = imageValues.firstOrNull { it.startsWith("http") }
            }
        }

        // 2. Open Graph и служебные мета-теги
        val ogTitle = allMetas["og:title"]?.let(::decodeEntities)
        val ogImage = allMetas["og:image"]
        val ogDescription = allMetas["og:description"]?.let(::decodeEntities)
        val ogPrice = allMetas["product:price:amount"]?.toBigDecimalOrNull()
        val ogCurrency = allMetas["product:price:currency"]?.takeIf { it.isNotBlank() }
        val siteName = allMetas["og:site_name"]?.takeIf { it.isNotBlank() }

        if (title.isBlank()) {
            val candidate = when {
                h1.isNotBlank() -> h1
                ogTitle != null -> ogTitle
                else -> ""
            }
            if (candidate.isNotBlank()) {
                title = decodeEntities(candidate)
                source = if (h1.isNotBlank()) "h1" else "open-graph"
            }
        }
        if (sku == null) {
            // Код товара с карточки: «Код товара: 5484718».
            code?.let { raw ->
                val digits = raw.filter { it.isDigit() }
                if (digits.isNotBlank()) sku = digits
            }
        }
        if (sku == null) {
            PurchaseLink.sku(sourceUrl.ifBlank { finalUrl })?.let { sku = it }
        }
        if (description.isBlank() && !ogDescription.isNullOrBlank()) description = ogDescription
        if (description.isBlank()) {
            allMetas["description"]?.let(::decodeEntities)?.takeIf { it.isNotBlank() }?.let { description = it }
        }
        if (image == null && !ogImage.isNullOrBlank() && !ogImage.contains("logo", ignoreCase = true)) {
            image = ogImage
            photoList = listOf(ogImage)
        }

        // 3. Фотографии страницы
        val ownPhotos = images.filter { it.startsWith("http") }.distinct()
        if (ownPhotos.isNotEmpty()) {
            if (image == null) image = ownPhotos.first()
            photoList = (listOfNotNull(image) + ownPhotos).distinct()
        }
        if (image == null && photoList.isNotEmpty()) image = photoList.first()

        // 4. Цена: сперва JSON-LD, потом страница, потом видимый текст
        val text = if (pageText.isBlank()) stripTags(html) else pageText
        val fromText = parsePriceFromText(text)
        val fromWidget = parsePriceValue(priceText)
        val normalAmount = jsonLdPrice ?: ogPrice ?: fromWidget ?: fromText

        // 5. Категория, регион и статус предложения — из страницы и видимого текста
        val lines = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        val category = categoryFromHtml(html, brand) ?: categoryFromLines(lines, title, brand)
        val region = regionFromText(text)
        if (availability == null) {
            availability = when {
                text.contains("Продажи прекращены", ignoreCase = true) -> "Продажи прекращены"
                text.contains("Нет в наличии", ignoreCase = true) -> "Нет в наличии"
                text.contains("Под заказ", ignoreCase = true) -> "Под заказ"
                normalAmount != null -> "В наличии"
                else -> null
            }
        }

        // 6. Модель и гарантия — из характеристик, если они там есть
        val model = characteristics.entries.firstOrNull { entry ->
            entry.key.trim().equals("Модель", ignoreCase = true) ||
                entry.key.trim().startsWith("Модель ", ignoreCase = true)
        }?.value?.takeIf { it.isNotBlank() }
        val warrantyFromCharacteristics = characteristics.entries.firstOrNull { entry ->
            val key = entry.key.trim().lowercase()
            key == "гарантия" || key.startsWith("гарантия ") || key == "срок гарантии"
        }?.value?.takeIf { it.isNotBlank() }
        val warranty = warranty?.takeIf { it.isNotBlank() } ?: warrantyFromCharacteristics

        val normal = PurchasePrice(normalAmount, ogCurrency ?: currency, PurchasePriceKind.NORMAL)

        return ImportedProduct(
            title = title,
            shopName = siteName ?: "DNS",
            marketplace = Marketplace.DNS.id,
            url = sourceUrl.ifBlank { finalUrl },
            finalUrl = finalUrl.ifBlank { sourceUrl },
            sku = sku,
            price = normal,
            discountPrice = PurchasePrice.unknown(currency = ogCurrency ?: currency, kind = PurchasePriceKind.DISCOUNT),
            cardPrice = PurchasePrice.unknown(currency = ogCurrency ?: currency, kind = PurchasePriceKind.CARD),
            mainImageUrl = image,
            extraImageUrls = photoList.drop(1).filter { it.startsWith("http") }.distinct(),
            description = description,
            characteristics = characteristics,
            category = category,
            manufacturer = brand,
            sellerName = siteName ?: "DNS",
            rating = rating,
            reviewCount = reviewCount,
            warranty = warranty,
            model = model,
            listingStatus = availability,
            priceRegion = region,
            source = source.ifBlank { "html" }
        )
    }

    /**
     * Цена из видимого текста.
     *
     * Ежемесячный платёж («от 16 182 ₽/ мес.») — не цена товара, поэтому
     * такие строки пропускаются.
     */
    fun parsePriceFromText(text: String): BigDecimal? {
        if (text.isBlank()) return null
        for (line in text.split('\n')) {
            val lower = line.lowercase()
            if (PRICE_NOISE.any { lower.contains(it) }) continue
            val value = parsePriceValue(line) ?: continue
            if (value.signum() > 0) return value
        }
        return null
    }

    /** Число из строки с ценой: «165 999 ₽» или «2 514 999 ₽». */
    fun parsePriceValue(text: String): BigDecimal? {
        if (text.isBlank()) return null
        // Ежемесячный платёж («от 16 182 ₽/ мес.») — не цена товара.
        if (PRICE_NOISE.any { text.lowercase().contains(it) }) return null
        val match = PRICE_WITH_RUB.find(text) ?: return null
        val digits = match.groupValues[1].filter { it.isDigit() }
        if (digits.isEmpty()) return null
        return digits.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    }

    /**
     * Категория из хлебных крошек страницы.
     *
     * Крошки размечены как `BreadcrumbList`: последняя — производитель, её
     * нужно пропустить. Категория — предпоследний раздел.
     */
    fun categoryFromHtml(html: String, brand: String? = null): String? {
        if (html.isBlank()) return null
        val crumbs = BREADCRUMB_ITEM.findAll(html).map { block ->
            val body = block.groupValues[1]
            val name = BREADCRUMB_NAME.find(body)?.groupValues?.get(1)?.let(::stripTags)?.trim().orEmpty()
            val isBrand = body.contains("initial-breadcrumb_manufacturer", ignoreCase = true) ||
                body.contains("PRODUCT_BRAND", ignoreCase = true) ||
                (brand != null && name.equals(brand, ignoreCase = true))
            name to isBrand
        }.filter { it.first.isNotEmpty() }.toList()
        if (crumbs.isEmpty()) return null
        return crumbs.filterNot { it.second }.lastOrNull()?.first?.takeIf { it.isNotBlank() }
    }

    /**
     * Категория из хлебных крошек.
     *
     * В начале текста страницы идёт цепочка разделов, затем бренд и название
     * товара. Категория — последний раздел перед брендом.
     */
    fun categoryFromLines(lines: List<String>, title: String, brand: String?): String? {
        val marker = title.trim().take(24)
        val titleIndex = lines.indexOfFirst { line ->
            line == title || (marker.isNotEmpty() && line.startsWith(marker))
        }
        val breadcrumb = (if (titleIndex >= 0) lines.take(titleIndex) else lines)
            .filter { it !in TEXT_NOISE }
            .filter { it.length <= 60 }
        val withoutBrand = if (brand != null) breadcrumb.filterNot { it.equals(brand, ignoreCase = true) } else breadcrumb
        return withoutBrand.lastOrNull()?.takeIf { it.isNotBlank() }
    }

    /** Регион, для которого показана цена. */
    fun regionFromText(text: String): String? {
        val match = Regex("""Ваш город\s*[:\n]?\s*([^\n?]+)""", RegexOption.IGNORE_CASE).find(text)
        return match?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    /** Наличие по значению из JSON-LD. */
    fun availabilityText(value: String?): String? {
        val raw = value?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return when {
            raw.endsWith("InStock", ignoreCase = true) -> "В наличии"
            raw.endsWith("OutOfStock", ignoreCase = true) -> "Нет в наличии"
            raw.endsWith("PreOrder", ignoreCase = true) -> "Под заказ"
            raw.endsWith("LimitedAvailability", ignoreCase = true) -> "Ограниченное количество"
            raw.endsWith("Discontinued", ignoreCase = true) -> "Продажи прекращены"
            else -> null
        }
    }

    // ---------------------------------------------------------------- служебное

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
