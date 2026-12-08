package com.sk.app.data.import

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Разбор объявления Авито.
 *
 * Данные объявления лежат в `window.__initialData__`: оттуда берутся
 * название, цена, описание, фотографии, характеристики, состояние, город,
 * продавец, дата публикации и доставка.
 */
class AvitoParserTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Блок данных объявления из настоящей страницы Авито. */
    private val avitoData: JsonObject = json.parseToJsonElement(
        """
        {
          "title": "Трансформеры Планшеты X360 2in1 HP Lenovo Dell",
          "description": "Самый большой ассортимент трансформеров, планшетов на Windows.",
          "priceValue": "11 999",
          "priceOld": "14 999",
          "priceMetric": "₽",
          "address": "Москва, Столярный пер., 2",
          "userType": "company",
          "time": 1795341455,
          "id": 7867023524,
          "cats": [
            ["Электроника", "/all/bytovaya_elektronika"],
            ["Ноутбуки", "/all/noutbuki"],
            ["Ноутбуки", "/all/noutbuki?params%5B112916%5D%5B0%5D=49"]
          ],
          "images": [
            {"1280x413": "https://10.img.avito.st/image/1/1.first.jpg"},
            {"1170x378": "https://11.img.avito.st/image/1/1.second.jpg"}
          ],
          "params": [
            ["Состояние", "Отличное"],
            ["Производитель", "Другое"],
            ["Модель", "Другая"],
            ["Оперативная память, ГБ", "64"]
          ],
          "sellerName": "Ноутбучная, Гарантия 1 Год",
          "sellerProfile": "company",
          "sellerScore": "5",
          "sellerRatingText": "388 отзывов",
          "sellerSummary": "5296 объявлений",
          "delivery": "true"
        }
        """.trimIndent()
    ) as JsonObject

    private fun parse(
        pageText: String = "",
        metas: Map<String, String> = mapOf("og:site_name" to "Авито"),
        avito: JsonObject? = avitoData,
        html: String = ""
    ) = AvitoParser.parse(
        html = html,
        pageText = pageText,
        finalUrl = "https://www.avito.ru/moskva/noutbuki/transformery_7867023524",
        sourceUrl = "https://www.avito.ru/moskva/noutbuki/transformery_7867023524",
        metas = metas,
        avito = avito
    )

    @Test
    fun объявлениеРазбираетсяПолностью() {
        val product = parse()

        assertEquals("Трансформеры Планшеты X360 2in1 HP Lenovo Dell", product.title)
        assertEquals("Авито", product.shopName)
        assertEquals("avito", product.marketplace)
        assertEquals("11999", product.price.amount?.toPlainString())
        assertEquals("RUB", product.price.currency)
        assertEquals("14999", product.discountPrice.amount?.toPlainString())
        assertEquals("7867023524", product.sku)
        assertEquals("https://10.img.avito.st/image/1/1.first.jpg", product.mainImageUrl)
        assertEquals(1, product.extraImageUrls.size)
        assertTrue(product.description.startsWith("Самый большой"))
        assertEquals(5.0, product.rating!!, 0.001)
        assertEquals(388, product.reviewCount)
        assertEquals("initial-data", product.source)
    }

    @Test
    fun площадкоСпецифичныеПоляЗаполняются() {
        val product = parse()

        assertEquals("Отличное", product.condition)
        assertEquals("Москва", product.city)
        assertEquals("Компания", product.sellerType)
        assertEquals("Ноутбучная, Гарантия 1 Год", product.sellerName)
        assertEquals(1795341455000L, product.publishedAt)
        assertEquals("Доставка доступна", product.delivery)
        assertEquals("Другое", product.manufacturer)
        assertEquals(4, product.characteristics.size)
        assertEquals("64", product.characteristics["Оперативная память, ГБ"])
    }

    @Test
    fun категорияБерётсяИзХлебныхКрошекБезФильтров() {
        val product = parse()
        assertEquals("Электроника → Ноутбуки", product.category)
    }

    @Test
    fun удалённоеОбъявлениеОтмечается() {
        val product = parse(pageText = "Объявление больше не существует")
        assertEquals("Объявление удалено", product.listingStatus)
        assertNotNull(product.url)
    }

    @Test
    fun безДанныхОбъявленияРаботаетOpenGraph() {
        val product = parse(
            avito = null,
            html = "<html><head><title>Кофемолка — Авито</title></head><body></body></html>",
            metas = mapOf(
                "og:site_name" to "Авито",
                "og:title" to "Кофемолка Bosch",
                "og:image" to "https://img.avito.st/image/1/1/kofemolka.jpg",
                "product:price:amount" to "4590"
            )
        )
        assertEquals("Кофемолка Bosch", product.title)
        assertEquals("4590", product.price.amount?.toPlainString())
        assertEquals("https://img.avito.st/image/1/1/kofemolka.jpg", product.mainImageUrl)
    }

    @Test
    fun числоОтзывовЧитаетсяИзПодписиПродавца() {
        assertEquals(388, AvitoParser.parseReviews("388 отзывов"))
        assertEquals(1400, AvitoParser.parseReviews("1,4k отзывов"))
        assertEquals(1, AvitoParser.parseReviews("1 отзыв"))
        assertNull(AvitoParser.parseReviews(null))
        assertNull(AvitoParser.parseReviews("без отзывов"))
    }

    @Test
    fun частноеЛицоОпределяется() {
        val private = json.parseToJsonElement(
            """{"title":"Велосипед","userType":"private","delivery":"false"}"""
        ) as JsonObject
        val product = parse(avito = private)
        assertEquals("Частное лицо", product.sellerType)
        assertEquals("Без доставки", product.delivery)
        assertFalse(product.price.isKnown)
    }

    @Test
    fun ценаДиапазономБерётсяПоНижнейГранице() {
        val data = json.parseToJsonElement(
            """{"title":"Видеокарта gtx 1080","priceValue":"12 750 — 15 000"}"""
        ) as JsonObject
        val product = parse(avito = data)
        assertEquals("12750", product.price.amount?.toPlainString())
    }

    @Test
    fun недоступноеОбъявлениеОтмечаетсяПоЗаголовку() {
        val data = json.parseToJsonElement(
            """{"title":"Объявление не посмотреть"}"""
        ) as JsonObject
        val product = parse(avito = data)
        assertEquals("Объявление удалено", product.listingStatus)
    }

    @Test
    fun данныеОбъявленияЧитаютсяИзИсходногоHtml() {
        val html = """
            <html><head><script>
            window.__initialData__ = "{\"item\":{\"item\":{\"title\":\"Магнитола\",\"price\":{\"value\":\"4 590\"},\"address\":\"Казань\"}}}";
            </script></head><body></body></html>
        """.trimIndent()
        val product = parse(avito = null, html = html)
        assertEquals("Магнитола", product.title)
        assertEquals("4590", product.price.amount?.toPlainString())
        assertEquals("Казань", product.city)
        assertEquals("html-initial-data", product.source)
    }
}
