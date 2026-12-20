package com.sk.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sk.app.ui.catalogs.BuiltInCatalogPreviewScreen
import com.sk.app.ui.catalogs.BuiltInCatalogsScreen
import com.sk.app.ui.catalogs.CatalogDetailScreen
import com.sk.app.ui.catalogs.CatalogEditorScreen
import com.sk.app.ui.catalogs.CatalogImportScreen
import com.sk.app.ui.catalogs.CatalogsScreen
import com.sk.app.ui.cooking.CookingScreen
import com.sk.app.ui.create.ChatGptScreen
import com.sk.app.ui.create.CreateScreen
import com.sk.app.ui.create.PasteResponseScreen
import com.sk.app.ui.create.decodeDraft
import com.sk.app.ui.finance.FinanceBudgetPlanScreen
import com.sk.app.ui.finance.FinanceBudgetScreen
import com.sk.app.ui.finance.FinanceCategoryScreen
import com.sk.app.ui.finance.FinanceExpensesScreen
import com.sk.app.ui.finance.FinanceHomeScreen
import com.sk.app.ui.finance.FinanceIncomeScreen
import com.sk.app.ui.finance.FinancePaymentEditorScreen
import com.sk.app.ui.finance.FinancePaymentsScreen
import com.sk.app.ui.finance.FinanceSettingsScreen
import com.sk.app.ui.finance.FinanceStatsScreen
import com.sk.app.ui.finance.FinanceTransactionScreen
import com.sk.app.ui.finance.FinanceWalletScreen
import com.sk.app.ui.home.HomeScreen
import com.sk.app.ui.home.defaultSections
import com.sk.app.ui.leisure.watchlist.BulkAddScreen
import com.sk.app.ui.leisure.watchlist.MediaEditorScreen
import com.sk.app.ui.leisure.watchlist.MediaExportScreen
import com.sk.app.ui.leisure.watchlist.MediaImportScreen
import com.sk.app.ui.leisure.watchlist.MediaStatsScreen
import com.sk.app.ui.leisure.watchlist.QuickAddScreen
import com.sk.app.ui.leisure.watchlist.RandomPickScreen
import com.sk.app.ui.leisure.watchlist.RecommendScreen
import com.sk.app.ui.leisure.watch.ManualMovieSearchScreen
import com.sk.app.ui.leisure.watch.LibraryImportScreen
import com.sk.app.ui.leisure.watch.PreferenceBoardScreen
import com.sk.app.ui.leisure.watch.PreferenceRecommendScreen
import com.sk.app.ui.leisure.watch.SharedMovieScreen
import com.sk.app.ui.leisure.watch.WatchHistoryScreen
import com.sk.app.ui.leisure.watch.WatchStatisticsScreen
import com.sk.app.ui.leisure.watch.WatchCompletionPrompt
import com.sk.app.ui.leisure.watch.WatchCollectionScreen
import com.sk.app.ui.leisure.watch.WatchListsScreen
import com.sk.app.ui.leisure.watch.WatchViewModel
import com.sk.app.ui.common.skViewModel
import com.sk.app.domain.MoviePlatforms
import com.sk.app.ui.leisure.watch.WatchApp
import com.sk.app.ui.leisure.watch.WatchOmdbDetailScreen
import com.sk.app.ui.leisure.watch.WatchSettingsScreen
import com.sk.app.ui.leisure.watch.WatchTitleDetailScreen
import com.sk.app.domain.TmdbType
import com.sk.app.ui.nav.KitchenDestination
import com.sk.app.ui.nav.Routes
import com.sk.app.ui.products.ProductDetailScreen
import com.sk.app.ui.products.ProductEditorScreen
import com.sk.app.ui.products.ProductsScreen
import com.sk.app.ui.purchases.PurchaseCatalogsScreen
import com.sk.app.ui.purchases.PurchaseChatGptScreen
import com.sk.app.ui.purchases.PurchaseCompareScreen
import com.sk.app.ui.purchases.PurchaseDetailScreen
import com.sk.app.ui.purchases.PurchaseEditorScreen
import com.sk.app.ui.purchases.PurchaseHistoryScreen
import com.sk.app.ui.purchases.PurchaseImportScreen
import com.sk.app.ui.purchases.PurchaseItemsScreen
import com.sk.app.ui.purchases.PurchasesScreen
import com.sk.app.ui.recipes.RecipeDetailScreen
import com.sk.app.ui.recipes.RecipeEditorScreen
import com.sk.app.ui.receipts.ReceiptDetailScreen
import com.sk.app.ui.receipts.ReceiptPasteScreen
import com.sk.app.ui.receipts.ReceiptsScreen
import com.sk.app.ui.settings.SettingsScreen
import com.sk.app.ui.share.ShareImportScreen
import com.sk.app.ui.shopping.ShoppingListScreen
import com.sk.app.ui.shopping.ShoppingListsScreen
import com.sk.app.ui.theme.SkTheme
import kotlinx.coroutines.flow.collect

