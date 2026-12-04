package com.sk.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.RecipeEntity
import com.sk.app.data.repo.CatalogRepository
import com.sk.app.domain.CatalogIds
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Первичное наполнение каталогов.
 *
 * Главная проверка — библиотека, в которой рецепты уже есть, а каталогов ещё нет.
 * Именно этот случай встречается при первом запуске обновления: прежняя библиотека
 * переезжает в «Мои блюда», отмеченные как избранные — ещё и в «Избранное».
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class CatalogBootstrapTest {

    private lateinit var db: SkDatabase
    private lateinit var catalogs: CatalogRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        catalogs = CatalogRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    /** Рецепт добавляется напрямую в таблицу: так он остаётся без каталога. */
    private fun insertRecipe(name: String, favorite: Boolean = false): Long = runBlocking {
        db.recipeDao().insertRecipe(
            RecipeEntity(
                name = name,
                isFavorite = favorite,
                createdAt = 1000,
                updatedAt = 1000
            )
        )
    }

    @Test
    fun пустаяБиблиотекаПолучаетСистемныеКаталоги() = runBlocking {
        val result = catalogs.bootstrapCatalogs()

        assertTrue(result.createdFavorites)
        assertTrue(result.createdMyDishes)
        assertEquals(0, result.recipesAttached)
        assertNotNull(catalogs.catalogById(CatalogIds.FAVORITES))
        assertNotNull(catalogs.catalogById(CatalogIds.MY_DISHES))
    }

    @Test
    fun рецептыБезКаталогаПереезжаютВМоиБлюда() = runBlocking {
        val first = insertRecipe("Борщ")
        val second = insertRecipe("Салат")
        val third = insertRecipe("Омлет")

        val result = catalogs.bootstrapCatalogs()

        assertEquals(3, result.recipesAttached)
        val myDishes = catalogs.recipeIdsInCatalog(CatalogIds.MY_DISHES)
        assertEquals(listOf(first, second, third).sorted(), myDishes.sorted())
        // Рецепт без каталога не остаётся.
        assertEquals(0, catalogs.recipesWithoutCatalog().size)
    }

    @Test
    fun избранноеСогласуетсяСФлагомРецепта() = runBlocking {
        val favorite = insertRecipe("Избранный", favorite = true)
        val ordinary = insertRecipe("Обычный")

        catalogs.bootstrapCatalogs()

        val favorites = catalogs.recipeIdsInCatalog(CatalogIds.FAVORITES)
        assertEquals(listOf(favorite), favorites)
        assertTrue(catalogs.isFavorite(favorite))
        assertTrue(!catalogs.isFavorite(ordinary))
    }

    @Test
    fun повторноеНаполнениеНеСоздаётДублей() = runBlocking {
        insertRecipe("Борщ")
        catalogs.bootstrapCatalogs()

        val second = catalogs.bootstrapCatalogs()

        assertEquals(0, second.recipesAttached)
        assertFalse(second.createdFavorites)
        assertFalse(second.createdMyDishes)
        assertEquals(1, catalogs.recipeIdsInCatalog(CatalogIds.MY_DISHES).size)
    }
}
