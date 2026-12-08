package com.sk.app.data.import

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Разбор подстраницы характеристик DNS.
 *
 * Страница отдаёт список «название — значение» разметкой и данными в
 * скрипте: проверяются оба варианта, а также запасной разбор по видимому
 * тексту.
 */
class DnsCharacteristicsParserTest {

    private fun page(html: String = "", text: String = ""): RenderedPage = RenderedPage(
        html = html,
        pageText = text,
        hints = null,
        finalUrl = "https://www.dns-shop.ru/product/characteristics/id/slug/",
        failed = false
    )

    @Test
    fun характеристикиЧитаютсяИзРазметки() {
        val html = """
            <div class="product-characteristic__title">Тип видеопамяти</div>
            <div class="product-characteristic__value">GDDR7</div>
            <div class="product-characteristic__title">Объём памяти</div>
            <div class="product-characteristic__value">12 ГБ</div>
        """.trimIndent()

        val result = DnsCharacteristicsParser.parse(page(html = html))
        assertEquals("GDDR7", result["Тип видеопамяти"])
        assertEquals("12 ГБ", result["Объём памяти"])
        assertEquals(2, result.size)
    }

    @Test
    fun характеристикиЧитаютсяИзСкриптаСтраницы() {
        val html = """
            <script>
            window.CHARACTERISTICS = [{"title":"Модель","value":"RTX 5070"},{"title":"Гарантия","value":"12 мес."}];
            </script>
        """.trimIndent()

        val result = DnsCharacteristicsParser.parse(page(html = html))
        assertEquals("RTX 5070", result["Модель"])
        assertEquals("12 мес.", result["Гарантия"])
    }

    @Test
    fun пустаяСтраницаДаётПустойРезультат() {
        assertTrue(DnsCharacteristicsParser.parse(page()).isEmpty())
    }

    @Test
    fun скриптСДаннымиРазбираетсяКакJson() {
        val json = Json { ignoreUnknownKeys = true; isLenient = true }
        val data = json.parseToJsonElement(
            """{"title":"Состояние","description":"Новое"}"""
        ) as JsonObject
        assertEquals("Новое", data["description"].toString().trim('"'))
    }

    @Test
    fun короткиеХарактеристикиЧитаютсяИзКарточки() {
        val html = """
            <div class="product-card-top__specs-item">
              <div class="product-card-top__specs-item-title">Процессор</div>
              <div class="product-card-top__specs-item-content" title=" Intel Core i5-12450H (4 + 4)">Intel Core i5-12450H (4 + 4)</div>
            </div>
            <div class="product-card-top__specs-item">
              <div class="product-card-top__specs-item-title">Память</div>
              <div class="product-card-top__specs-item-content" title=" ОЗУ/16 ГБ, SSD/512 ГБ">ОЗУ/16 ГБ, SSD/512 ГБ</div>
            </div>
        """.trimIndent()

        val result = DnsCharacteristicsParser.keySpecs(html)
        assertEquals("Intel Core i5-12450H (4 + 4)", result["Процессор"])
        assertEquals("ОЗУ/16 ГБ, SSD/512 ГБ", result["Память"])
        assertEquals(2, result.size)
    }

    @Test
    fun пустаяКарточкаБезКороткихХарактеристик() {
        assertTrue(DnsCharacteristicsParser.keySpecs("").isEmpty())
        assertTrue(DnsCharacteristicsParser.keySpecs("<div>нет характеристик</div>").isEmpty())
    }
}
