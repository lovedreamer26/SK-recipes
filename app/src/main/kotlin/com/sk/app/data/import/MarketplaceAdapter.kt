package com.sk.app.data.import

import android.content.Context
import android.util.Log
import com.sk.app.domain.Marketplace
import com.sk.app.domain.PurchaseLink
import com.sk.app.domain.PurchasePrice
import com.sk.app.domain.PurchasePriceKind
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Сетевая работа — всегда вне главного потока. */
private suspend fun <T> withContextIo(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

/**
 * Адаптер площадки.
 *
 * У каждой площадки свой адаптер: они получают данные о товаре по ссылке и
 * отдают одинаковую структуру [ImportedProduct].
 */
interface MarketplaceAdapter {
    val marketplace: Marketplace

    /** Возвращает данные о товаре либо бросает исключение с понятным текстом. */
    suspend fun fetch(url: String): ImportedProduct
}

/**
 * Адаптер Ozon.
 *
 * Карточка читается через браузерный движок: обычный HTTP-запрос к Ozon
 * возвращает проверочную страницу, а не карточку товара.
 */
class OzonAdapter(private val renderer: OzonPageRenderer) : MarketplaceAdapter {

    override val marketplace: Marketplace = Marketplace.OZON

    override suspend fun fetch(url: String): ImportedProduct {
        val page = renderer.render(url, desktop = false)
        var product = parse(page, url)

        // Мобильная версия Ozon для части карточек отдаёт облегчённую страницу
        // без данных товара. В этом случае страница открывается ещё раз с
        // десктопным User-Agent — так её видит обычный браузер.
        if (product.isIncomplete()) {
            Log.i(TAG, "Карточка без данных, повтор с десктопным User-Agent: $url")
            val desktopPage = renderer.render(url, desktop = true)
            val desktopProduct = parse(desktopPage, url)
            if (!desktopProduct.isIncomplete()) {
                product = desktopProduct
            }
        }
        return product
    }

    private fun parse(page: RenderedPage, sourceUrl: String): ImportedProduct = OzonParser.parse(
        html = page.html,
        pageText = page.pageText,
        finalUrl = page.finalUrl.ifBlank { sourceUrl },
        liteTitle = page.liteTitle,
        galleryImages = page.galleryImages,
        liteImages = page.liteImages,
        sourceUrl = sourceUrl
    )

    /** Товар получен не полностью: нет названия, цены или фотографии. */
    private fun ImportedProduct.isIncomplete(): Boolean =
        title.isBlank() || !price.isKnown || mainImageUrl.isNullOrBlank()

    companion object {
        private const val TAG = "OzonAdapter"
    }
}

/**
 * Реестр адаптеров.
 *
 * Площадки заведены заранее, но адаптер есть только у поддерживаемых: Ozon,
 * DNS и Авито. Остальные возвращаются как неподдерживаемые.
 */
class MarketplaceRegistry(adapters: List<MarketplaceAdapter>) {

    private val adapters: Map<Marketplace, MarketplaceAdapter> =
        adapters.associateBy { it.marketplace }

    fun adapterFor(marketplace: Marketplace?): MarketplaceAdapter? = adapters[marketplace]

    val supported: Set<Marketplace> get() = adapters.keys
}

/**
 * Загрузка фотографий товара в локальное хранилище.
 *
 * Фотографии сохраняются на устройстве: карточка должна открываться без
 * интернета.
 */
class ImageDownloader(private val photoStorage: com.sk.app.data.PhotoStorage) {

    /**
     * Скачивает и сохраняет фотографии.
     *
     * @return путь к главной фотографии и список путей к дополнительным.
     */
    suspend fun download(
        mainUrl: String?,
        extraUrls: List<String>,
        itemKey: Long
    ): Pair<String?, List<String>> = withContextIo {
        val main = mainUrl?.takeIf { it.isNotBlank() }?.let { url ->
            val bytes = runCatching { photoStorage.downloadImage(url) }.getOrNull()
            bytes?.let { photoStorage.saveBytes("purchase_$itemKey", it, extensionOf(url)) }
        }
        val extra = extraUrls.take(6).mapNotNull { url ->
            val bytes = runCatching { photoStorage.downloadImage(url) }.getOrNull()
            bytes?.let { photoStorage.saveBytes("purchase_${itemKey}_extra", it, extensionOf(url)) }
        }
        main to extra
    }

    private fun extensionOf(url: String): String =
        when {
            url.contains(".png", ignoreCase = true) -> "png"
            url.contains(".webp", ignoreCase = true) -> "webp"
            else -> "jpg"
        }
}

/**
 * Проверка полученных данных.
 *
 * Отделяет полную карточку от частичной и перечисляет недостающие
 * обязательные поля — приложение показывает их пользователю.
 */
object ProductValidator {

    /** Проверка черновика импорта. */
    fun validate(product: ImportedProduct): ValidationResult {
        val missing = mutableListOf<String>()
        if (product.title.isBlank()) missing += "название"
        if (!product.price.isKnown) missing += "цена"
        if (product.mainImageUrl.isNullOrBlank()) missing += "фотография"
        if (product.url.isBlank()) missing += "ссылка"
        if (product.shopName.isBlank()) missing += "магазин"
        return if (missing.isEmpty()) {
            ValidationResult.Complete
        } else {
            ValidationResult.Partial(missing)
        }
    }
}

/** Результат проверки карточки. */
sealed interface ValidationResult {
    /** Все обязательные поля заполнены. */
    data object Complete : ValidationResult

    /** Часть полей отсутствует. */
    data class Partial(val missing: List<String>) : ValidationResult
}

/**
 * Поиск дубликатов.
 *
 * Совпадение ищется по нормализованной ссылке, магазину с артикулом,
 * идентификатору товара и — в крайнем случае — по названию с вариантом.
 */
object DuplicateDetector {

    /**
     * Ищет дубликаты среди уже сохранённых карточек.
     *
     * @param items сохранённые карточки.
     * @param candidate импортируемая карточка.
     */
    fun find(items: List<DuplicateCandidate>, candidate: ImportedProduct): DuplicateCandidate? {
        val normalized = PurchaseLink.normalize(candidate.finalUrl.ifBlank { candidate.url })
        val sku = candidate.sku
        val titleKey = titleKey(candidate.title)

        return items.firstOrNull { existing ->
            when {
                existing.reason == DuplicateReason.NORMALIZED_URL &&
                    normalized.isNotEmpty() &&
                    normalized == normalizedKey(existing) -> true

                sku != null && existing.reason == DuplicateReason.SHOP_AND_SKU &&
                    existing.title.isNotBlank() &&
                    existing.title == sku -> true

                existing.reason == DuplicateReason.PRODUCT_ID &&
                    existing.title.isNotBlank() && existing.title == sku -> true

                existing.reason == DuplicateReason.TITLE &&
                    titleKey.isNotEmpty() && titleKey == normalizedKey(existing) -> true

                else -> false
            }
        }
    }

    /** Приводит название к сравнимому виду: без регистра и лишних пробелов. */
    fun titleKey(title: String): String = title
        .lowercase()
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .take(80)

    private fun normalizedKey(existing: DuplicateCandidate): String = when (existing.reason) {
        DuplicateReason.SHOP_AND_SKU, DuplicateReason.PRODUCT_ID -> existing.title
        DuplicateReason.TITLE -> titleKey(existing.title)
        DuplicateReason.NORMALIZED_URL -> existing.title
    }
}

/** Исключение импорта с понятным пользователю текстом. */
class ImportException(message: String) : IOException(message)

/**
 * Площадка временно ограничила количество запросов.
 *
 * Ограничение — часть правил площадки, его не обходят: приложение сообщает
 * о паузе и предлагает повторить попытку позже.
 */
class RateLimitException(message: String) : IOException(message)

/** Приведение текста цены к числу. */
internal fun String.toPurchaseAmount(): BigDecimal? =
    filter { it.isDigit() }.takeIf { it.isNotEmpty() }?.let { runCatching { BigDecimal(it) }.getOrNull() }

/** Создание цены из строки. */
internal fun String.toPurchasePrice(kind: PurchasePriceKind, currency: String = "RUB"): PurchasePrice =
    PurchasePrice(toPurchaseAmount(), currency, kind)
