package com.sk.app.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.math.BigDecimal

/**
 * Каталог покупок.
 *
 * Построен по образцу каталогов рецептов: свой заголовок, иконка, цвет и
 * порядок. Системный каталог помечен флагом и не удаляется.
 */
@Entity(
    tableName = "purchase_catalogs",
    indices = [Index("position")]
)
data class PurchaseCatalogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val iconKey: String = "shopping_bag",
    val colorArgb: Long = 0,
    val position: Int = 0,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = 0
)

/**
 * Карточка товара.
 *
 * Данные магазина (название, цены, фото, характеристики) и личные поля
 * пользователя (каталог, статус, приоритет, комментарий) лежат рядом, но в
 * разных колонках: обновление карточки из магазина не затирает личные поля.
 *
 * Типы цен хранятся раздельно: обычная, со скидкой и по карте маркетплейса.
 */
@Entity(
    tableName = "purchase_items",
    indices = [
        Index("catalogId"),
        Index("status"),
        Index("priority"),
        Index("shopName"),
        Index("addedAt"),
        Index("normalizedUrl")
    ]
)
data class PurchaseItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    // --- данные магазина ---
    val title: String,
    val shopName: String = "",
    val marketplace: String = "ozon",
    val url: String = "",
    val normalizedUrl: String = "",
    val sku: String? = null,
    val priceAmount: BigDecimal? = null,
    val priceCurrency: String = "RUB",
    val discountAmount: BigDecimal? = null,
    val discountCurrency: String = "RUB",
    val cardAmount: BigDecimal? = null,
    val cardCurrency: String = "RUB",
    val mainPhotoPath: String? = null,
    val extraPhotoPaths: List<String> = emptyList(),
    val description: String = "",
    val characteristics: Map<String, String> = emptyMap(),
    val category: String? = null,
    val manufacturer: String? = null,
    val sellerName: String? = null,
    val rating: Double? = null,
    val reviewCount: Int? = null,
    // --- площадко-специфичные поля (ТЗ п. 3 и п. 4) ---
    val warranty: String? = null,
    val model: String? = null,
    val listingStatus: String? = null,
    val priceRegion: String? = null,
    val condition: String? = null,
    val city: String? = null,
    val sellerType: String? = null,
    val publishedAt: Long? = null,
    val delivery: String? = null,
    val importedAt: Long = 0,
    val lastFetchedAt: Long = 0,
    // --- личные поля ---
    val catalogId: Long? = null,
    val status: String = "planning",
    val priority: String = "medium",
    val plannedDate: Long? = null,
    val plannedBudget: BigDecimal? = null,
    val desiredPrice: BigDecimal? = null,
    val quantity: Int = 1,
    val comment: String = "",
    val addedAt: Long = 0,
    val isFavorite: Boolean = false,
    // --- рекомендация ChatGPT ---
    val pros: List<String> = emptyList(),
    val cons: List<String> = emptyList(),
    val recommendationReason: String = "",
    val source: String = "manual"
)

/** Запись истории цен: появляется при импорте и при ручном обновлении. */
@Entity(
    tableName = "purchase_price_records",
    indices = [Index("itemId"), Index("recordedAt")]
)
data class PurchasePriceRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long,
    val amount: BigDecimal? = null,
    val currency: String = "RUB",
    val recordedAt: Long = 0,
    val kind: String = "normal"
)

/** Запись истории покупок. */
@Entity(
    tableName = "purchase_history",
    indices = [Index("purchasedAt"), Index("itemId")]
)
data class PurchaseHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long? = null,
    val title: String,
    val shopName: String = "",
    val actualAmount: BigDecimal? = null,
    val currency: String = "RUB",
    val quantity: Int = 1,
    val purchasedAt: Long = 0,
    val comment: String = ""
)

/** Цель покупки: несколько альтернатив под одну задачу. */
@Entity(
    tableName = "purchase_goals",
    indices = [Index("createdAt")]
)
data class PurchaseGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val budget: BigDecimal? = null,
    val currency: String = "RUB",
    val note: String = "",
    val createdAt: Long = 0,
    val closedAt: Long? = null,
    val winnerItemId: Long? = null
)

/** Сравнение альтернативных товаров. */
@Entity(
    tableName = "purchase_comparisons",
    indices = [Index("goalId"), Index("createdAt")]
)
data class PurchaseComparisonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val goalId: Long? = null,
    val winnerItemId: Long? = null,
    val createdAt: Long = 0
)

/** Товар в сравнении. */
@Entity(
    tableName = "purchase_comparison_items",
    indices = [Index("comparisonId"), Index("itemId")]
)
data class PurchaseComparisonItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val comparisonId: Long,
    val itemId: Long,
    val pros: List<String> = emptyList(),
    val cons: List<String> = emptyList()
)
