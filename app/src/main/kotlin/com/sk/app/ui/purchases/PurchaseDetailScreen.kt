package com.sk.app.ui.purchases

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.PurchaseItem
import com.sk.app.domain.PurchasePriceRecord
import com.sk.app.domain.PurchasePriority
import com.sk.app.domain.PurchaseStatus
import com.sk.app.ui.common.skViewModel
import java.math.BigDecimal

/**
 * Карточка покупки.
 *
 * В одной карточке собраны данные магазина и личные поля покупателя.
 * Девять действий доступны прямо из карточки.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseDetailScreen(
    itemId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onAddToComparison: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val viewModel: PurchaseDetailViewModel = skViewModel {
        PurchaseDetailViewModel(it.purchases, it.importEngine, it.imageDownloader)
    }
    val item by viewModel.item.collectAsStateWithLifecycle()
    val catalogs by viewModel.catalogs.collectAsStateWithLifecycle()
    val priceRecords by viewModel.priceRecords.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var showCatalogs by remember { mutableStateOf(false) }
    var showPurchased by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    LaunchedEffect(itemId) { viewModel.load(itemId) }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Карточка покупки") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.toggleFavorite() }) {
                        Icon(
                            imageVector = if (item?.isFavorite == true) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "В избранное"
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val current = item
        if (current == null) {
            EmptyState(text = "Карточка не найдена", modifier = Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Header(current) }
            item { ShopPrices(current) }
            item { MarketplaceDetails(current) }
            item {
                PersonalFields(
                    item = current,
                    catalogTitle = catalogs.firstOrNull { it.id == current.catalogId }?.title
                )
            }
            item {
                Actions(
                    current = current,
                    refreshing = refreshing,
                    onEdit = { onEdit(current.id) },
                    onMove = { showCatalogs = true },
                    onCompare = { onAddToComparison(current.id) },
                    onRefresh = { viewModel.refresh() },
                    onOpenInShop = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, android.net.Uri.parse(current.url))
                            )
                        }
                    },
                    onCopy = {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                        val manager = clipboard as android.content.ClipboardManager
                        manager.setPrimaryClip(android.content.ClipData.newPlainText("Ссылка", current.url))
                        viewModel.notify("Ссылка скопирована")
                    },
                    onPurchased = { showPurchased = true },
                    onDelete = { showDelete = true }
                )
            }
            if (current.description.isNotBlank()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SectionTitle(text = "Описание")
                        Text(text = current.description, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (current.characteristics.isNotEmpty()) {
                item { SectionTitle(text = "Характеристики") }
                items(current.characteristics.entries.toList()) { (key, value) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = key,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            item { SectionTitle(text = "История цены") }
            item { PriceHistoryBlock(priceRecords) }
        }
    }

    if (showCatalogs) {
        CatalogPickerDialog(
            catalogs = catalogs,
            currentId = item?.catalogId,
            onDismiss = { showCatalogs = false },
            onPick = { id ->
                viewModel.moveTo(id)
                showCatalogs = false
            }
        )
    }

    if (showPurchased) {
        PurchasedDialog(
            onDismiss = { showPurchased = false },
            onConfirm = { price, quantity, comment ->
                viewModel.markPurchased(price, quantity, System.currentTimeMillis(), comment)
                showPurchased = false
            }
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Удалить карточку?") },
            text = { Text("Карточка и её история цен будут удалены. Действие необратимо.") },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    viewModel.delete(onBack)
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("Отмена") }
            }
        )
    }
}

/** Название, фотография, магазин, рейтинг. */
@Composable
private fun Header(item: PurchaseItem) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        PurchasePhoto(path = item.mainPhotoPath, modifier = Modifier.size(110.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = item.title, style = MaterialTheme.typography.titleMedium)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MarketplaceBadge(marketplace = item.marketplace)
                if (item.shopName.isNotBlank()) {
                    Text(
                        text = item.shopName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (item.rating != null) {
                Text(
                    text = "Рейтинг ${item.rating}" + (item.reviewCount?.let { " · отзывов: $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!item.sku.isNullOrBlank()) {
                Text(
                    text = if (item.marketplace == com.sk.app.domain.Marketplace.AVITO.id) {
                        "ID объявления: ${item.sku}"
                    } else {
                        "Артикул: ${item.sku}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "Данные получены ${item.lastFetchedAt.toDateText()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Цены разных типов — хранятся и показываются раздельно. */
@Composable
private fun ShopPrices(item: PurchaseItem) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle(text = "Цены")
        PriceRow(label = "Цена на момент импорта", price = item.price)
        if (item.discountPrice.isKnown) PriceRow(label = "Цена со скидкой", price = item.discountPrice)
        if (item.cardPrice.isKnown) PriceRow(label = "Цена по карте", price = item.cardPrice)
        if (!item.url.isBlank()) {
            Text(
                text = item.url,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Строка с ценой. */
@Composable
private fun PriceRow(label: String, price: com.sk.app.domain.PurchasePrice) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Text(text = price.formatPrice(), style = MaterialTheme.typography.titleSmall)
    }
}

/**
 * Площадко-специфичные данные карточки.
 *
 * У DNS это гарантия, производитель, модель и регион цены, у Авито —
 * состояние, город, продавец, дата публикации и доставка. Пустые блоки не
 * показываются: если данных нет, строки просто нет.
 */
@Composable
private fun MarketplaceDetails(item: PurchaseItem) {
    val market = com.sk.app.domain.Marketplace.fromId(item.marketplace)
    val rows = buildList {
        when (market) {
            com.sk.app.domain.Marketplace.DNS -> {
                item.manufacturer?.takeIf { it.isNotBlank() }?.let { add("Производитель" to it) }
                item.model?.takeIf { it.isNotBlank() }?.let { add("Модель" to it) }
                item.warranty?.takeIf { it.isNotBlank() }?.let { add("Гарантия" to it) }
                item.priceRegion?.takeIf { it.isNotBlank() }?.let { add("Регион цены" to it) }
            }

            com.sk.app.domain.Marketplace.AVITO -> {
                item.condition?.takeIf { it.isNotBlank() }?.let { add("Состояние" to it) }
                item.city?.takeIf { it.isNotBlank() }?.let { add("Город" to it) }
                item.sellerType?.takeIf { it.isNotBlank() }?.let { add("Тип продавца" to it) }
                item.sellerName?.takeIf { it.isNotBlank() }?.let { add("Продавец" to it) }
                item.publishedAt?.let { add("Дата публикации" to it.toDateText()) }
                item.delivery?.takeIf { it.isNotBlank() }?.let { add("Доставка" to it) }
            }

            else -> Unit
        }
        item.listingStatus?.takeIf { it.isNotBlank() }?.let { add("Статус" to it) }
    }
    if (rows.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(text = "Данные площадки")
        rows.forEach { (label, value) -> Field(label, value) }
    }
}

/** Личные поля покупателя. */
@Composable
private fun PersonalFields(item: PurchaseItem, catalogTitle: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(text = "Личные данные")
        Field("Каталог", catalogTitle ?: "Нераспределённые")
        Field("Статус", item.status.title)
        Field("Приоритет", item.priority.title)
        Field("Планируемая дата", item.plannedDate?.toDateText() ?: "не задана")
        Field("Планируемый бюджет", item.plannedBudget?.formatMoney() ?: "не задан")
        Field("Желаемая цена", item.desiredPrice?.formatMoney() ?: "не задана")
        Field("Количество", item.quantity.toString())
        Field("Комментарий", item.comment.ifBlank { "нет" })
        Field("Дата добавления", item.addedAt.toDateText())
    }
}

/** Строка «поле — значение». */
@Composable
private fun Field(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1.2f))
    }
}

/** Девять действий карточки. */
@Composable
private fun Actions(
    current: PurchaseItem,
    refreshing: Boolean,
    onEdit: () -> Unit,
    onMove: () -> Unit,
    onCompare: () -> Unit,
    onRefresh: () -> Unit,
    onOpenInShop: () -> Unit,
    onCopy: () -> Unit,
    onPurchased: () -> Unit,
    onDelete: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(text = "Действия")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = null)
                Text("Редактировать", modifier = Modifier.padding(start = 6.dp))
            }
            OutlinedButton(onClick = onMove) {
                Icon(Icons.Filled.Folder, contentDescription = null)
                Text("В каталог", modifier = Modifier.padding(start = 6.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onCompare) {
                Icon(Icons.Filled.CompareArrows, contentDescription = null)
                Text("К сравнению", modifier = Modifier.padding(start = 6.dp))
            }
            OutlinedButton(onClick = onRefresh, enabled = !refreshing) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Text(if (refreshing) "Обновляем…" else "Обновить", modifier = Modifier.padding(start = 6.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onOpenInShop, enabled = current.url.isNotBlank()) {
                Icon(Icons.Filled.OpenInNew, contentDescription = null)
                Text("В магазине", modifier = Modifier.padding(start = 6.dp))
            }
            OutlinedButton(onClick = onCopy, enabled = current.url.isNotBlank()) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null)
                Text("Ссылка", modifier = Modifier.padding(start = 6.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onPurchased) {
                Icon(Icons.Filled.ShoppingCartCheckout, contentDescription = null)
                Text("Куплено", modifier = Modifier.padding(start = 6.dp))
            }
            OutlinedButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = null)
                Text("Удалить", modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** История цены: первая, последняя, минимальная, максимальная и изменение. */
@Composable
private fun PriceHistoryBlock(records: List<PurchasePriceRecord>) {
    if (records.isEmpty()) {
        Text(
            text = "Записей пока нет",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    val amounts = records.mapNotNull { it.amount }
    if (amounts.isEmpty()) {
        Text(
            text = "Записей пока нет",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    val first = amounts.first()
    val last = amounts.last()
    val min = amounts.min()
    val max = amounts.max()
    val change = last.subtract(first)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Field("Первая цена", first.formatMoney())
        Field("Последняя цена", last.formatMoney())
        Field("Минимальная", min.formatMoney())
        Field("Максимальная", max.formatMoney())
        Field(
            "Изменение",
            buildString {
                append(if (change.signum() >= 0) "+" else "−")
                append(change.abs().formatMoney())
            }
        )
        Text(
            text = "Записей: ${records.size}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Выбор каталога. */
@Composable
private fun CatalogPickerDialog(
    catalogs: List<com.sk.app.domain.PurchaseCatalog>,
    currentId: Long?,
    onDismiss: () -> Unit,
    onPick: (Long?) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Переместить в каталог") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onPick(null) }) { Text("Нераспределённые") }
                catalogs.forEach { catalog ->
                    TextButton(onClick = { onPick(catalog.id) }) {
                        Text(
                            text = if (catalog.id == currentId) "${catalog.title} ✓" else catalog.title
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

/** Отметка «куплено»: фактическая стоимость, количество и комментарий. */
@Composable
private fun PurchasedDialog(
    onDismiss: () -> Unit,
    onConfirm: (BigDecimal?, Int, String) -> Unit
) {
    var price by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }
    var comment by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Отметить как купленное") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it },
                    label = { Text("Фактическая стоимость") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it.filter(Char::isDigit).take(4) },
                    label = { Text("Количество") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Комментарий") }
                )
                Text(
                    text = "Дата покупки — сегодня. Магазин и название берутся из карточки.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(price.trim().toBigDecimalOrNull(), quantity.toIntOrNull() ?: 1, comment)
            }) { Text("Записать") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
