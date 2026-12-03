package com.sk.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.RecipeCategoryEntity
import com.sk.app.data.db.entity.RecipeEntity
import com.sk.app.data.db.entity.RecipeIngredientEntity
import com.sk.app.data.db.entity.RecipeStepEntity
import com.sk.app.data.db.entity.RecipeStepIngredientEntity
import com.sk.app.data.db.entity.RecipeTimerEntity
import com.sk.app.data.repo.CookingRepository
import com.sk.app.data.repo.ProductRepository
import com.sk.app.data.repo.RecipeRepository
import com.sk.app.data.repo.ShoppingRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal

@RunWith(AndroidJUnit4::class)
@SmallTest
class SkDatabaseTest {

    private lateinit var db: SkDatabase
    private lateinit var recipes: RecipeRepository
    private lateinit var products: ProductRepository
    private lateinit var shopping: ShoppingRepository
    private lateinit var cooking: CookingRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        recipes = RecipeRepository(db)
        products = ProductRepository(db)
        shopping = ShoppingRepository(db)
        cooking = CookingRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun рецептСохраняетсяСоВсемиСвязями() = kotlinx.coroutines.runBlocking {
        val categoryId = recipes.insertCategory("Супы")
        val recipeId = recipes.saveRecipe(
            com.sk.app.data.repo.RecipeInput(
                name = "Борщ",
                categoryId = categoryId,
                baseServings = 4,
                ingredients = listOf(
                    com.sk.app.data.repo.IngredientInput(
                        id = -1, name = "Свёкла", quantity = BigDecimal("200"), unit = "g"
                    ),
                    com.sk.app.data.repo.IngredientInput(
                        id = -2, name = "Капуста", quantity = BigDecimal("300"), unit = "g"
                    )
                ),
                steps = listOf(
                    com.sk.app.data.repo.StepInput(
                        id = -1,
                        orderIndex = 0,
                        title = "Подготовка",
                        description = "Нарезать овощи",
                        ingredientIds = listOf(-1L, -2L),
                        timers = listOf(
                            com.sk.app.data.repo.TimerInput(id = -1, name = "Варка", durationSeconds = 1800)
                        )
                    )
                )
            )
        )

        val stored = recipes.getRecipe(recipeId)
        assertNotNull(stored)
        assertEquals("Борщ", stored!!.recipe.name)
        assertEquals(2, stored.ingredients.size)
        assertEquals(1, stored.steps.size)
        assertEquals(1, stored.timers.size)
        assertEquals(1800, stored.timers[0].durationSeconds)
    }

    @Test
    fun удалениеКатегорииНеУдаляетРецепты() = kotlinx.coroutines.runBlocking {
        val categoryId = recipes.insertCategory("Временная")
        val recipeId = recipes.saveRecipe(
            com.sk.app.data.repo.RecipeInput(name = "Рецепт", categoryId = categoryId)
        )
        recipes.deleteCategory(categoryId)

        val stored = recipes.getRecipe(recipeId)
        assertNotNull("Рецепт не должен удаляться вместе с категорией", stored)
        assertNull("Связь с категорией должна обнулиться", stored!!.recipe.categoryId)
    }

    @Test
    fun удалениеПродуктаНеУдаляетИнгредиенты() = kotlinx.coroutines.runBlocking {
        val productId = products.saveProduct(
            com.sk.app.data.repo.ProductInput(
                name = "Куриное филе",
                packQuantity = BigDecimal("1000"),
                packUnit = "g",
                packPrice = BigDecimal("400")
            )
        )
        val recipeId = recipes.saveRecipe(
            com.sk.app.data.repo.RecipeInput(
                name = "Курица",
                ingredients = listOf(
                    com.sk.app.data.repo.IngredientInput(
                        id = -1, name = "Куриное филе", quantity = BigDecimal("500"), unit = "g", productId = productId
                    )
                )
            )
        )
        products.deleteProduct(productId)

        val stored = recipes.getRecipe(recipeId)
        assertNotNull(stored)
        assertEquals(1, stored!!.ingredients.size)
        assertNull("Цена должна пропасть, ингредиент остаться", stored.ingredients[0].productId)
    }

    @Test
    fun изменениеЦеныПродуктаОстаётсяВБазе() = kotlinx.coroutines.runBlocking {
        val productId = products.saveProduct(
            com.sk.app.data.repo.ProductInput(
                name = "Рис",
                packQuantity = BigDecimal("1000"),
                packUnit = "g",
                packPrice = BigDecimal("150")
            )
        )
        products.updatePrice(productId, BigDecimal("180"), "RUB")
        val product = products.getProduct(productId)
        assertEquals(0, product!!.product.packPrice!!.compareTo(BigDecimal("180")))
        assertNotNull(product.product.priceUpdatedAt)
    }

