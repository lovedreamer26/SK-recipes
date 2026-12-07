package com.sk.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.PhotoStorage
import com.sk.app.data.catalog.BuiltInCatalogs
import com.sk.app.data.catalog.CatalogArchiveCodec
import com.sk.app.data.catalog.CatalogTransfer
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.CatalogRepository
import com.sk.app.data.repo.ProductRepository
import com.sk.app.data.repo.RecipeRepository
import com.sk.app.domain.Units
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Встроенная библиотека готовых сборников.
 *
 * Проверяется то, что поставляется вместе с приложением: список сборников,
 * целостность каждого архива и то, что импорт нового сборника проходит
 * тем же кодом, что и импорт пользовательского файла.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class BuiltInCatalogsTest {

    private lateinit var context: android.content.Context
    private lateinit var builtIn: BuiltInCatalogs
    private lateinit var db: SkDatabase
    private lateinit var transfer: CatalogTransfer
    private lateinit var catalogs: CatalogRepository
    private lateinit var recipes: RecipeRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        builtIn = BuiltInCatalogs(context)
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val recipesRepo = RecipeRepository(db)
        val products = ProductRepository(db)
        catalogs = CatalogRepository(db)
        recipes = recipesRepo
        transfer = CatalogTransfer(db, catalogs, recipesRepo, products, PhotoStorage(context))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun библиотекаСодержитВсеСборники() = runBlocking {
        val entries = builtIn.list()

        assertEquals(7, entries.size)
        entries.forEach { entry ->
            assertTrue("пустое имя у ${entry.id}", entry.name.isNotBlank())
            assertTrue("пустое описание у ${entry.id}", entry.description.isNotBlank())
            assertEquals(40, entry.recipeCount)
            val cover = entry.cover
            assertNotNull("нет обложки у ${entry.id}", cover)
            // Обложка лежит рядом с каталогом и должна открываться.
            val bytes = context.assets.open("catalogs/${entry.id}/$cover").use { it.readBytes() }
            assertTrue(bytes.size > 0)
        }
    }

    @Test
    fun каждыйСборникЧитаетсяИРазбирается() = runBlocking {
        val entries = builtIn.list()

        entries.forEach { entry ->
            val content = builtIn.read(entry.id)

            assertEquals("sk-catalog", content.manifest.format)
            assertEquals(1, content.manifest.version)
            assertEquals(entry.name, content.manifest.name)
            assertEquals(entry.recipeCount, content.manifest.recipeCount)
            assertEquals(entry.id, content.catalog.sourceCatalogId)
            assertEquals(entry.recipeCount, content.recipes.size)

            content.recipes.forEach { recipe ->
                assertTrue("пустое имя в ${entry.id}", recipe.name.isNotBlank())
                assertTrue("нет ингредиентов в ${recipe.id}", recipe.ingredients.isNotEmpty())
                assertTrue("нет шагов в ${recipe.id}", recipe.steps.isNotEmpty())
                assertTrue("нет времени в ${recipe.id}", recipe.prepMinutes + recipe.cookMinutes > 0)
                assertTrue(
                    "неизвестная сложность в ${recipe.id}",
                    recipe.difficulty in setOf("easy", "medium", "hard")
                )
                recipe.ingredients.forEach { ingredient ->
                    assertTrue(
                        "неизвестная единица ${ingredient.unit} в ${recipe.id}",
                        Units.isValid(ingredient.unit)
                    )
                    assertNotNull(
                        "количество не разбирается в ${recipe.id}",
                        CatalogArchiveCodec.parseQuantity(ingredient.quantity)
                    )
                }
                recipe.steps.forEach { step ->
                    assertTrue("пустой шаг в ${recipe.id}", step.description.isNotBlank())
                    step.ingredients.forEach { index ->
                        assertTrue(
                            "ссылка на ингредиент мимо в ${recipe.id}",
                            index in recipe.ingredients.indices
                        )
                    }
                }
                val category = recipe.category
                if (category != null) {
                    assertTrue(
                        "неизвестная категория $category в ${recipe.id}",
                        category in RecipeRepository.DEFAULT_RECIPE_CATEGORIES
                    )
                }
            }
        }
    }

    @Test
    fun идентификаторыРецептовНеПовторяются() = runBlocking {
        val entries = builtIn.list()

        val ids = entries.flatMap { entry -> builtIn.read(entry.id).recipes.map { it.id } }

        assertEquals(ids.size, ids.distinct().size)
    }

    @Test
    fun импортНовогоСборникаПроходитОбщимКодом() = runBlocking {
        catalogs.bootstrapCatalogs()
        recipes.seedCategoriesIfEmpty()

        val content = builtIn.read("budget-soups")
        val result = transfer.importCatalog(content)

        assertTrue(result.isSuccess)
        assertEquals(40, result.recipesAdded)
        val catalog = catalogs.allCatalogs().first { it.sourceCatalogId == "budget-soups" }
        assertEquals("Бюджетные супы", catalog.name)
        assertEquals(40, catalogs.countIn(catalog.id))
        // Категория рецепта сопоставляется с категорией приложения.
        val soups = recipes.categories().first { it.name == "Супы" }
        val withCategory = recipes.observeRecipes().first().count { it.recipe.categoryId == soups.id }
        assertTrue("категория не проставлена", withCategory > 0)
    }

    @Test
    fun импортСборникаНеСоздаётПродукты() = runBlocking {
        catalogs.bootstrapCatalogs()
        recipes.seedCategoriesIfEmpty()

        val content = builtIn.read("budget-soups")
        transfer.importCatalog(content)

        // Каталог продуктов наполняется чеками и самим пользователем:
        // содержимое сборников его не засоряет.
        assertEquals(0, db.productDao().count())
        assertEquals(0, db.productDao().productCategories().size)
    }

    @Test
    fun повторныйИмпортСборникаНеСоздаётДублей() = runBlocking {
        catalogs.bootstrapCatalogs()
        recipes.seedCategoriesIfEmpty()

        val content = builtIn.read("budget-breakfast")
        val first = transfer.importCatalog(content)
        val second = transfer.importCatalog(content)

        assertEquals(40, first.recipesAdded)
        assertEquals(0, second.recipesAdded)
        assertEquals(40, second.recipesSkipped)
        assertEquals(40, recipes.count())
    }

    @Test
    fun фотографияИзСборникаДостаётсяРецепту() = runBlocking {
        catalogs.bootstrapCatalogs()
        recipes.seedCategoriesIfEmpty()

        val content = builtIn.read("budget-soups")
        val withPhoto = content.recipes.count { it.photo != null }
        assertTrue("в сборнике нет ни одной фотографии", withPhoto > 0)
        // У каждой указанной фотографии должен быть сам файл.
        content.recipes.filter { it.photo != null }.forEach { recipe ->
            assertNotNull("нет файла для ${recipe.id}", content.photoOf(recipe))
        }

        transfer.importCatalog(content)

        val stored = recipes.observeRecipes().first().count { it.recipe.photoPath != null }
        assertEquals(withPhoto, stored)
    }

    @Test
    fun обновлениеСборникаДописываетФотографиюРецептуБезСнимка() = runBlocking {
        catalogs.bootstrapCatalogs()
        recipes.seedCategoriesIfEmpty()

        val content = builtIn.read("classic-dishes")
        transfer.importCatalog(content)

        val recipeDao = db.recipeDao()
        val all = recipes.observeRecipes().first()
        val withPhoto = all.filter { it.recipe.photoPath != null }
        assertTrue("в сборнике нет фотографий", withPhoto.size >= 2)
        val target = withPhoto[0]
        val mine = withPhoto[1]
        val userPhoto = "photos/my_own_photo.jpg"

        // Рецепт без снимка — как будто он импортирован старой версией сборника.
        recipeDao.updateRecipe(target.recipe.copy(photoPath = null))
        // Рецепт со своим снимком — его приложение не должно перетирать.
        recipeDao.updateRecipe(mine.recipe.copy(photoPath = userPhoto))

        val result = transfer.importCatalog(content)

        assertTrue(result.isRepeatImport)
        assertEquals(1, result.photosAttached)
        assertNotNull(
            "фотография из сборника не дописана",
            recipeDao.getById(target.recipe.id)?.recipe?.photoPath
        )
        assertEquals(userPhoto, recipeDao.getById(mine.recipe.id)?.recipe?.photoPath)
    }
}
