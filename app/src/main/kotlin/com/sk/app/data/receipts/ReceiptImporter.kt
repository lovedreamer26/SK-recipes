package com.sk.app.data.receipts

import com.sk.app.data.db.entity.ProductEntity
import com.sk.app.data.repo.ProductInput
import com.sk.app.data.repo.ProductRepository
import com.sk.app.domain.ReceiptJson
import com.sk.app.domain.Units
import com.sk.app.domain.UnitFamily
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Что произойдёт с каждой позицией чека.
 *
 * Планирование идёт без записи в базу: пользователь сначала видит,
 * какие продукты будут созданы и где обновятся цены, и только потом
 * подтверждает импорт.
 */
sealed interface PlanEntry {

    /** Позиция чека. */
    val item: ReceiptJson.Item

    /** Название позиции так, как оно будет в приложении. */
    val productName: String

    /** Продукт уже был в базе — цена обновляется у него. */
    data class Existing(
        override val item: ReceiptJson.Item,
        val productId: Long,
        override val productName: String,
        /** Новая цена упаковки с учётом упаковки продукта. */
        val newPrice: BigDecimal,
        /** Цена отличается от прежней. */
        val priceChanged: Boolean,
        /** Название из чека будет сохранено как синоним продукта. */
        val aliasAdded: Boolean
    ) : PlanEntry

    /** Продукта в базе нет — он будет создан. */
    data class New(
        override val item: ReceiptJson.Item,
        override val productName: String,
        val categoryName: String? = null,
        val store: String? = null
    ) : PlanEntry
}

/** Разбор чека и намеченных действий. */
data class ReceiptPlan(
    val receipt: ReceiptJson.Receipt,
    val entries: List<PlanEntry>
) {
    /** Сколько продуктов уже было в базе. */
    val existingCount: Int get() = entries.count { it is PlanEntry.Existing }

    /** Сколько продуктов будет создано. */
    val newCount: Int get() = entries.count { it is PlanEntry.New }

    /** Сумма чека по позициям. */
    val total: BigDecimal
        get() = entries.fold(BigDecimal.ZERO) { acc, entry -> acc.add(entry.item.lineTotal) }
}

/**
 * Разбор распознанного чека на действия над каталогом продуктов.
 *
 * Позиция чека становится продуктом: если такой продукт уже есть,
 * обновляется его цена, иначе продукт создаётся. Цена всегда приводится
 * к упаковке продукта — цена за килограмм не должна встать на продукт
 * «упаковка 900 мл».
 */
class ReceiptPlanner(private val products: ProductRepository) {

    /** Строит план: ничего не записывает в базу. */
    suspend fun plan(receipt: ReceiptJson.Receipt): ReceiptPlan {
        val candidates = products.loadCandidates()
        val entries = receipt.items.map { item -> planItem(item, candidates, receipt.store) }
        return ReceiptPlan(receipt = receipt, entries = entries)
    }

    private suspend fun planItem(
        item: ReceiptJson.Item,
        candidates: List<com.sk.app.domain.ProductCandidate>,
        store: String
    ): PlanEntry {
        val existing = findProduct(item, candidates)
        if (existing != null) {
            val detail = products.getProduct(existing.id)?.product
            val price = detail?.let { priceForProduct(item, it) } ?: item.price
            // Название из чека сохраняется синонимом, только если оно действительно
            // другое и такого синонима ещё нет: иначе в базе появятся дубли.
            val aliasNeeded = detail != null &&
                com.sk.app.domain.ProductMatcher.normalize(detail.name) !=
                com.sk.app.domain.ProductMatcher.normalize(item.name) &&
                existing.aliases.none {
                    com.sk.app.domain.ProductMatcher.normalize(it) ==
                        com.sk.app.domain.ProductMatcher.normalize(item.name)
                }
            return PlanEntry.Existing(
                item = item,
                productId = existing.id,
                productName = detail?.name ?: existing.name,
                newPrice = price,
                priceChanged = detail?.packPrice?.compareTo(price) != 0,
                aliasAdded = aliasNeeded
            )
        }
        return PlanEntry.New(
            item = item,
            productName = item.name,
            categoryName = item.category.takeIf { it.isNotBlank() },
            store = store.takeIf { it.isNotBlank() }
        )
    }

    /**
     * Продукт, которому принадлежит позиция чека.
     *
     * Сначала точное совпадение по названию или синониму, затем — совпадение
     * по границе слова: чек называет товар подробнее, чем запись в базе
     * («Молоко 3,2% 900 мл» против «Молоко»). Совпадение только по границе
     * слова: «Сырок» не должен попасть в «Сыр».
     *
     * Неоднозначное совпадение не подходит: цена из чека не должна встать
     * на чужой продукт.
     */
    private fun findProduct(
        item: ReceiptJson.Item,
        candidates: List<com.sk.app.domain.ProductCandidate>
    ): com.sk.app.domain.ProductCandidate? {
        if (candidates.isEmpty()) return null
        val needle = com.sk.app.domain.ProductMatcher.normalize(item.name)
        if (needle.isBlank()) return null

        val exact = candidates.filter { candidate ->
            com.sk.app.domain.ProductMatcher.normalize(candidate.name) == needle ||
                candidate.aliases.any { com.sk.app.domain.ProductMatcher.normalize(it) == needle }
        }
        if (exact.size == 1) return exact.first()
        if (exact.size > 1) return null

        // Совпадение по границе слова. Из нескольких подходящих берётся
        // самый подробный: «Молоко 3,2%» подходит лучше, чем «Молоко».
        val prefixed = candidates.filter { candidate ->
            matchesByWordBoundary(candidate.name, needle) ||
                candidate.aliases.any { matchesByWordBoundary(it, needle) }
        }
        if (prefixed.isEmpty()) return null
        val best = prefixed.maxByOrNull {
            com.sk.app.domain.ProductMatcher.normalize(it.name).length
        } ?: return null
        val sameLength = prefixed.count {
            com.sk.app.domain.ProductMatcher.normalize(it.name).length ==
                com.sk.app.domain.ProductMatcher.normalize(best.name).length
        }
        // Одинаково подробные разные продукты — неоднозначность.
        return if (sameLength > 1) null else best
    }

