package com.sk.app.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Маршруты приложения.
 *
 * Приложение состоит из тематических разделов. У каждого раздела своё
 * внутреннее пространство маршрутов: кухня живёт под префиксом `kitchen/`,
 * досуг — под `leisure/`. Так новый раздел добавляется без правок чужих
 * экранов.
 */
object Routes {

    /** Главный экран: выбор тематического раздела. */
    const val HOME = "home"
    const val PERSONAL_NOTES = "personal/notes"
    const val PERSONAL_GAMES = "personal/games"
    const val PERSONAL_WORK = "personal/work"
    const val PERSONAL_STORAGE = "personal/storage"

    // ------------------------------------------------------------------ кухня

    /** Раздел «Кухня»: вход и пункты нижней панели. */
    const val KITCHEN_CATALOGS = "kitchen/catalogs"
    const val KITCHEN_PRODUCTS = "kitchen/products"
    const val KITCHEN_CREATE = "kitchen/create"
    const val KITCHEN_SHOPPING = "kitchen/shopping"
    const val KITCHEN_RECEIPTS = "kitchen/receipts"
    const val KITCHEN_SETTINGS = "kitchen/settings"

    /** Внутренние экраны кухни. */
    const val CATALOG_DETAIL = "catalog/{catalogId}"
    const val CATALOG_EDITOR = "catalog_editor?catalogId={catalogId}"
    const val CATALOG_LIBRARY = "catalog_library"
    const val BUILT_IN_CATALOG = "built_in_catalog/{catalogId}"
    const val CATALOG_IMPORT = "catalog_import"
    const val RECIPE_DETAIL = "recipe/{recipeId}"
    const val PRODUCT_DETAIL = "product/{productId}"
    const val CHATGPT = "chatgpt"
    const val CHATGPT_RESPONSE = "chatgpt_response"
    const val IMPORT = "import"
    const val RECIPE_EDITOR = "recipe_editor?recipeId={recipeId}&draft={draft}&catalogId={catalogId}"
    const val PRODUCT_EDITOR = "product_editor?productId={productId}"
    const val SHOPPING_DETAIL = "shopping/{listId}"
    const val RECEIPT_DETAIL = "receipt/{receiptId}"
    const val RECEIPT_PASTE = "receipt_paste/{receiptId}"
    const val SHARE_IMPORT = "share_import"
    const val COOKING = "cooking/{recipeId}"

    // ----------------------------------------------------------------- досуг

    /** Раздел «Досуг»: список инструментов. */
    const val LEISURE = "leisure"

    /** Инструмент «Что посмотреть?». */
    const val WATCHLIST = "leisure/watchlist"
    const val MEDIA_DETAIL = "leisure/media/{titleId}"
    const val MEDIA_EDITOR = "leisure/media_editor?titleId={titleId}"
    const val MEDIA_QUICK_ADD = "leisure/media_quick_add"
    const val MEDIA_BULK_ADD = "leisure/media_bulk_add"
    const val MEDIA_RECOMMEND = "leisure/media_recommend"
    const val MEDIA_IMPORT = "leisure/media_import"
    const val MEDIA_STATS = "leisure/media_stats"
    const val MEDIA_EXPORT = "leisure/media_export"
    const val MEDIA_RANDOM = "leisure/media_random"

    /** «Что посмотреть?» 2.0: карточка и настройки раздела. */
    const val WATCH_TITLE = "leisure/watch/title/{titleId}"
    const val WATCH_WORK = "leisure/watch/work/{tmdbId}/{tmdbType}"
    const val WATCH_MANUAL = "leisure/watch/manual"
    const val WATCH_HISTORY = "leisure/watch/history"
    const val LIBRARY_IMPORT = "leisure/watch/library-import?session={session}"
    fun libraryImport(session: String = "") = "leisure/watch/library-import?session=$session"
    const val PREFERENCES = "leisure/watch/preferences"
    const val PREFERENCE_RECOMMEND = "leisure/watch/preferences/recommend"
    const val WATCH_STATISTICS = "leisure/watch/statistics"
    const val WATCH_LISTS = "leisure/watch/lists"
    const val WATCH_COLLECTION = "leisure/watch/collection"
    const val WATCH_SHARE = "leisure/watch/share"
    const val WATCH_SETTINGS = "leisure/watch_settings"

    /** Карточка произведения в базе кино OMDb — по IMDb ID. */
    const val WATCH_OMDB = "leisure/watch/omdb/{imdbId}"

    // --------------------------------------------------------------- покупки

    /** Раздел «Покупки»: вход и его инструменты. */
    const val PURCHASES = "purchases"

    /** Список товаров покупок; каталог задаётся аргументом. */
    const val PURCHASE_ITEMS = "purchases/items?catalogId={catalogId}"

