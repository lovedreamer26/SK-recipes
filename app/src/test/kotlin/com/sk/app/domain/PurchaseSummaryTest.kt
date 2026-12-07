package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Расчёт сводки планируемых покупок.
 *
 * Главное правило: суммы в разных валютах не складываются, а товары без
 * известной цены считаются отдельно — иначе итог получается бессмысленным.
 */
class PurchaseSummaryTest {

    private fun item(
        title: String,
        price: String?,
        currency: String = "RUB",
        status: PurchaseStatus = PurchaseStatus.PLANNING,
        priority: PurchasePriority = PurchasePriority.MEDIUM
    ) = PurchaseItem(
        id = title.hashCode().toLong(),
        title = title,
        price = PurchasePrice(price?.let { BigDecimal(it) }, currency, PurchasePriceKind.NORMAL),
        status = status,
        priority = priority
    )

    @Test
    fun суммыСчитаютсяОтдельноПоВалютам() {
        val summary = purchaseSummary(
            listOf(
                item("Молоко", "100"),
                item("Сыр", "250"),
                item("Coffee", "20", "USD")
            ),
            emptyList()
        )

        assertEquals(2, summary.totalsByCurrency.size)
        assertEquals(BigDecimal("350"), summary.totalsByCurrency["RUB"])
        assertEquals(BigDecimal("20"), summary.totalsByCurrency["USD"])
    }

    @Test
    fun товарыБезЦеныСчитаютсяОтдельно() {
        val summary = purchaseSummary(
            listOf(
                item("Молоко", "100"),
                item("Подарок", null)
            ),
            emptyList()
        )

        assertEquals(1, summary.itemsWithoutPrice)
        assertEquals(BigDecimal("100"), summary.totalsByCurrency["RUB"])
    }

    @Test
    fun купленныеИОтменённыеВСуммуНеВходят() {
        val summary = purchaseSummary(
            listOf(
                item("Молоко", "100"),
                item("Сыр", "250", status = PurchaseStatus.PURCHASED),
                item("Йогурт", "80", status = PurchaseStatus.CANCELLED)
            ),
            emptyList()
        )

        assertEquals(BigDecimal("100"), summary.totalsByCurrency["RUB"])
        assertEquals(1, summary.plannedCount)
    }

    @Test
    fun срочныеСчитаютсяОтдельно() {
        val summary = purchaseSummary(
            listOf(
                item("Молоко", "100", priority = PurchasePriority.URGENT),
                item("Сыр", "250", priority = PurchasePriority.LOW)
            ),
            emptyList()
        )

        assertEquals(1, summary.priorityCount)
        assertEquals(2, summary.plannedCount)
    }

    @Test
    fun пустойРазделДаётНулевуюСводку() {
        val summary = purchaseSummary(emptyList(), emptyList())

        assertTrue(summary.totalsByCurrency.isEmpty())
        assertEquals(0, summary.plannedCount)
        assertEquals(0, summary.itemsWithoutPrice)
    }

    @Test
    fun статусИПриоритетЧитаютсяПоКоду() {
        assertEquals(PurchaseStatus.WAITING_DISCOUNT, PurchaseStatus.fromCode("waiting_discount"))
        assertEquals(PurchaseStatus.PLANNING, PurchaseStatus.fromCode("что-то другое"))
        assertEquals(PurchasePriority.HIGH, PurchasePriority.fromCode("high"))
        assertEquals(PurchasePriority.MEDIUM, PurchasePriority.fromCode(null))
    }
}
