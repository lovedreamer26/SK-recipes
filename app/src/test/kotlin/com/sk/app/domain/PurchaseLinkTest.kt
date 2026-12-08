package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Работа со ссылками на товары.
 *
 * Проверяется то, от чего зависит импорт: ссылка находится в тексте,
 * площадка определяется, шумовые параметры не мешают находить дубликаты.
 */
class PurchaseLinkTest {

    @Test
    fun ссылкаНаходитсяВТекстеСообщения() {
        val text = "Посмотри этот товар https://www.ozon.ru/product/1234567-abc/?from_sku=1 — классный"
        assertEquals("https://www.ozon.ru/product/1234567-abc/?from_sku=1", PurchaseLink.extractUrl(text))
    }

    @Test
    fun ссылкаБезСхемыРаспознаётся() {
        assertEquals("https://ozon.ru/product/1234567-abc/", PurchaseLink.extractUrl("ozon.ru/product/1234567-abc/"))
    }

    @Test
    fun вТекстеБезСсылкиПусто() {
        assertNull(PurchaseLink.extractUrl("просто слова без адреса"))
        assertNull(PurchaseLink.extractUrl(null))
        assertNull(PurchaseLink.extractUrl("   "))
    }

    @Test
    fun площадкаОпределяетсяПоХосту() {
        assertEquals(Marketplace.OZON, PurchaseLink.detect("https://www.ozon.ru/product/1234567-abc/"))
        assertEquals(Marketplace.OZON, PurchaseLink.detect("https://ozon.ru/t/abc123/"))
        assertEquals(Marketplace.WILDBERRIES, PurchaseLink.detect("https://www.wildberries.ru/catalog/12345/"))
        assertEquals(Marketplace.YANDEX_MARKET, PurchaseLink.detect("https://market.yandex.ru/product/12345/"))
        assertEquals(Marketplace.DNS, PurchaseLink.detect("https://www.dns-shop.ru/product/12345/"))
        assertEquals(Marketplace.AVITO, PurchaseLink.detect("https://www.avito.ru/moskva/noutbuki/7867023524"))
        assertEquals(Marketplace.AVITO, PurchaseLink.detect("https://avito.ru/item/7867023524"))
        assertEquals(Marketplace.MVIDEO, PurchaseLink.detect("https://www.mvideo.ru/product/12345/"))
        assertEquals(Marketplace.ALIEXPRESS, PurchaseLink.detect("https://aliexpress.ru/item/12345.html"))
    }

    @Test
    fun неизвестнаяПлощадкаНеОпределяется() {
        assertNull(PurchaseLink.detect("https://example.com/product/1"))
        assertNull(PurchaseLink.detect(null))
    }

    @Test
    fun поддерживаютсяOzonDnsИАвито() {
        assertTrue(Marketplace.OZON.isSupported)
        assertTrue(Marketplace.DNS.isSupported)
        assertTrue(Marketplace.AVITO.isSupported)
        assertFalse(Marketplace.WILDBERRIES.isSupported)
        assertFalse(Marketplace.YANDEX_MARKET.isSupported)
        assertFalse(Marketplace.MVIDEO.isSupported)
        assertFalse(Marketplace.ALIEXPRESS.isSupported)
    }

    @Test
    fun шумовыеПараметрыНеВлияютНаНормализацию() {
        val noisy = PurchaseLink.normalize("https://www.ozon.ru/product/1234567-abc/?from_sku=9&utm_source=tg")
        val clean = PurchaseLink.normalize("https://ozon.ru/product/1234567-abc")
        assertEquals(clean, noisy)
    }

    @Test
    fun вариантТовараОстаётсяВНормализованнойСсылке() {
        // Разные варианты одного товара — разные покупки, поэтому параметр
        // variant не считается шумовым.
        val normalized = PurchaseLink.normalize("https://ozon.ru/product/1234567-abc/?variant=gold")
        assertTrue(normalized.contains("variant=gold"))
    }

    @Test
    fun нормализацияУбираетХостПрефиксИЗавершающийСлеш() {
        assertEquals(
            "ozon.ru/product/1234567-abc",
            PurchaseLink.normalize("https://www.ozon.ru/product/1234567-abc/")
        )
    }

    @Test
    fun значимыеПараметрыСохраняются() {
        val normalized = PurchaseLink.normalize("https://ozon.ru/product/1/?variant=gold&color=red")
        assertTrue(normalized.contains("variant=gold"))
        assertTrue(normalized.contains("color=red"))
    }

    @Test
    fun пустаяСсылкаДаётПустойРезультат() {
        assertEquals("", PurchaseLink.normalize(null))
        assertEquals("", PurchaseLink.normalize("  "))
    }

    @Test
    fun артикулДостаётсяИзАдреса() {
        assertEquals("1234567", PurchaseLink.sku("https://www.ozon.ru/product/1234567-abc/"))
        assertEquals("1234567", PurchaseLink.sku("https://www.ozon.ru/product/some-name-1234567/"))
        assertNull(PurchaseLink.sku("https://ozon.ru/t/abc/"))
    }

    @Test
    fun короткаяСсылкаОпознаётся() {
        assertTrue(PurchaseLink.isShortLink("https://ozon.ru/t/abc123/"))
        assertTrue(PurchaseLink.isShortLink("https://ozon.ru/link/abc123/"))
        assertFalse(PurchaseLink.isShortLink("https://ozon.ru/product/1234567-abc/"))
        assertFalse(PurchaseLink.isShortLink(null))
    }

    @Test
    fun идентификаторОбъявленияАвитоДостаётсяИзАдреса() {
        assertEquals(
            "7867023524",
            PurchaseLink.sku("https://www.avito.ru/moskva/noutbuki/transformery_7867023524")
        )
    }

    @Test
    fun состояниеТовараОпределяетНовыйИлиПодержанный() {
        val new = PurchaseItem(title = "Кофеварка", condition = "Новое")
        val used = PurchaseItem(title = "Кофеварка", condition = "Б/у")
        val excellent = PurchaseItem(title = "Кофеварка", condition = "Отличное")
        val unknown = PurchaseItem(title = "Кофеварка")

        assertTrue(new.isNewCondition)
        assertFalse(new.isUsedCondition)
        assertFalse(used.isNewCondition)
        assertTrue(used.isUsedCondition)
        assertTrue(excellent.isUsedCondition)
        assertFalse(unknown.isUsedCondition)
    }
}
