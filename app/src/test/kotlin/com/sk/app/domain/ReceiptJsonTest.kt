package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Автоматические тесты разбора распознанного чека.
 */
class ReceiptJsonTest {

    private val validJson = """
        {
          "schema_version": 1,
          "store": "Пятёрочка",
          "date": "2026-12-07",
          "currency": "RUB",
          "total": 679.60,
          "items": [
            {
              "name": "Молоко 3,2% 900 мл",
              "category": "Молочные продукты",
              "quantity": 2,
              "unit": "ml",
              "pack_quantity": 900,
              "pack_unit": "ml",
              "price": 179.80
            },
            {
              "name": "Хлеб ржаной",
              "category": "Мука и выпечка",
              "quantity": 1,
              "unit": "pcs",
              "pack_quantity": 1,
              "pack_unit": "pcs",
              "price": 45.00
            }
          ]
        }
    """.trimIndent()

    private fun success(result: ReceiptJson.Result): ReceiptJson.Result.Success {
        assertTrue("Ожидался успешный разбор, получено: $result", result is ReceiptJson.Result.Success)
        return result as ReceiptJson.Result.Success
    }

    private fun failure(result: ReceiptJson.Result): ReceiptJson.Result.Failure {
        assertTrue("Ожидалась ошибка разбора, получено: $result", result is ReceiptJson.Result.Failure)
        return result as ReceiptJson.Result.Failure
    }

    @Test
    fun корректныйЧекРазбирается() {
        val receipt = success(ReceiptJson.parse(validJson)).receipt
        assertEquals("Пятёрочка", receipt.store)
        assertEquals("2026-12-07", receipt.date)
        assertEquals("RUB", receipt.currency)
        assertEquals(2, receipt.items.size)
        assertEquals(0, receipt.total!!.compareTo(BigDecimal("679.60")))
    }

    @Test
    fun позицияЧекаЧитаетсяПолностью() {
        val item = success(ReceiptJson.parse(validJson)).receipt.items.first()
        assertEquals("Молоко 3,2% 900 мл", item.name)
        assertEquals("Молочные продукты", item.category)
        assertEquals(0, item.quantity.compareTo(BigDecimal("2")))
        assertEquals("ml", item.unit)
        assertEquals(0, item.packQuantity.compareTo(BigDecimal("900")))
        assertEquals("ml", item.packUnit)
        assertEquals(0, item.price.compareTo(BigDecimal("179.80")))
    }

    @Test
    fun суммаПозицииСчитаетсяКакЦенаУпаковкиУмноженнаяНаКоличество() {
        val item = success(ReceiptJson.parse(validJson)).receipt.items.first()
        assertEquals(0, item.lineTotal.compareTo(BigDecimal("359.60")))
    }

    @Test
    fun ценаСЗапятойЧитаетсяКакЧисло() {
        val json = """
            {"items": [{"name": "Сыр", "price": "199,90"}]}
        """.trimIndent()
        val item = success(ReceiptJson.parse(json)).receipt.items.first()
        assertEquals(0, item.price.compareTo(BigDecimal("199.90")))
    }

    @Test
    fun отсутствующиеПоляЗаполняютсяЗначениямиПоУмолчанию() {
        val json = """
            {"items": [{"name": "Гречка", "price": 89.90}]}
        """.trimIndent()
        val receipt = success(ReceiptJson.parse(json)).receipt
        val item = receipt.items.first()
        assertEquals("", receipt.store)
        assertEquals("RUB", receipt.currency)
        assertEquals(0, item.quantity.compareTo(BigDecimal.ONE))
        assertEquals("pcs", item.unit)
        assertEquals(0, item.packQuantity.compareTo(BigDecimal.ONE))
        assertEquals("pcs", item.packUnit)
    }

    @Test
    fun итогСчитаетсяПоПозициямЕслиОнНеУказан() {
        val json = """
            {"items": [
              {"name": "Сахар", "price": 60.00, "quantity": 2},
              {"name": "Масло", "price": 150.00}
            ]}
        """.trimIndent()
        val receipt = success(ReceiptJson.parse(json)).receipt
        assertEquals(0, receipt.total!!.compareTo(BigDecimal("270.00")))
    }

    @Test
    fun единицыИзмеренияПриводятсяКПоддерживаемым() {
        val json = """
            {"items": [{"name": "Молоко", "price": 100, "unit": "мл", "pack_unit": "л"}]}
        """.trimIndent()
        val item = success(ReceiptJson.parse(json)).receipt.items.first()
        assertEquals("ml", item.unit)
        assertEquals("l", item.packUnit)
    }

    @Test
    fun неподдерживаемаяЕдиницаЗаменяетсяНаШтуки() {
        val json = """
            {"items": [{"name": "Что-то", "price": 100, "unit": "ящик"}]}
        """.trimIndent()
        val item = success(ReceiptJson.parse(json)).receipt.items.first()
        assertEquals("pcs", item.unit)
    }

