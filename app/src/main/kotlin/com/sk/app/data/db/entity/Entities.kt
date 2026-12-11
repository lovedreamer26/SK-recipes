package com.sk.app.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.math.BigDecimal

// ---------------------------------------------------------------- категории

@Entity(tableName = "recipe_categories", indices = [Index(value = ["name"], unique = true)])
data class RecipeCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isCustom: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(tableName = "product_categories", indices = [Index(value = ["name"], unique = true)])
data class ProductCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isCustom: Boolean = false
)

// ------------------------------------------------------------------ рецепты

@Entity(
    tableName = "recipes",
    foreignKeys = [
        ForeignKey(
            entity = RecipeCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("categoryId"),
        Index("name"),
        Index("updatedAt"),
        Index("createdAt")
    ]
)
data class RecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val categoryId: Long? = null,
    val photoPath: String? = null,
    val tags: List<String> = emptyList(),
    val difficulty: String = "easy",
    val prepTimeMinutes: Int = 0,
    val cookTimeMinutes: Int = 0,
    val baseServings: Int = 2,
    /** Фактически получившееся количество порций. */
    val actualServings: Int? = null,
    /** Фактическая себестоимость, заданная вручную. */
    val actualTotalCost: BigDecimal? = null,
    val tips: List<String> = emptyList(),
    val notes: String = "",
    val isFavorite: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
) {
    val totalTimeMinutes: Int get() = prepTimeMinutes + cookTimeMinutes
}

@Entity(
    tableName = "recipe_ingredients",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("recipeId"), Index("productId"), Index("name")]
)
data class RecipeIngredientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val name: String,
    val quantity: BigDecimal,
    val unit: String,
    val note: String = "",
    val isOptional: Boolean = false,
    val isToTaste: Boolean = false,
    val productId: Long? = null,
    /** Ручная стоимость ингредиента — приоритет над базой продуктов. */
    val manualCost: BigDecimal? = null,
    /** Пользовательский коэффициент: 1 единица ингредиента = N единиц упаковки продукта. */
    val customFactor: BigDecimal? = null,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "recipe_steps",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("recipeId")]
)
data class RecipeStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val orderIndex: Int,
    val title: String = "",
    val description: String = "",
    val durationSeconds: Int? = null
)

