package com.sk.app.data.repo

import androidx.room.withTransaction
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.dao.CatalogSummary
import com.sk.app.data.db.dao.RecipeWithDetails
import com.sk.app.data.db.entity.CatalogEntity
import com.sk.app.data.db.entity.RecipeCatalogEntity
import com.sk.app.data.db.entity.RecipeExternalIdEntity
import com.sk.app.domain.Catalog
import com.sk.app.domain.CatalogIds
import com.sk.app.domain.CatalogRules
import com.sk.app.domain.CatalogType
import com.sk.app.domain.DeletionPlan
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/** Что произошло при удалении каталога. */
data class CatalogDeletionResult(
    val movedToTarget: Int = 0,
    val deletedWithCatalog: Int = 0,
    val unlinkedOnly: Int = 0
)

/** Итог первичного наполнения каталогов. */
data class CatalogBootstrapResult(
    val createdFavorites: Boolean = false,
    val createdMyDishes: Boolean = false,
    val recipesAttached: Int = 0,
    val favoritesReconciled: Int = 0
)

/**
 * Репозиторий каталогов — единственная точка правды о принадлежности рецептов.
 *
 * Рецепт всегда принадлежит хотя бы одному каталогу: связи хранятся отдельно,
 * копирования данных не происходит, поэтому правка рецепта видна во всех каталогах.
 */
class CatalogRepository(private val db: SkDatabase) {

    private val dao = db.catalogDao()
    private val recipeDao = db.recipeDao()

    // ------------------------------------------------------------- чтение

    fun observeCatalogs(): Flow<List<Catalog>> =
        dao.observeCatalogs().map { list -> list.map { it.toDomain() } }

    fun observeCatalog(id: String): Flow<Catalog?> =
        dao.observeCatalog(id).map { it?.toDomain() }

    suspend fun allCatalogs(): List<Catalog> = dao.allCatalogs().map { it.toDomain() }

    /**
     * Каталог по идентификатору.
     *
     * Возвращается полная сводка: число рецептов и запасная фотография
     * считаются по связям, а не берутся из строки каталога.
     */
    suspend fun catalogById(id: String): Catalog? = dao.catalogSummary(id)?.toDomain()

    suspend fun userCatalogs(): List<Catalog> =
        dao.userCatalogs().map { it.toDomain() }
    fun observeRecipesInCatalog(catalogId: String): Flow<List<RecipeWithDetails>> =
        dao.observeRecipesInCatalog(catalogId)

    suspend fun recipesInCatalog(catalogId: String): List<RecipeWithDetails> =
        dao.recipesOf(catalogId)

    suspend fun recipeIdsInCatalog(catalogId: String): List<Long> = dao.recipeIdsOf(catalogId)

    suspend fun catalogsOfRecipe(recipeId: Long): List<String> = dao.catalogsOfRecipe(recipeId)

    /** Каталоги рецепта с наблюдением: список обновляется сразу. */
    fun observeCatalogsOfRecipe(recipeId: Long): Flow<List<String>> =
        dao.observeCatalogsOfRecipe(recipeId)

    suspend fun catalogsOfRecipes(recipeIds: List<Long>): Map<Long, List<String>> =
        recipeIds.associateWith { dao.catalogsOfRecipe(it) }

    suspend fun countIn(catalogId: String): Int = dao.countRecipes(catalogId)

    /** Рецепты, которые не числятся ни в одном каталоге: таких быть не должно. */
    suspend fun recipesWithoutCatalog(): List<Long> = dao.recipesWithoutCatalog()

    suspend fun recipeIdByExternalId(externalId: String): Long? =
        dao.recipeIdByExternalId(externalId)

    /**
     * Дописывает рецепту фотографию из сборника — только если своей ещё нет.
     *
     * Нужен при обновлении сборника: рецепт, импортированный раньше без снимка,
     * получает фотографию из обновлённой библиотеки. Собственный снимок
     * пользователя при этом сохраняется.
     *
     * @return true, если фотография была дописана.
     */
    suspend fun setRecipePhotoIfEmpty(recipeId: Long, photoPath: String): Boolean =
        recipeDao.setPhotoPathIfEmpty(recipeId, photoPath) > 0

    // ------------------------------------------------- первичное наполнение

