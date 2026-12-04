package com.sk.app.data.repo

import androidx.room.withTransaction
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.RecipeCategoryEntity
import com.sk.app.data.db.entity.RecipeEntity
import com.sk.app.data.db.entity.RecipeIngredientEntity
import com.sk.app.data.db.entity.RecipeStepEntity
import com.sk.app.data.db.entity.RecipeStepIngredientEntity
import com.sk.app.data.db.entity.RecipeTimerEntity
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal

data class IngredientInput(
    /** Положительный id — существующий ингредиент, отрицательный — новый (черновик). */
    val id: Long,
    val name: String,
    val quantity: BigDecimal,
    val unit: String,
    val note: String = "",
    val isOptional: Boolean = false,
    val isToTaste: Boolean = false,
    val productId: Long? = null,
    val manualCost: BigDecimal? = null,
    val customFactor: BigDecimal? = null
)

data class TimerInput(
    val id: Long,
    val name: String,
    val durationSeconds: Int
)

data class StepInput(
    /** Положительный id — существующий шаг, отрицательный — новый. */
    val id: Long,
    val orderIndex: Int,
    val title: String = "",
    val description: String = "",
    val durationSeconds: Int? = null,
    val ingredientIds: List<Long> = emptyList(),
    val timers: List<TimerInput> = emptyList()
)

data class RecipeInput(
    val id: Long? = null,
    val name: String,
    val description: String = "",
    val categoryId: Long? = null,
    val photoPath: String? = null,
    val tags: List<String> = emptyList(),
    val difficulty: String = "easy",
    val prepTimeMinutes: Int = 0,
    val cookTimeMinutes: Int = 0,
    val baseServings: Int = 2,
    val actualServings: Int? = null,
    val actualTotalCost: BigDecimal? = null,
    val tips: List<String> = emptyList(),
    val notes: String = "",
    val isFavorite: Boolean = false,
    val ingredients: List<IngredientInput> = emptyList(),
    val steps: List<StepInput> = emptyList(),
    /**
     * Каталоги, в которые попадёт рецепт.
     *
     * Пустой список недопустим: рецепт без каталога сохранить нельзя —
     * в этом случае используется каталог «Мои блюда».
     */
    val catalogIds: List<String> = emptyList()
)

class RecipeRepository(private val db: SkDatabase) {

    private val dao = db.recipeDao()
    private val catalogDao = db.catalogDao()

    fun observeRecipes() = dao.observeAll()

    fun observeRecipe(id: Long) = dao.observeById(id)

    fun observeStepLinks(recipeId: Long) = dao.observeStepLinks(recipeId)

    /** Связи «шаг ↔ ингредиент» — нужны при передаче рецепта другому пользователю. */
    suspend fun stepLinks(recipeId: Long) = dao.stepLinks(recipeId)

    fun observeCategories(): Flow<List<RecipeCategoryEntity>> = dao.observeRecipeCategories()

    suspend fun categories(): List<RecipeCategoryEntity> = dao.recipeCategories()

    suspend fun categoryById(id: Long): RecipeCategoryEntity? = dao.recipeCategoryById(id)

    suspend fun count(): Int = dao.count()

    suspend fun getRecipe(id: Long) = dao.getById(id)

    /** Все рецепты с составом и шагами — на данный момент. */
    suspend fun allRecipes() = dao.getAllRecipes()