    /**
     * Одно название начинается с другого — целым словом.
     *
     * Пустая строка не подходит никогда: иначе позиция без названия
     * совпала бы с любым продуктом.
     */
    private fun matchesByWordBoundary(productName: String, normalizedItem: String): Boolean {
        val product = com.sk.app.domain.ProductMatcher.normalize(productName)
        if (product.isBlank() || normalizedItem.isBlank()) return false
        return normalizedItem.startsWith("$product ") || product.startsWith("$normalizedItem ")
    }

    /**
     * Цена упаковки продукта, выведенная из цены чека.
     *
     * Цена в чеке относится к упаковке из чека. Если упаковка продукта
     * измеряется той же величиной (например, в граммах), цена пересчитывается
     * через цену за базовую единицу. Иначе берётся цена чека как есть.
     */
    private fun priceForProduct(item: ReceiptJson.Item, product: ProductEntity): BigDecimal {
        val receiptUnit = Units.byCode(item.packUnit) ?: return item.price
        val productUnit = Units.byCode(product.packUnit) ?: return item.price
        if (receiptUnit.family != productUnit.family) return item.price

        val receiptBase = Units.convert(
            item.packQuantity,
            item.packUnit,
            Units.baseUnitOf(receiptUnit.family)
        ) ?: return item.price
        if (receiptBase.signum() <= 0) return item.price

        val productBase = Units.convert(
            product.packQuantity,
            product.packUnit,
            Units.baseUnitOf(productUnit.family)
        ) ?: return item.price
        if (productBase.signum() <= 0) return item.price

        val pricePerBase = item.price.divide(receiptBase, 6, RoundingMode.HALF_UP)
        return pricePerBase.multiply(productBase).setScale(2, RoundingMode.HALF_UP)
    }
}

/**
 * Применение плана: создание продуктов и запись цен.
 */
class ReceiptImporter(private val products: ProductRepository) {

    /** Результат импорта чека. */
    data class Result(
        val productsCreated: Int = 0,
        val productsUpdated: Int = 0,
        val pricesChanged: Int = 0,
        val aliasesAdded: Int = 0,
        /** Куда встала каждая позиция чека. */
        val applied: List<Applied> = emptyList(),
        val error: String? = null
    ) {
        val isSuccess: Boolean get() = error == null
    }

    /** Позиция чека после импорта. */
    data class Applied(
        val item: ReceiptJson.Item,
        val productId: Long,
        val productName: String,
        val price: BigDecimal,
        val isNewProduct: Boolean
    )

    /** Записывает план в базу. */
    suspend fun apply(plan: ReceiptPlan): Result {
        var created = 0
        var updated = 0
        var pricesChanged = 0
        var aliasesAdded = 0
        val applied = mutableListOf<Applied>()

        for (entry in plan.entries) {
            when (entry) {
                is PlanEntry.Existing -> {
                    products.updatePrice(entry.productId, entry.newPrice, plan.receipt.currency)
                    updated++
                    if (entry.priceChanged) pricesChanged++
                    if (entry.aliasAdded) {
                        products.addAlias(entry.productId, entry.item.name)
                        aliasesAdded++
                    }
                    applied += Applied(
                        item = entry.item,
                        productId = entry.productId,
                        productName = entry.productName,
                        price = entry.newPrice,
                        isNewProduct = false
                    )
                }

                is PlanEntry.New -> {
                    val categoryId = entry.categoryName?.let { name ->
                        products.findCategoryByName(name) ?: products.insertCategory(name)
                    }
                    val productId = products.saveProduct(
                        ProductInput(
                            name = entry.productName,
                            categoryId = categoryId,
                            store = entry.store,
                            packQuantity = entry.item.packQuantity,
                            packUnit = entry.item.packUnit,
                            packPrice = entry.item.price,
                            currency = plan.receipt.currency
                        )
                    )
                    created++
                    applied += Applied(
                        item = entry.item,
                        productId = productId,
                        productName = entry.productName,
                        price = entry.item.price,
                        isNewProduct = true
                    )
                }
            }
        }

        return Result(
            productsCreated = created,
            productsUpdated = updated,
            pricesChanged = pricesChanged,
            aliasesAdded = aliasesAdded,
            applied = applied
        )
    }

    companion object {
        /** Единицы, которые нельзя привести к упаковке продукта. */
        fun unsupportedUnit(unit: String): Boolean = Units.byCode(unit) == null

        /** Семейство единицы — для проверки совместимости упаковок. */
        fun familyOf(unit: String): UnitFamily? = Units.byCode(unit)?.family
    }
}
