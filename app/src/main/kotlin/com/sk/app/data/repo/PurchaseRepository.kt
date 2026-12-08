package com.sk.app.data.repo

import com.sk.app.data.db.dao.PurchaseDao
import com.sk.app.data.db.entity.PurchaseCatalogEntity
import com.sk.app.data.db.entity.PurchaseComparisonEntity
import com.sk.app.data.db.entity.PurchaseComparisonItemEntity
import com.sk.app.data.db.entity.PurchaseGoalEntity
import com.sk.app.data.db.entity.PurchaseHistoryEntity
import com.sk.app.data.db.entity.PurchaseItemEntity
import com.sk.app.data.db.entity.PurchasePriceRecordEntity
import com.sk.app.data.import.DuplicateCandidate
import com.sk.app.data.import.DuplicateReason
import com.sk.app.data.import.ImportedProduct
import com.sk.app.domain.PurchaseCatalog
import com.sk.app.domain.PurchaseComparison
import com.sk.app.domain.PurchaseComparisonItem
import com.sk.app.domain.PurchaseGoal
import com.sk.app.domain.PurchaseHistoryRecord
import com.sk.app.domain.PurchaseItem
import com.sk.app.domain.PurchasePrice
import com.sk.app.domain.PurchasePriceKind
import com.sk.app.domain.PurchasePriceRecord
import com.sk.app.domain.PurchasePriority
import com.sk.app.domain.PurchaseStatus
import com.sk.app.domain.PurchaseLink
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.math.BigDecimal

/**
 * Хранение раздела «Покупки».
 *
 * Это «Local Storage» движка импорта и одновременно источник данных для
 * экранов: поиск, фильтры и сортировка выполняются в памяти, как и в других
 * разделах приложения.
 */
