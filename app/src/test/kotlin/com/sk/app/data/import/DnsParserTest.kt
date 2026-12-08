package com.sk.app.data.import

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Разбор карточки товара DNS.
 *
 * Проверяется на настоящем HTML: основной источник данных — JSON-LD
 * `Product`, запасные — Open Graph, `h1` и видимый текст страницы.
 */
class DnsParserTest {

    /** Настоящий JSON-LD карточки DNS. */
    private val dnsJsonLd = """
        {
          "@context": "https://schema.org/",
          "@type": "Product",
          "name": "Видеокарта MSI GeForce RTX 5070 GAMING TRIO OC [RTX 5070 12G GAMING TRIO OC]",
          "description": "Игровая видеокарта с тремя вентиляторами и 12 ГБ памяти GDDR7.",
          "sku": "5617108",
          "offers": {
            "@type": "Offer",
            "url": "https://www.dns-shop.ru/product/a356cf29eaa7d9cb/videokarta/",
            "availability": "https://schema.org/InStock",
            "price": 165999,
            "priceCurrency": "RUB"
          },
          "aggregateRating": {
            "@type": "AggregateRating",
            "ratingValue": 4.87,
            "worstRating": 1,
            "bestRating": 5,
            "reviewCount": 488
          },
          "image": [
            "https://c.dns-shop.ru/thumb/st1/fit/300/300/f3f8965b2eab95cfce5dc627120f4c5f/main.jpg",
            "https://c.dns-shop.ru/thumb/st1/fit/300/300/e3a120aa7fb644d59234b0f63d82bc98/second.jpg"
          ],
          "brand": {"@type": "Brand", "name": "MSI"}
        }
    """.trimIndent()

    private val page = """
        <html>
        <head>
          <title>Купить Видеокарта MSI GeForce RTX 5070 GAMING TRIO OC в интернет-магазине DNS.</title>
          <meta property="og:site_name" content="dns-shop.ru">
          <meta property="og:title" content="Видеокарта MSI GeForce RTX 5070 GAMING TRIO OC">
          <meta property="og:image" content="https://c.dns-shop.ru/thumb/st1/fit/120/120/main.jpg">
          <meta property="description" content="Игровая видеокарта с подсветкой.">
          <script type="application/ld+json">$dnsJsonLd</script>
        </head>
        <body><h1>Видеокарта MSI GeForce RTX 5070 GAMING TRIO OC</h1></body>
        </html>
    """.trimIndent()

    /** Видимый текст настоящей карточки DNS. */
    private val pageText = """
        Открыть в приложении
        Открыть
        Каталог
        Комплектующие для ПК
        Основные комплектующие для ПК
        Видеокарты
        MSI
        Видеокарта MSI GeForce RTX 5070 GAMING TRIO OC [RTX 5070 12G GAMING TRIO OC]
        4.87
        488 отзывов
        5617108
        Указанное предложение действительно на 08.12.2026
        165 999 ₽
        от 16 182 ₽/ мес.
        Купить
        Ваш город
        Пятигорск?
    """.trimIndent()

    @Test
    fun jsonLdДаётПолнуюКарточку() {
        val product = DnsParser.parse(
            html = page,
            pageText = pageText,
            finalUrl = "https://www.dns-shop.ru/product/a356cf29eaa7d9cb/videokarta/",
            sourceUrl = "https://www.dns-shop.ru/product/a356cf29eaa7d9cb/videokarta/",
            metas = mapOf(
                "og:site_name" to "dns-shop.ru",
                "og:title" to "Видеокарта MSI GeForce RTX 5070 GAMING TRIO OC",
                "og:image" to "https://c.dns-shop.ru/thumb/st1/fit/120/120/main.jpg"
            ),
            jsonLdBlocks = listOf(dnsJsonLd)
        )

        assertEquals("Видеокарта MSI GeForce RTX 5070 GAMING TRIO OC [RTX 5070 12G GAMING TRIO OC]", product.title)
        assertEquals("dns-shop.ru", product.shopName)
        assertEquals("5617108", product.sku)
        assertEquals("165999", product.price.amount?.toPlainString())
        assertEquals("RUB", product.price.currency)
        assertEquals("MSI", product.manufacturer)
        assertEquals(4.87, product.rating!!, 0.001)
        assertEquals(488, product.reviewCount)
        assertNotNull(product.mainImageUrl)
        assertTrue(product.mainImageUrl!!.startsWith("https://c.dns-shop.ru/"))
        assertEquals(1, product.extraImageUrls.size)
        assertEquals("В наличии", product.listingStatus)
        assertEquals("dns", product.marketplace)
    }

    @Test
    fun ежемесячныйПлатёжНеПутаетсяСЦеной() {
        val amount = DnsParser.parsePriceFromText(pageText)
        assertEquals("165999", amount?.toPlainString())
    }

    @Test
    fun ценаИзВидимогоТекстаБерётсяПравильно() {
        assertEquals("2514999", DnsParser.parsePriceValue("2 514 999 ₽")?.toPlainString())
        assertEquals("165999", DnsParser.parsePriceValue("165 999 ₽")?.toPlainString())
        assertNull(DnsParser.parsePriceValue("от 16 182 ₽/ мес."))
    }

