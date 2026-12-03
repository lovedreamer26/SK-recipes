package com.sk.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.PhotoStorage
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.BackupRepository
import com.sk.app.data.repo.BackupResult
import com.sk.app.data.repo.ProductRepository
import com.sk.app.data.repo.RecipeRepository
import com.sk.app.data.repo.ShoppingRepository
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
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
@MediumTest
class BackupRoundTripTest {

    private lateinit var db: SkDatabase
    private lateinit var recipes: RecipeRepository
    private lateinit var products: ProductRepository
    private lateinit var shopping: ShoppingRepository
    private lateinit var backup: BackupRepository
    private lateinit var context: android.content.Context
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        recipes = RecipeRepository(db)
        products = ProductRepository(db)
        shopping = ShoppingRepository(db)
        backup = BackupRepository(context, db, PhotoStorage(context))
        tempDir = File(context.cacheDir, "backup_test").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun резервнаяКопияВосстанавливаетДанные() = kotlinx.coroutines.runBlocking {
        val productId = products.saveProduct(
            com.sk.app.data.repo.ProductInput(
                name = "Куриное филе",
                packQuantity = BigDecimal("1000"),
                packUnit = "g",
                packPrice = BigDecimal("400"),
                aliases = listOf("курица грудка")
            )
        )
        val recipeId = recipes.saveRecipe(
            com.sk.app.data.repo.RecipeInput(
                name = "Паста с курицей",
                baseServings = 4,
                ingredients = listOf(
                    com.sk.app.data.repo.IngredientInput(
                        id = -1, name = "Куриное филе", quantity = BigDecimal("500"), unit = "g", productId = productId
                    )
                ),
                steps = listOf(
                    com.sk.app.data.repo.StepInput(
                        id = -1, orderIndex = 0, title = "Подготовка", description = "Нарезать",
                        ingredientIds = listOf(-1L),
                        timers = listOf(com.sk.app.data.repo.TimerInput(id = -1, name = "Варка", durationSeconds = 600))
                    )
                )
            )
        )
        val listId = shopping.createList("На неделю")
        shopping.addManualItem(listId, "Молоко", BigDecimal("2"), "l")

        val file = File(tempDir, "backup.skbackup")
        val exportResult = backup.exportTo(file)
        assertTrue(exportResult is BackupResult.Success)

        db.clearAllTables()
        assertEquals(0, recipes.count())
        assertEquals(0, products.count())

        val importResult = backup.importFrom(file)
        assertTrue(importResult is BackupResult.Success)

        assertEquals(1, recipes.count())
        assertEquals(1, products.count())

        // Идентификаторы после импорта назначаются заново, поэтому проверяем по названию.
        val restored = recipes.observeRecipes()
            .first()
            .first { it.recipe.name == "Паста с курицей" }
        assertEquals("Паста с курицей", restored.recipe.name)
        assertEquals(1, restored.ingredients.size)
        assertEquals(1, restored.timers.size)
        assertEquals(600, restored.timers[0].durationSeconds)

        // Связь ингредиента с продуктом сохранена: продукт существует и называется так же.
        val restoredProductId = restored.ingredients[0].productId
        assertNotNull(restoredProductId)
        val restoredProduct = products.getProduct(restoredProductId!!)!!
        assertEquals("Куриное филе", restoredProduct.product.name)
        assertEquals(0, restoredProduct.product.packPrice!!.compareTo(BigDecimal("400")))
        assertEquals(1, restoredProduct.aliases.size)
    }

    @Test
    fun повреждённаяКопияНеУдаляетТекущиеДанные() = kotlinx.coroutines.runBlocking {
        products.saveProduct(
            com.sk.app.data.repo.ProductInput(
                name = "Рис",
                packQuantity = BigDecimal("1000"),
                packUnit = "g",
                packPrice = BigDecimal("150")
            )
        )

        val broken = File(tempDir, "broken.skbackup")
        broken.writeText("это не архив")

        val result = backup.importFrom(broken)
        assertTrue(result is BackupResult.Failure)
        assertEquals(1, products.count())
    }

    @Test
    fun архивБезМанифестаОтклоняется() = kotlinx.coroutines.runBlocking {
        val file = File(tempDir, "no_manifest.skbackup")
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("data/payload.json"))
            zip.write("{}".toByteArray())
            zip.closeEntry()
        }
        val result = backup.importFrom(file)
        assertTrue(result is BackupResult.Failure)
    }

    @Test
    fun архивСМанифестомИДаннымиСодержитФотографии() = kotlinx.coroutines.runBlocking {
        val photo = File(context.filesDir, "photos").apply { mkdirs() }
        val photoFile = File(photo, "test_photo.jpg")
        photoFile.writeBytes(byteArrayOf(1, 2, 3, 4, 5))

        recipes.saveRecipe(
            com.sk.app.data.repo.RecipeInput(
                name = "С фото",
                photoPath = photoFile.absolutePath,
                ingredients = listOf(
                    com.sk.app.data.repo.IngredientInput(id = -1, name = "Соль", quantity = BigDecimal("5"), unit = "g")
                )
            )
        )

        val file = File(tempDir, "with_photo.skbackup")
        val result = backup.exportTo(file)
        assertTrue(result is BackupResult.Success)

        val names = mutableListOf<String>()
        java.util.zip.ZipInputStream(file.inputStream()).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                names += entry.name
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        assertTrue(names.contains("manifest.json"))
        assertTrue(names.contains("data/payload.json"))
        assertTrue(names.any { it.startsWith("photos/") })
    }
}