    /**
     * Создаёт системные каталоги и переносит прежнюю библиотеку в каталоги.
     *
     * Выполняется при каждом запуске, но изменения идемпотентны:
     * существующие каталоги не трогаются, дубликаты не создаются.
     * Это покрывает и обновление приложения, и первую установку.
     */
    suspend fun bootstrapCatalogs(): CatalogBootstrapResult = db.withTransaction {
        val now = System.currentTimeMillis()
        var createdFavorites = false
        var createdMyDishes = false

        if (dao.catalogById(CatalogIds.FAVORITES) == null) {
            dao.insertCatalog(
                CatalogEntity(
                    id = CatalogIds.FAVORITES,
                    name = "Избранное",
                    description = "Системный каталог с избранными рецептами",
                    type = CatalogType.SYSTEM.code,
                    createdAt = now,
                    updatedAt = now,
                    sortOrder = CatalogIds.FAVORITES_ORDER
                )
            )
            createdFavorites = true
        }

        if (dao.catalogById(CatalogIds.MY_DISHES) == null) {
            dao.insertCatalog(
                CatalogEntity(
                    id = CatalogIds.MY_DISHES,
                    name = "Мои блюда",
                    description = "Личные рецепты и всё, что создано вручную",
                    type = CatalogType.USER.code,
                    createdAt = now,
                    updatedAt = now,
                    sortOrder = CatalogIds.MY_DISHES_ORDER
                )
            )
            createdMyDishes = true
        }

        // Прежняя библиотека без каталогов переезжает в «Мои блюда».
        val orphans = dao.recipesWithoutCatalog()
        if (orphans.isNotEmpty()) {
            dao.insertLinks(
                orphans.map { RecipeCatalogEntity(CatalogIds.MY_DISHES, it, now, 0) }
            )
        }

        // Сверка избранного: флаг в рецепте и связь с «Избранным» должны совпадать.
        var reconciled = 0
        dao.recipesMissingFavoriteLink(CatalogIds.FAVORITES).forEach { id ->
            dao.insertLink(RecipeCatalogEntity(CatalogIds.FAVORITES, id, now, 0))
            reconciled++
        }
        dao.staleFavoriteLinks(CatalogIds.FAVORITES).forEach { id ->
            dao.deleteLink(CatalogIds.FAVORITES, id)
            reconciled++
        }

        CatalogBootstrapResult(
            createdFavorites = createdFavorites,
            createdMyDishes = createdMyDishes,
            recipesAttached = orphans.size,
            favoritesReconciled = reconciled
        )
    }

    // ------------------------------------------------------------- запись

    /** Создаёт пользовательский каталог и возвращает его идентификатор. */
    suspend fun createCatalog(
        name: String,
        description: String = "",
        coverPath: String? = null,
        type: CatalogType = CatalogType.USER,
        sourceCatalogId: String? = null,
        sourceVersion: Int = 0
    ): String = db.withTransaction {
        val now = System.currentTimeMillis()
        val id = "cat-" + UUID.randomUUID().toString()
        val maxOrder = dao.allCatalogs().maxOfOrNull { it.sortOrder } ?: 0
        dao.insertCatalog(
            CatalogEntity(
                id = id,
                name = name.trim(),
                description = description.trim(),
                coverPath = coverPath,
                type = type.code,
                createdAt = now,
                updatedAt = now,
                sortOrder = maxOrder + 1,
                sourceCatalogId = sourceCatalogId,
                sourceVersion = sourceVersion
            )
        )
        id
    }

    suspend fun updateCatalog(catalog: Catalog) = db.withTransaction {
        dao.updateCatalog(
            CatalogEntity(
                id = catalog.id,
                name = catalog.name.trim(),
                description = catalog.description.trim(),
                coverPath = catalog.coverPath,
                type = catalog.type.code,
                createdAt = catalog.createdAt,
                updatedAt = System.currentTimeMillis(),
                sortOrder = catalog.sortOrder,
                sourceCatalogId = catalog.sourceCatalogId,
                sourceVersion = catalog.sourceVersion
            )
        )
    }

