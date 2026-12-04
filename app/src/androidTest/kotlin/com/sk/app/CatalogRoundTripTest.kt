package com.sk.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.PhotoStorage
import com.sk.app.data.catalog.ArchiveCatalog
import com.sk.app.data.catalog.ArchiveIngredient
import com.sk.app.data.catalog.ArchiveManifest
import com.sk.app.data.catalog.ArchiveRecipe
import com.sk.app.data.catalog.ArchiveStep
import com.sk.app.data.catalog.CatalogArchiveContent
import com.sk.app.data.catalog.CatalogTransfer
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.BackupRepository
import com.sk.app.data.repo.BackupResult
import com.sk.app.data.repo.CatalogRepository
import com.sk.app.data.repo.ProductRepository
import com.sk.app.data.repo.RecipeInput
import com.sk.app.data.repo.RecipeRepository
import com.sk.app.domain.CatalogIds
import com.sk.app.domain.CatalogType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
 * Каталоги на настоящем устройстве: импорт, повторный импорт, избранное,
 * удаление каталога и резервная копия со связями.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class CatalogRoundTripTest {

    private lateinit var db: SkDatabase
    private lateinit var recipes: RecipeRepository
    private lateinit var products: ProductRepository
    private lateinit var catalogs: CatalogRepository
    private lateinit var transfer: CatalogTransfer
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
        catalogs = CatalogRepository(db)
        transfer = CatalogTransfer(db, catalogs, recipes, products, PhotoStorage(context))
        backup = BackupRepository(context, db, PhotoStorage(context), catalogs)
        tempDir = File(context.cacheDir, "catalog_test").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun archive(
        sourceId: String = "cheap-tasty",
        name: String = "Вкусно и недорого",
        recipes: List<ArchiveRecipe> = listOf(
            ArchiveRecipe(
                id = "ct-01",
                name = "Омлет с сыром",
                description = "Быстрый завтрак",
                servings = 2,
                prepMinutes = 5,
                cookMinutes = 10,
                ingredients = listOf(
                    ArchiveIngredient("Яйца куриные", "3", "pcs"),
                    ArchiveIngredient("Молоко", "60", "ml")
                ),
                steps = listOf(
                    ArchiveStep(
                        title = "Взбить яйца",
                        description = "Взбить яйца с молоком",
                        seconds = 60,
                        ingredients = listOf(0, 1),
                        timers = listOf(com.sk.app.data.catalog.ArchiveTimer("Взбивание", 60))
                    )
                )
            ),
            ArchiveRecipe(
                id = "ct-02",
                name = "Гренки с яйцом",
                servings = 2,
                ingredients = listOf(ArchiveIngredient("Хлеб", "2", "pcs"))
            )
        )
    ): CatalogArchiveContent {
        val catalog = ArchiveCatalog(
            id = sourceId,
            name = name,
            description = "Тестовый сборник",
            type = CatalogType.IMPORTED.code,
            sourceCatalogId = sourceId,
            sourceVersion = 1
        )
        val manifest = ArchiveManifest(
            name = name,
            description = "Тестовый сборник",
            recipeCount = recipes.size
        )
        return CatalogArchiveContent(manifest, catalog, recipes, emptyMap())
    }

    // --------------------------------------------------------------- импорт

    @Test
    fun импортСоздаётКаталогИРецепты() = runBlocking {
        catalogs.bootstrapCatalogs()

        val result = transfer.importCatalog(archive())

        assertTrue(result.isSuccess)
        assertEquals(2, result.recipesAdded)
        assertEquals(2, recipes.count())

        val imported = catalogs.allCatalogs().first { it.sourceCatalogId == "cheap-tasty" }
        assertEquals("Вкусно и недорого", imported.name)
        assertEquals(2, catalogs.countIn(imported.id))
        // Счётчик в шапке каталога берётся из связей, а не из строки каталога.
        assertEquals(2, catalogs.catalogById(imported.id)!!.recipeCount)
    }

    @Test
    fun повторныйИмпортНеСоздаётДублей() = runBlocking {
        catalogs.bootstrapCatalogs()

        val first = transfer.importCatalog(archive())
        val second = transfer.importCatalog(archive())

        assertTrue(first.isSuccess)
        assertTrue(second.isSuccess)
        // Повторный импорт узнаёт рецепты по постоянному идентификатору и не создаёт дублей.
        assertEquals(0, second.recipesAdded)
        assertEquals(2, second.recipesSkipped)
        assertTrue(second.isRepeatImport)
        assertEquals(2, recipes.count())
        assertEquals(1, catalogs.allCatalogs().count { it.sourceCatalogId == "cheap-tasty" })
    }

    @Test
    fun предпросмотрПоказываетСоставКаталога() = runBlocking {
        catalogs.bootstrapCatalogs()
        val preview = transfer.preview(archive())
        assertEquals("Вкусно и недорого", preview.name)
        assertEquals(2, preview.recipeCount)
        assertEquals(listOf("Омлет с сыром", "Гренки с яйцом"), preview.recipeNames)
        assertTrue(preview.duplicates.isEmpty())
    }

    @Test
    fun повторныйИмпортНеПерезаписываетПравкиПользователя() = runBlocking {
        catalogs.bootstrapCatalogs()
        transfer.importCatalog(archive())

        // Пользователь меняет описание рецепта.
        val catalogId = catalogs.allCatalogs().first { it.sourceCatalogId == "cheap-tasty" }.id
        val recipe = recipes.observeRecipes().first().first { it.recipe.name == "Омлет с сыром" }
        recipes.saveRecipe(
            RecipeInput(
                id = recipe.recipe.id,
                name = "Омлет с сыром",
                description = "Моё собственное описание",
                ingredients = recipe.ingredients.map {
                    com.sk.app.data.repo.IngredientInput(
                        id = it.id,
                        name = it.name,
                        quantity = it.quantity,
                        unit = it.unit
                    )
                },
                steps = emptyList(),
                catalogIds = listOf(catalogId)
            )
        )

        transfer.importCatalog(archive())

        val after = recipes.observeRecipes().first().first { it.recipe.name == "Омлет с сыром" }
        assertEquals("Моё собственное описание", after.recipe.description)
    }

    // ------------------------------------------------------------ избранное

    @Test
    fun избранноеСоздаётСвязьИФлаг() = runBlocking {
        catalogs.bootstrapCatalogs()
        val recipeId = recipes.saveRecipe(RecipeInput(name = "Омлет", catalogIds = listOf(CatalogIds.MY_DISHES)))

        catalogs.setFavorite(recipeId, true)

        assertTrue(catalogs.isFavorite(recipeId))
        // Рецепт остаётся в «Моих блюдах» и дополнительно попадает в «Избранное».
        assertEquals(
            setOf(CatalogIds.MY_DISHES, CatalogIds.FAVORITES),
            catalogs.catalogsOfRecipe(recipeId).toSet()
        )
        val stored = recipes.getRecipe(recipeId)!!
        assertTrue(stored.recipe.isFavorite)
    }

    @Test
    fun снятиеИзбранногоУбираетСвязь() = runBlocking {
        catalogs.bootstrapCatalogs()
        val recipeId = recipes.saveRecipe(RecipeInput(name = "Омлет", catalogIds = listOf(CatalogIds.MY_DISHES)))
        catalogs.setFavorite(recipeId, true)

        catalogs.setFavorite(recipeId, false)

        assertTrue(!catalogs.isFavorite(recipeId))
        assertEquals(listOf(CatalogIds.MY_DISHES), catalogs.catalogsOfRecipe(recipeId))
    }

    // ------------------------------------------------- рецепт без каталога

    @Test
    fun рецептВсегдаИмеетКаталог() = runBlocking {
        catalogs.bootstrapCatalogs()
        val catalogId = catalogs.createCatalog("Праздники")
        val recipeId = recipes.saveRecipe(RecipeInput(name = "Омлет", catalogIds = listOf(catalogId)))

        catalogs.removeRecipes(catalogId, listOf(recipeId))

        assertEquals(listOf(CatalogIds.MY_DISHES), catalogs.catalogsOfRecipe(recipeId))
    }

    @Test
    fun новыйРецептБезКаталогаПопадаетВМоиБлюда() = runBlocking {
        catalogs.bootstrapCatalogs()
        val recipeId = recipes.saveRecipe(RecipeInput(name = "Омлет"))
        assertEquals(listOf(CatalogIds.MY_DISHES), catalogs.catalogsOfRecipe(recipeId))
    }

    // ------------------------------------------------------- удаление каталога

    @Test
    fun удалениеКаталогаПереноситОсиротевшиеРецепты() = runBlocking {
        catalogs.bootstrapCatalogs()
        val catalogId = catalogs.createCatalog("Праздники")
        val recipeId = recipes.saveRecipe(RecipeInput(name = "Омлет", catalogIds = listOf(catalogId)))

        val result = catalogs.deleteCatalog(catalogId, listOf(CatalogIds.MY_DISHES), deleteOrphans = false)

        assertEquals(1, result.movedToTarget)
        assertEquals(0, result.deletedWithCatalog)
        assertEquals(listOf(CatalogIds.MY_DISHES), catalogs.catalogsOfRecipe(recipeId))
    }

    @Test
    fun удалениеКаталогаБезПереносаУдаляетРецепт() = runBlocking {
        catalogs.bootstrapCatalogs()
        val catalogId = catalogs.createCatalog("Праздники")
        recipes.saveRecipe(RecipeInput(name = "Омлет", catalogIds = listOf(catalogId)))

        val result = catalogs.deleteCatalog(catalogId, emptyList(), deleteOrphans = true)

        assertEquals(1, result.deletedWithCatalog)
        assertEquals(0, recipes.count())
    }

    @Test
    fun избранноеНельзяУдалить() = runBlocking {
        catalogs.bootstrapCatalogs()
        val result = catalogs.deleteCatalog(CatalogIds.FAVORITES, emptyList(), deleteOrphans = true)
        assertEquals(0, result.deletedWithCatalog)
        assertNotNull(catalogs.catalogById(CatalogIds.FAVORITES))
    }

    // ------------------------------------------------------ резервная копия

    @Test
    fun резервнаяКопияСохраняетКаталогиИСвязи() = runBlocking {
        catalogs.bootstrapCatalogs()
        val catalogId = catalogs.createCatalog("Праздники")
        val recipeId = recipes.saveRecipe(RecipeInput(name = "Омлет", catalogIds = listOf(catalogId)))
        catalogs.setFavorite(recipeId, true)

        val file = File(tempDir, "backup.skbackup")
        assertTrue(backup.exportTo(file) is BackupResult.Success)

        db.clearAllTables()
        assertEquals(0, recipes.count())

        assertTrue(backup.importFrom(file) is BackupResult.Success)

        assertEquals(1, recipes.count())
        val restoredCatalog = catalogs.allCatalogs().first { it.name == "Праздники" }
        // После восстановления идентификатор рецепта назначается заново,
        // поэтому связь проверяется по названию.
        val restoredRecipe = recipes.observeRecipes().first().first { it.recipe.name == "Омлет" }
        assertEquals(listOf(restoredRecipe.recipe.id), catalogs.recipeIdsInCatalog(restoredCatalog.id))
        assertTrue(catalogs.isFavorite(restoredRecipe.recipe.id))
        assertNotNull(catalogs.catalogById(CatalogIds.FAVORITES))
        assertNotNull(catalogs.catalogById(CatalogIds.MY_DISHES))
    }

    @Test
    fun резервнаяКопияСохраняетЦенуПродукта() = runBlocking {
        val productId = products.saveProduct(
            com.sk.app.data.repo.ProductInput(
                name = "Яйца куриные",
                packQuantity = BigDecimal("10"),
                packUnit = "pcs",
                packPrice = BigDecimal("120")
            )
        )
        assertNotNull(productId)

        val file = File(tempDir, "backup_price.skbackup")
        assertTrue(backup.exportTo(file) is BackupResult.Success)
        db.clearAllTables()
        assertTrue(backup.importFrom(file) is BackupResult.Success)

        val restored = products.observeProducts().first().first { it.product.name == "Яйца куриные" }
        assertEquals(0, restored.product.packPrice!!.compareTo(BigDecimal("120")))
    }

    // ------------------------------------------------------------- экспорт

    @Test
    fun экспортКаталогаСодержитРецепты() = runBlocking {
        catalogs.bootstrapCatalogs()
        val catalogId = catalogs.createCatalog("Праздники")
        recipes.saveRecipe(RecipeInput(name = "Омлет", catalogIds = listOf(catalogId)))

        val content = transfer.exportCatalog(catalogId)

        assertNotNull(content)
        assertEquals(1, content!!.recipes.size)
        assertEquals("Омлет", content.recipes.first().name)
        assertEquals("Праздники", content.catalog.name)
    }
}
