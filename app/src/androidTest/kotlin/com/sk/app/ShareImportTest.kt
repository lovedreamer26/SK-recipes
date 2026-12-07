package com.sk.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.PhotoStorage
import com.sk.app.data.catalog.CatalogTransfer
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.CatalogRepository
import com.sk.app.data.repo.IngredientInput
import com.sk.app.data.repo.ProductInput
import com.sk.app.data.repo.ProductRepository
import com.sk.app.data.repo.RecipeInput
import com.sk.app.data.repo.RecipeRepository
import com.sk.app.data.repo.ShoppingRepository
import com.sk.app.data.repo.StepInput
import com.sk.app.data.repo.TimerInput
import com.sk.app.data.share.ShareBuilder
import com.sk.app.data.share.ShareCodec
import com.sk.app.data.share.ShareImporter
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
 * Обмен содержимым между пользователями.
 *
 * Проверяется полный путь: содержимое собрано из базы, сообщение
 * закодировано, разобрано и импортировано в базу получателя.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class ShareImportTest {

    private lateinit var context: Context
    private lateinit var db: SkDatabase
    private lateinit var shopping: ShoppingRepository
    private lateinit var recipes: RecipeRepository
    private lateinit var products: ProductRepository
    private lateinit var catalogs: CatalogRepository
    private lateinit var builder: ShareBuilder
    private lateinit var importer: ShareImporter

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val photoStorage = PhotoStorage(context)
        recipes = RecipeRepository(db)
        products = ProductRepository(db)
        catalogs = CatalogRepository(db)
        shopping = ShoppingRepository(db)
        val transfer = CatalogTransfer(db, catalogs, recipes, products, photoStorage)
        builder = ShareBuilder(shopping, recipes, products, photoStorage)
        importer = ShareImporter(db, shopping, recipes, products, catalogs, transfer, photoStorage)
    }

    @After
    fun tearDown() {
        db.close()
    }

    /** Сообщение проходит путь от базы отправителя до базы получателя. */
    private suspend fun sendAndReceive(packet: com.sk.app.data.share.SharePacket) =
        ShareCodec.decodeOrThrow(ShareCodec.encode(packet))

    @Test
    fun списокПокупокПереноситсяКДругомуПользователю() = runBlocking {
        catalogs.bootstrapCatalogs()
        products.saveProduct(
            ProductInput(
                name = "Молоко",
                packQuantity = BigDecimal.ONE,
                packUnit = "l",
                packPrice = BigDecimal("89.90")
            )
        )
        val listId = shopping.createList("Пятница")
        shopping.addManualItem(listId, "Молоко", BigDecimal("2"), "l")
        shopping.addManualItem(listId, "Хлеб", BigDecimal("1"), "pcs")

        val packet = builder.shoppingList(listId)!!
        val received = sendAndReceive(packet)
        val result = importer.import(received)

        assertTrue(result.isSuccess)
        assertNotNull(result.shoppingListId)
        val newId = result.shoppingListId!!
        // Список получателя не сливается со списком отправителя: появляется копия.
        assertEquals("Пятница (2)", shopping.getList(newId)?.name)

        val items = shopping.itemsOf(newId)
        assertEquals(2, items.size)
        val milk = items.first { it.name == "Молоко" }
        assertEquals("2", milk.quantityNeeded.toPlainString())
        assertEquals("l", milk.unit)
        // Продукт, который уже есть в базе получателя, связывается с позицией.
        assertNotNull("позиция не связана с продуктом", milk.productId)
    }

    @Test
    fun отметкиКупленоИЦеныПереносятся() = runBlocking {
        catalogs.bootstrapCatalogs()
        val listId = shopping.createList("С подсказками")
        shopping.addManualItem(listId, "Соль", BigDecimal("1"), "pcs")
        val item = shopping.itemsOf(listId).first()
        shopping.setBought(item.id, true)
        shopping.setActualPrice(item.id, BigDecimal("30"))

        val packet = builder.shoppingList(listId)!!
        val received = sendAndReceive(packet)
        val result = importer.import(received)
        val newId = result.shoppingListId!!

        val imported = shopping.itemsOf(newId).first()
        assertTrue("отметка «куплено» потерялась", imported.isBought)
        assertEquals("30", imported.actualPrice?.toPlainString())
    }

    @Test
    fun повторныйИмпортСпискаНеСливаетСписки() = runBlocking {
        catalogs.bootstrapCatalogs()
        val listId = shopping.createList("Пятница")
        shopping.addManualItem(listId, "Хлеб", BigDecimal("1"), "pcs")

        val packet = builder.shoppingList(listId)!!
        importer.import(sendAndReceive(packet))
        importer.import(sendAndReceive(packet))

        val names = shopping.observeListsOnce().map { it.name }
        // Список отправителя и две полученные копии — сливать их нельзя.
        assertEquals(3, names.size)
        assertTrue(names.contains("Пятница"))
        assertTrue(names.contains("Пятница (2)"))
        assertTrue(names.contains("Пятница (3)"))
    }

    @Test
    fun рецептПереноситсяКДругомуПользователю() = runBlocking {
        catalogs.bootstrapCatalogs()
        recipes.seedCategoriesIfEmpty()
        val recipeId = recipes.saveRecipe(
            RecipeInput(
                name = "Борщ постный",
                description = "Классический борщ",
                baseServings = 4,
                prepTimeMinutes = 20,
                cookTimeMinutes = 60,
                ingredients = listOf(
                    IngredientInput(
                        id = -1L,
                        name = "Свёкла",
                        quantity = BigDecimal("400"),
                        unit = "g"
                    )
                ),
                steps = listOf(
                    StepInput(
                        id = -1L,
                        orderIndex = 0,
                        title = "Отварить свёклу",
                        description = "Варить 40 минут",
                        durationSeconds = 2400,
                        timers = listOf(TimerInput(id = -1L, name = "Варка", durationSeconds = 2400))
                    )
                )
            )
        )

        val packet = builder.recipe(recipeId)!!
        val received = sendAndReceive(packet)
        val result = importer.import(received)

        assertTrue(result.isSuccess)
        val newId = result.recipeIds.first()
        val stored = recipes.getRecipe(newId)!!
        assertEquals("Борщ постный", stored.recipe.name)
        assertEquals(4, stored.recipe.baseServings)
        assertEquals(80, stored.recipe.totalTimeMinutes)
        assertEquals(1, stored.ingredients.size)
        assertEquals("Свёкла", stored.ingredients.first().name)
        assertEquals("400", stored.ingredients.first().quantity.toPlainString())
        assertEquals(1, stored.steps.size)
        assertEquals("Отварить свёклу", stored.steps.first().title)
        assertEquals(1, stored.timers.size)
    }

    @Test
    fun продуктИзЧужогоРецептаСоздаётсяБезЦены() = runBlocking {
        catalogs.bootstrapCatalogs()
        val recipeId = recipes.saveRecipe(
            RecipeInput(
                name = "Омлет",
                ingredients = listOf(
                    IngredientInput(
                        id = -1L,
                        name = "Яйца",
                        quantity = BigDecimal("3"),
                        unit = "pcs"
                    )
                )
            )
        )

        val packet = builder.recipe(recipeId)!!
        val result = importer.import(sendAndReceive(packet))

        // Каталог продуктов наполняется чеками и вручную: чужой рецепт
        // продуктов не создаёт и цен не выдумывает.
        val created = products.allProducts().firstOrNull { it.product.name == "Яйца" }
        assertNull("продукт из чужого рецепта не должен создаваться", created)
        val stored = recipes.getRecipe(result.recipeIds.first())!!
        assertEquals("Яйца", stored.ingredients.first().name)
        assertNull("ингредиент остаётся без продукта", stored.ingredients.first().productId)
    }

    @Test
    fun ценыОбновляютИзвестныйПродукт() = runBlocking {
        val productId = products.saveProduct(
            ProductInput(
                name = "Молоко",
                packQuantity = BigDecimal.ONE,
                packUnit = "l",
                packPrice = BigDecimal("100")
            )
        )

        // Цена пришла от другого пользователя: в базе у неё другой магазин.
        val packet = com.sk.app.data.share.SharePacket(
            kind = com.sk.app.data.share.ShareFormat.KIND_PRICES,
            title = "Цены на продукты",
            prices = listOf(
                com.sk.app.data.share.SharePrice(
                    name = "Молоко",
                    store = "Пятёрочка",
                    packQuantity = "1",
                    packUnit = "l",
                    packPrice = "89.90",
                    currency = "RUB"
                )
            )
        )

        val result = importer.import(sendAndReceive(packet))

        assertTrue(result.isSuccess)
        assertEquals(1, result.productsUpdated)
        assertEquals(0, result.productsCreated)
        assertEquals("89.90", products.getProduct(productId)?.product?.packPrice?.toPlainString())
    }

    @Test
    fun ценаНеизвестногоПродуктаСоздаётПродукт() = runBlocking {
        val packet = com.sk.app.data.share.SharePacket(
            kind = com.sk.app.data.share.ShareFormat.KIND_PRICES,
            title = "Цены на продукты",
            prices = listOf(
                com.sk.app.data.share.SharePrice(
                    name = "Гречка",
                    store = "Пятёрочка",
                    packQuantity = "1",
                    packUnit = "kg",
                    packPrice = "120"
                )
            )
        )

        val result = importer.import(sendAndReceive(packet))

        assertTrue(result.isSuccess)
        assertEquals(1, result.productsCreated)
        val created = products.allProducts().firstOrNull { it.product.name == "Гречка" }
        assertNotNull("продукт не создан", created)
        assertEquals("120", created!!.product.packPrice?.toPlainString())
        assertEquals("Пятёрочка", created.product.store)
    }

    @Test
    fun магазинПолучателяНеЗатирается() = runBlocking {
        val productId = products.saveProduct(
            ProductInput(
                name = "Молоко",
                packQuantity = BigDecimal.ONE,
                packUnit = "l",
                packPrice = BigDecimal("100"),
                store = "ВкусВилл"
            )
        )
        val packet = com.sk.app.data.share.SharePacket(
            kind = com.sk.app.data.share.ShareFormat.KIND_PRICES,
            prices = listOf(
                com.sk.app.data.share.SharePrice(
                    name = "Молоко",
                    store = "Пятёрочка",
                    packQuantity = "1",
                    packUnit = "l",
                    packPrice = "89.90"
                )
            )
        )

        importer.import(sendAndReceive(packet))

        // Цена обновилась, а магазин остался прежним.
        assertEquals("ВкусВилл", products.getProduct(productId)?.product?.store)
        assertEquals("89.90", products.getProduct(productId)?.product?.packPrice?.toPlainString())
    }

    @Test
    fun чужиеДанныеНеПопадаютВБазу() = runBlocking {
        val result = importer.import(
            com.sk.app.data.share.SharePacket(
                kind = "что-то другое",
                title = "Неизвестное"
            )
        )
        assertTrue(!result.isSuccess)
        assertEquals(0, shopping.countLists())
        assertEquals(0, recipes.count())
    }

    @Test
    fun списокПокупокВиденВСписке() = runBlocking {
        catalogs.bootstrapCatalogs()
        val listId = shopping.createList("Пятница")
        shopping.addManualItem(listId, "Хлеб", BigDecimal("1"), "pcs")
        val packet = builder.shoppingList(listId)!!
        importer.import(sendAndReceive(packet))

        val lists = shopping.observeLists().first()
        assertEquals(2, lists.size)
        assertTrue(lists.any { it.name == "Пятница" })
        assertTrue(lists.any { it.name == "Пятница (2)" })
    }
}
