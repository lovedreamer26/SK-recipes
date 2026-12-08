package com.sk.app.domain

import java.math.BigDecimal

/**
 * Раздел «Покупки»: статусы, приоритеты, площадки и модели карточек.
 *
 * Денежные значения хранятся в [BigDecimal] и всегда с валютой: суммы в
 * разных валютах складывать нельзя, поэтому валюта — не украшение, а часть
 * значения.
 */
enum class PurchaseStatus(val code: String, val title: String) {
    PLANNING("planning", "Планирую купить"),
    CHOOSING("choosing", "Выбираю вариант"),
    SAVING_UP("saving_up", "Коплю"),
    WAITING_DISCOUNT("waiting_discount", "Ожидаю скидку"),
    ORDERED("ordered", "Заказано"),
    PURCHASED("purchased", "Куплено"),
    CANCELLED("cancelled", "Отменено");

    /** Статусы, при которых товар ещё можно купить. */
    val isActive: Boolean get() = this != PURCHASED && this != CANCELLED

    companion object {
        fun fromCode(code: String?): PurchaseStatus =
            entries.firstOrNull { it.code == code } ?: PLANNING
    }
}

enum class PurchasePriority(val code: String, val title: String) {
    URGENT("urgent", "Срочный"),
    HIGH("high", "Высокий"),
    MEDIUM("medium", "Средний"),
    LOW("low", "Низкий");

    /** Порядок сортировки: чем меньше, тем важнее. */
    val order: Int get() = ordinal

    companion object {
        fun fromCode(code: String?): PurchasePriority =
            entries.firstOrNull { it.code == code } ?: MEDIUM
    }
}

/**
 * Площадка-источник карточки.
 *
 * Полноценно поддержаны Ozon, DNS и Авито: у каждой свой адаптер импорта, но
 * интерфейс раздела «Покупки» общий. Остальные заведены заранее — адаптеров
 * для них пока нет.
 */
enum class Marketplace(val id: String, val title: String) {
    OZON("ozon", "Ozon"),
    WILDBERRIES("wildberries", "Wildberries"),
    YANDEX_MARKET("yandex_market", "Яндекс Маркет"),
    DNS("dns", "DNS"),
    AVITO("avito", "Авито"),
    MVIDEO("mvideo", "М.Видео"),
    ALIEXPRESS("aliexpress", "AliExpress");

    /** Есть ли рабочий адаптер импорта. */
    val isSupported: Boolean get() = this == OZON || this == DNS || this == AVITO

