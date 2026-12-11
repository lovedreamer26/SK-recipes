package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sk.app.data.db.entity.ShoppingListEntity
import com.sk.app.data.db.entity.ShoppingListItemEntity
import com.sk.app.data.db.entity.ShoppingListRecipeEntity
import com.sk.app.data.db.entity.ShoppingListSequenceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ShoppingDao {

    @Query("SELECT * FROM shopping_lists ORDER BY isArchived ASC, updatedAt DESC")
    fun observeLists(): Flow<List<ShoppingListEntity>>

    @Query("SELECT * FROM shopping_lists WHERE id = :id")
    fun observeList(id: Long): Flow<ShoppingListEntity?>

    @Query("SELECT * FROM shopping_lists WHERE id = :id")
    suspend fun getList(id: Long): ShoppingListEntity?

    @Query("SELECT * FROM shopping_lists ORDER BY updatedAt DESC")
    suspend fun getAllLists(): List<ShoppingListEntity>

    @Query("DELETE FROM shopping_lists")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM shopping_lists")
    suspend fun countLists(): Int

    /** Наибольший выданный номер автоназванного списка. */
    @Query("SELECT COALESCE(MAX(autoNumber), 0) FROM shopping_lists")
    suspend fun maxAutoNumber(): Int

    // ------------------------------------------------------ счётчик названий

    @Query("SELECT * FROM shopping_list_sequence WHERE id = 1")
    suspend fun listSequence(): ShoppingListSequenceEntity?

    @Query("SELECT * FROM shopping_list_sequence WHERE id = 1")
    fun observeListSequence(): Flow<ShoppingListSequenceEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertListSequence(sequence: ShoppingListSequenceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertList(list: ShoppingListEntity): Long

    @Update
    suspend fun updateList(list: ShoppingListEntity)

    @Query("DELETE FROM shopping_lists WHERE id = :id")
    suspend fun deleteList(id: Long)

    // -------------------------------------------------------------- позиции

    @Query("SELECT * FROM shopping_list_items WHERE listId = :listId ORDER BY isBought ASC, sortOrder ASC, id ASC")
    fun observeItems(listId: Long): Flow<List<ShoppingListItemEntity>>

    @Query("SELECT * FROM shopping_list_items WHERE listId = :listId")
    suspend fun itemsOf(listId: Long): List<ShoppingListItemEntity>

    @Query("SELECT * FROM shopping_list_items WHERE id = :id")
    suspend fun itemById(id: Long): ShoppingListItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<ShoppingListItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: ShoppingListItemEntity): Long

    @Update
    suspend fun updateItem(item: ShoppingListItemEntity)

    @Query("DELETE FROM shopping_list_items WHERE id = :id")
    suspend fun deleteItem(id: Long)

    @Query("DELETE FROM shopping_list_items WHERE listId = :listId")
    suspend fun deleteItems(listId: Long)

    @Query("UPDATE shopping_list_items SET isBought = :bought WHERE id = :id")
    suspend fun setBought(id: Long, bought: Boolean)

    /**
     * Ссылка на созданный из покупки расход раздела «Финансы».
     *
     * Ссылка живёт на стороне списка: удаление списка не трогает уже
     * совершённую финансовую операцию.
     */
    @Query("UPDATE shopping_list_items SET financeTransactionId = :transactionId WHERE id = :id")
    suspend fun setFinanceTransaction(id: Long, transactionId: Long?)

    @Query("SELECT financeTransactionId FROM shopping_list_items WHERE id = :id")
    suspend fun financeTransactionId(id: Long): Long?

    /**
     * Отметка переноса покупки в запас продукта.
     *
     * Повторный перенос той же позиции не создаёт вторую запись о запасе.
     */
    @Query("UPDATE shopping_list_items SET movedToStock = :moved WHERE id = :id")
    suspend fun setMovedToStock(id: Long, moved: Boolean)

    // ------------------------------------------------------ источники рецептов

    @Query("SELECT * FROM shopping_list_recipes WHERE listId = :listId")
    fun observeListRecipes(listId: Long): Flow<List<ShoppingListRecipeEntity>>

    @Query("SELECT * FROM shopping_list_recipes WHERE listId = :listId")
    suspend fun listRecipesOf(listId: Long): List<ShoppingListRecipeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertListRecipes(links: List<ShoppingListRecipeEntity>)

    @Query("DELETE FROM shopping_list_recipes WHERE listId = :listId")
    suspend fun deleteListRecipes(listId: Long)
}