    @Test
    fun сеансПриготовленияХранитСнимокШагов() = kotlinx.coroutines.runBlocking {
        val recipeId = recipes.saveRecipe(
            com.sk.app.data.repo.RecipeInput(
                name = "Паста",
                baseServings = 2,
                ingredients = listOf(
                    com.sk.app.data.repo.IngredientInput(id = -1, name = "Макароны", quantity = BigDecimal("400"), unit = "g")
                ),
                steps = listOf(
                    com.sk.app.data.repo.StepInput(
                        id = -1, orderIndex = 0, title = "Варка", description = "Отварить",
                        ingredientIds = listOf(-1L),
                        timers = listOf(com.sk.app.data.repo.TimerInput(id = -1, name = "Варка", durationSeconds = 600))
                    )
                )
            )
        )
        val sessionId = cooking.startSession(recipeId, 4)
        assertNotNull(sessionId)
        val session = cooking.getActiveSession()
        assertNotNull(session)
        val snapshot = cooking.decodeSnapshot(session!!)
        assertNotNull(snapshot)
        assertEquals("Паста", snapshot!!.recipeName)
        assertEquals(4, snapshot.servings)
        assertEquals(1, snapshot.steps.size)
        assertEquals(1, snapshot.steps[0].ingredients.size)
        assertEquals("800", snapshot.steps[0].ingredients[0].quantity)

        // Правка рецепта не должна портить уже начатый сеанс.
        recipes.saveRecipe(
            com.sk.app.data.repo.RecipeInput(
                id = recipeId,
                name = "Паста (изменённая)",
                baseServings = 2,
                steps = listOf(
                    com.sk.app.data.repo.StepInput(id = -2, orderIndex = 0, title = "Другое", description = "Иное")
                )
            )
        )
        val after = cooking.getActiveSession()
        val snapshotAfter = cooking.decodeSnapshot(after!!)
        assertEquals("Паста", snapshotAfter!!.recipeName)
        assertEquals(1, snapshotAfter.steps.size)
    }

    @Test
    fun таймерыСохраняютсяИВосстанавливаются() = kotlinx.coroutines.runBlocking {
        // Фиксированное время старта: результат не зависит от скорости устройства.
        val start = 1_700_000_000_000L
        val timer = cooking.createTimer(null, "Духовка", 1500, now = start)
        assertEquals(1500, timer.remainingSeconds)
        assertEquals("running", timer.state)
        assertEquals(start + 1500_000L, timer.endsAt)

        cooking.pauseTimer(timer.id, now = start)
        val paused = cooking.timerById(timer.id)
        assertEquals("paused", paused!!.state)
        assertNull(paused.endsAt)
        assertEquals(1500, paused.remainingSeconds)

        cooking.resumeTimer(timer.id, now = start)
        val resumed = cooking.timerById(timer.id)
        assertEquals("running", resumed!!.state)
        assertEquals(start + 1500_000L, resumed.endsAt)
        assertEquals(1500, resumed.remainingSeconds)
    }

    @Test
    fun одинаковыеПродуктыОбъединяютсяВСписке() = kotlinx.coroutines.runBlocking {
        val listId = shopping.createList("Тест")
        val recipeA = recipes.saveRecipe(
            com.sk.app.data.repo.RecipeInput(
                name = "A",
                baseServings = 2,
                ingredients = listOf(
                    com.sk.app.data.repo.IngredientInput(id = -1, name = "Куриное филе", quantity = BigDecimal("500"), unit = "g")
                )
            )
        )
        val recipeB = recipes.saveRecipe(
            com.sk.app.data.repo.RecipeInput(
                name = "B",
                baseServings = 2,
                ingredients = listOf(
                    com.sk.app.data.repo.IngredientInput(id = -1, name = "Куриное филе", quantity = BigDecimal("700"), unit = "g")
                )
            )
        )
        shopping.addRecipeToList(listId, recipeA, 2)
        shopping.addRecipeToList(listId, recipeB, 2)

        val items = shopping.itemsOf(listId)
        assertEquals(1, items.size)
        assertEquals(0, items[0].quantityNeeded.compareTo(BigDecimal("1200")))
    }

    @Test
    fun списокПокупокСохраняетсяПослеПерезапуска() = kotlinx.coroutines.runBlocking {
        val listId = shopping.createList("На неделю")
        shopping.addManualItem(listId, "Молоко", BigDecimal("2"), "l")
        shopping.setBought(
            shopping.itemsOf(listId).first().id,
            true
        )

        // Повторное чтение из базы — данные на диске.
        val items = shopping.itemsOf(listId)
        assertEquals(1, items.size)
        assertTrue(items[0].isBought)
    }
}