class MainActivity : ComponentActivity() {

    override fun onStop() {
        com.sk.app.ui.personal.PersonalActivityClock.background()
        super.onStop()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        com.sk.app.ui.personal.PersonalActivityClock.touch()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as SkApplication).container
        handleSharedText(intent, container)
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(
                initialValue = com.sk.app.data.settings.AppSettings()
            )
            SkTheme(themeMode = settings.themeMode) {
                val recovery by (application as SkApplication).recoveryState.collectAsStateWithLifecycle()
                val message = recovery
                if (message == null) SkApp()
                else androidx.compose.material3.Surface {
                    androidx.compose.material3.Text(message)
                }
            }
        }
    }

    /**
     * Приложение выбрано получателем в мессенджере: приходит обычный текст.
     *
     * Текст кладётся в сеанс обмена, а экран импорта подхватывает его
     * при открытии. Ничего не разбирается заранее: пользователь сам
     * решает, добавлять ли присланное.
     *
     * Если в тексте есть ссылка на товар маркетплейса, сообщение уходит в
     * раздел «Покупки»: там такие ссылки импортируются. Остальные тексты
     * попадают в общий импорт кухни.
     */
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSharedText(intent, (application as SkApplication).container)
    }

    private fun handleSharedText(intent: android.content.Intent?, container: AppContainer) {
        if (intent == null) return
        if (intent.action != android.content.Intent.ACTION_SEND) return
        val text = intent.getStringExtra(android.content.Intent.EXTRA_TEXT) ?: return
        val url = com.sk.app.domain.PurchaseLink.extractUrl(text)
        val marketplace = url?.let { com.sk.app.domain.PurchaseLink.detect(it) }
        if (MoviePlatforms.url(text) != null) {
            val subject = intent.getStringExtra(android.content.Intent.EXTRA_SUBJECT)
            container.sharedMovie.value = if (MoviePlatforms.sharedTitle(text).isBlank() && !subject.isNullOrBlank()) {
                "$subject\n$text"
            } else text
        } else if (marketplace != null) {
            container.purchaseShareSession.setPendingLink(text)
        } else {
            container.shareSession.setPendingText(text)
        }
    }

    companion object {
        const val EXTRA_TIMER_FINISHED = "timer_finished"
        const val EXTRA_SESSION_ID = "session_id"
    }
}

