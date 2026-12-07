package com.sk.app.data.import

import com.sk.app.domain.Marketplace
import com.sk.app.domain.PurchasePrice
import com.sk.app.domain.PurchasePriceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

/**
 * Поиск дубликатов при импорте.
 *
 * Совпадение ищется по нормализованной ссылке, магазину с артикулом и — в
 * крайнем случае — по названию. Это защищает от двойного добавления одного
 * и того же товара.
 */
class DuplicateDetectorTest {

    private fun candidate(
        title: String,
        url: String = "",
        sku: String? = null,
        price: String? = null
    ) = ImportedProduct(
        title = title,
        shopName = "Ozon",
        marketplace = Marketplace.OZON.id,
        url = url,
        finalUrl = url,
        sku = sku,
        price = PurchasePrice(price?.let { BigDecimal(it) }, "RUB", PurchasePriceKind.NORMAL)
    )

    private fun saved(
        itemId: Long,
        key: String,
        reason: DuplicateReason,
        price: String? = null
    ) = DuplicateCandidate(
        itemId = itemId,
        title = key,
        reason = reason,
        price = PurchasePrice(price?.let { BigDecimal(it) }, "RUB", PurchasePriceKind.NORMAL)
    )

    @Test
    fun одинаковаяСсылкаСчитаетсяДубликатом() {
        val existing = listOf(
            saved(1, "ozon.ru/product/1234567-a", DuplicateReason.NORMALIZED_URL)
        )
        val product = candidate(
            title = "Кофемолка",
            url = "https://www.ozon.ru/product/1234567-a/?utm_source=tg"
        )

        val found = DuplicateDetector.find(existing, product)

        assertNotNull(found)
        assertEquals(1L, found!!.itemId)
    }

    @Test
    fun одинаковыйАртикулСчитаетсяДубликатом() {
        val existing = listOf(saved(2, "1234567", DuplicateReason.SHOP_AND_SKU))
        val product = candidate(title = "Чай", url = "https://www.ozon.ru/product/chay-7654321/", sku = "1234567")

        val found = DuplicateDetector.find(existing, product)

        assertNotNull(found)
        assertEquals(2L, found!!.itemId)
    }

    @Test
    fun одинаковоеНазваниеСчитаетсяДубликатом() {
        val existing = listOf(saved(3, "кофемолка zx 150 вт чёрная", DuplicateReason.TITLE))
        val product = candidate(title = "Кофемолка ZX, 150 Вт, чёрная", url = "https://www.ozon.ru/product/other-1/")

        val found = DuplicateDetector.find(existing, product)

        assertNotNull(found)
        assertEquals(3L, found!!.itemId)
    }

    @Test
    fun разныеТоварыНеСчитаютсяДубликатами() {
        val existing = listOf(
            saved(1, "ozon.ru/product/1234567-a", DuplicateReason.NORMALIZED_URL),
            saved(2, "7654321", DuplicateReason.SHOP_AND_SKU)
        )
        val product = candidate(title = "Другая кофемолка", url = "https://www.ozon.ru/product/9999999-b/", sku = "5555555")

        assertNull(DuplicateDetector.find(existing, product))
    }

    @Test
    fun пустойСписокНеДаётДубликатов() {
        val product = candidate(title = "Любой", url = "https://www.ozon.ru/product/1/")
        assertNull(DuplicateDetector.find(emptyList(), product))
    }

    @Test
    fun ключНазванияПриводитсяКСравнимомуВиду() {
        assertEquals(
            DuplicateDetector.titleKey("Кофемолка ZX, 150 Вт!"),
            DuplicateDetector.titleKey("  кофемолка   zx  150 вт  ")
        )
    }
}
