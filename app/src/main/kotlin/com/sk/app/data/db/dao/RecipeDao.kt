package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.sk.app.data.db.entity.RecipeCategoryEntity
import com.sk.app.data.db.entity.RecipeEntity
import com.sk.app.data.db.entity.RecipeIngredientEntity
import com.sk.app.data.db.entity.RecipeStepEntity
import com.sk.app.data.db.entity.RecipeStepIngredientEntity
import com.sk.app.data.db.entity.RecipeTimerEntity
import kotlinx.coroutines.flow.Flow

data class RecipeWithDetails(
    @Embedded val recipe: RecipeEntity,
    @Relation(parentColumn = "id", entityColumn = "recipeId")
    val ingredients: List<RecipeIngredientEntity>,
    @Relation(parentColumn = "id", entityColumn = "recipeId")
    val steps: List<RecipeStepEntity>,
    @Relation(parentColumn = "id", entityColumn = "recipeId")
    val timers: List<RecipeTimerEntity>
)

@Dao
interface RecipeDao {

    @Transaction
    @Query("SELECT * FROM recipes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<RecipeWithDetails>>

    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :id")
    fun observeById(id: Long): Flow<RecipeWithDetails?>

    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :id")
    suspend fun getById(id: Long): RecipeWithDetails?

    @Transaction
    @Query("SELECT * FROM recipes ORDER BY updatedAt DESC")
    suspend fun getAllRecipes(): List<RecipeWithDetails>

    @Query("SELECT COUNT(*) FROM recipes")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecipe(recipe: RecipeEntity): Long

    @Update
    suspend fun updateRecipe(recipe: RecipeEntity)

    @Query("DELETE FROM recipes WHERE id = :id")
    suspend fun deleteRecipeById(id: Long)

    @Query("UPDATE recipes SET isFavorite = :favorite, updatedAt = :timestamp WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean, timestamp: Long)

    @Query("UPDATE recipes SET actualServings = :servings, actualTotalCost = :cost, updatedAt = :timestamp WHERE id = :id")
    suspend fun setActualResult(id: Long, servings: Int?, cost: java.math.BigDecimal?, timestamp: Long)

    /**
     * Прикрепляет фотографию из сборника, только если у рецепта её ещё нет.
     *
     * Снимок, загруженный самим пользователем, не перезаписывается: обновление
     * сборника дополняет рецепт, но не отбирает то, что выбрал человек.
     */
    @Query("UPDATE recipes SET photoPath = :photoPath WHERE id = :id AND (photoPath IS NULL OR photoPath = '')")
    suspend fun setPhotoPathIfEmpty(id: Long, photoPath: String): Int

    // ------------------------------------------------------------ ингредиенты

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIngredients(items: List<RecipeIngredientEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIngredient(item: RecipeIngredientEntity): Long

    @Update
    suspend fun updateIngredient(item: RecipeIngredientEntity)

    @Query("DELETE FROM recipe_ingredients WHERE id = :id")
    suspend fun deleteIngredientById(id: Long)

    @Query("DELETE FROM recipe_ingredients WHERE recipeId = :recipeId")
    suspend fun deleteIngredients(recipeId: Long)

    @Query("SELECT * FROM recipe_ingredients WHERE recipeId = :recipeId ORDER BY sortOrder ASC, id ASC")
    suspend fun ingredientsOf(recipeId: Long): List<RecipeIngredientEntity>

    @Query("SELECT * FROM recipe_ingredients WHERE id = :id")
    suspend fun ingredientById(id: Long): RecipeIngredientEntity?

    // ------------------------------------------------------------------ шаги

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSteps(items: List<RecipeStepEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStep(step: RecipeStepEntity): Long

    @Update
    suspend fun updateStep(step: RecipeStepEntity)

    @Query("DELETE FROM recipe_steps WHERE id = :id")
    suspend fun deleteStepById(id: Long)

    @Query("DELETE FROM recipe_steps WHERE recipeId = :recipeId")
    suspend fun deleteSteps(recipeId: Long)

    @Query("SELECT * FROM recipe_steps WHERE recipeId = :recipeId ORDER BY orderIndex ASC, id ASC")
    suspend fun stepsOf(recipeId: Long): List<RecipeStepEntity>

    @Query("SELECT * FROM recipe_step_ingredients WHERE stepId IN (SELECT id FROM recipe_steps WHERE recipeId = :recipeId)")
    suspend fun stepLinks(recipeId: Long): List<RecipeStepIngredientEntity>

    @Query(
        "SELECT rsi.* FROM recipe_step_ingredients rsi " +
            "INNER JOIN recipe_steps s ON s.id = rsi.stepId WHERE s.recipeId = :recipeId"
    )
    fun observeStepLinks(recipeId: Long): Flow<List<RecipeStepIngredientEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStepLinks(links: List<RecipeStepIngredientEntity>)

    @Query("DELETE FROM recipe_step_ingredients WHERE stepId = :stepId")
    suspend fun clearStepLinks(stepId: Long)

    @Query("DELETE FROM recipe_step_ingredients WHERE stepId IN (SELECT id FROM recipe_steps WHERE recipeId = :recipeId)")
    suspend fun clearStepLinksForRecipe(recipeId: Long)

    // ---------------------------------------------------------------- таймеры

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimers(items: List<RecipeTimerEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimer(timer: RecipeTimerEntity): Long

    @Update
    suspend fun updateTimer(timer: RecipeTimerEntity)

    @Query("DELETE FROM recipe_timers WHERE id = :id")
    suspend fun deleteTimerById(id: Long)

    @Query("DELETE FROM recipe_timers WHERE recipeId = :recipeId")
    suspend fun deleteTimers(recipeId: Long)

    @Query("SELECT * FROM recipe_timers WHERE recipeId = :recipeId ORDER BY id ASC")
    suspend fun timersOf(recipeId: Long): List<RecipeTimerEntity>

    // -------------------------------------------------------------- категории

    @Query("SELECT * FROM recipe_categories ORDER BY sortOrder ASC, name ASC")
    fun observeRecipeCategories(): Flow<List<RecipeCategoryEntity>>

    @Query("SELECT * FROM recipe_categories ORDER BY sortOrder ASC, name ASC")
    suspend fun recipeCategories(): List<RecipeCategoryEntity>

    @Query("SELECT * FROM recipe_categories WHERE id = :id")
    suspend fun recipeCategoryById(id: Long): RecipeCategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecipeCategory(category: RecipeCategoryEntity): Long

    @Update
    suspend fun updateRecipeCategory(category: RecipeCategoryEntity)

    @Query("DELETE FROM recipe_categories WHERE id = :id")
    suspend fun deleteRecipeCategory(id: Long)

    /** Полная очистка пользовательских рецептов (для восстановления из резервной копии). */
    @Query("DELETE FROM recipes")
    suspend fun clearAll()
}