@Composable
fun SkApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val container = (androidx.compose.ui.platform.LocalContext.current.applicationContext as SkApplication).container
    val settings by container.settings.settings.collectAsStateWithLifecycle(
        initialValue = com.sk.app.data.settings.AppSettings()
    )

    // Нижняя панель принадлежит разделу «Кухня»: у разделов своя навигация.
    val topLevel = KitchenDestination.entries.any { it.route == currentRoute }

    // Сообщение из мессенджера: открываем экран получения содержимого.
    LaunchedEffect(Unit) {
        container.shareSession.pending.collect { text ->
            if (!text.isNullOrBlank()) {
                navController.navigate(Routes.SHARE_IMPORT)
            }
        }
    }

    LaunchedEffect(Unit) {
        container.sharedMovie.collect { text ->
            if (text != null) navController.navigate(Routes.WATCH_SHARE) { launchSingleTop = true }
        }
    }
    WatchCompletionPrompt()
    // Ссылка на товар из меню «Поделиться»: открываем импорт раздела «Покупки».
    LaunchedEffect(Unit) {
        container.purchaseShareSession.pendingLink.collect { text ->
            if (!text.isNullOrBlank()) {
                navController.navigate(Routes.PURCHASE_IMPORT)
            }
        }
    }

    Scaffold(
        bottomBar = {
            if (topLevel) {
                NavigationBar {
                    KitchenDestination.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = currentRoute == destination.route,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(destination.icon, contentDescription = null) },
                            label = {
                                // Подпись в одну строку: «Настройки» не помещалось в две строки.
                                Text(
                                    text = destination.label,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    sections = defaultSections(
                        Routes.KITCHEN_CATALOGS,
                        Routes.LEISURE,
                        Routes.PURCHASES,
                        Routes.FINANCE
                    ),
                    onOpenSection = { section ->
                        section.route?.let { navController.navigate(it) }
                    },
                    onOpenSettings = { navController.navigate(Routes.KITCHEN_SETTINGS) }
                )
            }

            composable(Routes.PERSONAL_NOTES) {
                com.sk.app.ui.personal.PersonalScreen(com.sk.app.personal.PersonalSection.NOTES, onBack = { navController.popBackStack() }, onStorage = { navController.navigate(Routes.PERSONAL_STORAGE) })
            }
            composable(Routes.PERSONAL_GAMES) {
                com.sk.app.ui.personal.PersonalScreen(com.sk.app.personal.PersonalSection.GAMES, onBack = { navController.popBackStack() }, onStorage = { navController.navigate(Routes.PERSONAL_STORAGE) })
            }
            composable(Routes.PERSONAL_WORK) {
                com.sk.app.ui.personal.PersonalScreen(com.sk.app.personal.PersonalSection.WORK, onBack = { navController.popBackStack() }, onStorage = { navController.navigate(Routes.PERSONAL_STORAGE) })
            }
            composable(Routes.PERSONAL_STORAGE) { com.sk.app.ui.personal.PersonalStorageScreen(onBack = { navController.popBackStack() }) }

            // --------------------------------------------------------- финансы

            composable(Routes.FINANCE) {
                FinanceHomeScreen(
                    onBack = { navController.popBackStack() },
                    onOpenWallet = { navController.navigate(Routes.FINANCE_WALLET) },
                    onOpenIncome = { navController.navigate(Routes.FINANCE_INCOME) },
                    onOpenExpenses = { navController.navigate(Routes.FINANCE_EXPENSES) },
                    onOpenPayments = { navController.navigate(Routes.FINANCE_PAYMENTS) },
                    onOpenBudget = { navController.navigate(Routes.FINANCE_BUDGETS) },
                    onOpenStats = { navController.navigate(Routes.FINANCE_STATS) },
                    onOpenSettings = { navController.navigate(Routes.FINANCE_SETTINGS) }
                )
            }

            composable(Routes.FINANCE_WALLET) {
                FinanceWalletScreen(
                    onBack = { navController.popBackStack() },
                    onOpenTransaction = { navController.navigate(Routes.financeTransaction(it)) }
                )
            }

            composable(Routes.FINANCE_INCOME) {
                FinanceIncomeScreen(
                    onBack = { navController.popBackStack() },
                    onOpenTransaction = { navController.navigate(Routes.financeTransaction(it)) }
                )
            }

            composable(Routes.FINANCE_EXPENSES) {
                FinanceExpensesScreen(
                    onBack = { navController.popBackStack() },
                    onOpenTransaction = { navController.navigate(Routes.financeTransaction(it)) },
                    onOpenCategories = { navController.navigate(Routes.FINANCE_CATEGORIES) }
                )
            }

            composable(Routes.FINANCE_CATEGORIES) {
                FinanceCategoryScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.FINANCE_PAYMENTS) {
                FinancePaymentsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenTemplate = { navController.navigate(Routes.financePaymentEditor(it)) }
                )
            }

            composable(
                route = Routes.FINANCE_PAYMENT_EDITOR,
                arguments = listOf(
                    navArgument("templateId") { type = NavType.LongType; defaultValue = -1L }
                )
            ) { entry ->
                val raw = entry.arguments?.getLong("templateId") ?: -1L
                FinancePaymentEditorScreen(
                    templateId = if (raw > 0) raw else null,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }

            composable(Routes.FINANCE_BUDGETS) {
                FinanceBudgetScreen(
                    onBack = { navController.popBackStack() },
                    onOpenPlan = { navController.navigate(Routes.financeBudgetPlan(it)) }
                )
            }

            composable(
                route = Routes.FINANCE_BUDGET_PLAN,
                arguments = listOf(navArgument("planId") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("planId") ?: 0L
                FinanceBudgetPlanScreen(
                    planId = id,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.FINANCE_STATS) {
                FinanceStatsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenExpenses = { navController.navigate(Routes.FINANCE_EXPENSES) }
                )
            }

            composable(Routes.FINANCE_SETTINGS) {
                FinanceSettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenCategories = { navController.navigate(Routes.FINANCE_CATEGORIES) }
                )
            }

            composable(
                route = Routes.FINANCE_TRANSACTION,
                arguments = listOf(navArgument("transactionId") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("transactionId") ?: 0L
                FinanceTransactionScreen(
                    transactionId = id,
                    onBack = { navController.popBackStack() },
                    onOpenOrigin = { origin, _ ->
                        when (origin) {
                            "payment" -> navController.navigate(Routes.FINANCE_PAYMENTS)
                            "kitchen" -> navController.navigate(Routes.KITCHEN_SHOPPING)
                            else -> navController.popBackStack()
                        }
                    }
                )
            }

            // --------------------------------------------------------- покупки

            composable(Routes.PURCHASES) {
                PurchasesScreen(
                    onBack = { navController.popBackStack() },
                    onOpenItems = { catalogId ->
                        navController.navigate(Routes.purchaseItems(catalogId))
                    },
                    onOpenImport = { navController.navigate(Routes.PURCHASE_IMPORT) },
                    onOpenCreate = { navController.navigate(Routes.purchaseEditor()) },
                    onOpenCompare = { navController.navigate(Routes.PURCHASE_COMPARE) },
                    onOpenChatGpt = { navController.navigate(Routes.PURCHASE_CHATGPT) },
                    onOpenHistory = { navController.navigate(Routes.PURCHASE_HISTORY) },
                    onOpenCatalogs = { navController.navigate(Routes.PURCHASE_CATALOGS) }
                )
            }

            composable(
                route = Routes.PURCHASE_ITEMS,
                arguments = listOf(
                    navArgument("catalogId") { type = NavType.LongType; defaultValue = Routes.ALL_PURCHASES }
                )
            ) { entry ->
                val raw = entry.arguments?.getLong("catalogId") ?: Routes.ALL_PURCHASES
                PurchaseItemsScreen(
                    catalogId = when (raw) {
                        Routes.ALL_PURCHASES -> null
                        else -> raw
                    },
                    onBack = { navController.popBackStack() },
                    onOpenItem = { navController.navigate(Routes.purchaseDetail(it)) },
                    onAddByLink = { navController.navigate(Routes.PURCHASE_IMPORT) },
                    onCreate = { navController.navigate(Routes.purchaseEditor()) }
                )
            }

            composable(
                route = Routes.PURCHASE_DETAIL,
                arguments = listOf(navArgument("itemId") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("itemId") ?: 0L
                PurchaseDetailScreen(
                    itemId = id,
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate(Routes.purchaseEditor(it)) },
                    onAddToComparison = { navController.navigate(Routes.PURCHASE_COMPARE) }
                )
            }

            composable(
                route = Routes.PURCHASE_EDITOR,
                arguments = listOf(
                    navArgument("itemId") { type = NavType.LongType; defaultValue = -1L }
                )
            ) { entry ->
                val id = entry.arguments?.getLong("itemId") ?: -1L
                PurchaseEditorScreen(
                    itemId = if (id > 0) id else null,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }

            composable(Routes.PURCHASE_CATALOGS) {
                PurchaseCatalogsScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.PURCHASE_IMPORT) {
                // Ссылка из меню «Поделиться» забирается один раз: повторное
                // открытие экрана не должно импортировать её снова.
                val shared = remember { container.purchaseShareSession.consumePendingLink() }
                PurchaseImportScreen(
                    initialLink = shared,
                    onBack = { navController.popBackStack() },
                    onImported = { itemId ->
                        if (itemId != null && itemId > 0) {
                            navController.navigate(Routes.purchaseDetail(itemId)) {
                                popUpTo(Routes.PURCHASE_IMPORT) { inclusive = true }
                            }
                        } else {
                            navController.popBackStack()
                        }
                    }
                )
            }

            composable(Routes.PURCHASE_COMPARE) {
                PurchaseCompareScreen(
                    onBack = { navController.popBackStack() },
                    onOpenItem = { navController.navigate(Routes.purchaseDetail(it)) }
                )
            }

            composable(Routes.PURCHASE_CHATGPT) {
                PurchaseChatGptScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.PURCHASE_HISTORY) {
                PurchaseHistoryScreen(
                    onBack = { navController.popBackStack() },
                    onOpenItem = { navController.navigate(Routes.purchaseDetail(it)) }
                )
            }

            composable(Routes.LEISURE) {
                WatchApp(
                    onBack = { navController.popBackStack() },
                    onOpenTitle = { navController.navigate(Routes.watchTitle(it)) },
                    onOpenWork = { imdbId -> navController.navigate(Routes.watchOmdb(imdbId)) },
                    onOpenTool = { tool ->
                        val route = when (tool) {
                            "quick" -> Routes.MEDIA_QUICK_ADD
                            "bulk" -> Routes.MEDIA_BULK_ADD
                            "recommend" -> Routes.MEDIA_RECOMMEND
                            "import" -> Routes.MEDIA_IMPORT
                            "export" -> Routes.MEDIA_EXPORT
                            "manual" -> Routes.WATCH_MANUAL
                            "history" -> Routes.WATCH_HISTORY
                            "statistics" -> Routes.WATCH_STATISTICS
                            "library" -> Routes.libraryImport()
                            "preferences" -> Routes.PREFERENCES
                            "lists" -> Routes.WATCH_LISTS
                            "collection" -> Routes.WATCH_COLLECTION
                            else -> Routes.MEDIA_QUICK_ADD
                        }
                        navController.navigate(route)
                    },
                    onOpenSettings = { navController.navigate(Routes.WATCH_SETTINGS) }
                )
            }

            composable(
                route = Routes.WATCH_TITLE,
                arguments = listOf(navArgument("titleId") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("titleId") ?: 0L
                WatchTitleDetailScreen(
                    titleId = id,
                    onOpenWork = { imdbId -> navController.navigate(Routes.watchOmdb(imdbId)) }
                )
            }

            composable(
                route = Routes.WATCH_OMDB,
                arguments = listOf(navArgument("imdbId") { type = NavType.StringType })
            ) { entry ->
                val imdbId = entry.arguments?.getString("imdbId").orEmpty()
                WatchOmdbDetailScreen(imdbId = imdbId)
            }

            composable(Routes.WATCH_MANUAL) { ManualMovieSearchScreen { navController.popBackStack() } }
            composable(Routes.WATCH_HISTORY) {
                WatchHistoryScreen({ navController.popBackStack() }) { navController.navigate(Routes.watchTitle(it)) }
            }
            composable(Routes.LIBRARY_IMPORT, arguments = listOf(navArgument("session") { defaultValue = "" })) { entry ->
                LibraryImportScreen({ navController.popBackStack() }, entry.arguments?.getString("session").orEmpty())
            }
            composable(Routes.PREFERENCES) {
                PreferenceBoardScreen({ navController.popBackStack() },
                    { navController.navigate(Routes.watchTitle(it)) },
                    { navController.navigate(Routes.PREFERENCE_RECOMMEND) })
            }
            composable(Routes.PREFERENCE_RECOMMEND) {
                PreferenceRecommendScreen({ navController.popBackStack() },
                    { navController.navigate(Routes.libraryImport(it)) })
            }
            composable(Routes.WATCH_STATISTICS) {
                WatchStatisticsScreen({ navController.popBackStack() }) { navController.navigate(Routes.watchTitle(it)) }
            }
            composable(Routes.WATCH_COLLECTION) {
                val vm = skViewModel { WatchViewModel(it) }
                val state by vm.state.collectAsStateWithLifecycle()
                WatchCollectionScreen(state, vm, { navController.navigate(Routes.watchTitle(it)) })
            }
            composable(Routes.WATCH_LISTS) {
                val vm = skViewModel { WatchViewModel(it) }
                val state by vm.state.collectAsStateWithLifecycle()
                WatchListsScreen(state, vm, { navController.navigate(Routes.watchTitle(it)) })
            }
            composable(Routes.WATCH_SHARE) {
                val text by container.sharedMovie.collectAsStateWithLifecycle()
                text?.let { shared ->
                    SharedMovieScreen(shared,
                        onBack = { container.sharedMovie.value = null; navController.popBackStack() },
                        onManualSearch = { navController.navigate(Routes.WATCH_MANUAL) },
                        onSaved = { id ->
                            container.sharedMovie.value = null
                            navController.popBackStack()
                            navController.navigate(Routes.watchTitle(id))
                        })
                }
            }
            composable(Routes.WATCH_SETTINGS) {
                WatchSettingsScreen(onBack = { navController.popBackStack() })
            }

            composable(
                route = Routes.MEDIA_EDITOR,
                arguments = listOf(
                    navArgument("titleId") { type = NavType.LongType; defaultValue = -1L }
                )
            ) { entry ->
                val id = entry.arguments?.getLong("titleId") ?: -1L
                MediaEditorScreen(
                    titleId = if (id > 0) id else null,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }

            composable(Routes.MEDIA_QUICK_ADD) {
                QuickAddScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }

            composable(Routes.MEDIA_BULK_ADD) {
                BulkAddScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }

            composable(Routes.MEDIA_RECOMMEND) {
                RecommendScreen(
                    onBack = { navController.popBackStack() },
                    onOpenResponse = { navController.navigate(Routes.MEDIA_IMPORT) },
                    onOpenPreferences = { navController.navigate(Routes.PREFERENCE_RECOMMEND) }
                )
            }

            composable(Routes.MEDIA_IMPORT) {
                MediaImportScreen(
                    onBack = { navController.popBackStack() },
                    onImported = { navController.popBackStack() }
                )
            }

            composable(Routes.MEDIA_STATS) {
                MediaStatsScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.MEDIA_EXPORT) {
                MediaExportScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.MEDIA_RANDOM) {
                RandomPickScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.KITCHEN_CATALOGS) {
                CatalogsScreen(
                    onOpenCatalog = { navController.navigate(Routes.catalogDetail(it)) },
                    onCreateCatalog = { navController.navigate(Routes.catalogEditor()) },
                    onImportFromFile = { navController.navigate(Routes.CATALOG_IMPORT) },
                    onOpenBuiltIn = { navController.navigate(Routes.CATALOG_LIBRARY) }
                )
            }

            composable(
                route = Routes.CATALOG_DETAIL,
                arguments = listOf(navArgument("catalogId") { type = NavType.StringType })
            ) { entry ->
                val id = entry.arguments?.getString("catalogId").orEmpty()
                CatalogDetailScreen(
                    catalogId = id,
                    currency = settings.activeCurrency,
                    onBack = { navController.popBackStack() },
                    onOpenRecipe = { navController.navigate(Routes.recipeDetail(it)) },
                    onCreateRecipe = { navController.navigate(Routes.recipeEditor(catalogId = id)) },
                    onOpenCooking = { navController.navigate(Routes.cooking(it)) },
                    onEditCatalog = { navController.navigate(Routes.catalogEditor(id)) },
                    onExportCatalog = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.CATALOG_EDITOR,
                arguments = listOf(
                    navArgument("catalogId") { type = NavType.StringType; defaultValue = "" }
                )
            ) { entry ->
                val id = entry.arguments?.getString("catalogId").orEmpty()
                CatalogEditorScreen(
                    catalogId = id.ifEmpty { null },
                    onBack = { navController.popBackStack() },
                    onSaved = {
                        if (navController.previousBackStackEntry != null) navController.popBackStack()
                        else navController.popBackStack()
                    }
                )
            }

            composable(Routes.CATALOG_LIBRARY) {
                BuiltInCatalogsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenCatalog = { navController.navigate(Routes.catalogDetail(it)) },
                    onOpenPreview = { navController.navigate(Routes.builtInCatalog(it)) },
                    onImportFromFile = { navController.navigate(Routes.CATALOG_IMPORT) }
                )
            }

            composable(
                route = Routes.BUILT_IN_CATALOG,
                arguments = listOf(navArgument("catalogId") { type = NavType.StringType })
            ) { entry ->
                val id = entry.arguments?.getString("catalogId").orEmpty()
                BuiltInCatalogPreviewScreen(
                    catalogId = id,
                    onBack = { navController.popBackStack() },
                    onOpenCatalog = { catalogId ->
                        navController.navigate(Routes.catalogDetail(catalogId)) {
                            popUpTo(Routes.BUILT_IN_CATALOG) { inclusive = true }
                        }
                    }
                )
            }

            composable(Routes.CATALOG_IMPORT) {
                CatalogImportScreen(
                    onBack = { navController.popBackStack() },
                    onOpenCatalog = { id ->
                        navController.navigate(Routes.catalogDetail(id)) {
                            popUpTo(Routes.KITCHEN_CATALOGS)
                        }
                    }
                )
            }

            composable(
                route = Routes.RECIPE_DETAIL,
                arguments = listOf(navArgument("recipeId") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("recipeId") ?: 0L
                RecipeDetailScreen(
                    recipeId = id,
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate(Routes.recipeEditor(it)) },
                    onCooking = { navController.navigate(Routes.cooking(it)) },
                    onOpenShoppingList = { navController.navigate(Routes.shoppingDetail(it)) }
                )
            }

            composable(Routes.KITCHEN_PRODUCTS) {
                ProductsScreen(
                    onOpenProduct = { navController.navigate(Routes.productDetail(it)) },
                    onCreateProduct = { navController.navigate(Routes.productEditor()) }
                )
            }

            composable(
                route = Routes.PRODUCT_DETAIL,
                arguments = listOf(navArgument("productId") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("productId") ?: 0L
                ProductDetailScreen(
                    productId = id,
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate(Routes.productEditor(id)) }
                )
            }

            composable(Routes.PRODUCT_EDITOR) { entry ->
                val id = entry.arguments?.getLong("productId") ?: -1L
                ProductEditorScreen(
                    productId = if (id > 0) id else null,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }

            composable(Routes.KITCHEN_CREATE) {
                CreateScreen(
                    onManualCreate = { navController.navigate(Routes.recipeEditor()) },
                    onChatGpt = { navController.navigate(Routes.CHATGPT) },
                    onImportShared = { navController.navigate(Routes.SHARE_IMPORT) }
                )
            }

            composable(Routes.CHATGPT) {
                ChatGptScreen(
                    onBack = { navController.popBackStack() },
                    onOpenResponse = { navController.navigate(Routes.CHATGPT_RESPONSE) }
                )
            }

            composable(Routes.CHATGPT_RESPONSE) {
                PasteResponseScreen(
                    onBack = { navController.popBackStack() },
                    onImported = { draft, repaired, repairs ->
                        // Формат ответа мог быть восстановлен автоматически —
                        // сообщаем об этом на экране предпросмотра.
                        container.chatGptSession.setPreviewNotice(
                            if (repaired) {
                                "Формат ответа автоматически исправлен. " +
                                    "Проверьте рецепт перед сохранением"
                            } else {
                                null
                            }
                        )
                        // Черновик передаётся через сессию: большой JSON
                        // не помещается в аргументы маршрута навигации.
                        container.chatGptSession.setPendingDraft(draft)
                        navController.navigate(Routes.recipeEditor())
                    }
                )
            }

            composable(
                route = Routes.RECIPE_EDITOR,
                arguments = listOf(
                    navArgument("recipeId") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("draft") { type = NavType.StringType; defaultValue = "" },
                    navArgument("catalogId") { type = NavType.StringType; defaultValue = "" }
                )
            ) { entry ->
                val id = entry.arguments?.getLong("recipeId") ?: -1L
                val draftEncoded = entry.arguments?.getString("draft").orEmpty()
                val catalogId = entry.arguments?.getString("catalogId").orEmpty().ifEmpty { null }
                val session = container.chatGptSession
                // Черновик приходит либо из маршрута (короткие рецепты),
                // либо из сеанса импорта — большой JSON не помещается в маршрут.
                val routeDraft = remember(draftEncoded) { decodeDraft(Uri.decode(draftEncoded)) }
                val draft = routeDraft ?: session.pendingDraft
                DisposableEffect(Unit) {
                    onDispose { session.setPendingDraft(null) }
                }
                RecipeEditorScreen(
                    recipeId = if (id > 0) id else null,
                    draft = draft,
                    initialCatalogId = catalogId,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }

            composable(Routes.KITCHEN_SHOPPING) {
                ShoppingListsScreen(
                    onOpenList = { navController.navigate(Routes.shoppingDetail(it)) },
                    onCreateList = { },
                    onImportShared = { navController.navigate(Routes.SHARE_IMPORT) }
                )
            }

            composable(Routes.KITCHEN_RECEIPTS) {
                ReceiptsScreen(
                    onOpenReceipt = { navController.navigate(Routes.receiptDetail(it)) }
                )
            }

            composable(
                route = Routes.RECEIPT_DETAIL,
                arguments = listOf(navArgument("receiptId") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("receiptId") ?: 0L
                ReceiptDetailScreen(
                    receiptId = id,
                    onBack = { navController.popBackStack() },
                    onProcessReceipt = { navController.navigate(Routes.receiptPaste(id)) }
                )
            }

            composable(
                route = Routes.RECEIPT_PASTE,
                arguments = listOf(navArgument("receiptId") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("receiptId") ?: 0L
                ReceiptPasteScreen(
                    receiptId = id,
                    onBack = { navController.popBackStack() },
                    onImported = { navController.popBackStack() }
                )
            }

            composable(Routes.SHARE_IMPORT) {
                ShareImportScreen(
                    onBack = { navController.popBackStack() },
                    onShoppingImported = { listId ->
                        navController.navigate(Routes.shoppingDetail(listId)) {
                            popUpTo(Routes.SHARE_IMPORT) { inclusive = true }
                        }
                    },
                    onRecipeImported = { recipeId ->
                        navController.navigate(Routes.recipeDetail(recipeId)) {
                            popUpTo(Routes.SHARE_IMPORT) { inclusive = true }
                        }
                    },
                    onPricesImported = {
                        navController.navigate(Routes.KITCHEN_PRODUCTS) {
                            popUpTo(Routes.SHARE_IMPORT) { inclusive = true }
                        }
                    }
                )
            }

            composable(
                route = Routes.SHOPPING_DETAIL,
                arguments = listOf(navArgument("listId") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("listId") ?: 0L
                if (id > 0) {
                    ShoppingListScreen(
                        listId = id,
                        onBack = { navController.popBackStack() },
                        onAddFromRecipe = { navController.navigate(Routes.KITCHEN_CATALOGS) },
                        onOpenExpense = { transactionId ->
                            navController.navigate(Routes.financeTransaction(transactionId))
                        }
                    )
                } else {
                    ShoppingListsScreen(
                        onOpenList = { navController.navigate(Routes.shoppingDetail(it)) },
                        onCreateList = { navController.popBackStack() }
                    )
                }
            }

            composable(Routes.KITCHEN_SETTINGS) {
                SettingsScreen(onPersonalStorage = { navController.navigate(Routes.PERSONAL_STORAGE) })
            }

            composable(
                route = Routes.COOKING,
                arguments = listOf(navArgument("recipeId") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("recipeId") ?: 0L
                CookingScreen(
                    recipeId = id,
                    currency = settings.activeCurrency,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