    /** Служебное значение: показать все товары раздела. */
    const val ALL_PURCHASES = -2L
    const val PURCHASE_DETAIL = "purchases/item/{itemId}"
    const val PURCHASE_EDITOR = "purchases/editor?itemId={itemId}"
    const val PURCHASE_CATALOGS = "purchases/catalogs"
    const val PURCHASE_IMPORT = "purchases/import"
    const val PURCHASE_COMPARE = "purchases/compare"
    const val PURCHASE_CHATGPT = "purchases/chatgpt"
    const val PURCHASE_HISTORY = "purchases/history"

    // --------------------------------------------------------------- финансы

    /** Раздел «Финансы»: главная страница и его инструменты. */
    const val FINANCE = "finance"

    /** Кошелёк: баланс и история операций. */
    const val FINANCE_WALLET = "finance/wallet"

    /** Доходы: календарь поступлений. */
    const val FINANCE_INCOME = "finance/income"

    /** Расходы: список, фильтры и категории. */
    const val FINANCE_EXPENSES = "finance/expenses"

    /** Управление категориями расходов. */
    const val FINANCE_CATEGORIES = "finance/categories"

    /** Обязательные платежи. */
    const val FINANCE_PAYMENTS = "finance/payments"

    /** Карточка регулярного платежа; `templateId` — -1 для нового. */
    const val FINANCE_PAYMENT_EDITOR = "finance/payment_editor?templateId={templateId}"

    /** Планы бюджета. */
    const val FINANCE_BUDGETS = "finance/budgets"

    /** Калькулятор одного плана. */
    const val FINANCE_BUDGET_PLAN = "finance/budget_plan/{planId}"

    /** Статистика и графики. */
    const val FINANCE_STATS = "finance/stats"

    /** Настройки раздела. */
    const val FINANCE_SETTINGS = "finance/settings"

    /** Карточка финансовой операции. */
    const val FINANCE_TRANSACTION = "finance/transaction/{transactionId}"

    fun catalogDetail(id: String) = "catalog/$id"
    fun builtInCatalog(id: String) = "built_in_catalog/$id"
    fun catalogEditor(id: String? = null) = "catalog_editor?catalogId=${id ?: ""}"
    fun recipeDetail(id: Long) = "recipe/$id"
    fun productDetail(id: Long) = "product/$id"
    fun recipeEditor(id: Long? = null, draft: String = "", catalogId: String? = null) =
        "recipe_editor?recipeId=${id ?: -1L}&draft=$draft&catalogId=${catalogId.orEmpty()}"
    fun productEditor(id: Long? = null) = "product_editor?productId=${id ?: -1L}"
    fun shoppingDetail(id: Long) = "shopping/$id"
    fun receiptDetail(id: Long) = "receipt/$id"
    fun receiptPaste(id: Long) = "receipt_paste/$id"
    fun cooking(id: Long) = "cooking/$id"
    fun mediaDetail(id: Long) = "leisure/media/$id"
    fun mediaEditor(id: Long? = null) = "leisure/media_editor?titleId=${id ?: -1L}"

    /** Карточка произведения из коллекции. */
    fun watchTitle(id: Long) = "leisure/watch/title/$id"

    /** Карточка произведения из базы TMDB. */
    fun watchWork(tmdbId: Int, tmdbType: String) = "leisure/watch/work/$tmdbId/$tmdbType"

    /** Карточка произведения из базы кино OMDb. */
    fun watchOmdb(imdbId: String) = "leisure/watch/omdb/${imdbId.trim()}"

    /** Список товаров покупок; `null` — все товары раздела. */
    fun purchaseItems(catalogId: Long? = null) = "purchases/items?catalogId=${catalogId ?: ALL_PURCHASES}"

    /** Карточка товара. */
    fun purchaseDetail(id: Long) = "purchases/item/$id"

    /** Создание или правка карточки. */
    fun purchaseEditor(id: Long? = null) = "purchases/editor?itemId=${id ?: -1L}"

    /** Карточка регулярного платежа. */
    fun financePaymentEditor(templateId: Long? = null) =
        "finance/payment_editor?templateId=${templateId ?: -1L}"

    /** Калькулятор плана бюджета. */
    fun financeBudgetPlan(planId: Long) = "finance/budget_plan/$planId"

    /** Карточка финансовой операции. */
    fun financeTransaction(id: Long) = "finance/transaction/$id"
}

/**
 * Пункты нижней панели раздела «Кухня».
 *
 * Внутренняя навигация кухни сохранена: те же шесть разделов, что и раньше,
 * только живут они внутри тематического раздела.
 */
enum class KitchenDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    RECIPES(Routes.KITCHEN_CATALOGS, "Рецепты", Icons.Filled.Kitchen),
    PRODUCTS(Routes.KITCHEN_PRODUCTS, "Продукты", Icons.Filled.Storefront),
    CREATE(Routes.KITCHEN_CREATE, "Создать", Icons.Filled.Add),
    SHOPPING(Routes.KITCHEN_SHOPPING, "Покупки", Icons.Filled.ShoppingCart),
    RECEIPTS(Routes.KITCHEN_RECEIPTS, "Чеки", Icons.AutoMirrored.Filled.ReceiptLong),
    SETTINGS(Routes.KITCHEN_SETTINGS, "Настройки", Icons.Filled.Settings)
}
