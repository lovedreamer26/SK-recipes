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
import com.sk.app.ui.nav.Routes
import com.sk.app.ui.nav.TopLevelDestination
import com.sk.app.ui.products.ProductDetailScreen
import com.sk.app.ui.products.ProductEditorScreen
import com.sk.app.ui.products.ProductsScreen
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as SkApplication).container
        handleSharedText(intent, container)
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(
                initialValue = com.sk.app.data.settings.AppSettings()
            )
            SkTheme(themeMode = settings.themeMode) {
                SkApp()
            }
        }
    }

    /**
     * Приложение выбрано получателем в мессенджере: приходит обычный текст.
     *
     * Текст кладётся в сеанс обмена, а экран импорта подхватывает его
     * при открытии. Ничего не разбирается заранее: пользователь сам
     * решает, добавлять ли присланное.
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
        container.shareSession.setPendingText(text)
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

    val topLevel = TopLevelDestination.entries.any { it.route == currentRoute }

    // Сообщение из мессенджера: открываем экран получения содержимого.
    LaunchedEffect(Unit) {
        container.shareSession.pending.collect { text ->
            if (!text.isNullOrBlank()) {
                navController.navigate(Routes.SHARE_IMPORT)
            }
        }
    }

    Scaffold(
        bottomBar = {
            if (topLevel) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { destination ->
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
            startDestination = Routes.CATALOGS,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            composable(Routes.CATALOGS) {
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
                            popUpTo(Routes.CATALOGS)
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

            composable(Routes.PRODUCTS) {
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

            composable(Routes.CREATE) {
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

            composable(Routes.SHOPPING) {
                ShoppingListsScreen(
                    onOpenList = { navController.navigate(Routes.shoppingDetail(it)) },
                    onCreateList = { },
                    onImportShared = { navController.navigate(Routes.SHARE_IMPORT) }
                )
            }

            composable(Routes.RECEIPTS) {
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
                    onPasteResponse = { navController.navigate(Routes.receiptPaste(id)) }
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
                    onImported = {
                        navController.navigate(Routes.receiptDetail(id)) {
                            popUpTo(Routes.RECEIPT_PASTE) { inclusive = true }
                        }
                    }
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
                        navController.navigate(Routes.PRODUCTS) {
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
                        onAddFromRecipe = { navController.navigate(Routes.CATALOGS) }
                    )
                } else {
                    ShoppingListsScreen(
                        onOpenList = { navController.navigate(Routes.shoppingDetail(it)) },
                        onCreateList = { navController.popBackStack() }
                    )
                }
            }

            composable(Routes.SETTINGS) {
                SettingsScreen()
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
