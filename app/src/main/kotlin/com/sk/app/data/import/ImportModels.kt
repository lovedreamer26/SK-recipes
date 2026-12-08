package com.sk.app.data.import

import com.sk.app.domain.Marketplace
import com.sk.app.domain.PurchasePrice
import com.sk.app.domain.PurchasePriceKind
import java.math.BigDecimal

/**
 * Данные, полученные из интернет-магазина.
 *
 * Это «сырое» содержимое карточки до проверки: отсутствующие поля остаются
 * пустыми, ничего не додумывается.
 */
data class ImportedProduct(
    val title: String = "",
    val shopName: String = "",
    val marketplace: String = Marketplace.OZON.id,
    val url: String = "",
    val finalUrl: String = "",
    val sku: String? = null,
    val price: PurchasePrice = PurchasePrice.unknown(),
    val discountPrice: PurchasePrice = PurchasePrice.unknown(kind = PurchasePriceKind.DISCOUNT),
    val cardPrice: PurchasePrice = PurchasePrice.unknown(kind = PurchasePriceKind.CARD),
    val mainImageUrl: String? = null,
    val extraImageUrls: List<String> = emptyList(),
    val description: String = "",
    val characteristics: Map<String, String> = emptyMap(),
    val category: String? = null,
    val manufacturer: String? = null,
    val sellerName: String? = null,
    val rating: Double? = null,
    val reviewCount: Int? = null,
    // --- площадко-специфичные поля (ТЗ п. 3 и п. 4) ---
    /** Гарантия производителя (DNS). */
    val warranty: String? = null,
    /** Модель товара (DNS). */
    val model: String? = null,
    /** Наличие на момент импорта или состояние объявления (DNS, Авито). */
    val listingStatus: String? = null,
    /** Регион, для которого указана цена (DNS). */
    val priceRegion: String? = null,
    /** Состояние товара: новое или бывшее в употреблении (Авито). */
    val condition: String? = null,
    /** Город продавца (Авито). */
    val city: String? = null,
    /** Тип продавца: частное лицо или компания (Авито). */
    val sellerType: String? = null,
    /** Дата публикации объявления (Авито). */
    val publishedAt: Long? = null,
    /** Возможность доставки (Авито). */
    val delivery: String? = null,
    /** Откуда взяты данные: json-ld, open-graph, html и т.п. */
    val source: String = ""
) {
    /** Заполнены ли обязательные поля. */
    val hasRequiredFields: Boolean
        get() = title.isNotBlank() && price.isKnown && mainImageUrl != null && url.isNotBlank()
}

/**
 * Состояние импорта — по ТЗ п. 8.
 *
 * Ошибки различаются по природе: «нет сети», «площадка не поддерживается» и
 * «данные получены, но неполные» лечатся по-разному.
 */
sealed interface ImportStatus {

    /** Идёт загрузка. */
    data object Loading : ImportStatus

    /** Товар загружен полностью. */
    data class Success(val product: ImportedProduct) : ImportStatus

    /** Товар загружен частично: черновик сохраняется. */
    data class Partial(val product: ImportedProduct, val missing: List<String>) : ImportStatus

    /** Товар недоступен в магазине. */
    data class Unavailable(val message: String) : ImportStatus

    /** Площадка не поддерживается движком импорта. */
    data class Unsupported(val shop: String) : ImportStatus

    /**
     * Площадка временно ограничивает количество запросов.
     *
     * Ограничение — часть правил площадки: обходить его нельзя, поэтому
     * приложение сообщает о паузе и предлагает повторить позже.
     */
    data class RateLimited(val message: String) : ImportStatus

    /** Ошибка интернет-соединения. */
    data class NetworkError(val message: String) : ImportStatus

    /** Ошибка получения данных: ответ получен, но разобрать его не удалось. */
    data class DataError(val message: String) : ImportStatus
}

/** Результат импорта вместе с черновиком и пояснением. */
data class ImportResult(
    val status: ImportStatus,
    val draft: ImportedProduct? = null,
    val message: String = "",
    /** Уже сохранённая карточка, если товар найден среди существующих. */
    val duplicate: DuplicateCandidate? = null
) {
    val isSuccess: Boolean get() = status is ImportStatus.Success
    val isPartial: Boolean get() = status is ImportStatus.Partial

    companion object {
        fun loading(): ImportResult = ImportResult(ImportStatus.Loading)

        fun success(product: ImportedProduct): ImportResult =
            ImportResult(ImportStatus.Success(product), product)

        fun partial(product: ImportedProduct, missing: List<String>): ImportResult =
            ImportResult(ImportStatus.Partial(product, missing), product)

        fun unavailable(message: String): ImportResult =
            ImportResult(ImportStatus.Unavailable(message), message = message)

        fun unsupported(shop: String): ImportResult =
            ImportResult(ImportStatus.Unsupported(shop), message = "Магазин не поддерживается: $shop")

        fun rateLimited(message: String): ImportResult =
            ImportResult(ImportStatus.RateLimited(message), message = message)

        fun network(message: String): ImportResult =
            ImportResult(ImportStatus.NetworkError(message), message = message)

        fun data(message: String): ImportResult =
            ImportResult(ImportStatus.DataError(message), message = message)
    }
}

/** Найденный дубликат карточки. */
data class DuplicateCandidate(
    val itemId: Long,
    val title: String,
    val reason: DuplicateReason,
    val price: PurchasePrice
)

/** Почему карточка считается дубликатом. */
enum class DuplicateReason(val title: String) {
    NORMALIZED_URL("совпадает ссылка"),
    SHOP_AND_SKU("совпадают магазин и артикул"),
    PRODUCT_ID("совпадает идентификатор товара"),
    TITLE("совпадают название и вариант")
}

/** Решение пользователя при повторном добавлении. */
enum class DuplicateResolution {
    /** Открыть существующую карточку. */
    OPEN_EXISTING,

    /** Обновить данные существующей карточки. */
    UPDATE_EXISTING,

    /** Добавить как отдельный товар. */
    ADD_SEPARATE
}

/** Смещение цены: во сколько раз изменилась. */
fun BigDecimal.changeRatio(previous: BigDecimal): BigDecimal? =
    if (previous.signum() == 0) null else this.subtract(previous).divide(previous, 4, java.math.RoundingMode.HALF_UP)