    @Test
    fun категорияБерётсяИзХлебныхКрошек() {
        val product = DnsParser.parse(
            html = page,
            pageText = pageText,
            finalUrl = "https://www.dns-shop.ru/product/a356cf29eaa7d9cb/videokarta/",
            metas = mapOf("og:site_name" to "dns-shop.ru"),
            jsonLdBlocks = listOf(dnsJsonLd)
        )
        assertEquals("Видеокарты", product.category)
    }

    @Test
    fun регионЦеныОпределяется() {
        val product = DnsParser.parse(
            html = page,
            pageText = pageText,
            finalUrl = "https://www.dns-shop.ru/product/a356cf29eaa7d9cb/videokarta/",
            metas = mapOf("og:site_name" to "dns-shop.ru"),
            jsonLdBlocks = listOf(dnsJsonLd)
        )
        assertEquals("Пятигорск", product.priceRegion)
    }

    @Test
    fun модельИГарантияБерутсяИзХарактеристик() {
        val product = DnsParser.parse(
            html = page,
            pageText = pageText,
            finalUrl = "https://www.dns-shop.ru/product/a356cf29eaa7d9cb/videokarta/",
            metas = mapOf("og:site_name" to "dns-shop.ru"),
            jsonLdBlocks = listOf(dnsJsonLd),
            characteristics = mapOf(
                "Модель" to "RTX 5070 12G GAMING TRIO OC",
                "Гарантия" to "12 мес.",
                "Тип памяти" to "GDDR7"
            )
        )
        assertEquals("RTX 5070 12G GAMING TRIO OC", product.model)
        assertEquals("12 мес.", product.warranty)
        assertEquals(3, product.characteristics.size)
    }

    @Test
    fun продажиПрекращеныОпределяются() {
        val html = """
            <html><head></head><body>
            <ul itemprop="breadcrumbList">
              <li itemprop="itemListElement" itemscope itemtype="http://schema.org/ListItem" class="breadcrumb-list__item initial-breadcrumb">
                <a href="/catalog/" itemprop="item"><span itemprop="name">Каталог</span></a>
              </li>
              <li itemprop="itemListElement" itemscope itemtype="http://schema.org/ListItem" class="breadcrumb-list__item initial-breadcrumb">
                <a href="/catalog/17/periferiya/" itemprop="item"><span itemprop="name">Периферия и аксессуары</span></a>
              </li>
              <li itemprop="itemListElement" itemscope itemtype="http://schema.org/ListItem" class="breadcrumb-list__item initial-breadcrumb">
                <a href="/catalog/17/monitory/" itemprop="item"><span itemprop="name">Мониторы</span></a>
              </li>
              <li itemprop="itemListElement" itemscope itemtype="http://schema.org/ListItem" class="breadcrumb-list__item initial-breadcrumb initial-breadcrumb_manufacturer">
                <a href="/catalog/17/monitory/?brand=aoc" itemprop="item" data-commerce-target="PRODUCT_BRAND"><span itemprop="name">AOC</span></a>
              </li>
            </ul>
            <h1>Монитор AOC 27" 27G2U/BK</h1>
            </body></html>
        """.trimIndent()

        val product = DnsParser.parse(
            html = html,
            pageText = "Периферия и аксессуары\nМониторы\nAOC\nМонитор AOC 27\"\n" +
                "Указанное предложение действительно на 08.12.2026\nПродажи прекращены",
            finalUrl = "https://www.dns-shop.ru/product/2b8b8e7e90db3332/monitor-aoc/",
            metas = mapOf("og:site_name" to "dns-shop.ru")
        )
        assertEquals("Продажи прекращены", product.listingStatus)
        assertFalse(product.price.isKnown)
        assertEquals("Мониторы", product.category)
    }

    @Test
    fun безJsonLdРаботаетЗапаснойИсточник() {
        val product = DnsParser.parse(
            html = "<html><head><meta property=\"og:title\" content=\"Кофемолка DNS\">" +
                "<meta property=\"og:image\" content=\"https://c.dns-shop.ru/thumb/st1/fit/120/120/k.jpg\">" +
                "<meta property=\"product:price:amount\" content=\"4590\"></head>" +
                "<body><h1>Кофемолка DNS</h1></body></html>",
            pageText = "Кофемолка DNS\n4 590 ₽",
            finalUrl = "https://www.dns-shop.ru/product/xyz/kofemolka/",
            metas = mapOf(
                "og:title" to "Кофемолка DNS",
                "og:image" to "https://c.dns-shop.ru/thumb/st1/fit/120/120/k.jpg",
                "product:price:amount" to "4590"
            )
        )
        assertEquals("Кофемолка DNS", product.title)
        assertEquals("4590", product.price.amount?.toPlainString())
        assertNotNull(product.mainImageUrl)
    }

    @Test
    fun наличиеЧитаетсяПоЗначениюJsonLd() {
        assertEquals("В наличии", DnsParser.availabilityText("https://schema.org/InStock"))
        assertEquals("Нет в наличии", DnsParser.availabilityText("https://schema.org/OutOfStock"))
        assertEquals("Под заказ", DnsParser.availabilityText("https://schema.org/PreOrder"))
        assertNull(DnsParser.availabilityText(null))
    }
}
