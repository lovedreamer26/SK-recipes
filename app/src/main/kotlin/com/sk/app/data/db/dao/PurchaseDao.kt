package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sk.app.data.db.entity.PurchaseCatalogEntity
import com.sk.app.data.db.entity.PurchaseComparisonEntity
import com.sk.app.data.db.entity.PurchaseComparisonItemEntity
import com.sk.app.data.db.entity.PurchaseGoalEntity
import com.sk.app.data.db.entity.PurchaseHistoryEntity
import com.sk.app.data.db.entity.PurchaseItemEntity
import com.sk.app.data.db.entity.PurchasePriceRecordEntity
import kotlinx.coroutines.flow.Flow

/** Доступ к данным раздела «Покупки». */
@Dao
interface PurchaseDao {

    // -------------------------------------------------------------- каталоги

    @Query("SELECT * FROM purchase_catalogs ORDER BY position ASC, id ASC")
    fun observeCatalogs(): Flow<List<PurchaseCatalogEntity>>

    @Query("SELECT * FROM purchase_catalogs ORDER BY position ASC, id ASC")
    suspend fun catalogs(): List<PurchaseCatalogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCatalog(catalog: PurchaseCatalogEntity): Long

    @Update
    suspend fun updateCatalog(catalog: PurchaseCatalogEntity)

    @Delete
    suspend fun deleteCatalog(catalog: PurchaseCatalogEntity)

    @Query("UPDATE purchase_catalogs SET position = :position WHERE id = :id")
    suspend fun setCatalogPosition(id: Long, position: Int)

    // ---------------------------------------------------------------- товары

    @Query("SELECT * FROM purchase_items ORDER BY addedAt DESC")
    fun observeItems(): Flow<List<PurchaseItemEntity>>

    @Query("SELECT * FROM purchase_items WHERE id = :id")
    fun observeItem(id: Long): Flow<PurchaseItemEntity?>

    @Query("SELECT * FROM purchase_items WHERE id = :id")
    suspend fun item(id: Long): PurchaseItemEntity?

    @Query("SELECT * FROM purchase_items")
    suspend fun items(): List<PurchaseItemEntity>

    @Query("SELECT * FROM purchase_items WHERE id IN (:ids)")
    suspend fun itemsByIds(ids: List<Long>): List<PurchaseItemEntity>

    @Query("SELECT * FROM purchase_items WHERE normalizedUrl = :normalized LIMIT 1")
    suspend fun itemByNormalizedUrl(normalized: String): PurchaseItemEntity?

    @Query("SELECT * FROM purchase_items WHERE sku = :sku AND shopName = :shop LIMIT 1")
    suspend fun itemBySkuAndShop(sku: String, shop: String): PurchaseItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: PurchaseItemEntity): Long

    @Update
    suspend fun updateItem(item: PurchaseItemEntity)

    @Delete
    suspend fun deleteItem(item: PurchaseItemEntity)

    @Query("UPDATE purchase_items SET catalogId = :catalogId WHERE id = :id")
    suspend fun moveItem(id: Long, catalogId: Long?)

    // -------------------------------------------------------- история цен

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPriceRecord(record: PurchasePriceRecordEntity): Long

    @Query("SELECT * FROM purchase_price_records WHERE itemId = :itemId ORDER BY recordedAt ASC")
    fun observePriceRecords(itemId: Long): Flow<List<PurchasePriceRecordEntity>>

    @Query("SELECT * FROM purchase_price_records WHERE itemId = :itemId ORDER BY recordedAt ASC")
    suspend fun priceRecords(itemId: Long): List<PurchasePriceRecordEntity>

    @Query("SELECT * FROM purchase_price_records")
    suspend fun allPriceRecords(): List<PurchasePriceRecordEntity>

    // ------------------------------------------------------- история покупок

    @Query("SELECT * FROM purchase_history ORDER BY purchasedAt DESC")
    fun observeHistory(): Flow<List<PurchaseHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: PurchaseHistoryEntity): Long

    @Query("DELETE FROM purchase_history WHERE id = :id")
    suspend fun deleteHistory(id: Long)

    @Query("SELECT * FROM purchase_history")
    suspend fun history(): List<PurchaseHistoryEntity>

    // --------------------------------------------------------------- цели

    @Query("SELECT * FROM purchase_goals ORDER BY createdAt DESC")
    fun observeGoals(): Flow<List<PurchaseGoalEntity>>

    @Query("SELECT * FROM purchase_goals ORDER BY createdAt DESC")
    suspend fun goals(): List<PurchaseGoalEntity>

    @Query("SELECT * FROM purchase_goals WHERE id = :id")
    suspend fun goal(id: Long): PurchaseGoalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: PurchaseGoalEntity): Long

    @Update
    suspend fun updateGoal(goal: PurchaseGoalEntity)

    @Delete
    suspend fun deleteGoal(goal: PurchaseGoalEntity)

    // --------------------------------------------------------- сравнения

    @Query("SELECT * FROM purchase_comparisons ORDER BY createdAt DESC")
    fun observeComparisons(): Flow<List<PurchaseComparisonEntity>>

    @Query("SELECT * FROM purchase_comparisons")
    suspend fun comparisons(): List<PurchaseComparisonEntity>

    @Query("SELECT * FROM purchase_comparisons WHERE id = :id")
    suspend fun comparison(id: Long): PurchaseComparisonEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComparison(comparison: PurchaseComparisonEntity): Long

    @Update
    suspend fun updateComparison(comparison: PurchaseComparisonEntity)

    @Delete
    suspend fun deleteComparison(comparison: PurchaseComparisonEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComparisonItem(item: PurchaseComparisonItemEntity): Long

    @Query("DELETE FROM purchase_comparison_items WHERE comparisonId = :comparisonId")
    suspend fun clearComparisonItems(comparisonId: Long)

    @Query("SELECT * FROM purchase_comparison_items WHERE comparisonId = :comparisonId")
    fun observeComparisonItems(comparisonId: Long): Flow<List<PurchaseComparisonItemEntity>>

    @Query("SELECT * FROM purchase_comparison_items")
    suspend fun comparisonItems(): List<PurchaseComparisonItemEntity>

    @Query("DELETE FROM purchase_comparison_items WHERE id = :id")
    suspend fun deleteComparisonItem(id: Long)

    // ------------------------------------------------------------ очистка

    /** Очистка раздела при восстановлении из резервной копии. */
    @Query("DELETE FROM purchase_catalogs")
    suspend fun clearCatalogs()

    @Query("DELETE FROM purchase_items")
    suspend fun clearItems()

    @Query("DELETE FROM purchase_price_records")
    suspend fun clearPriceRecords()

    @Query("DELETE FROM purchase_history")
    suspend fun clearHistory()

    @Query("DELETE FROM purchase_goals")
    suspend fun clearGoals()

    @Query("DELETE FROM purchase_comparison_items")
    suspend fun clearComparisonItems()

    @Query("DELETE FROM purchase_comparisons")
    suspend fun clearComparisons()
}
