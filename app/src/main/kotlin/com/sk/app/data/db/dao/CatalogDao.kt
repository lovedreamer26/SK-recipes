package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.sk.app.data.db.entity.CatalogEntity
import com.sk.app.data.db.entity.RecipeCatalogEntity
import com.sk.app.data.db.entity.RecipeExternalIdEntity
import kotlinx.coroutines.flow.Flow

/** Сводка по каталогу для экрана каталогов. */
data class CatalogSummary(
    val id: String,
    val name: String,
    val description: String,
    val coverPath: String?,
    val type: String,
    val sortOrder: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val sourceCatalogId: String?,
    val sourceVersion: Int,
    /** Сколько рецептов в каталоге. */
    val recipeCount: Int,
    /** Фотография одного из рецептов — обложка по умолчанию, если своей нет. */
    val fallbackPhoto: String?
)

@Dao
interface CatalogDao {

    // -------------------------------------------------------------- каталоги

    @Query(
        "SELECT c.id AS id, c.name AS name, c.description AS description, c.coverPath AS coverPath, " +
            "c.type AS type, c.sortOrder AS sortOrder, c.createdAt AS createdAt, c.updatedAt AS updatedAt, " +
            "c.sourceCatalogId AS sourceCatalogId, c.sourceVersion AS sourceVersion, " +
            "(SELECT COUNT(*) FROM recipe_catalogs rc WHERE rc.catalogId = c.id) AS recipeCount, " +
            "(SELECT r.photoPath FROM recipes r " +
            "  INNER JOIN recipe_catalogs rc2 ON rc2.recipeId = r.id " +
            "  WHERE rc2.catalogId = c.id AND r.photoPath IS NOT NULL " +
            "  ORDER BY rc2.sortOrder ASC, r.id ASC LIMIT 1) AS fallbackPhoto " +
            "FROM catalogs c ORDER BY c.sortOrder ASC, c.name COLLATE NOCASE ASC"
    )
    fun observeCatalogs(): Flow<List<CatalogSummary>>

    @Query(
        "SELECT c.id AS id, c.name AS name, c.description AS description, c.coverPath AS coverPath, " +
            "c.type AS type, c.sortOrder AS sortOrder, c.createdAt AS createdAt, c.updatedAt AS updatedAt, " +
            "c.sourceCatalogId AS sourceCatalogId, c.sourceVersion AS sourceVersion, " +
            "(SELECT COUNT(*) FROM recipe_catalogs rc WHERE rc.catalogId = c.id) AS recipeCount, " +
            "(SELECT r.photoPath FROM recipes r " +
            "  INNER JOIN recipe_catalogs rc2 ON rc2.recipeId = r.id " +
            "  WHERE rc2.catalogId = c.id AND r.photoPath IS NOT NULL " +
            "  ORDER BY rc2.sortOrder ASC, r.id ASC LIMIT 1) AS fallbackPhoto " +
            "FROM catalogs c WHERE c.id = :id"
    )
    fun observeCatalog(id: String): Flow<CatalogSummary?>

    @Query("SELECT * FROM catalogs WHERE id = :id")
    suspend fun catalogById(id: String): CatalogEntity?

    /**
     * Сводка по одному каталогу.
     *
     * В отличие от [catalogById] содержит число рецептов и запасную фотографию,
     * поэтому в шапке каталога показывается реальный счётчик.
     */
    @Query(
        "SELECT c.id AS id, c.name AS name, c.description AS description, c.coverPath AS coverPath, " +
            "c.type AS type, c.sortOrder AS sortOrder, c.createdAt AS createdAt, c.updatedAt AS updatedAt, " +
            "c.sourceCatalogId AS sourceCatalogId, c.sourceVersion AS sourceVersion, " +
            "(SELECT COUNT(*) FROM recipe_catalogs rc WHERE rc.catalogId = c.id) AS recipeCount, " +
            "(SELECT r.photoPath FROM recipes r " +
            "  INNER JOIN recipe_catalogs rc2 ON rc2.recipeId = r.id " +
            "  WHERE rc2.catalogId = c.id AND r.photoPath IS NOT NULL " +
            "  ORDER BY rc2.sortOrder ASC, r.id ASC LIMIT 1) AS fallbackPhoto " +
            "FROM catalogs c WHERE c.id = :id"
    )
    suspend fun catalogSummary(id: String): CatalogSummary?

