package com.sk.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.ReceiptItemEntity
import com.sk.app.data.receipts.PlanEntry
import com.sk.app.data.receipts.ReceiptImporter
import com.sk.app.data.receipts.ReceiptPlanner
import com.sk.app.data.repo.ProductInput
import com.sk.app.data.repo.ProductRepository
import com.sk.app.data.repo.ReceiptRepository
import com.sk.app.domain.ReceiptJson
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
 * Раздел «Чеки»: полный путь от распознанного чека до записанных цен.
 *
 * Проверяется главное: позиция чека создаёт продукт (или находит имеющийся)
 * и записывает в него цену.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class ReceiptImportTest {

    private lateinit var context: Context
    private lateinit var db: SkDatabase
    private lateinit var products: ProductRepository
    private lateinit var receipts: ReceiptRepository
    private lateinit var planner: ReceiptPlanner
    private lateinit var importer: ReceiptImporter

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        products = ProductRepository(db)
        receipts = ReceiptRepository(db)
        planner = ReceiptPlanner(products)
        importer = ReceiptImporter(products)
    }

    @After
    fun tearDown() {
        db.close()
    }

    /** Ответ ChatGPT с распознанным чеком. */
    private val answer = """
        {
          "schema_version": 1,
          "store": "Пятёрочка",
          "date": "2026-12-07",
          "currency": "RUB",
          "total": 224.80,
          "items": [
            {
              "name": "Молоко 3,2% 900 мл",
              "category": "Молочные продукты",
              "quantity": 1,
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

    private fun parsed(): ReceiptJson.Receipt {
        val result = ReceiptJson.parse(answer)
        assertTrue("Чек должен разбираться, получено: $result", result is ReceiptJson.Result.Success)
        return (result as ReceiptJson.Result.Success).receipt
    }

    @Test
    fun чекСоздаётПродуктыИЗаписываетЦены() = runBlocking {
        val plan = planner.plan(parsed())
        assertEquals(2, plan.entries.size)
        assertEquals(2, plan.newCount)

        val result = importer.apply(plan)
        assertTrue(result.isSuccess)
        assertEquals(2, result.productsCreated)

        val all = products.allProducts()
        assertEquals(2, all.size)

        val milk = all.first { it.product.name == "Молоко 3,2% 900 мл" }
        assertEquals(0, milk.product.packPrice!!.compareTo(BigDecimal("179.80")))
        assertEquals(0, milk.product.packQuantity.compareTo(BigDecimal("900")))
        assertEquals("ml", milk.product.packUnit)
        assertEquals("Пятёрочка", milk.product.store)

        val bread = all.first { it.product.name == "Хлеб ржаной" }
        assertEquals(0, bread.product.packPrice!!.compareTo(BigDecimal("45.00")))
    }

    @Test
    fun категорияИзЧекаПроставляетсяПродукту() = runBlocking {
        importer.apply(planner.plan(parsed()))
        val milk = products.allProducts().first { it.product.name == "Молоко 3,2% 900 мл" }
        val categories = products.observeProductCategories().first()
        val categoryName = categories.firstOrNull { it.id == milk.product.categoryId }?.name
        assertEquals("Молочные продукты", categoryName)
    }

    @Test
    fun существующийПродуктНаходитсяИЦенаОбновляется() = runBlocking {
        val id = products.saveProduct(
            ProductInput(
                name = "Хлеб ржаной",
                packQuantity = BigDecimal.ONE,
                packUnit = "pcs",
                packPrice = BigDecimal("40.00")
            )
        )

        val plan = planner.plan(parsed())
        val breadEntry = plan.entries.first { it.item.name == "Хлеб ржаной" }
        assertTrue("Хлеб должен быть найден в базе", breadEntry is PlanEntry.Existing)

        val result = importer.apply(plan)
        assertEquals(1, result.productsUpdated)
        assertEquals(1, result.productsCreated)
        assertEquals(1, result.pricesChanged)

        val updated = products.getProduct(id)!!.product
        assertEquals(0, updated.packPrice!!.compareTo(BigDecimal("45.00")))
        assertNotNull(updated.priceUpdatedAt)
    }

    @Test
    fun продуктНаходитсяПоСинониму() = runBlocking {
        products.saveProduct(
            ProductInput(
                name = "Молоко",
                packQuantity = BigDecimal("900"),
                packUnit = "ml",
                packPrice = BigDecimal("170.00"),
                aliases = listOf("Молоко 3,2% 900 мл")
            )
        )

        val plan = planner.plan(parsed())
        val milkEntry = plan.entries.first { it.item.name == "Молоко 3,2% 900 мл" }
        assertTrue(milkEntry is PlanEntry.Existing)
    }

    @Test
    fun неоднозначноеСовпадениеНеСчитаетсяЗаНайденныйПродукт() = runBlocking {
        // Два продукта с одинаковым названием: цена не должна встать ни на один из них.
        products.saveProduct(
            ProductInput(name = "Хлеб", packQuantity = BigDecimal.ONE, packUnit = "pcs")
        )
        products.saveProduct(
            ProductInput(name = "Хлеб", packQuantity = BigDecimal.ONE, packUnit = "pcs")
        )

        val plan = planner.plan(parsed())
        val breadEntry = plan.entries.first { it.item.name == "Хлеб ржаной" }
        assertTrue(breadEntry is PlanEntry.New)
    }

    @Test
    fun упаковкаПоУмолчаниюЗаменяетсяУпаковкойЧека() = runBlocking {
        // Продукт из ингредиента рецепта: упаковка «1 г», цены нет.
        products.saveProduct(
            ProductInput(
                name = "Молоко",
                packQuantity = BigDecimal.ONE,
                packUnit = "ml",
                packPrice = null
            )
        )

        val plan = planner.plan(parsed())
        val milkEntry = plan.entries.first { it.item.name == "Молоко 3,2% 900 мл" }
        assertTrue(milkEntry is PlanEntry.Existing)
        assertTrue((milkEntry as PlanEntry.Existing).packChanged)
        // Цена чека — как в чеке, без пересчёта в «1 мл».
        assertEquals(0, milkEntry.newPrice.compareTo(BigDecimal("179.80")))

        importer.apply(plan)

        val milk = products.allProducts().first { it.product.name == "Молоко" }.product
        assertEquals(0, milk.packPrice!!.compareTo(BigDecimal("179.80")))
        assertEquals(0, milk.packQuantity.compareTo(BigDecimal("900")))
        assertEquals("ml", milk.packUnit)
    }

    @Test
    fun ценаПересчитываетсяПодУпаковкуПродукта() = runBlocking {
        // В базе молоко в литровой упаковке, в чеке — 900 мл за 179,80.
        products.saveProduct(
            ProductInput(
                name = "Молоко",
                packQuantity = BigDecimal("1000"),
                packUnit = "ml",
                packPrice = BigDecimal("190.00")
            )
        )

        val plan = planner.plan(parsed())
        val milkEntry = plan.entries.first {
            it.item.name == "Молоко 3,2% 900 мл"
        }
        assertTrue(milkEntry is PlanEntry.Existing)
        // 179,80 за 900 мл → 199,78 за 1000 мл.
        assertEquals(0, (milkEntry as PlanEntry.Existing).newPrice.compareTo(BigDecimal("199.78")))
    }

    @Test
    fun позицииЧекаСохраняютсяВместеСЦенами() = runBlocking {
        val receiptId = receipts.createReceipt(photoPath = "/tmp/receipt.jpg", store = "Пятёрочка")
        val result = importer.apply(planner.plan(parsed()))

        receipts.replaceItems(
            receiptId,
            result.applied.mapIndexed { index, applied ->
                ReceiptItemEntity(
                    receiptId = receiptId,
                    productId = applied.productId,
                    name = applied.item.name,
                    quantity = applied.item.quantity,
                    unit = applied.item.unit,
                    packQuantity = applied.item.packQuantity,
                    packUnit = applied.item.packUnit,
                    price = applied.price,
                    isNewProduct = applied.isNewProduct,
                    sortOrder = index
                )
            }
        )
        receipts.markRecognized(receiptId, "Пятёрочка", null, BigDecimal("224.80"))

        val items = receipts.itemsOf(receiptId)
        assertEquals(2, items.size)
        assertEquals("Молоко 3,2% 900 мл", items.first().name)
        assertNotNull(items.first().productId)
        assertTrue(items.all { it.isNewProduct })

        val receipt = receipts.getReceipt(receiptId)!!
        assertTrue(receipt.isRecognized)
        assertEquals("Пятёрочка", receipt.store)
        assertEquals(0, receipt.total!!.compareTo(BigDecimal("224.80")))
    }

    @Test
    fun удалениеПродуктаОбнуляетСсылкуВПозицииЧека() = runBlocking {
        val receiptId = receipts.createReceipt(photoPath = "/tmp/receipt.jpg")
        val result = importer.apply(planner.plan(parsed()))
        receipts.replaceItems(
            receiptId,
            result.applied.mapIndexed { index, applied ->
                ReceiptItemEntity(
                    receiptId = receiptId,
                    productId = applied.productId,
                    name = applied.item.name,
                    price = applied.price,
                    sortOrder = index
                )
            }
        )

        val productId = result.applied.first().productId
        products.deleteProduct(productId)

        val items = receipts.itemsOf(receiptId)
        assertEquals(2, items.size)
        assertNull("Ссылка на удалённый продукт должна обнулиться", items.first().productId)
    }

    @Test
    fun удалениеЧекаУдаляетЕгоПозиции() = runBlocking {
        val receiptId = receipts.createReceipt(photoPath = "/tmp/receipt.jpg")
        val result = importer.apply(planner.plan(parsed()))
        receipts.replaceItems(
            receiptId,
            result.applied.mapIndexed { index, applied ->
                ReceiptItemEntity(
                    receiptId = receiptId,
                    productId = applied.productId,
                    name = applied.item.name,
                    price = applied.price,
                    sortOrder = index
                )
            }
        )

        receipts.deleteReceipt(receiptId)
        assertTrue(receipts.itemsOf(receiptId).isEmpty())
    }

    @Test
    fun чекВиденВСпискеРаздела() = runBlocking {
        val receiptId = receipts.createReceipt(photoPath = "/tmp/receipt.jpg", store = "Пятёрочка")
        val result = importer.apply(planner.plan(parsed()))
        receipts.replaceItems(
            receiptId,
            result.applied.mapIndexed { index, applied ->
                ReceiptItemEntity(
                    receiptId = receiptId,
                    productId = applied.productId,
                    name = applied.item.name,
                    price = applied.price,
                    sortOrder = index
                )
            }
        )
        receipts.markRecognized(receiptId, "Пятёрочка", null, BigDecimal("224.80"))

        val list = receipts.observeReceipts().first()
        assertEquals(1, list.size)
        assertEquals("Пятёрочка", list.first().store)
        assertEquals(2, list.first().itemCount)
        assertTrue(list.first().isRecognized)
    }

    @Test
    fun повторныйИмпортТогоЖеЧекаНеСоздаётДублейПродуктов() = runBlocking {
        importer.apply(planner.plan(parsed()))
        importer.apply(planner.plan(parsed()))
        // Второй раз продукт уже найден: цена обновляется, новый не создаётся.
        assertEquals(2, products.allProducts().size)
    }
}
