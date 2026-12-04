package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Правила каталогов — чистая логика, проверяется без базы и Android.
 */
class CatalogRulesTest {

    private fun catalog(
        id: String,
        name: String = id,
        type: CatalogType = CatalogType.USER,
        sortOrder: Int = 0
    ) = Catalog(id = id, name = name, type = type, sortOrder = sortOrder)

    private val favorites = catalog(
        CatalogIds.FAVORITES,
        "Избранное",
        CatalogType.SYSTEM,
        CatalogIds.FAVORITES_ORDER
    )
    private val myDishes = catalog(CatalogIds.MY_DISHES, "Мои блюда", CatalogType.USER, CatalogIds.MY_DISHES_ORDER)

    // --------------------------------------------------------------- удаление

    @Test
    fun `избранное удалить нельзя`() {
        assertFalse(CatalogRules.canDelete(favorites))
        assertTrue(CatalogRules.canDelete(myDishes))
    }

    @Test
    fun `избранное переименовать нельзя`() {
        assertFalse(CatalogRules.canRename(favorites))
        assertTrue(CatalogRules.canRename(myDishes))
    }

    @Test
    fun `рецепт только из удаляемого каталога считается осиротевшим`() {
        val plan = CatalogRules.planDeletion(
            catalogId = "cat-1",
            recipeIds = listOf(1L, 2L),
            catalogsOfRecipe = mapOf(
                1L to listOf("cat-1"),
                2L to listOf("cat-1", "cat-2")
            )
        )
        assertEquals(listOf(1L), plan.orphans)
        assertEquals(listOf(2L), plan.linkOnly)
        assertTrue(plan.hasOrphans)
        assertEquals(2, plan.totalAffected)
    }

    @Test
    fun `перенос возможен только в другой каталог`() {
        val plan = CatalogRules.planDeletion(
            catalogId = "cat-1",
            recipeIds = listOf(1L),
            catalogsOfRecipe = mapOf(1L to listOf("cat-1")),
            targetCatalogId = "cat-1"
        )
        assertNull(plan.targetCatalogId)
    }

    @Test
    fun `выбранный каталог сохраняется в плане`() {
        val plan = CatalogRules.planDeletion(
            catalogId = "cat-1",
            recipeIds = listOf(1L),
            catalogsOfRecipe = mapOf(1L to listOf("cat-1")),
            targetCatalogId = "cat-2"
        )
        assertEquals("cat-2", plan.targetCatalogId)
    }

    // --------------------------------------------------------------- порядок

    @Test
    fun `избранное остаётся первым при любой перестановке`() {
        val current = listOf(favorites, myDishes, catalog("cat-1"), catalog("cat-2"))
        val order = CatalogRules.applyOrder(current, listOf("cat-2", "cat-1", CatalogIds.MY_DISHES))
        assertEquals(CatalogIds.FAVORITES, order.keys.first())
        assertEquals(0, order.getValue(CatalogIds.FAVORITES))
    }

    @Test
    fun `перестановка сохраняет все каталоги`() {
        val current = listOf(favorites, myDishes, catalog("cat-1"), catalog("cat-2"))
        val order = CatalogRules.applyOrder(current, listOf("cat-2", "cat-1"))
        assertEquals(4, order.size)
        assertEquals(current.map { it.id }.toSet(), order.keys)
    }

    @Test
    fun `неизвестные идентификаторы игнорируются`() {
        val current = listOf(favorites, myDishes)
        val order = CatalogRules.applyOrder(current, listOf("cat-999"))
        assertEquals(setOf(CatalogIds.FAVORITES, CatalogIds.MY_DISHES), order.keys)
    }

    // -------------------------------------------------------- каталог по умолчанию

    @Test
    fun `каталогом по умолчанию является Мои блюда`() {
        val default = CatalogRules.defaultCatalog(listOf(favorites, myDishes, catalog("cat-1")))
        assertEquals(CatalogIds.MY_DISHES, default?.id)
    }

    @Test
    fun `без Моих блюд выбирается первый обычный каталог`() {
        val default = CatalogRules.defaultCatalog(listOf(favorites, catalog("cat-1")))
        assertEquals("cat-1", default?.id)
    }

    @Test
    fun `если каталогов нет — выбора нет`() {
        assertNull(CatalogRules.defaultCatalog(emptyList()))
    }

    // ----------------------------------------------------------------- имена

    @Test
    fun `одинаковое имя каталога запрещено`() {
        val catalogs = listOf(favorites, catalog("cat-1", "Быстрый ужин"))
        assertTrue(CatalogRules.duplicateName(catalogs, "быстрый ужин"))
        assertTrue(CatalogRules.duplicateName(catalogs, "  Быстрый ужин  "))
        assertFalse(CatalogRules.duplicateName(catalogs, "Салаты"))
    }

    @Test
    fun `при переименовании каталога его имя не считается дубликатом`() {
        val catalogs = listOf(catalog("cat-1", "Быстрый ужин"))
        assertFalse(CatalogRules.duplicateName(catalogs, "Быстрый ужин", exceptId = "cat-1"))
        assertTrue(CatalogRules.duplicateName(catalogs, "Быстрый ужин", exceptId = "cat-2"))
    }

    @Test
    fun `пустое имя не считается дубликатом`() {
        assertFalse(CatalogRules.duplicateName(listOf(favorites), "   "))
    }

    // ------------------------------------------------------------------ типы

    @Test
    fun `неизвестный тип каталога читается как пользовательский`() {
        assertEquals(CatalogType.USER, CatalogType.from("что-то другое"))
        assertEquals(CatalogType.SYSTEM, CatalogType.from("system"))
        assertEquals(CatalogType.IMPORTED, CatalogType.from("imported"))
    }

    @Test
    fun `идентификатор каталога нельзя использовать повторно`() {
        assertFalse(CatalogRules.canCreateWithId("cat-1", listOf("cat-1", "cat-2")))
        assertTrue(CatalogRules.canCreateWithId("cat-3", listOf("cat-1", "cat-2")))
    }
}
