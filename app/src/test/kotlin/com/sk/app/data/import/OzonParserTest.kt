package com.sk.app.data.import

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Разбор карточки товара Ozon.
 *
 * Проверяется на настоящем HTML: основной источник данных — JSON-LD
 * `Product`, запасные — заголовок страницы и «облегчённая» карточка.
 */
class OzonParserTest {

    private val jsonLdPage = """
        <html>
        <head>
          <title>Кофемолка ZX купить на Ozon — 4 590 ₽</title>
          <meta property="og:site_name" content="Ozon">
          <meta property="og:image" content="https://cdn.ozon.ru/ir.ozone.ru/s3/cms/photo/product/main.jpg">
          <script type="application/ld+json">
          {
            "@context": "https://schema.org",
            "@type": "Product",
            "name": "Кофемолка ZX, 150 Вт, чёрная",
            "description": "Кофемолка для дома",
            "sku": "1234567",
            "image": ["https://cdn.ozon.ru/s3/cms/photo/main.jpg", "https://cdn.ozon.ru/s3/cms/photo/second.jpg"],
            "brand": {"@type": "Brand", "name": "ZX"},
            "offers": {"@type": "Offer", "price": "4590", "priceCurrency": "RUB"},
            "aggregateRating": {"ratingValue": "4,8", "reviewCount": "1 204"},
            "additionalProperty": [
              {"@type": "PropertyValue", "name": "Мощность", "value": "150 Вт"},
              {"@type": "PropertyValue", "name": "Цвет", "value": "Чёрный"}
            ]
          }
          </script>
        </head>
        <body><h1>Кофемолка ZX, 150 Вт, чёрная</h1></body>
        </html>
    """.trimIndent()

    @Test
    fun jsonLdДаётПолнуюКарточку() {
        val product = OzonParser.parse(
            html = jsonLdPage,
            pageText = "Кофемолка ZX 4 590 ₽",
            finalUrl = "https://www.ozon.ru/product/kofemolka-zx-1234567/"
        )

        assertEquals("Кофемолка ZX, 150 Вт, чёрная", product.title)
        assertEquals("Ozon", product.shopName)
        assertEquals("1234567", product.sku)
        assertEquals("4590", product.price.amount?.toPlainString())
        assertEquals("RUB", product.price.currency)
        assertEquals("https://cdn.ozon.ru/s3/cms/photo/main.jpg", product.mainImageUrl)
        assertEquals(1, product.extraImageUrls.size)
        assertEquals("ZX", product.manufacturer)
        assertEquals(4.8, product.rating!!, 0.01)
        assertEquals(1204, product.reviewCount)
        assertEquals("150 Вт", product.characteristics["Мощность"])
        assertEquals("Чёрный", product.characteristics["Цвет"])
        assertEquals("json-ld", product.source)
    }

    @Test
    fun полнаяКарточкаЗаполняетОбязательныеПоля() {
        val product = OzonParser.parse(
            html = jsonLdPage,
            pageText = "4 590 ₽",
            finalUrl = "https://www.ozon.ru/product/kofemolka-zx-1234567/"
        )

        assertTrue(product.hasRequiredFields)
        assertEquals(ValidationResult.Complete, ProductValidator.validate(product))
    }

    @Test
    fun ценаПоКартеИПоАкцииРазбираютсяОтдельно() {
        val text = "4 590 ₽ с Ozon Картой 4 190 ₽ Цена по акции 3 990 ₽"

        val variants = OzonParser.parsePriceVariants(text)

        assertEquals("4590", variants[com.sk.app.domain.PurchasePriceKind.NORMAL]?.toPlainString())
        assertEquals("4190", variants[com.sk.app.domain.PurchasePriceKind.CARD]?.toPlainString())
        assertEquals("3990", variants[com.sk.app.domain.PurchasePriceKind.DISCOUNT]?.toPlainString())
    }

    @Test
    fun заголовокСтраницыДаётНазваниеКогдаJsonLdНет() {
        val html = """
            <html><head><title>Кофемолка ZX (1234567) купить на Ozon</title></head>
            <body></body></html>
        """.trimIndent()

        val product = OzonParser.parse(
            html = html,
            pageText = "4 590 ₽",
            finalUrl = "https://www.ozon.ru/product/kofemolka-zx-1234567/"
        )

        assertEquals("Кофемолка ZX", product.title)
        assertEquals("1234567", product.sku)
        assertEquals("ozon-title", product.source)
    }

    @Test
    fun облегчённаяКарточкаБерётНазваниеИзВиджета() {
        val product = OzonParser.parse(
            html = "<html><head><title>Товар отсутствует — Ozon</title></head><body></body></html>",
            pageText = "1 290 ₽",
            finalUrl = "https://www.ozon.ru/product/tovar-1234567/",
            liteTitle = "Кофемолка ZX",
            liteImages = listOf("https://cdn.ozon.ru/s3/cms/photo/lite.jpg")
        )

        assertEquals("Кофемолка ZX", product.title)
        assertEquals("lite-card", product.source)
        assertEquals("https://cdn.ozon.ru/s3/cms/photo/lite.jpg", product.mainImageUrl)
    }

    @Test
    fun логотипOzonНеСчитаетсяФотографиейТовара() {
        val html = """
            <html><head>
            <meta property="og:image" content="https://ir.ozone.ru/s3/cms/logo/og_ozon_ru.png">
            </head><body></body></html>
        """.trimIndent()

        val product = OzonParser.parse(html = html, pageText = "", finalUrl = "https://www.ozon.ru/product/1/")

        assertNull(product.mainImageUrl)
    }

    @Test
    fun частичнаяКарточкаПеречисляетНедостающиеПоля() {
        val product = OzonParser.parse(html = "<html><body></body></html>", pageText = "", finalUrl = "")

        val validation = ProductValidator.validate(product)
        assertTrue(validation is ValidationResult.Partial)
        val missing = (validation as ValidationResult.Partial).missing
        assertTrue(missing.contains("название"))
        assertTrue(missing.contains("цена"))
        assertTrue(missing.contains("фотография"))
    }

    @Test
    fun ценаЧитаетсяИзТекстаСтраницы() {
        val product = OzonParser.parse(
            html = "<html><body><h1>Чай</h1></body></html>",
            pageText = "Чай 1 290 ₽",
            finalUrl = "https://www.ozon.ru/product/chay-1234567/"
        )

        assertEquals("1290", product.price.amount?.toPlainString())
        assertNotNull(product.title)
    }
}
