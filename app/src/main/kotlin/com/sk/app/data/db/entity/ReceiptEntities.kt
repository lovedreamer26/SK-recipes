package com.sk.app.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.math.BigDecimal

// ------------------------------------------------------------------- чеки

/**
 * Чек из магазина: фотография, магазин, дата покупки и итоговая сумма.
 *
 * Позиции чека хранятся отдельно — так они переживают правку продукта
 * и остаются историей покупки.
 */
@Entity(
    tableName = "receipts",
    indices = [Index("createdAt"), Index("store")]
)
data class ReceiptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Фотография чека внутри приватного каталога приложения. */
    val photoPath: String? = null,
    /** Магазин, в котором совершена покупка. */
    val store: String = "",
    /** Дата покупки (epoch millis); null — дата не распознана. */
    val purchasedAt: Long? = null,
    /** Итоговая сумма чека. */
    val total: BigDecimal? = null,
    val currency: String = "RUB",
    /** Что было в чеке — заметка пользователя. */
    val note: String = "",
    /** Распознан ли чек: после импорта позиций. */
    val isRecognized: Boolean = false,
    val createdAt: Long = 0
)

/**
 * Позиция чека.
 *
 * Ссылка на продукт хранится, чтобы было видно, куда ушла цена:
 * продукт мог быть найден в базе или создан заново.
 */
@Entity(
    tableName = "receipt_items",
    foreignKeys = [
        ForeignKey(
            entity = ReceiptEntity::class,
            parentColumns = ["id"],
            childColumns = ["receiptId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("receiptId"), Index("productId"), Index("name")]
)
data class ReceiptItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val receiptId: Long,
    /** Продукт, которому записана цена. */
    val productId: Long? = null,
    /** Название позиции так, как оно прочитано в чеке. */
    val name: String,
    /** Сколько упаковок в позиции. */
    val quantity: BigDecimal = BigDecimal.ONE,
    /** Единица измерения товара. */
    val unit: String = "pcs",
    /** Сколько товара в одной упаковке. */
    val packQuantity: BigDecimal = BigDecimal.ONE,
    /** Единица измерения упаковки. */
    val packUnit: String = "pcs",
    /** Цена одной упаковки. */
    val price: BigDecimal = BigDecimal.ZERO,
    /** Позиция была создана как новый продукт. */
    val isNewProduct: Boolean = false,
    val sortOrder: Int = 0
) {
    /** Сумма позиции: цена упаковки × количество упаковок. */
    val lineTotal: BigDecimal
        get() = price.multiply(quantity)
}
