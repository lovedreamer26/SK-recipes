package com.sk.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.ShoppingRepository
import com.sk.app.data.repo.ShoppingRepository.StockTransferResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal

/**
 * Перенос купленной позиции в запас продукта.
 *
 * Проверяются правила из ТЗ: название, количество и единица переносятся как
 * есть, штуки не превращаются в граммы, повторный перенос не создаёт вторую
 * запись, а история покупок от переноса не меняется.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class ShoppingStockTransferTest {

    private lateinit var db: SkDatabase
    private lateinit var shopping: ShoppingRepository

    @Before
    fun setUp() {
        val context: android.content.Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        shopping = ShoppingRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun addItem(
        listId: Long,
        name: String,
        quantity: String,
        unit: String
    ): Long {
        shopping.addManualItem(listId, name, quantity.toBigDecimal(), unit)
        // Последняя добавленная позиция — та, что только что создана.
        return shopping.itemsOf(listId).last().id
    }

    @Test
    fun переносСоздаётПродуктИЗапас() = runBlocking {
        val listId = shopping.createList("")
        val itemId = addItem(listId, "Картофель", "2", "kg")

        val result = shopping.transferToStock(itemId)

        assertTrue(result is StockTransferResult.Success)
        val success = result as StockTransferResult.Success
        assertEquals("Картофель", success.productName)
        assertEquals(BigDecimal("2"), success.quantity)
        assertEquals("kg", success.unit)

        val product = db.productDao().getById(success.productId)!!.product
        assertEquals(BigDecimal("2"), product.stockQuantity)
        assertEquals("kg", product.stockUnit)
    }

    @Test
    fun переносНеМеняетИсториюПокупок() = runBlocking {
        val listId = shopping.createList("")
        val itemId = addItem(listId, "Молоко", "1", "pcs")

        shopping.transferToStock(itemId)

        val item = shopping.itemsOf(listId).first()
        assertEquals(BigDecimal("1"), item.quantityNeeded)
        assertEquals("pcs", item.unit)
        assertEquals("Молоко", item.name)
    }

    @Test
    fun повторныйПереносНеСоздаётДубль() = runBlocking {
        val listId = shopping.createList("")
        val itemId = addItem(listId, "Сыр", "300", "g")

        val first = shopping.transferToStock(itemId)
        assertTrue(first is StockTransferResult.Success)

        val second = shopping.transferToStock(itemId)
        assertTrue(second is StockTransferResult.AlreadyMoved)

        assertEquals(1, db.productDao().count())
        val product = db.productDao().getAll().first().product
        assertEquals(BigDecimal("300"), product.stockQuantity)
    }

    @Test
    fun штукиНеПревращаютсяВГраммы() = runBlocking {
        val listId = shopping.createList("")
        val itemId = addItem(listId, "Яйца", "10", "pcs")

        val result = shopping.transferToStock(itemId) as StockTransferResult.Success

        assertEquals("pcs", result.unit)
        assertEquals(BigDecimal("10"), result.quantity)
    }

    @Test
    fun несовместимыеЕдиницыНеОбъединяются() = runBlocking {
        val listId = shopping.createList("")
        val first = addItem(listId, "Гречка", "1", "kg")
        shopping.transferToStock(first)

        val second = addItem(listId, "Гречка", "2", "pcs")
        val result = shopping.transferToStock(second)

        assertTrue(result is StockTransferResult.IncompatibleUnit)
        val product = db.productDao().getAll().first().product
        assertEquals(BigDecimal("1"), product.stockQuantity)
        assertEquals("kg", product.stockUnit)
    }

    @Test
    fun одинаковыеЕдиницыСкладываются() = runBlocking {
        val listId = shopping.createList("")
        val first = addItem(listId, "Мука", "1", "kg")
        shopping.transferToStock(first)

        val second = addItem(listId, "Мука", "500", "g")
        val result = shopping.transferToStock(second) as StockTransferResult.Success

        assertEquals(BigDecimal("1.5"), result.quantity)
        assertEquals("kg", result.unit)
    }
}