class PurchaseRepository(
    private val dao: PurchaseDao
) {

    // -------------------------------------------------------------- каталоги

    fun observeCatalogs(): Flow<List<PurchaseCatalog>> =
        dao.observeCatalogs().map { list -> list.map { it.toDomain() } }

    suspend fun catalogs(): List<PurchaseCatalog> = dao.catalogs().map { it.toDomain() }

    suspend fun createCatalog(
        title: String,
        iconKey: String = "shopping_bag",
        colorArgb: Long = 0
    ): Long {
        val position = (dao.catalogs().maxOfOrNull { it.position } ?: 0) + 1
        return dao.insertCatalog(
            PurchaseCatalogEntity(
                title = title,
                iconKey = iconKey,
                colorArgb = colorArgb,
                position = position,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateCatalog(catalog: PurchaseCatalog) {
        dao.updateCatalog(
            PurchaseCatalogEntity(
                id = catalog.id,
                title = catalog.title,
                iconKey = catalog.iconKey,
                colorArgb = catalog.colorArgb,
                position = catalog.position,
                isBuiltIn = catalog.isBuiltIn,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun renameCatalog(catalog: PurchaseCatalog, title: String) {
        updateCatalog(catalog.copy(title = title))
    }

    suspend fun deleteCatalog(catalogId: Long, moveItemsToUnassigned: Boolean) {
        if (moveItemsToUnassigned) {
            dao.items().filter { it.catalogId == catalogId }.forEach { dao.moveItem(it.id, null) }
        }
        dao.catalogs().firstOrNull { it.id == catalogId }?.let { dao.deleteCatalog(it) }
    }

    suspend fun moveCatalog(id: Long, newPosition: Int) {
        dao.setCatalogPosition(id, newPosition)
    }

    // ---------------------------------------------------------------- товары

    fun observeItems(): Flow<List<PurchaseItem>> =
        dao.observeItems().map { list -> list.map { it.toDomain() } }

    fun observeItem(id: Long): Flow<PurchaseItem?> =
        dao.observeItem(id).map { it?.toDomain() }

    suspend fun item(id: Long): PurchaseItem? = dao.item(id)?.toDomain()

    suspend fun items(): List<PurchaseItem> = dao.items().map { it.toDomain() }

    suspend fun itemsByIds(ids: List<Long>): List<PurchaseItem> =
        dao.itemsByIds(ids).map { it.toDomain() }

    suspend fun createItem(
        title: String,
        shopName: String = "",
        url: String = "",
        price: BigDecimal? = null,
        currency: String = "RUB",
        catalogId: Long? = null,
        comment: String = ""
    ): Long {
        val now = System.currentTimeMillis()
        val entity = PurchaseItemEntity(
            title = title,
            shopName = shopName,
            url = url,
            normalizedUrl = PurchaseLink.normalize(url),
            priceAmount = price,
            priceCurrency = currency,
            catalogId = catalogId,
            comment = comment,
            addedAt = now,
            importedAt = now,
            lastFetchedAt = now,
            source = PurchaseItem.SOURCE_MANUAL
        )
        val id = dao.insertItem(entity)
        if (price != null) {
            recordPrice(id, price, currency, PurchasePriceKind.NORMAL, now)
        }
        return id
    }

    /**
     * Сохраняет карточку, полученную из магазина.
     *
     * Личные поля (каталог, статус, приоритет, комментарий, характеристики
     * пользователя) не затрагиваются — их задаёт человек.
     */
    suspend fun saveImported(
        product: ImportedProduct,
        catalogId: Long? = null,
        keepPersonalFieldsFrom: Long? = null
    ): Long {
        val now = System.currentTimeMillis()
        val existing = keepPersonalFieldsFrom?.let { dao.item(it) }
        val entity = PurchaseItemEntity(
            id = existing?.id ?: 0,
            title = product.title,
            shopName = product.shopName,
            marketplace = product.marketplace,
            url = product.finalUrl.ifBlank { product.url },
            normalizedUrl = PurchaseLink.normalize(product.finalUrl.ifBlank { product.url }),
            sku = product.sku,
            priceAmount = product.price.amount,
            priceCurrency = product.price.currency,
            discountAmount = product.discountPrice.amount,
            discountCurrency = product.discountPrice.currency,
            cardAmount = product.cardPrice.amount,
            cardCurrency = product.cardPrice.currency,
            mainPhotoPath = existing?.mainPhotoPath,
            extraPhotoPaths = existing?.extraPhotoPaths ?: emptyList(),
            description = product.description,
            characteristics = product.characteristics,
            category = product.category,
            manufacturer = product.manufacturer,
            sellerName = product.sellerName,
            rating = product.rating,
            reviewCount = product.reviewCount,
            warranty = product.warranty,
            model = product.model,
            listingStatus = product.listingStatus,
            priceRegion = product.priceRegion,
            condition = product.condition,
            city = product.city,
            sellerType = product.sellerType,
            publishedAt = product.publishedAt,
            delivery = product.delivery,
            importedAt = existing?.importedAt ?: now,
            lastFetchedAt = now,
            catalogId = existing?.catalogId ?: catalogId,
            status = existing?.status ?: PurchaseStatus.PLANNING.code,
            priority = existing?.priority ?: PurchasePriority.MEDIUM.code,
            plannedDate = existing?.plannedDate,
            plannedBudget = existing?.plannedBudget,
            desiredPrice = existing?.desiredPrice,
            quantity = existing?.quantity ?: 1,
            comment = existing?.comment.orEmpty(),
            addedAt = existing?.addedAt ?: now,
            isFavorite = existing?.isFavorite ?: false,
            pros = existing?.pros ?: emptyList(),
            cons = existing?.cons ?: emptyList(),
            recommendationReason = existing?.recommendationReason.orEmpty(),
            source = PurchaseItem.SOURCE_IMPORT
        )
        val id = dao.insertItem(entity)
        product.price.amount?.let {
            recordPrice(id, it, product.price.currency, PurchasePriceKind.NORMAL, now)
        }
        return id
    }

    suspend fun updateItem(item: PurchaseItem) {
        dao.updateItem(item.toEntity())
    }

    suspend fun deleteItem(item: PurchaseItem) {
        dao.deleteItem(item.toEntity())
    }

    suspend fun moveItem(itemId: Long, catalogId: Long?) {
        dao.moveItem(itemId, catalogId)
    }

    suspend fun setStatus(itemId: Long, status: PurchaseStatus) {
        dao.item(itemId)?.let { dao.updateItem(it.copy(status = status.code)) }
    }

    suspend fun setPriority(itemId: Long, priority: PurchasePriority) {
        dao.item(itemId)?.let { dao.updateItem(it.copy(priority = priority.code)) }
    }

    /**
     * Заменяет данные магазина, сохраняя личные поля карточки.
     *
     * Если площадка больше не отдаёт какое-то поле (например, объявление
     * удалили), прежнее значение сохраняется: карточка остаётся полной, а
     * статус объявления показывает, что данные больше не подтверждены.
     */
    suspend fun applyRefreshedData(itemId: Long, product: ImportedProduct) {
        val existing = dao.item(itemId) ?: return
        val now = System.currentTimeMillis()
        dao.updateItem(
            existing.copy(
                title = product.title.ifBlank { existing.title },
                shopName = product.shopName.ifBlank { existing.shopName },
                priceAmount = product.price.amount ?: existing.priceAmount,
                priceCurrency = product.price.currency,
                discountAmount = product.discountPrice.amount ?: existing.discountAmount,
                cardAmount = product.cardPrice.amount ?: existing.cardAmount,
                description = product.description.ifBlank { existing.description },
                characteristics = product.characteristics.ifEmpty { existing.characteristics },
                manufacturer = product.manufacturer ?: existing.manufacturer,
                sellerName = product.sellerName ?: existing.sellerName,
                rating = product.rating ?: existing.rating,
                reviewCount = product.reviewCount ?: existing.reviewCount,
                warranty = product.warranty ?: existing.warranty,
                model = product.model ?: existing.model,
                listingStatus = product.listingStatus ?: existing.listingStatus,
                priceRegion = product.priceRegion ?: existing.priceRegion,
                condition = product.condition ?: existing.condition,
                city = product.city ?: existing.city,
                sellerType = product.sellerType ?: existing.sellerType,
                publishedAt = product.publishedAt ?: existing.publishedAt,
                delivery = product.delivery ?: existing.delivery,
                lastFetchedAt = now
            )
        )
        product.price.amount?.let {
            recordPrice(itemId, it, product.price.currency, PurchasePriceKind.NORMAL, now)
        }
    }

    /** Карточки, среди которых ищется дубликат. */
    suspend fun duplicateCandidates(): List<DuplicateCandidate> = dao.items().map { entity ->
        DuplicateCandidate(
            itemId = entity.id,
            title = when {
                entity.normalizedUrl.isNotBlank() -> entity.normalizedUrl
                !entity.sku.isNullOrBlank() -> entity.sku
                else -> titleKey(entity.title)
            },
            reason = when {
                entity.normalizedUrl.isNotBlank() -> DuplicateReason.NORMALIZED_URL
                !entity.sku.isNullOrBlank() -> DuplicateReason.SHOP_AND_SKU
                else -> DuplicateReason.TITLE
            },
            price = PurchasePrice(entity.priceAmount, entity.priceCurrency, PurchasePriceKind.NORMAL)
        )
    }

    // -------------------------------------------------------- история цен

    suspend fun recordPrice(
        itemId: Long,
        amount: BigDecimal,
        currency: String,
        kind: PurchasePriceKind,
        recordedAt: Long = System.currentTimeMillis()
    ) {
        dao.insertPriceRecord(
            PurchasePriceRecordEntity(
                itemId = itemId,
                amount = amount,
                currency = currency,
                recordedAt = recordedAt,
                kind = kind.code
            )
        )
    }

    fun observePriceRecords(itemId: Long): Flow<List<PurchasePriceRecord>> =
        dao.observePriceRecords(itemId).map { list -> list.map { it.toDomain() } }

    suspend fun priceRecords(itemId: Long): List<PurchasePriceRecord> =
        dao.priceRecords(itemId).map { it.toDomain() }

    /** Все записи истории цен — для экрана истории. */
    suspend fun allPriceRecords(): List<PurchasePriceRecord> =
        dao.allPriceRecords().map { it.toDomain() }

    // ------------------------------------------------------- история покупок

    fun observeHistory(): Flow<List<PurchaseHistoryRecord>> =
        dao.observeHistory().map { list -> list.map { it.toDomain() } }

    suspend fun addHistory(entry: PurchaseHistoryRecord): Long =
        dao.insertHistory(
            PurchaseHistoryEntity(
                itemId = entry.itemId,
                title = entry.title,
                shopName = entry.shopName,
                actualAmount = entry.actualPrice,
                currency = entry.currency,
                quantity = entry.quantity,
                purchasedAt = entry.purchasedAt,
                comment = entry.comment
            )
        )

    suspend fun deleteHistory(id: Long) = dao.deleteHistory(id)

    // --------------------------------------------------------------- цели

    fun observeGoals(): Flow<List<PurchaseGoal>> =
        dao.observeGoals().map { list -> list.map { it.toDomain() } }

    suspend fun goals(): List<PurchaseGoal> = dao.goals().map { it.toDomain() }

    suspend fun createGoal(title: String, budget: BigDecimal?, currency: String, note: String = ""): Long =
        dao.insertGoal(
            PurchaseGoalEntity(
                title = title,
                budget = budget,
                currency = currency,
                note = note,
                createdAt = System.currentTimeMillis()
            )
        )

    suspend fun updateGoal(goal: PurchaseGoal) {
        dao.updateGoal(
            PurchaseGoalEntity(
                id = goal.id,
                title = goal.title,
                budget = goal.budget,
                currency = goal.currency,
                note = goal.note,
                createdAt = goal.createdAt,
                closedAt = goal.closedAt,
                winnerItemId = goal.winnerItemId
            )
        )
    }

    suspend fun deleteGoal(goal: PurchaseGoal) = dao.deleteGoal(goal.toEntity())

    suspend fun setGoalWinner(goalId: Long, itemId: Long?) {
        dao.goal(goalId)?.let {
            dao.updateGoal(it.copy(winnerItemId = itemId, closedAt = if (itemId == null) it.closedAt else System.currentTimeMillis()))
        }
    }

    // --------------------------------------------------------- сравнения

    fun observeComparisons(): Flow<List<PurchaseComparison>> =
        dao.observeComparisons().map { list ->
            val links = dao.comparisonItems()
            list.map { it.toDomain(links) }
        }

    suspend fun comparisons(): List<PurchaseComparison> {
        val links = dao.comparisonItems()
        return dao.comparisons().map { it.toDomain(links) }
    }

    suspend fun createComparison(title: String, goalId: Long? = null, itemIds: List<Long> = emptyList()): Long {
        val now = System.currentTimeMillis()
        val id = dao.insertComparison(
            PurchaseComparisonEntity(title = title, goalId = goalId, createdAt = now)
        )
        itemIds.forEach { itemId ->
            dao.insertComparisonItem(PurchaseComparisonItemEntity(comparisonId = id, itemId = itemId))
        }
        return id
    }

    fun observeComparisonItems(comparisonId: Long): Flow<List<PurchaseComparisonItem>> =
        dao.observeComparisonItems(comparisonId).map { list -> list.map { it.toDomain() } }

    suspend fun addItemToComparison(comparisonId: Long, itemId: Long) {
        dao.insertComparisonItem(PurchaseComparisonItemEntity(comparisonId = comparisonId, itemId = itemId))
    }

    suspend fun removeItemFromComparison(comparisonId: Long, itemId: Long) {
        dao.comparisonItems()
            .filter { it.comparisonId == comparisonId && it.itemId == itemId }
            .forEach { dao.deleteComparisonItem(it.id) }
    }

    suspend fun setComparisonWinner(comparisonId: Long, itemId: Long?) {
        dao.comparison(comparisonId)?.let { dao.updateComparison(it.copy(winnerItemId = itemId)) }
    }

    suspend fun deleteComparison(comparison: PurchaseComparison) {
        dao.clearComparisonItems(comparison.id)
        dao.deleteComparison(comparison.toEntity())
    }

    // ------------------------------------------------------------ сводка

    /** Сводка для главного экрана раздела. */
    suspend fun summary(): com.sk.app.domain.PurchaseSummary =
        com.sk.app.domain.purchaseSummary(dao.items().map { it.toDomain() }, dao.goals().map { it.toDomain() })
}

// ------------------------------------------------------------------ маппинг

/** Приведение названия к сравнимому виду — совпадает с DuplicateDetector. */
private fun titleKey(title: String): String = title
    .lowercase()
    .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
    .trim()
    .take(80)

private fun PurchaseCatalogEntity.toDomain() = PurchaseCatalog(
    id = id,
    title = title,
    iconKey = iconKey,
    colorArgb = colorArgb,
    position = position,
    isBuiltIn = isBuiltIn
)

private fun PurchaseItemEntity.toDomain() = PurchaseItem(
    id = id,
    title = title,
    shopName = shopName,
    marketplace = marketplace,
    url = url,
    normalizedUrl = normalizedUrl,
    sku = sku,
    price = PurchasePrice(priceAmount, priceCurrency, PurchasePriceKind.NORMAL),
    discountPrice = PurchasePrice(discountAmount, discountCurrency, PurchasePriceKind.DISCOUNT),
    cardPrice = PurchasePrice(cardAmount, cardCurrency, PurchasePriceKind.CARD),
    mainPhotoPath = mainPhotoPath,
    extraPhotoPaths = extraPhotoPaths,
    description = description,
    characteristics = characteristics,
    category = category,
    manufacturer = manufacturer,
    sellerName = sellerName,
    rating = rating,
    reviewCount = reviewCount,
    warranty = warranty,
    model = model,
    listingStatus = listingStatus,
    priceRegion = priceRegion,
    condition = condition,
    city = city,
    sellerType = sellerType,
    publishedAt = publishedAt,
    delivery = delivery,
    importedAt = importedAt,
    lastFetchedAt = lastFetchedAt,
    catalogId = catalogId,
    status = PurchaseStatus.fromCode(status),
    priority = PurchasePriority.fromCode(priority),
    plannedDate = plannedDate,
    plannedBudget = plannedBudget,
    desiredPrice = desiredPrice,
    quantity = quantity,
    comment = comment,
    addedAt = addedAt,
    isFavorite = isFavorite,
    pros = pros,
    cons = cons,
    recommendationReason = recommendationReason,
    source = source
)

private fun PurchaseItem.toEntity() = PurchaseItemEntity(
    id = id,
    title = title,
    shopName = shopName,
    marketplace = marketplace,
    url = url,
    normalizedUrl = normalizedUrl,
    sku = sku,
    priceAmount = price.amount,
    priceCurrency = price.currency,
    discountAmount = discountPrice.amount,
    discountCurrency = discountPrice.currency,
    cardAmount = cardPrice.amount,
    cardCurrency = cardPrice.currency,
    mainPhotoPath = mainPhotoPath,
    extraPhotoPaths = extraPhotoPaths,
    description = description,
    characteristics = characteristics,
    category = category,
    manufacturer = manufacturer,
    sellerName = sellerName,
    rating = rating,
    reviewCount = reviewCount,
    warranty = warranty,
    model = model,
    listingStatus = listingStatus,
    priceRegion = priceRegion,
    condition = condition,
    city = city,
    sellerType = sellerType,
    publishedAt = publishedAt,
    delivery = delivery,
    importedAt = importedAt,
    lastFetchedAt = lastFetchedAt,
    catalogId = catalogId,
    status = status.code,
    priority = priority.code,
    plannedDate = plannedDate,
    plannedBudget = plannedBudget,
    desiredPrice = desiredPrice,
    quantity = quantity,
    comment = comment,
    addedAt = addedAt,
    isFavorite = isFavorite,
    pros = pros,
    cons = cons,
    recommendationReason = recommendationReason,
    source = source
)

private fun PurchasePriceRecordEntity.toDomain() = PurchasePriceRecord(
    id = id,
    itemId = itemId,
    amount = amount,
    currency = currency,
    recordedAt = recordedAt,
    kind = PurchasePriceKind.entries.firstOrNull { it.code == kind } ?: PurchasePriceKind.NORMAL
)

private fun PurchaseHistoryEntity.toDomain() = PurchaseHistoryRecord(
    id = id,
    itemId = itemId,
    title = title,
    shopName = shopName,
    actualPrice = actualAmount,
    currency = currency,
    quantity = quantity,
    purchasedAt = purchasedAt,
    comment = comment
)

private fun PurchaseGoalEntity.toDomain() = PurchaseGoal(
    id = id,
    title = title,
    budget = budget,
    currency = currency,
    note = note,
    createdAt = createdAt,
    closedAt = closedAt,
    winnerItemId = winnerItemId
)

private fun PurchaseGoal.toEntity() = PurchaseGoalEntity(
    id = id,
    title = title,
    budget = budget,
    currency = currency,
    note = note,
    createdAt = createdAt,
    closedAt = closedAt,
    winnerItemId = winnerItemId
)

private fun PurchaseComparisonEntity.toDomain(links: List<PurchaseComparisonItemEntity>) = PurchaseComparison(
    id = id,
    title = title,
    goalId = goalId,
    itemIds = links.filter { it.comparisonId == id }.map { it.itemId },
    winnerItemId = winnerItemId,
    createdAt = createdAt
)

private fun PurchaseComparison.toEntity() = PurchaseComparisonEntity(
    id = id,
    title = title,
    goalId = goalId,
    winnerItemId = winnerItemId,
    createdAt = createdAt
)

private fun PurchaseComparisonItemEntity.toDomain() = PurchaseComparisonItem(
    id = id,
    itemId = itemId,
    pros = pros,
    cons = cons
)