    companion object {
        fun fromId(id: String?): Marketplace? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

/**
 * Тип цены магазина.
 *
 * Типы хранятся раздельно: обычная цена, цена со скидкой и цена по карте
 * маркетплейса — разные предложения одного товара, смешивать их нельзя.
 */
enum class PurchasePriceKind(val code: String, val title: String) {
    NORMAL("normal", "Обычная цена"),
    DISCOUNT("discount", "Цена со скидкой"),
    CARD("card", "Цена по карте")
}

/** Цена одного типа с указанием валюты. */
data class PurchasePrice(
    val amount: BigDecimal?,
    val currency: String,
    val kind: PurchasePriceKind
) {
    val isKnown: Boolean get() = amount != null

    companion object {
        fun unknown(currency: String = "RUB", kind: PurchasePriceKind = PurchasePriceKind.NORMAL) =
            PurchasePrice(null, currency, kind)
    }
}

/**
 * Каталог покупок.
 *
 * Построен по образцу каталогов рецептов: свой заголовок, иконка, цвет и
 * порядок. Системный каталог «Нераспределённые» удалить нельзя.
 */
data class PurchaseCatalog(
    val id: Long = 0,
    val title: String,
    val iconKey: String = "shopping_bag",
    val colorArgb: Long = 0,
    val position: Int = 0,
    val isBuiltIn: Boolean = false
)

/**
 * Карточка товара: импортированные данные магазина и личные поля пользователя.
 *
 * Личные поля намеренно отделены от данных магазина: обновление карточки из
 * магазина не должно затирать комментарий, приоритет, статус или каталоги.
 */
data class PurchaseItem(
    val id: Long = 0,
    // --- данные магазина ---
    val title: String,
    val shopName: String = "",
    val marketplace: String = Marketplace.OZON.id,
    val url: String = "",
    val normalizedUrl: String = "",
    val sku: String? = null,
    val price: PurchasePrice = PurchasePrice.unknown(),
    val discountPrice: PurchasePrice = PurchasePrice.unknown(kind = PurchasePriceKind.DISCOUNT),
    val cardPrice: PurchasePrice = PurchasePrice.unknown(kind = PurchasePriceKind.CARD),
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
    val importedAt: Long = 0,
    val lastFetchedAt: Long = 0,
    // --- личные поля ---
    val catalogId: Long? = null,
    val status: PurchaseStatus = PurchaseStatus.PLANNING,
    val priority: PurchasePriority = PurchasePriority.MEDIUM,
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
    val source: String = SOURCE_MANUAL
) {
    companion object {
        const val SOURCE_MANUAL = "manual"
        const val SOURCE_IMPORT = "import"
        const val SOURCE_CHATGPT = "chatgpt"

        /** Цена, по которой товар учитывается в сумме планируемых покупок. */
        val PurchaseItem.effectivePrice: PurchasePrice
            get() = if (price.isKnown) price else if (discountPrice.isKnown) discountPrice else cardPrice
    }
}

/**
 * Товар явно помечен как новый.
 *
 * У Авито состояние бывает «Новое», «Б/у», «Отличное», «Хорошее» и другое:
 * новым считается только «Новое», остальное — бывший в употреблении товар.
 */
val PurchaseItem.isNewCondition: Boolean
    get() = condition?.trim()?.lowercase()?.startsWith("новое") == true

/**
 * Товар бывший в употреблении.
 *
 * Важно при сравнении: подержанный товар не становится лучше только из-за
 * более низкой цены.
 */
val PurchaseItem.isUsedCondition: Boolean
    get() = condition != null && !isNewCondition

/** Цель покупки: несколько альтернатив под одну задачу. */
data class PurchaseGoal(
    val id: Long = 0,
    val title: String,
    val budget: BigDecimal? = null,
    val currency: String = "RUB",
    val note: String = "",
    val createdAt: Long = 0,
    val closedAt: Long? = null,
    val winnerItemId: Long? = null
)

/** Товар, добавленный к сравнению. */
data class PurchaseComparisonItem(
    val id: Long = 0,
    val itemId: Long,
    val pros: List<String> = emptyList(),
    val cons: List<String> = emptyList()
)

/** Сравнение альтернативных товаров. */
data class PurchaseComparison(
    val id: Long = 0,
    val title: String,
    val goalId: Long? = null,
    val itemIds: List<Long> = emptyList(),
    val winnerItemId: Long? = null,
    val createdAt: Long = 0
)

/** Запись истории цен: фиксируется при импорте и при ручном обновлении. */
data class PurchasePriceRecord(
    val id: Long = 0,
    val itemId: Long,
    val amount: BigDecimal?,
    val currency: String,
    val recordedAt: Long,
    val kind: PurchasePriceKind = PurchasePriceKind.NORMAL
)

/** Запись истории покупок: состоявшаяся покупка. */
data class PurchaseHistoryRecord(
    val id: Long = 0,
    val itemId: Long?,
    val title: String,
    val shopName: String,
    val actualPrice: BigDecimal?,
    val currency: String,
    val quantity: Int,
    val purchasedAt: Long,
    val comment: String = ""
)

/** Сводка планируемых покупок. */
data class PurchaseSummary(
    val totalsByCurrency: Map<String, BigDecimal>,
    val itemsWithoutPrice: Int,
    val plannedCount: Int,
    val priorityCount: Int
)

/**
 * Расчёт сводки планируемых покупок.
 *
 * Взаимоисключающие варианты одной покупки (товары внутри цели) считаются
 * один раз: побеждающий вариант, а при его отсутствии — самый дешёвый.
 * Суммы в разных валютах не складываются: у каждой валюты своя сумма.
 * Товары без известной цены учитываются отдельно.
 */
fun purchaseSummary(items: List<PurchaseItem>, goals: List<PurchaseGoal>): PurchaseSummary {
    val totals = linkedMapOf<String, BigDecimal>()
    var withoutPrice = 0
    var planned = 0
    var priority = 0

    items.forEach { item ->
        if (!item.status.isActive) return@forEach
        planned++
        if (item.priority == PurchasePriority.URGENT) priority++
        val amount = item.price.amount
        if (amount == null) {
            withoutPrice++
            return@forEach
        }
        totals[item.price.currency] = (totals[item.price.currency] ?: BigDecimal.ZERO).add(amount)
    }

    return PurchaseSummary(
        totalsByCurrency = totals,
        itemsWithoutPrice = withoutPrice,
        plannedCount = planned,
        priorityCount = priority
    )
}