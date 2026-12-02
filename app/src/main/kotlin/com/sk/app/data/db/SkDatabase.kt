package com.sk.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.sk.app.data.db.dao.CookingDao
import com.sk.app.data.db.dao.ProductDao
import com.sk.app.data.db.dao.RecipeDao
import com.sk.app.data.db.dao.ShoppingDao
import com.sk.app.data.db.entity.ActiveTimerEntity
import com.sk.app.data.db.entity.CookingSessionEntity
import com.sk.app.data.db.entity.ProductAliasEntity
import com.sk.app.data.db.entity.ProductCategoryEntity
import com.sk.app.data.db.entity.ProductEntity
import com.sk.app.data.db.entity.RecipeCategoryEntity
import com.sk.app.data.db.entity.RecipeEntity
import com.sk.app.data.db.entity.RecipeIngredientEntity
import com.sk.app.data.db.entity.RecipeStepEntity
import com.sk.app.data.db.entity.RecipeStepIngredientEntity
import com.sk.app.data.db.entity.RecipeTimerEntity
import com.sk.app.data.db.entity.ShoppingListEntity
import com.sk.app.data.db.entity.ShoppingListItemEntity
import com.sk.app.data.db.entity.ShoppingListRecipeEntity
import com.sk.app.data.db.entity.UnitFactorEntity

@Database(
    entities = [
        RecipeEntity::class,
        RecipeIngredientEntity::class,
        RecipeStepEntity::class,
        RecipeStepIngredientEntity::class,
        RecipeTimerEntity::class,
        RecipeCategoryEntity::class,
        ProductEntity::class,
        ProductAliasEntity::class,
        ProductCategoryEntity::class,
        ShoppingListEntity::class,
        ShoppingListItemEntity::class,
        ShoppingListRecipeEntity::class,
        CookingSessionEntity::class,
        ActiveTimerEntity::class,
        UnitFactorEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class SkDatabase : RoomDatabase() {

    abstract fun recipeDao(): RecipeDao
    abstract fun productDao(): ProductDao
    abstract fun shoppingDao(): ShoppingDao
    abstract fun cookingDao(): CookingDao

    companion object {
        private const val NAME = "sk.db"

        fun build(context: Context): SkDatabase =
            Room.databaseBuilder(context.applicationContext, SkDatabase::class.java, NAME)
                .build()
    }
}
