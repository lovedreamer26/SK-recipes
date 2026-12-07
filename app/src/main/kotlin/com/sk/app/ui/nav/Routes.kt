package com.sk.app.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.ui.graphics.vector.ImageVector

object Routes {
    /** Раздел «Рецепты» открывается сразу экраном каталогов. */
    const val CATALOGS = "catalogs"
    const val CATALOG_DETAIL = "catalog/{catalogId}"
    const val CATALOG_EDITOR = "catalog_editor?catalogId={catalogId}"
    const val CATALOG_LIBRARY = "catalog_library"
    const val BUILT_IN_CATALOG = "built_in_catalog/{catalogId}"
    const val CATALOG_IMPORT = "catalog_import"
    const val RECIPE_DETAIL = "recipe/{recipeId}"
    const val PRODUCTS = "products"
    const val PRODUCT_DETAIL = "product/{productId}"
    const val CREATE = "create"
    const val CHATGPT = "chatgpt"
    const val CHATGPT_RESPONSE = "chatgpt_response"
    const val IMPORT = "import"
    const val RECIPE_EDITOR = "recipe_editor?recipeId={recipeId}&draft={draft}&catalogId={catalogId}"
    const val PRODUCT_EDITOR = "product_editor?productId={productId}"
    const val SHOPPING = "shopping"
    const val SHOPPING_DETAIL = "shopping/{listId}"
    const val RECEIPTS = "receipts"
    const val RECEIPT_DETAIL = "receipt/{receiptId}"
    const val RECEIPT_PASTE = "receipt_paste/{receiptId}"
    const val SHARE_IMPORT = "share_import"
    const val SETTINGS = "settings"
    const val COOKING = "cooking/{recipeId}"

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
}

enum class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    RECIPES(Routes.CATALOGS, "Рецепты", Icons.Filled.Kitchen),
    PRODUCTS(Routes.PRODUCTS, "Продукты", Icons.Filled.Storefront),
    CREATE(Routes.CREATE, "Создать", Icons.Filled.Add),
    SHOPPING(Routes.SHOPPING, "Покупки", Icons.Filled.ShoppingCart),
    RECEIPTS(Routes.RECEIPTS, "Чеки", Icons.AutoMirrored.Filled.ReceiptLong),
    SETTINGS(Routes.SETTINGS, "Настройки", Icons.Filled.Settings)
}
