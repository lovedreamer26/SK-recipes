package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.sk.app.data.db.entity.ProductAliasEntity
import com.sk.app.data.db.entity.ProductCategoryEntity
import com.sk.app.data.db.entity.ProductEntity
import com.sk.app.data.db.entity.RecipeEntity
import com.sk.app.data.db.entity.UnitFactorEntity
import kotlinx.coroutines.flow.Flow

data class ProductWithDetails(
    @Embedded val product: ProductEntity,
    @Relation(parentColumn = "id", entityColumn = "productId")
    val aliases: List<ProductAliasEntity>
)

@Dao
interface ProductDao {

    @Transaction
    @Query("SELECT * FROM products ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<ProductWithDetails>>

    @Transaction
    @Query("SELECT * FROM products ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAll(): List<ProductWithDetails>

    @Transaction
    @Query("SELECT * FROM products WHERE id = :id")
    fun observeById(id: Long): Flow<ProductWithDetails?>

    @Transaction
    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun getById(id: Long): ProductWithDetails?

    @Query("SELECT COUNT(*) FROM products")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: ProductEntity): Long

    @Update
    suspend fun updateProduct(product: ProductEntity)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteProductById(id: Long)

    @Query("UPDATE products SET packPrice = :price, currency = :currency, priceUpdatedAt = :timestamp WHERE id = :id")
    suspend fun updatePrice(id: Long, price: java.math.BigDecimal?, currency: String, timestamp: Long)

    @Query("UPDATE products SET packQuantity = :quantity, packUnit = :unit WHERE id = :id")
    suspend fun updatePack(id: Long, quantity: java.math.BigDecimal, unit: String)

    /**
     * Фактический запас продукта.
     *
     * Меняется только сам запас: упаковка, цена и история покупок остаются
     * прежними.
     */
    @Query("UPDATE products SET stockQuantity = :quantity, stockUnit = :unit WHERE id = :id")
    suspend fun updateStock(id: Long, quantity: java.math.BigDecimal, unit: String)

    /**
     * Магазин заполняется, только если он ещё не указан.
     *
     * Так цена, присланная другим пользователем, дополняет карточку товара,
     * но не затирает магазин, который выбрал сам человек.
     */
    @Query("UPDATE products SET store = :store WHERE id = :id AND (store IS NULL OR store = '')")
    suspend fun setStoreIfEmpty(id: Long, store: String): Int

    // --------------------------------------------------------------- псевдонимы

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAliases(aliases: List<ProductAliasEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlias(alias: ProductAliasEntity): Long

    @Query("DELETE FROM product_aliases WHERE id = :id")
    suspend fun deleteAliasById(id: Long)

    @Query("DELETE FROM product_aliases WHERE productId = :productId")
    suspend fun deleteAliases(productId: Long)

    // ---------------------------------------------------------- категории

    @Query("SELECT * FROM product_categories ORDER BY name COLLATE NOCASE ASC")
    fun observeProductCategories(): Flow<List<ProductCategoryEntity>>

    @Query("SELECT * FROM product_categories ORDER BY name COLLATE NOCASE ASC")
    suspend fun productCategories(): List<ProductCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProductCategory(category: ProductCategoryEntity): Long

    @Update
    suspend fun updateProductCategory(category: ProductCategoryEntity)

    @Query("DELETE FROM product_categories WHERE id = :id")
    suspend fun deleteProductCategory(id: Long)

    // ------------------------------------------------- связь с рецептами

    @Query("SELECT COUNT(DISTINCT recipeId) FROM recipe_ingredients WHERE productId = :productId")
    fun observeUsageCount(productId: Long): Flow<Int>

    @Query(
        "SELECT r.* FROM recipes r " +
            "INNER JOIN recipe_ingredients i ON i.recipeId = r.id " +
            "WHERE i.productId = :productId ORDER BY r.name COLLATE NOCASE ASC"
    )
    fun observeRecipesUsing(productId: Long): Flow<List<RecipeEntity>>

    // ------------------------------------------------ пользовательские коэффициенты

    @Query("SELECT * FROM unit_factors")
    fun observeUnitFactors(): Flow<List<UnitFactorEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUnitFactor(factor: UnitFactorEntity)

    @Query("DELETE FROM unit_factors WHERE unitCode = :code")
    suspend fun deleteUnitFactor(code: String)

    /** Полная очистка продуктов и их псевдонимов. */
    @Query("DELETE FROM products")
    suspend fun clearAll()
}
