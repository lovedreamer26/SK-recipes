package com.sk.app.data.repo

import androidx.room.withTransaction
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.dao.ReceiptSummary
import com.sk.app.data.db.entity.ReceiptEntity
import com.sk.app.data.db.entity.ReceiptItemEntity
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal

/**
 * Хранение чеков: фотография, магазин, позиции и цены.
 *
 * Чек — это история покупки. Позиции чека ссылаются на продукты,
 * поэтому по чеку видно, какая цена куда записана.
 */
class ReceiptRepository(private val db: SkDatabase) {

    private val dao = db.receiptDao()

    fun observeReceipts(): Flow<List<ReceiptSummary>> = dao.observeReceipts()

    fun observeReceipt(id: Long): Flow<ReceiptSummary?> = dao.observeReceipt(id)

    fun observeItems(receiptId: Long): Flow<List<ReceiptItemEntity>> = dao.observeItems(receiptId)

    suspend fun getReceipt(id: Long): ReceiptEntity? = dao.getReceipt(id)

    suspend fun itemsOf(receiptId: Long): List<ReceiptItemEntity> = dao.itemsOf(receiptId)

    suspend fun countReceipts(): Int = dao.countReceipts()

    /** Новый чек с фотографией. */
    suspend fun createReceipt(
        photoPath: String?,
        store: String = "",
        purchasedAt: Long? = null,
        total: BigDecimal? = null,
        currency: String = "RUB",
        note: String = ""
    ): Long = dao.insertReceipt(
        ReceiptEntity(
            photoPath = photoPath,
            store = store.trim(),
            purchasedAt = purchasedAt,
            total = total,
            currency = currency,
            note = note.trim(),
            isRecognized = false,
            createdAt = System.currentTimeMillis()
        )
    )

    suspend fun updateReceipt(receipt: ReceiptEntity) = dao.updateReceipt(receipt)

    /** Удаление чека вместе с позициями. Фотографию удаляет вызывающий код. */
    suspend fun deleteReceipt(id: Long) = dao.deleteReceipt(id)

    /** Замена позиций чека: повторный разбор переписывает состав. */
    suspend fun replaceItems(receiptId: Long, items: List<ReceiptItemEntity>) = db.withTransaction {
        dao.deleteItems(receiptId)
        if (items.isNotEmpty()) dao.insertItems(items)
    }

    /** Пометка чека о распознанном. */
    suspend fun markRecognized(id: Long, store: String?, purchasedAt: Long?, total: BigDecimal?) {
        val receipt = dao.getReceipt(id) ?: return
        dao.updateReceipt(
            receipt.copy(
                store = store?.trim()?.takeIf { it.isNotEmpty() } ?: receipt.store,
                purchasedAt = purchasedAt ?: receipt.purchasedAt,
                total = total ?: receipt.total,
                isRecognized = true
            )
        )
    }
}
