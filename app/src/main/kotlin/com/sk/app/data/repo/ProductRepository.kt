package com.sk.app.data.repo

import androidx.room.withTransaction
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.ProductAliasEntity
import com.sk.app.data.db.entity.ProductCategoryEntity
import com.sk.app.data.db.entity.ProductEntity
import com.sk.app.domain.MatchResult
import com.sk.app.domain.ProductCandidate
import com.sk.app.domain.ProductMatcher
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal

data class ProductInput(
    val id: Long? = null,
    val name: String,
    val categoryId: Long? = null,
    val manufacturer: String? = null,
    val store: String? = null,
    val packQuantity: BigDecimal,
    val packUnit: String,
    val packPrice: BigDecimal? = null,
    val currency: String = "RUB",
    val notes: String = "",
    val aliases: List<String> = emptyList()
)

class ProductRepository(private val db: SkDatabase) {

    private val dao = db.productDao()

    fun observeProducts() = dao.observeAll()

    fun observeProduct(id: Long) = dao.observeById(id)

    fun observeProductCategories(): Flow<List<ProductCategoryEntity>> = dao.observeProductCategories()

    fun observeUsageCount(productId: Long) = dao.observeUsageCount(productId)

    fun observeRecipesUsing(productId: Long) = dao.observeRecipesUsing(productId)

    fun observeUnitFactors() = dao.observeUnitFactors()

    suspend fun getProduct(id: Long) = dao.getById(id)

    /** Все продукты с синонимами — для подбора и передачи цен. */
    suspend fun allProducts() = dao.getAll()

    suspend fun count(): Int = dao.count()

    suspend fun saveProduct(input: ProductInput): Long = db.withTransaction {
        val id: Long
        if (input.id == null) {
            id = dao.insertProduct(
                ProductEntity(
                    name = input.name.trim(),
                    categoryId = input.categoryId,
                    manufacturer = input.manufacturer?.trim()?.takeIf { it.isNotEmpty() },
                    store = input.store?.trim()?.takeIf { it.isNotEmpty() },
                    packQuantity = input.packQuantity,
                    packUnit = input.packUnit,
                    packPrice = input.packPrice,
                    currency = input.currency,
                    priceUpdatedAt = input.packPrice?.let { System.currentTimeMillis() },
                    notes = input.notes.trim()
                )
            )
        } else {
            id = input.id
            // Фактический запас при правке карточки не меняется: его ведут
            // отдельно — переносом покупки и уточнением вручную.
            val stock = dao.getById(id)?.product
            dao.updateProduct(
                ProductEntity(
                    id = id,
                    name = input.name.trim(),
                    categoryId = input.categoryId,
                    manufacturer = input.manufacturer?.trim()?.takeIf { it.isNotEmpty() },
                    store = input.store?.trim()?.takeIf { it.isNotEmpty() },
                    packQuantity = input.packQuantity,
                    packUnit = input.packUnit,
                    packPrice = input.packPrice,
                    currency = input.currency,
                    priceUpdatedAt = input.packPrice?.let { System.currentTimeMillis() },
                    notes = input.notes.trim(),
                    stockQuantity = stock?.stockQuantity ?: BigDecimal.ZERO,
                    stockUnit = stock?.stockUnit ?: ""
                )
            )
        }

        val existing = dao.getById(id)?.aliases.orEmpty()
        dao.deleteAliases(id)
        val aliasEntities = (input.aliases.map { it.trim() }.filter { it.isNotEmpty() } + existing.map { it.alias })
            .distinctBy { ProductMatcher.normalize(it) }
            .filter { ProductMatcher.normalize(it) != ProductMatcher.normalize(input.name) }
            .map { ProductAliasEntity(productId = id, alias = it) }
        if (aliasEntities.isNotEmpty()) dao.insertAliases(aliasEntities)
        id
    }

    suspend fun deleteProduct(id: Long) = dao.deleteProductById(id)

    /** Изменение фактической цены: связанные рецепты пересчитываются автоматически. */
    suspend fun updatePrice(id: Long, price: BigDecimal?, currency: String) =
        dao.updatePrice(id, price, currency, System.currentTimeMillis())

    suspend fun updatePack(id: Long, quantity: BigDecimal, unit: String) =
        dao.updatePack(id, quantity, unit)

    /**
     * Фактический запас продукта.
     *
     * Уточняется вручную в разделе «Продукты»: например, купленную упаковку
     * риса пересчитывают в 900 г. История покупок при этом не меняется.
     */
    suspend fun updateStock(id: Long, quantity: BigDecimal, unit: String) =
        dao.updateStock(id, quantity, unit)

    /** Магазин заполняется, только если он ещё не указан. */
    suspend fun setStoreIfEmpty(id: Long, store: String) {
        dao.setStoreIfEmpty(id, store.trim())
    }

    suspend fun addAlias(productId: Long, alias: String) {
        val trimmed = alias.trim()
        if (trimmed.isEmpty()) return
        dao.insertAlias(ProductAliasEntity(productId = productId, alias = trimmed))
    }

    suspend fun deleteAlias(id: Long) = dao.deleteAliasById(id)

    // ------------------------------------------------------------ категории

    suspend fun insertCategory(name: String, isCustom: Boolean = true): Long {
        val trimmed = name.trim()
        // Категория с таким названием уже есть — возвращаем её: вставка
        // с заменой удалила бы прежнюю категорию вместе с её продуктами.
        findCategoryByName(trimmed)?.let { return it }
        return dao.insertProductCategory(ProductCategoryEntity(name = trimmed, isCustom = isCustom))
    }

    /** Категория по названию без учёта регистра — для чека и импорта. */
    suspend fun findCategoryByName(name: String): Long? {
        val needle = name.trim().lowercase()
        if (needle.isEmpty()) return null
        return dao.productCategories().firstOrNull { it.name.trim().lowercase() == needle }?.id
    }

    suspend fun updateCategory(category: ProductCategoryEntity) = dao.updateProductCategory(category)

    suspend fun deleteCategory(id: Long) = dao.deleteProductCategory(id)

    // ------------------------------------------------------- подбор продукта

    /** Кандидаты для привязки ингредиента к продукту. */
    suspend fun loadCandidates(): List<ProductCandidate> =
        dao.getAll().map {
            ProductCandidate(
                id = it.product.id,
                name = it.product.name,
                packUnit = it.product.packUnit,
                aliases = it.aliases.map { a -> a.alias },
                hasPrice = it.product.packPrice != null
            )
        }

    suspend fun matchIngredient(name: String): MatchResult = ProductMatcher.match(name, loadCandidates())

    // -------------------------------------------------- коэффициенты единиц

    suspend fun setUnitFactor(code: String, factor: BigDecimal) {
        dao.upsertUnitFactor(com.sk.app.data.db.entity.UnitFactorEntity(code, factor))
    }

    suspend fun removeUnitFactor(code: String) = dao.deleteUnitFactor(code)
}