    @Query("SELECT * FROM catalogs ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    suspend fun allCatalogs(): List<CatalogEntity>

    @Query("SELECT * FROM catalogs WHERE type != 'system' ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    suspend fun userCatalogs(): List<CatalogEntity>

    @Query("SELECT COUNT(*) FROM catalogs")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCatalog(catalog: CatalogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCatalogs(catalogs: List<CatalogEntity>)

    @Update
    suspend fun updateCatalog(catalog: CatalogEntity)

    @Query("DELETE FROM catalogs WHERE id = :id")
    suspend fun deleteCatalogById(id: String)

    /** Полная очистка каталогов — используется при восстановлении из резервной копии. */
    @Query("DELETE FROM catalogs")
    suspend fun clearCatalogs()

    /**
     * Идентификаторы рецептов, которые не числятся ни в одном каталоге.
     *
     * Возвращаются именно идентификаторы: запрос выбирает `id`, а не количество,
     * иначе список содержал бы одно число — счётчик найденных рецептов.
     */
    @Query("SELECT r.id FROM recipes r WHERE NOT EXISTS (SELECT 1 FROM recipe_catalogs rc WHERE rc.recipeId = r.id)")
    suspend fun recipesWithoutCatalog(): List<Long>

    // ------------------------------------------------------ рецепты в каталоге

    @Transaction
    @Query(
        "SELECT recipes.* FROM recipes " +
            "INNER JOIN recipe_catalogs ON recipe_catalogs.recipeId = recipes.id " +
            "WHERE recipe_catalogs.catalogId = :catalogId " +
            "ORDER BY recipes.name COLLATE NOCASE ASC"
    )
    fun observeRecipesInCatalog(catalogId: String): Flow<List<RecipeWithDetails>>

    @Transaction
    @Query(
        "SELECT recipes.* FROM recipes " +
            "INNER JOIN recipe_catalogs ON recipe_catalogs.recipeId = recipes.id " +
            "WHERE recipe_catalogs.catalogId = :catalogId " +
            "ORDER BY recipes.name COLLATE NOCASE ASC"
    )
    suspend fun recipesOf(catalogId: String): List<RecipeWithDetails>

    @Query("SELECT COUNT(*) FROM recipe_catalogs WHERE catalogId = :catalogId")
    suspend fun countRecipes(catalogId: String): Int

    @Query("SELECT recipeId FROM recipe_catalogs WHERE catalogId = :catalogId")
    suspend fun recipeIdsOf(catalogId: String): List<Long>

    // ------------------------------------------------------------------ связи

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLink(link: RecipeCatalogEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLinks(links: List<RecipeCatalogEntity>)

    @Query("DELETE FROM recipe_catalogs WHERE catalogId = :catalogId AND recipeId = :recipeId")
    suspend fun deleteLink(catalogId: String, recipeId: Long)

    @Query("DELETE FROM recipe_catalogs WHERE catalogId = :catalogId")
    suspend fun deleteLinksOfCatalog(catalogId: String)

    @Query("DELETE FROM recipe_catalogs WHERE recipeId = :recipeId")
    suspend fun deleteLinksOfRecipe(recipeId: Long)

    @Query("SELECT * FROM recipe_catalogs WHERE recipeId = :recipeId")
    suspend fun linksOfRecipe(recipeId: Long): List<RecipeCatalogEntity>

    @Query("SELECT catalogId FROM recipe_catalogs WHERE recipeId = :recipeId")
    suspend fun catalogsOfRecipe(recipeId: Long): List<String>

    @Query("SELECT catalogId FROM recipe_catalogs WHERE recipeId = :recipeId")
    fun observeCatalogsOfRecipe(recipeId: Long): Flow<List<String>>

    @Query("SELECT * FROM recipe_catalogs ORDER BY catalogId ASC, sortOrder ASC")
    suspend fun allLinks(): List<RecipeCatalogEntity>

    @Query("SELECT * FROM recipe_catalogs WHERE catalogId = :catalogId ORDER BY sortOrder ASC")
    suspend fun linksOfCatalog(catalogId: String): List<RecipeCatalogEntity>

    /** Рецепты с флагом «избранное», у которых нет связи с системным каталогом. */
    @Query(
        "SELECT r.id FROM recipes r WHERE r.isFavorite = 1 AND NOT EXISTS " +
            "(SELECT 1 FROM recipe_catalogs rc WHERE rc.recipeId = r.id AND rc.catalogId = :favoritesId)"
    )
    suspend fun recipesMissingFavoriteLink(favoritesId: String): List<Long>

    /** Связи с системным каталогом, у которых рецепт больше не отмечен как избранный. */
    @Query(
        "SELECT rc.recipeId FROM recipe_catalogs rc WHERE rc.catalogId = :favoritesId AND NOT EXISTS " +
            "(SELECT 1 FROM recipes r WHERE r.id = rc.recipeId AND r.isFavorite = 1)"
    )
    suspend fun staleFavoriteLinks(favoritesId: String): List<Long>

    // ------------------------------------------- постоянные идентификаторы рецептов

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExternalId(link: RecipeExternalIdEntity)

    @Query("SELECT recipeId FROM recipe_external_ids WHERE externalId = :externalId")
    suspend fun recipeIdByExternalId(externalId: String): Long?

    @Query("SELECT * FROM recipe_external_ids WHERE recipeId = :recipeId")
    suspend fun externalIdOf(recipeId: Long): RecipeExternalIdEntity?

    @Query("SELECT * FROM recipe_external_ids")
    suspend fun allExternalIds(): List<RecipeExternalIdEntity>
}
