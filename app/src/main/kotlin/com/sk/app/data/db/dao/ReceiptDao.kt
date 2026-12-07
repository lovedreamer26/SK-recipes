package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sk.app.data.db.entity.ReceiptEntity
import com.sk.app.data.db.entity.ReceiptItemEntity
import kotlinx.coroutines.flow.Flow

/** Чек вместе с числом позиций — для списка раздела «Чеки». */
data class ReceiptSummary(
    val id: Long,
    val photoPath: String?,
    val store: String,
    val purchasedAt: Long?,
    val total: java.math.BigDecimal?,
    val currency: String,
    val note: String,
    val isRecognized: Boolean,
    val createdAt: Long,
    /** Сколько позиций в чеке. */
    val itemCount: Int
)

@Dao
interface ReceiptDao {

    @Query(
        "SELECT r.id AS id, r.photoPath AS photoPath, r.store AS store, " +
            "r.purchasedAt AS purchasedAt, r.total AS total, r.currency AS currency, " +
            "r.note AS note, r.isRecognized AS isRecognized, r.createdAt AS createdAt, " +
            "(SELECT COUNT(*) FROM receipt_items i WHERE i.receiptId = r.id) AS itemCount " +
            "FROM receipts r ORDER BY r.createdAt DESC"
    )
    fun observeReceipts(): Flow<List<ReceiptSummary>>

    @Query(
        "SELECT r.id AS id, r.photoPath AS photoPath, r.store AS store, " +
            "r.purchasedAt AS purchasedAt, r.total AS total, r.currency AS currency, " +
            "r.note AS note, r.isRecognized AS isRecognized, r.createdAt AS createdAt, " +
            "(SELECT COUNT(*) FROM receipt_items i WHERE i.receiptId = r.id) AS itemCount " +
            "FROM receipts r WHERE r.id = :id"
    )
    fun observeReceipt(id: Long): Flow<ReceiptSummary?>

    @Query("SELECT * FROM receipts WHERE id = :id")
    suspend fun getReceipt(id: Long): ReceiptEntity?

    @Query("SELECT * FROM receipts ORDER BY createdAt DESC")
    suspend fun allReceipts(): List<ReceiptEntity>

    @Query("SELECT COUNT(*) FROM receipts")
    suspend fun countReceipts(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReceipt(receipt: ReceiptEntity): Long

    @Update
    suspend fun updateReceipt(receipt: ReceiptEntity)

    @Query("DELETE FROM receipts WHERE id = :id")
    suspend fun deleteReceipt(id: Long)

    @Query("DELETE FROM receipts")
    suspend fun clearAll()

    // -------------------------------------------------------------- позиции

    @Query("SELECT * FROM receipt_items WHERE receiptId = :receiptId ORDER BY sortOrder ASC, id ASC")
    fun observeItems(receiptId: Long): Flow<List<ReceiptItemEntity>>

    @Query("SELECT * FROM receipt_items WHERE receiptId = :receiptId ORDER BY sortOrder ASC, id ASC")
    suspend fun itemsOf(receiptId: Long): List<ReceiptItemEntity>

    @Query("SELECT * FROM receipt_items WHERE receiptId = :receiptId")
    suspend fun itemsWithoutProduct(receiptId: Long): List<ReceiptItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<ReceiptItemEntity>)

    @Query("DELETE FROM receipt_items WHERE receiptId = :receiptId")
    suspend fun deleteItems(receiptId: Long)
}