@Entity(
    tableName = "recipe_step_ingredients",
    primaryKeys = ["stepId", "ingredientId"],
    foreignKeys = [
        ForeignKey(
            entity = RecipeStepEntity::class,
            parentColumns = ["id"],
            childColumns = ["stepId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = RecipeIngredientEntity::class,
            parentColumns = ["id"],
            childColumns = ["ingredientId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("stepId"), Index("ingredientId")]
)
data class RecipeStepIngredientEntity(
    val stepId: Long,
    val ingredientId: Long
)

@Entity(
    tableName = "recipe_timers",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = RecipeStepEntity::class,
            parentColumns = ["id"],
            childColumns = ["stepId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("recipeId"), Index("stepId")]
)
data class RecipeTimerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val stepId: Long? = null,
    val name: String,
    val durationSeconds: Int
)

// ----------------------------------------------------------------- продукты

@Entity(
    tableName = "products",
    foreignKeys = [
        ForeignKey(
            entity = ProductCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("categoryId"), Index("name")]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val categoryId: Long? = null,
    val manufacturer: String? = null,
    val store: String? = null,
    /** Количество в упаковке (например, 1000 г). */
    val packQuantity: BigDecimal,
    val packUnit: String,
    /** Фактическая цена упаковки. */
    val packPrice: BigDecimal? = null,
    val currency: String = "RUB",
    val priceUpdatedAt: Long? = null,
    val notes: String = "",
    /**
     * Фактический запас продукта.
     *
     * Появляется, когда купленную позицию переносят из списка покупок: в
     * продукте хранится, сколько есть на руках и в какой единице. Запас можно
     * уточнить вручную — история покупок от этого не меняется.
     */
    val stockQuantity: BigDecimal = BigDecimal.ZERO,
    val stockUnit: String = ""
)

@Entity(
    tableName = "product_aliases",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("productId")]
)
data class ProductAliasEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val alias: String
)

// ------------------------------------------------------------------ покупки

@Entity(tableName = "shopping_lists")
data class ShoppingListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /**
     * Порядковый номер автоназванного списка.
     *
     * Пустое значение — список назван пользователем. Номер выдаётся из
     * монотонного счётчика и не переиспользуется после удаления списка.
     */
    val autoNumber: Int? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val isArchived: Boolean = false,
    val isCompleted: Boolean = false
)

/**
 * Счётчик автоназваний списков покупок.
 *
 * Хранится в базе, поэтому нумерация не сбивается после перезапуска
 * приложения и номера удалённых списков не выдаются заново.
 */
@Entity(tableName = "shopping_list_sequence")
data class ShoppingListSequenceEntity(
    @PrimaryKey val id: Int = 1,
    val value: Int = 0
)

@Entity(
    tableName = "shopping_list_items",
    foreignKeys = [
        ForeignKey(
            entity = ShoppingListEntity::class,
            parentColumns = ["id"],
            childColumns = ["listId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("listId"), Index("productId")]
)
data class ShoppingListItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val listId: Long,
    val productId: Long? = null,
    val name: String,
    val quantityNeeded: BigDecimal,
    val unit: String,
    val packQuantity: BigDecimal? = null,
    val packUnit: String? = null,
    val packPrice: BigDecimal? = null,
    /** Сколько продукта уже есть дома. */
    val atHomeQuantity: BigDecimal = BigDecimal.ZERO,
    val isBought: Boolean = false,
    /** Фактическая цена, введённая в магазине. */
    val actualPrice: BigDecimal? = null,
    val note: String = "",
    val sortOrder: Int = 0,
    val categoryId: Long? = null,
    /**
     * Созданный из покупки расход раздела «Финансы».
     *
     * Ссылка живёт на стороне списка покупок: удаление списка не трогает
     * уже совершённую финансовую операцию, а удаление расхода снимает
     * отметку «Учтено в финансах».
     */
    val financeTransactionId: Long? = null,
    /**
     * Покупка уже перенесена в запас продукта.
     *
     * Отметка защищает от повторного переноса: в продукте не появляется
     * вторая запись о той же покупке.
     */
    val movedToStock: Boolean = false
)

@Entity(
    tableName = "shopping_list_recipes",
    foreignKeys = [
        ForeignKey(
            entity = ShoppingListEntity::class,
            parentColumns = ["id"],
            childColumns = ["listId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("listId"), Index("recipeId")]
)
data class ShoppingListRecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val listId: Long,
    val recipeId: Long,
    val servings: Int
)

// --------------------------------------------------------------- приготовление

@Entity(tableName = "cooking_sessions", indices = [Index("recipeId"), Index("isActive")])
data class CookingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    /** Снимок названия и шагов на момент старта — правка рецепта не ломает сеанс. */
    val snapshot: String,
    val servings: Int,
    val currentStep: Int = 0,
    val completedSteps: String = "",
    val startedAt: Long = 0,
    val finishedAt: Long? = null,
    val isActive: Boolean = true
)

@Entity(tableName = "active_timers", indices = [Index("sessionId"), Index("state")])
data class ActiveTimerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long? = null,
    val name: String,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    /** Момент фактического окончания (epoch millis); null — таймер на паузе. */
    val endsAt: Long? = null,
    /** running | paused | finished */
    val state: String = "running",
    val createdAt: Long = 0
)

// ---------------------------------------------------------- пользовательские коэффициенты

@Entity(tableName = "unit_factors")
data class UnitFactorEntity(
    @PrimaryKey val unitCode: String,
    val factorToBase: BigDecimal
)
