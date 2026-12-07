package com.sk.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.import.ImportedProduct
import com.sk.app.data.repo.PurchaseRepository
import com.sk.app.data.db.SkDatabase
import com.sk.app.domain.PurchasePrice
import com.sk.app.domain.PurchasePriceKind
import com.sk.app.domain.PurchasePriority
import com.sk.app.domain.PurchaseStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal

/**
 * Хранение раздела «Покупки».
 *
 * Проверяется главное: личные поля карточки не затираются обновлением из
 * магазина, цены разных типов хранятся раздельно, история цен и покупок
 * накапливается, дубликаты находятся.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class PurchaseRepositoryTest {

    private lateinit var db: SkDatabase
    private lateinit var repository: PurchaseRepository

    @Before
    fun setUp() {
        val context: android.content.Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PurchaseRepository(db.purchaseDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun product(
        title: String = "Кофемолка",
        url: String = "https://www.ozon.ru/product/kofemolka-1234567/",
        price: String? = "4590",
        sku: String? = "1234567"
    ) = ImportedProduct(
        title = title,
        shopName = "Ozon",
        url = url,
        finalUrl = url,
        sku = sku,
        price = PurchasePrice(price?.let { BigDecimal(it) }, "RUB", PurchasePriceKind.NORMAL),
        discountPrice = PurchasePrice(BigDecimal("3990"), "RUB", PurchasePriceKind.DISCOUNT),
        cardPrice = PurchasePrice(BigDecimal("4190"), "RUB", PurchasePriceKind.CARD),
        mainImageUrl = "https://cdn.ozon.ru/photo.jpg",
        characteristics = mapOf("Мощность" to "150 Вт")
    )

    @Test
    fun карточкаСохраняетсяСоВсемиПолями() = runBlocking {
        val id = repository.saveImported(product(), catalogId = null)

        val item = repository.item(id)
        assertNotNull(item)
        assertEquals("Кофемолка", item!!.title)
        assertEquals("4590", item.price.amount?.toPlainString())
        assertEquals("3990", item.discountPrice.amount?.toPlainString())
        assertEquals("4190", item.cardPrice.amount?.toPlainString())
        assertEquals("1234567", item.sku)
        assertEquals("150 Вт", item.characteristics["Мощность"])
        assertEquals(PurchaseItemSource.from(item.source), PurchaseItemSource.IMPORT)
    }

    @Test
    fun личныеПоляНеЗатираютсяОбновлением() = runBlocking {
        val id = repository.saveImported(product(), catalogId = null)
        repository.updateItem(
            repository.item(id)!!.copy(
                comment = "мой комментарий",
                priority = PurchasePriority.URGENT,
                status = PurchaseStatus.WAITING_DISCOUNT,
                isFavorite = true
            )
        )

        repository.applyRefreshedData(id, product(title = "Кофемолка ZX", price = "3999"))

        val item = repository.item(id)!!
        assertEquals("мой комментарий", item.comment)
        assertEquals(PurchasePriority.URGENT, item.priority)
        assertEquals(PurchaseStatus.WAITING_DISCOUNT, item.status)
        assertTrue(item.isFavorite)
        // Данные магазина при этом обновились.
        assertEquals("Кофемолка ZX", item.title)
        assertEquals("3999", item.price.amount?.toPlainString())
    }

    @Test
    fun историяЦенНакапливается() = runBlocking {
        val id = repository.saveImported(product(), catalogId = null)
        repository.recordPrice(id, BigDecimal("3999"), "RUB", PurchasePriceKind.NORMAL)
        repository.applyRefreshedData(id, product(price = "3899"))

        val records = repository.priceRecords(id)
        assertTrue(records.size >= 2)
        assertEquals("4590", records.first().amount?.toPlainString())
        assertEquals("3899", records.last().amount?.toPlainString())
    }

    @Test
    fun историяПокупокСохраняется() = runBlocking {
        val id = repository.saveImported(product(), catalogId = null)
        repository.addHistory(
            com.sk.app.domain.PurchaseHistoryRecord(
                itemId = id,
                title = "Кофемолка",
                shopName = "Ozon",
                actualPrice = BigDecimal("4500"),
                currency = "RUB",
                quantity = 1,
                purchasedAt = 1000
            )
        )

        val history = repository.observeHistory().first()
        assertEquals(1, history.size)
        assertEquals("4500", history.first().actualPrice?.toPlainString())
    }

    @Test
    fun каталогУдаляетсяТоварыОстаются() = runBlocking {
        val catalogId = repository.createCatalog("Техника")
        val itemId = repository.saveImported(product(), catalogId = catalogId)

        repository.deleteCatalog(catalogId, moveItemsToUnassigned = false)

        assertNull(repository.catalogs().firstOrNull { it.id == catalogId })
        assertNotNull(repository.item(itemId))
    }

    @Test
    fun товарыПереносятсяВНераспределённые() = runBlocking {
        val catalogId = repository.createCatalog("Техника")
        val itemId = repository.saveImported(product(), catalogId = catalogId)

        repository.deleteCatalog(catalogId, moveItemsToUnassigned = true)

        assertNull(repository.item(itemId)!!.catalogId)
    }

    @Test
    fun дубликатНаходитсяПоСсылке() = runBlocking {
        repository.saveImported(product(), catalogId = null)

        val candidates = repository.duplicateCandidates()
        assertEquals(1, candidates.size)
        assertEquals("ozon.ru/product/kofemolka-1234567", candidates.first().title)
    }

    @Test
    fun сводкаСчитаетсяПоВалютам() = runBlocking {
        repository.saveImported(product(), catalogId = null)
        val second = product(title = "Чай", url = "https://www.ozon.ru/product/chay-7654321/", price = "250", sku = "7654321")
        repository.saveImported(second, catalogId = null)

        val summary = repository.summary()
        assertEquals(2, summary.plannedCount)
        assertEquals(BigDecimal("4840"), summary.totalsByCurrency["RUB"])
    }

    @Test
    fun цельЗакрываетсяПобедителем() = runBlocking {
        val itemId = repository.saveImported(product(), catalogId = null)
        val goalId = repository.createGoal("Кофемолка", BigDecimal("5000"), "RUB")

        repository.setGoalWinner(goalId, itemId)

        val goal = repository.goals().first()
        assertEquals(itemId, goal.winnerItemId)
        assertNotNull(goal.closedAt)
    }

    @Test
    fun сравнениеСобираетТовары() = runBlocking {
        val first = repository.saveImported(product(), catalogId = null)
        val second = repository.saveImported(
            product(title = "Чай", url = "https://www.ozon.ru/product/chay-7654321/", sku = "7654321"),
            catalogId = null
        )

        val comparisonId = repository.createComparison("Кофе или чай", null, listOf(first, second))

        val comparisons = repository.comparisons()
        assertEquals(1, comparisons.size)
        assertEquals(2, comparisons.first().itemIds.size)
        assertEquals(comparisonId, comparisons.first().id)
    }

    /** Источник карточки: импорт или ручное создание. */
    private enum class PurchaseItemSource(val code: String) {
        MANUAL("manual"),
        IMPORT("import"),
        CHATGPT("chatgpt");

        companion object {
            fun from(code: String) = entries.firstOrNull { it.code == code } ?: MANUAL
        }
    }
}
