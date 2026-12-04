package com.sk.app.domain

/**
 * Тип каталога.
 *
 * - [SYSTEM] — системный каталог «Избранное», создаётся автоматически и не удаляется;
 * - [USER] — пользовательский каталог, созданный вручную;
 * - [IMPORTED] — каталог, полученный из файла или из встроенной библиотеки.
 */
enum class CatalogType(val code: String) {
    SYSTEM("system"),
    USER("user"),
    IMPORTED("imported");

    companion object {
        fun from(code: String?): CatalogType =
            entries.firstOrNull { it.code == code } ?: USER
    }
}

/** Зарезервированные идентификаторы каталогов. */
object CatalogIds {
    /** Системный каталог «Избранное». */
    const val FAVORITES = "favorites"

    /** Каталог «Мои блюда» — каталог по умолчанию для новых рецептов. */
    const val MY_DISHES = "my-dishes"

    /** «Избранное» всегда первым: минимальный порядок сортировки. */
    const val FAVORITES_ORDER = -1000

    /** «Мои блюда» — сразу после «Избранного». */
    const val MY_DISHES_ORDER = -999
}

/** Каталог в терминах предметной области. */
data class Catalog(
    val id: String,
    val name: String,
    val description: String = "",
    val coverPath: String? = null,
    val type: CatalogType = CatalogType.USER,
    val sortOrder: Int = 0,
    val recipeCount: Int = 0,
    /** Фото одного из рецептов — подставляется, если своей обложки нет. */
    val fallbackPhoto: String? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val sourceCatalogId: String? = null,
    val sourceVersion: Int = 0
) {
    val isSystem: Boolean get() = type == CatalogType.SYSTEM
    val isFavorites: Boolean get() = id == CatalogIds.FAVORITES
    val isMyDishes: Boolean get() = id == CatalogIds.MY_DISHES

    /** Обложка: своя, иначе фото рецепта каталога, иначе ничего. */
    val effectiveCover: String? get() = coverPath ?: fallbackPhoto
}

/**
 * План удаления каталога.
 *
 * Рецепт, который есть и в других каталогах, теряет только связь с удаляемым.
 * Рецепт, который есть только в удаляемом каталоге, обязан быть перенесён
 * в другой каталог или удалён вместе с ним — «рецептов без каталога» не бывает.
 */
data class DeletionPlan(
    /** Рецепты, которые останутся в других каталогах: удаляется только связь. */
    val linkOnly: List<Long>,
    /** Рецепты, которые больше нигде не числятся: нужен перенос или удаление. */
    val orphans: List<Long>,
    /** Куда переносятся «осиротевшие» рецепты, если каталог выбран. */
    val targetCatalogId: String? = null
) {
    val hasOrphans: Boolean get() = orphans.isNotEmpty()
    val totalAffected: Int get() = linkOnly.size + orphans.size
}

object CatalogRules {

    /** Системный каталог «Избранное» удалить нельзя. */
    fun canDelete(catalog: Catalog): Boolean = !catalog.isFavorites

    /** Системный каталог «Избранное» нельзя переименовать. */
    fun canRename(catalog: Catalog): Boolean = !catalog.isFavorites

    /** Каталог нельзя создать повторно с тем же идентификатором. */
    fun canCreateWithId(id: String, existingIds: Collection<String>): Boolean =
        id !in existingIds

    /**
     * Разбор последствий удаления каталога.
     *
     * @param catalogId удаляемый каталог;
     * @param recipeIds рецепты каталога;
     * @param catalogsOfRecipe прочие каталоги каждого рецепта;
     * @param targetCatalogId каталог, выбранный для переноса «осиротевших» рецептов.
     */
    fun planDeletion(
        catalogId: String,
        recipeIds: List<Long>,
        catalogsOfRecipe: Map<Long, List<String>>,
        targetCatalogId: String? = null
    ): DeletionPlan {
        val linkOnly = mutableListOf<Long>()
        val orphans = mutableListOf<Long>()
        recipeIds.forEach { id ->
            val others = catalogsOfRecipe[id].orEmpty().filter { it != catalogId }
            if (others.isEmpty()) orphans += id else linkOnly += id
        }
        return DeletionPlan(
            linkOnly = linkOnly,
            orphans = orphans,
            targetCatalogId = targetCatalogId?.takeIf { it != catalogId }
        )
    }

    /**
     * Порядок каталогов после перестановки.
     *
     * «Избранное» остаётся первым независимо от действий пользователя.
     */
    fun applyOrder(current: List<Catalog>, orderedIds: List<String>): Map<String, Int> {
        val result = LinkedHashMap<String, Int>()
        var position = 0
        current.filter { it.isFavorites }.forEach { result[it.id] = position++ }
        orderedIds.filter { it != CatalogIds.FAVORITES }.forEach { id ->
            if (current.any { it.id == id }) result[id] = position++
        }
        current.filter { !result.containsKey(it.id) && !it.isFavorites }.forEach {
            result[it.id] = position++
        }
        return result
    }

    /**
     * Каталог по умолчанию для нового рецепта.
     *
     * Используется постоянный идентификатор «Мои блюда», поэтому переименование
     * каталога не ломает выбор. Если каталога нет — предлагается выбрать другой.
     */
    fun defaultCatalog(catalogs: List<Catalog>): Catalog? =
        catalogs.firstOrNull { it.id == CatalogIds.MY_DISHES }
            ?: catalogs.firstOrNull { !it.isFavorites }

    /** Имена каталогов, которые нельзя использовать: уже существующие. */
    fun duplicateName(catalogs: List<Catalog>, name: String, exceptId: String? = null): Boolean {
        val target = name.trim().lowercase()
        if (target.isEmpty()) return false
        return catalogs.any { it.id != exceptId && it.name.trim().lowercase() == target }
    }
}