    suspend fun renameCatalog(id: String, name: String, description: String? = null) =
        db.withTransaction {
            val current = dao.catalogById(id) ?: return@withTransaction
            if (current.id == CatalogIds.FAVORITES) return@withTransaction
            dao.updateCatalog(
                current.copy(
                    name = name.trim(),
                    description = description?.trim() ?: current.description,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }

    suspend fun setCover(id: String, coverPath: String?) = db.withTransaction {
        val current = dao.catalogById(id) ?: return@withTransaction
        dao.updateCatalog(current.copy(coverPath = coverPath, updatedAt = System.currentTimeMillis()))
    }

    /**
     * Удаление каталога.
     *
     * Рецепты, которые есть и в других каталогах, теряют только связь.
     * Рецепты, которые остались только здесь, переносятся в выбранные каталоги
     * либо удаляются — по явному подтверждению пользователя.
     */
    suspend fun deleteCatalog(
        catalogId: String,
        targetCatalogIds: List<String> = emptyList(),
        deleteOrphans: Boolean = false
    ): CatalogDeletionResult = db.withTransaction {
        val now = System.currentTimeMillis()
        val catalog = dao.catalogById(catalogId)
            ?: return@withTransaction CatalogDeletionResult()
        if (catalog.id == CatalogIds.FAVORITES) {
            return@withTransaction CatalogDeletionResult()
        }

        val recipeIds = dao.recipeIdsOf(catalogId)
        val catalogsOfRecipe = recipeIds.associateWith { dao.catalogsOfRecipe(it) }
        val plan = CatalogRules.planDeletion(catalogId, recipeIds, catalogsOfRecipe)

        var moved = 0
        var deleted = 0

        if (plan.orphans.isNotEmpty()) {
            val targets = targetCatalogIds.filter { it != catalogId && dao.catalogById(it) != null }
            if (deleteOrphans || targets.isEmpty()) {
                // Переносить некуда: рецепты удаляются, чтобы не осталось
                // рецептов без каталога.
                plan.orphans.forEach { recipeDao.deleteRecipeById(it) }
                deleted = plan.orphans.size
            } else {
                val links = plan.orphans.flatMap { recipeId ->
                    targets.map { target ->
                        RecipeCatalogEntity(target, recipeId, now, 0)
                    }
                }
                dao.insertLinks(links)
                moved = plan.orphans.size
            }
        }

        // Связи удаляемого каталога снимаются каскадом вместе с каталогом.
        dao.deleteCatalogById(catalogId)

        CatalogDeletionResult(
            movedToTarget = moved,
            deletedWithCatalog = deleted,
            unlinkedOnly = plan.linkOnly.size
        )
    }

    /** Удаление каталога с переносом «осиротевших» рецептов в один каталог. */
    suspend fun deleteCatalog(
        catalogId: String,
        targetCatalogId: String?,
        deleteOrphans: Boolean
    ): CatalogDeletionResult =
        deleteCatalog(catalogId, listOfNotNull(targetCatalogId), deleteOrphans)

    // ------------------------------------------------------ рецепты в каталогах

    suspend fun addRecipes(catalogId: String, recipeIds: List<Long>) = db.withTransaction {
        val now = System.currentTimeMillis()
        val existing = dao.recipeIdsOf(catalogId).toSet()
        val links = recipeIds
            .filter { it !in existing }
            .mapIndexed { index, id -> RecipeCatalogEntity(catalogId, id, now, index) }
        if (links.isNotEmpty()) dao.insertLinks(links)
    }

    suspend fun removeRecipes(catalogId: String, recipeIds: List<Long>) = db.withTransaction {
        recipeIds.forEach { dao.deleteLink(catalogId, it) }
        // Рецепт без каталога недопустим: возвращаем его в «Мои блюда».
        recipeIds.forEach { id ->
            if (dao.catalogsOfRecipe(id).isEmpty()) {
                dao.insertLink(RecipeCatalogEntity(CatalogIds.MY_DISHES, id, System.currentTimeMillis(), 0))
            }
        }
    }

    suspend fun moveRecipes(fromCatalogId: String, toCatalogId: String, recipeIds: List<Long>) =
        db.withTransaction {
            val now = System.currentTimeMillis()
            val target = dao.recipeIdsOf(toCatalogId).toSet()
            recipeIds.forEach { id ->
                dao.deleteLink(fromCatalogId, id)
                if (id !in target) dao.insertLink(RecipeCatalogEntity(toCatalogId, id, now, 0))
            }
        }

    /** Перестановка каталогов. «Избранное» остаётся первым. */
    suspend fun reorder(orderedIds: List<String>) = db.withTransaction {
        val current = dao.allCatalogs().map { it.toDomain() }
        val order = CatalogRules.applyOrder(current, orderedIds)
        val now = System.currentTimeMillis()
        order.forEach { (id, position) ->
            val entity = dao.catalogById(id) ?: return@forEach
            if (entity.sortOrder != position) {
                dao.updateCatalog(entity.copy(sortOrder = position, updatedAt = now))
            }
        }
    }

    /**
     * Избранное.
     *
     * Единый источник данных — связь с системным каталогом «Избранное»;
     * флаг в рецепте обновляется в той же транзакции, чтобы оба представления
     * не расходились. Копия рецепта при этом не создаётся.
     */
    suspend fun setFavorite(recipeId: Long, favorite: Boolean) = db.withTransaction {
        val now = System.currentTimeMillis()
        recipeDao.setFavorite(recipeId, favorite, now)
        if (favorite) {
            dao.insertLink(RecipeCatalogEntity(CatalogIds.FAVORITES, recipeId, now, 0))
        } else {
            dao.deleteLink(CatalogIds.FAVORITES, recipeId)
        }
    }

    suspend fun isFavorite(recipeId: Long): Boolean =
        dao.linksOfRecipe(recipeId).any { it.catalogId == CatalogIds.FAVORITES }

    // ------------------------------------------------- постоянные идентификаторы

    suspend fun bindExternalId(recipeId: Long, externalId: String, sourceCatalogId: String?) =
        db.withTransaction {
            dao.insertExternalId(RecipeExternalIdEntity(recipeId, externalId, sourceCatalogId))
        }

    private fun CatalogSummary.toDomain() = Catalog(
        id = id,
        name = name,
        description = description,
        coverPath = coverPath,
        type = CatalogType.from(type),
        sortOrder = sortOrder,
        recipeCount = recipeCount,
        fallbackPhoto = fallbackPhoto,
        createdAt = createdAt,
        updatedAt = updatedAt,
        sourceCatalogId = sourceCatalogId,
        sourceVersion = sourceVersion
    )

    private fun CatalogEntity.toDomain() = Catalog(
        id = id,
        name = name,
        description = description,
        coverPath = coverPath,
        type = CatalogType.from(type),
        sortOrder = sortOrder,
        recipeCount = 0,
        fallbackPhoto = null,
        createdAt = createdAt,
        updatedAt = updatedAt,
        sourceCatalogId = sourceCatalogId,
        sourceVersion = sourceVersion
    )
}
