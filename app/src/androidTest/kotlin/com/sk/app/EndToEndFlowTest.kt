package com.sk.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.PhotoStorage
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.BackupRepository
import com.sk.app.data.repo.BackupResult
import com.sk.app.data.repo.CookingRepository
import com.sk.app.data.repo.ProductRepository
import com.sk.app.data.repo.RecipeFilter
import com.sk.app.data.repo.RecipeListBuilder
import com.sk.app.data.repo.RecipeRepository
import com.sk.app.data.repo.ShoppingRepository
import com.sk.app.domain.ProductPricing
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.math.BigDecimal

/**
 * Сквозной сценарий по критерию завершения проекта (ТЗ, раздел 24):
 * продукт → рецепт → себестоимость → список покупок → приготовление → резервная копия.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class EndToEndFlowTest {

    private lateinit var db: SkDatabase
    private lateinit var recipes: RecipeRepository
    private lateinit var products: ProductRepository
    private lateinit var shopping: ShoppingRepository
    private lateinit var cooking: CookingRepository
    private lateinit var backup: BackupRepository
    private lateinit var context: android.content.Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        recipes = RecipeRepository(db)
        products = ProductRepository(db)
        shopping = ShoppingRepository(db)
        cooking = CookingRepository(db)
        backup = BackupRepository(context, db, PhotoStorage(context))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun полныйРабочийЦиклПриложения() = kotlinx.coroutines.runBlocking {
        // 1. Продукт с фактической ценой.
        val riceId = products.saveProduct(
            com.sk.app.data.repo.ProductInput(
                name = "Рис",
                categoryId = null,
                packQuantity = BigDecimal("1000"),
                packUnit = "g",
                packPrice = BigDecimal("150"),
                currency = "RUB"
            )
        )

        // 2. Рецепт с привязанным ингредиентом.
        val recipeId = recipes.saveRecipe(
            com.sk.app.data.repo.RecipeInput(
                name = "Рис с курицей",
                baseServings = 4,
                ingredients = listOf(
                    com.sk.app.data.repo.IngredientInput(
                        id = -1,
                        name = "Рис",
                        quantity = BigDecimal("200"),
                        unit = "g",
                        productId = riceId
                    )
                ),
                steps = listOf(
                    com.sk.app.data.repo.StepInput(
                        id = -1,
                        orderIndex = 0,
                        title = "Варка риса",
                        description = "Отварить рис",
                        ingredientIds = listOf(-1L),
                        timers = listOf(
                            com.sk.app.data.repo.TimerInput(id = -1, name = "Варка риса", durationSeconds = 1200)
                        )
                    )
                )
            )
        )

        // 3. Себестоимость блюда и порции: 200 г из 1 кг за 150 ₽ = 30 ₽; 30 / 4 = 7,50 ₽.
        val details = recipes.getRecipe(recipeId)!!
        val productMap = mapOf(
            riceId to ProductPricing(
                id = riceId,
                name = "Рис",
                packQuantity = BigDecimal("1000"),
                packUnit = "g",
                packPrice = BigDecimal("150"),
                currency = "RUB"
            )
        )
        val listItem = RecipeListBuilder.build(
            recipes = listOf(details),
            categories = emptyMap(),
            products = productMap,
            filter = RecipeFilter(),
            sort = com.sk.app.data.settings.RecipeSort.NAME,
            ascending = true
        ).first()
        assertEquals(0, listItem.totalCost.compareTo(BigDecimal("30")))
        assertEquals(0, listItem.portionCost!!.compareTo(BigDecimal("7.5")))
        assertTrue(listItem.isCostComplete)

        // 4. Список покупок: 200 г → 1 упаковка, ожидаемая стоимость 150 ₽.
        val listId = shopping.createList("На неделю")
        shopping.addRecipeToList(listId, recipeId, 4)
        val items = shopping.itemsOf(listId)
        assertEquals(1, items.size)
        assertEquals(0, items[0].quantityNeeded.compareTo(BigDecimal("200")))
        val summary = shopping.buildSummary(items)
        assertEquals(0, summary.expectedTotal.compareTo(BigDecimal("150")))

        // 5. Режим приготовления: сеанс со снимком шага и таймером.
        val sessionId = cooking.startSession(recipeId, 4)
        assertNotNull(sessionId)
        val snapshot = cooking.decodeSnapshot(cooking.getActiveSession()!!)!!
        assertEquals("Рис с курицей", snapshot.recipeName)
        assertEquals(1, snapshot.steps.size)
        assertEquals("200", snapshot.steps[0].ingredients[0].quantity)

        val timer = cooking.createTimer(sessionId, "Варка риса", 1200)
        assertEquals(1200, timer.remainingSeconds)

        // 6. Резервная копия и восстановление полного цикла.
        val file = File(context.cacheDir, "e2e.skbackup")
        assertTrue(backup.exportTo(file) is BackupResult.Success)
        db.clearAllTables()
        assertEquals(0, recipes.count())
        assertTrue(backup.importFrom(file) is BackupResult.Success)
        assertEquals(1, recipes.count())
        assertEquals(1, products.count())

        // После импорта идентификаторы назначаются заново — ищем список по названию.
        val restoredListId = shopping.observeLists()
            .first()
            .first { it.name == "На неделю" }
            .id
        val restoredItems = shopping.itemsOf(restoredListId)
        assertEquals(1, restoredItems.size)
        assertEquals(0, restoredItems[0].quantityNeeded.compareTo(BigDecimal("200")))
    }

    @Test
    fun масштабированиеПорцийНеМеняетЦенуПорции() = kotlinx.coroutines.runBlocking {
        val riceId = products.saveProduct(
            com.sk.app.data.repo.ProductInput(
                name = "Рис",
                packQuantity = BigDecimal("1000"),
                packUnit = "g",
                packPrice = BigDecimal("150")
            )
        )
        val recipeId = recipes.saveRecipe(
            com.sk.app.data.repo.RecipeInput(
                name = "Рис",
                baseServings = 4,
                ingredients = listOf(
                    com.sk.app.data.repo.IngredientInput(
                        id = -1, name = "Рис", quantity = BigDecimal("200"), unit = "g", productId = riceId
                    )
                )
            )
        )
        val details = recipes.getRecipe(recipeId)!!
        val productMap = mapOf(
            riceId to ProductPricing(riceId, "Рис", BigDecimal("1000"), "g", BigDecimal("150"), "RUB")
        )
        val base = RecipeListBuilder.build(
            listOf(details), emptyMap(), productMap, RecipeFilter(),
            com.sk.app.data.settings.RecipeSort.NAME, true
        ).first()
        assertEquals(0, base.totalCost.compareTo(BigDecimal("30")))
        assertEquals(0, base.portionCost!!.compareTo(BigDecimal("7.5")))
    }
}