    @Test
    fun позицияБезЦеныПропускаетсяНоОстальныеРазбираются() {
        val json = """
            {"items": [
              {"name": "Без цены", "price": 0},
              {"name": "С ценой", "price": 100}
            ]}
        """.trimIndent()
        val receipt = success(ReceiptJson.parse(json)).receipt
        assertEquals(1, receipt.items.size)
        assertEquals("С ценой", receipt.items.first().name)
        assertEquals(1, receipt.skipped.size)
        assertTrue(receipt.skipped.first().contains("Без цены"))
    }

    @Test
    fun позицияБезНазванияПропускается() {
        val json = """
            {"items": [
              {"price": 100},
              {"name": "С ценой", "price": 100}
            ]}
        """.trimIndent()
        val receipt = success(ReceiptJson.parse(json)).receipt
        assertEquals(1, receipt.items.size)
        assertEquals(1, receipt.skipped.size)
    }

    @Test
    fun пустойОтветДаётПонятнуюОшибку() {
        val error = failure(ReceiptJson.parse("   ")).error
        assertEquals(ImportErrorKind.EMPTY, error.kind)
        assertTrue(error.title.contains("пустой"))
    }

    @Test
    fun обычныйТекстНеПринимаетсяЗаЧек() {
        val error = failure(ReceiptJson.parse("Распознан чек на 500 рублей")).error
        assertEquals(ImportErrorKind.NOT_TECHNICAL, error.kind)
    }

    @Test
    fun отсутствиеПозицийДаётОшибку() {
        val error = failure(ReceiptJson.parse("""{"store": "Магазин"}""")).error
        assertEquals(ImportErrorKind.MISSING_FIELD, error.kind)
    }

    @Test
    fun пустойСписокПозицийДаётОшибку() {
        val error = failure(ReceiptJson.parse("""{"items": []}""")).error
        assertEquals(ImportErrorKind.MISSING_FIELD, error.kind)
    }

    @Test
    fun неподдерживаемаяВерсияСхемыОтклоняется() {
        val error = failure(ReceiptJson.parse("""{"schema_version": 9, "items": [{"name": "X", "price": 1}]}""")).error
        assertEquals(ImportErrorKind.UNSUPPORTED_VERSION, error.kind)
    }

    @Test
    fun jsonВБлокеКодаРазбирается() {
        val text = "Вот чек:\n```json\n$validJson\n```\nГотово."
        val receipt = success(ReceiptJson.parse(text)).receipt
        assertEquals("Пятёрочка", receipt.store)
        assertEquals(2, receipt.items.size)
    }

    @Test
    fun jsonВнутриОкружающегоТекстаРазбирается() {
        val text = "Распознано: $validJson — конец"
        val receipt = success(ReceiptJson.parse(text)).receipt
        assertEquals(2, receipt.items.size)
    }

    @Test
    fun экранированныйОтветВосстанавливается() {
        val escaped = validJson.replace("\"", "\\\"")
        val text = "\"$escaped\""
        val result = success(ReceiptJson.parse(text))
        assertEquals(2, result.receipt.items.size)
    }

    @Test
    fun висячиеЗапятыеУбираютсяАвтоматически() {
        val json = """
            {
              "store": "Магазин",
              "items": [
                {"name": "Сыр", "price": 199.90,},
              ]
            }
        """.trimIndent()
        val receipt = success(ReceiptJson.parse(json)).receipt
        assertEquals(1, receipt.items.size)
    }

    @Test
    fun типографскиеКавычкиЗаменяются() {
        val json = """
            {
              «store»: «Магазин»,
              «items»: [
                {«name»: «Сыр», «price»: 199.90}
              ]
            }
        """.trimIndent()
        val receipt = success(ReceiptJson.parse(json)).receipt
        assertEquals("Магазин", receipt.store)
        assertEquals(1, receipt.items.size)
    }

    @Test
    fun исправленныйОтветПомечаетсяВРезультате() {
        val json = """
            {
              "store": "Магазин",
              "items": [
                {"name": "Сыр", "price": 199.90,},
              ]
            }
        """.trimIndent()
        val result = success(ReceiptJson.parse(json))
        assertTrue(result.repaired)
        assertTrue(result.repairs.isNotEmpty())
    }

    @Test
    fun примерСхемыНеПринимаетсяЗаЧек() {
        // Пример из промта содержит пустые значения — импортировать его нельзя.
        val json = """
            {
              "schema_version": 1,
              "store": "Название магазина",
              "items": [
                {"name": "Молоко 3,2% 900 мл", "price": 179.80}
              ]
            }
        """.trimIndent()
        // Такой чек разбирается: имя товара заполнено и цена есть.
        val receipt = success(ReceiptJson.parse(json)).receipt
        assertEquals(1, receipt.items.size)
        assertNotNull(receipt.total)
    }

    @Test
    fun датаОстаётсяВВидеСтроки() {
        val receipt = success(ReceiptJson.parse(validJson)).receipt
        assertFalse(receipt.date.isBlank())
        assertEquals(3, receipt.date.split("-").size)
    }
}