    /** Сохранение рецепта вместе с ингредиентами, шагами, связями и таймерами. */
    suspend fun saveRecipe(input: RecipeInput): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        val recipeId: Long
        if (input.id == null) {
            recipeId = dao.insertRecipe(
                RecipeEntity(
                    name = input.name.trim(),
                    description = input.description.trim(),
                    categoryId = input.categoryId,
                    photoPath = input.photoPath,
                    tags = input.tags.map { it.trim() }.filter { it.isNotEmpty() },
                    difficulty = input.difficulty,
                    prepTimeMinutes = input.prepTimeMinutes,
                    cookTimeMinutes = input.cookTimeMinutes,
                    baseServings = input.baseServings.coerceAtLeast(1),
                    actualServings = input.actualServings,
                    actualTotalCost = input.actualTotalCost,
                    tips = input.tips.map { it.trim() }.filter { it.isNotEmpty() },
                    notes = input.notes.trim(),
                    isFavorite = input.isFavorite,
                    createdAt = now,
                    updatedAt = now
                )
            )
        } else {
            recipeId = input.id
            dao.updateRecipe(
                RecipeEntity(
                    id = recipeId,
                    name = input.name.trim(),
                    description = input.description.trim(),
                    categoryId = input.categoryId,
                    photoPath = input.photoPath,
                    tags = input.tags.map { it.trim() }.filter { it.isNotEmpty() },
                    difficulty = input.difficulty,
                    prepTimeMinutes = input.prepTimeMinutes,
                    cookTimeMinutes = input.cookTimeMinutes,
                    baseServings = input.baseServings.coerceAtLeast(1),
                    actualServings = input.actualServings,
                    actualTotalCost = input.actualTotalCost,
                    tips = input.tips.map { it.trim() }.filter { it.isNotEmpty() },
                    notes = input.notes.trim(),
                    isFavorite = input.isFavorite,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }

        // ---- ингредиенты
        val existingIngredients = dao.ingredientsOf(recipeId).associateBy { it.id }
        val ingredientIdMap = mutableMapOf<Long, Long>()
        val keptIngredients = mutableSetOf<Long>()
        input.ingredients.forEachIndexed { index, ing ->
            val entity = RecipeIngredientEntity(
                id = 0,
                recipeId = recipeId,
                name = ing.name.trim(),
                quantity = ing.quantity,
                unit = ing.unit,
                note = ing.note.trim(),
                isOptional = ing.isOptional,
                isToTaste = ing.isToTaste,
                productId = ing.productId,
                manualCost = ing.manualCost,
                customFactor = ing.customFactor,
                sortOrder = index
            )
            if (ing.id > 0 && existingIngredients.containsKey(ing.id)) {
                dao.updateIngredient(entity.copy(id = ing.id))
                ingredientIdMap[ing.id] = ing.id
                keptIngredients += ing.id
            } else {
                val newId = dao.insertIngredient(entity)
                ingredientIdMap[ing.id] = newId
                keptIngredients += newId
            }
        }
        existingIngredients.keys.filter { it !in keptIngredients }.forEach { dao.deleteIngredientById(it) }

        // ---- шаги
        val existingSteps = dao.stepsOf(recipeId).associateBy { it.id }
        val stepIdMap = mutableMapOf<Long, Long>()
        val keptSteps = mutableSetOf<Long>()
        input.steps.forEachIndexed { index, step ->
            val entity = RecipeStepEntity(
                id = 0,
                recipeId = recipeId,
                orderIndex = index,
                title = step.title.trim(),
                description = step.description.trim(),
                durationSeconds = step.durationSeconds
            )
            if (step.id > 0 && existingSteps.containsKey(step.id)) {
                dao.updateStep(entity.copy(id = step.id))
                stepIdMap[step.id] = step.id
                keptSteps += step.id
            } else {
                val newId = dao.insertStep(entity)
                stepIdMap[step.id] = newId
                keptSteps += newId
            }
        }
        existingSteps.keys.filter { it !in keptSteps }.forEach { dao.deleteStepById(it) }

        // ---- связи шаг ↔ ингредиент
        val links = mutableListOf<RecipeStepIngredientEntity>()
        input.steps.forEach { step ->
            val stepId = stepIdMap[step.id] ?: return@forEach
            step.ingredientIds.mapNotNull { ingredientIdMap[it] }.forEach { ingredientId ->
                links += RecipeStepIngredientEntity(stepId = stepId, ingredientId = ingredientId)
            }
        }
        dao.clearStepLinksForRecipe(recipeId)
        if (links.isNotEmpty()) dao.insertStepLinks(links)

        // ---- шаблонные таймеры
        dao.deleteTimers(recipeId)
        val timers = input.steps.flatMap { step ->
            val stepId = stepIdMap[step.id]
            step.timers.map { timer ->
                RecipeTimerEntity(
                    id = 0,
                    recipeId = recipeId,
                    stepId = stepId,
                    name = timer.name.trim().ifEmpty { "Таймер" },
                    durationSeconds = timer.durationSeconds.coerceAtLeast(1)
                )
            }
        }
        if (timers.isNotEmpty()) dao.insertTimers(timers)

        // ---- принадлежность каталогам: рецепт без каталога недопустим
        val requested = input.catalogIds.filter { it.isNotBlank() }.distinct()
        val targets = if (requested.isEmpty()) {
            listOf(com.sk.app.domain.CatalogIds.MY_DISHES)
        } else {
            requested
        }
        val now2 = System.currentTimeMillis()
        val catalogLinks = targets
            .filter { catalogId ->
                catalogDao.catalogById(catalogId) != null
            }
            .mapIndexed { index, catalogId ->
                com.sk.app.data.db.entity.RecipeCatalogEntity(
                    catalogId = catalogId,
                    recipeId = recipeId,
                    addedAt = now2,
                    sortOrder = index
                )
            }
        if (catalogLinks.isNotEmpty()) catalogDao.insertLinks(catalogLinks)

        recipeId
    }

    suspend fun deleteRecipe(id: Long) = dao.deleteRecipeById(id)

    /**
     * Отметка «избранное».
     *
     * Флаг рецепта и связь с системным каталогом «Избранное» обновляются вместе —
     * так избранное остаётся единым источником данных для обоих представлений.
     */
    suspend fun toggleFavorite(id: Long, favorite: Boolean) = db.withTransaction {
        val now = System.currentTimeMillis()
        dao.setFavorite(id, favorite, now)
        if (favorite) {
            catalogDao.insertLink(
                com.sk.app.data.db.entity.RecipeCatalogEntity(
                    catalogId = com.sk.app.domain.CatalogIds.FAVORITES,
                    recipeId = id,
                    addedAt = now,
                    sortOrder = 0
                )
            )
        } else {
            catalogDao.deleteLink(com.sk.app.domain.CatalogIds.FAVORITES, id)
        }
    }

    suspend fun setActualResult(id: Long, servings: Int?, cost: BigDecimal?) =
        dao.setActualResult(id, servings, cost, System.currentTimeMillis())

    /** Дублирование рецепта: копия со сдвигом «(копия)». Копия попадает в те же каталоги. */
    suspend fun duplicateRecipe(id: Long): Long? {
        val source = dao.getById(id) ?: return null
        val links = dao.stepLinks(id)
        val now = System.currentTimeMillis()
        val sourceCatalogs = catalogDao.catalogsOfRecipe(id)
        val newId = saveRecipe(
            RecipeInput(
                name = "${source.recipe.name} (копия)",
                description = source.recipe.description,
                categoryId = source.recipe.categoryId,
                photoPath = source.recipe.photoPath,
                tags = source.recipe.tags,
                difficulty = source.recipe.difficulty,
                prepTimeMinutes = source.recipe.prepTimeMinutes,
                cookTimeMinutes = source.recipe.cookTimeMinutes,
                baseServings = source.recipe.baseServings,
                tips = source.recipe.tips,
                notes = source.recipe.notes,
                ingredients = source.ingredients.map {
                    IngredientInput(
                        id = it.id,
                        name = it.name,
                        quantity = it.quantity,
                        unit = it.unit,
                        note = it.note,
                        isOptional = it.isOptional,
                        isToTaste = it.isToTaste,
                        productId = it.productId,
                        manualCost = it.manualCost,
                        customFactor = it.customFactor
                    )
                },
                steps = source.steps.map { step ->
                    StepInput(
                        id = step.id,
                        orderIndex = step.orderIndex,
                        title = step.title,
                        description = step.description,
                        durationSeconds = step.durationSeconds,
                        ingredientIds = links.filter { it.stepId == step.id }.map { it.ingredientId },
                        timers = source.timers.filter { it.stepId == step.id }.map {
                            TimerInput(id = it.id, name = it.name, durationSeconds = it.durationSeconds)
                        }
                    )
                },
                catalogIds = sourceCatalogs
            )
        )
        return newId
    }

    // ------------------------------------------------------------ категории

    suspend fun insertCategory(name: String, isCustom: Boolean = true): Long =
        dao.insertRecipeCategory(RecipeCategoryEntity(name = name.trim(), isCustom = isCustom))

    suspend fun updateCategory(category: RecipeCategoryEntity) = dao.updateRecipeCategory(category)

    /** Удаление категории не удаляет рецепты: связи обнуляются (SET_NULL). */
    suspend fun deleteCategory(id: Long) = dao.deleteRecipeCategory(id)

    /** Наполнение предустановленными категориями при первом запуске. */
    suspend fun seedCategoriesIfEmpty() {
        if (dao.recipeCategories().isNotEmpty()) return
        DEFAULT_RECIPE_CATEGORIES.forEachIndexed { index, name ->
            dao.insertRecipeCategory(
                RecipeCategoryEntity(name = name, isCustom = false, sortOrder = index)
            )
        }
    }

    companion object {
        val DEFAULT_RECIPE_CATEGORIES = listOf(
            "Завтраки", "Супы", "Салаты", "Основные блюда", "Гарниры", "Мясные блюда",
            "Рыбные блюда", "Выпечка", "Десерты", "Напитки", "Закуски", "Соусы",
            "Семейные рецепты", "Другое"
        )
    }
}
