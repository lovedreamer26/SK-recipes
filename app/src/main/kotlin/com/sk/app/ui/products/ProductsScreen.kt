package com.sk.app.ui.products

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.Money
import com.sk.app.domain.ShoppingUnits
import com.sk.app.domain.Units
import com.sk.app.ui.common.EmptyState
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.skViewModel
import com.sk.app.ui.share.ShareActions
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductsScreen(
    onOpenProduct: (Long) -> Unit,
    onCreateProduct: () -> Unit
) {
    val viewModel = skViewModel { ProductsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var deleteTarget by remember { mutableStateOf<ProductUi?>(null) }
    var priceTarget by remember { mutableStateOf<ProductUi?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Продукты") },
                actions = {
                    IconButton(onClick = {
                        viewModel.sharePrices { text ->
                            ShareActions.shareText(context, "Цены на продукты", text)
                        }
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = "Поделиться ценами")
                    }
                }
            )
        },
        floatingActionButton = {
            Button(onClick = onCreateProduct, shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Продукт")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Поиск продукта") }
            )

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = state.selectedCategoryId == null,
                        onClick = { viewModel.setCategory(null) },
                        label = { Text("Все") }
                    )
                }
                items(state.categories, key = { it.id }) { category ->
                    FilterChip(
                        selected = state.selectedCategoryId == category.id,
                        onClick = {
                            viewModel.setCategory(if (state.selectedCategoryId == category.id) null else category.id)
                        },
                        label = { Text(category.name) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.items.isEmpty()) {
                    item {
                        EmptyState(
                            title = "Каталог пуст",
                            message = "Здесь появятся продукты из чеков и те, что вы заведёте сами. " +
                                "Цены из чеков используются во всех рецептах.",
                            icon = Icons.Filled.Add
                        )
                    }
                }
                items(state.items, key = { it.id }) { product ->
                    ProductCard(
                        product = product,
                        currency = state.currency,
                        onClick = { onOpenProduct(product.id) },
                        onChangePrice = { priceTarget = product },
                        onDelete = { deleteTarget = product }
                    )
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }

    deleteTarget?.let { product ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Удалить продукт?") },
            text = {
                Text(
                    "«${product.name}» будет удалён. Связанные рецепты и ингредиенты сохранятся, " +
                        "но у них пропадёт цена."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteProduct(product.id)
                    deleteTarget = null
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Отмена") } }
        )
    }

    priceTarget?.let { product ->
        PriceDialog(
            product = product,
            currency = state.currency,
            onConfirm = { price ->
                viewModel.updatePrice(product.id, price)
                priceTarget = null
            },
            onDismiss = { priceTarget = null }
        )
    }
}

@Composable
private fun ProductCard(
    product: ProductUi,
    currency: String,
    onClick: () -> Unit,
    onChangePrice: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(product.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Упаковка: ${product.packQuantity.toPlainString()} ${product.packUnitTitle}" +
                            (product.categoryName?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (product.packPrice != null) Money.format(product.packPrice, currency) else "нет цены",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (product.packPrice != null) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.tertiary
                    )
                    androidx.compose.foundation.layout.Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Ещё")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Изменить цену") },
                                onClick = { menuOpen = false; onChangePrice() }
                            )
                            DropdownMenuItem(
                                text = { Text("Удалить") },
                                onClick = { menuOpen = false; onDelete() }
                            )
                        }
                    }
                }
            }
            if (product.stockQuantity.signum() > 0) {
                Text(
                    "Фактический запас: ${product.stockQuantity.toPlainString()} ${product.stockUnitTitle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (product.pricePerBase != null) {
                Text(
                    "Цена за 1 ${product.baseUnitTitle}: ${Money.format(product.pricePerBase, currency)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            product.priceUpdatedAt?.let {
                Text(
                    "Цена обновлена ${formatDate(it)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (product.aliases.isNotEmpty()) {
                Text(
                    "Также: ${product.aliases.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductEditorScreen(
    productId: Long?,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit
) {
    val viewModel = skViewModel(key = "product_${productId ?: "new"}") { ProductEditorViewModel(it, productId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showCategoryPicker by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (productId == null) "Новый продукт" else "Продукт") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    TextButton(onClick = { viewModel.save(onSaved) }) { Text("Сохранить") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(title = "Основное") {
                    OutlinedTextField(
                        value = state.name,
                        onValueChange = viewModel::setName,
                        label = { Text("Название") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = { showCategoryPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Категория: " + (state.categories.firstOrNull { it.id == state.categoryId }?.name ?: "не выбрана")
                        )
                    }
                    OutlinedTextField(
                        value = state.manufacturer,
                        onValueChange = viewModel::setManufacturer,
                        label = { Text("Производитель (необязательно)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.store,
                        onValueChange = viewModel::setStore,
                        label = { Text("Магазин (необязательно)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                SectionCard(title = "Упаковка и цена") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.packQuantity,
                            onValueChange = viewModel::setPackQuantity,
                            label = { Text("Количество в упаковке") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = state.packUnit,
                            onValueChange = { value ->
                                val code = Units.byCode(value)?.code ?: value.trim()
                                if (Units.isValid(code)) viewModel.setPackUnit(code)
                            },
                            label = { Text("Ед. изм.") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = state.packPrice,
                        onValueChange = viewModel::setPackPrice,
                        label = { Text("Фактическая цена упаковки") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Валюта: ${state.currency}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                SectionCard(title = "Альтернативные названия") {
                    state.aliases.forEach { alias ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(alias, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { viewModel.removeAlias(alias) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Удалить")
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = state.newAlias,
                            onValueChange = viewModel::setNewAlias,
                            label = { Text("Например: курица грудка") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.addAlias() }) {
                            Icon(Icons.Filled.Add, contentDescription = "Добавить")
                        }
                    }
                }
            }

            item {
                SectionCard(title = "Заметки") {
                    OutlinedTextField(
                        value = state.notes,
                        onValueChange = viewModel::setNotes,
                        minLines = 2,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showCategoryPicker) {
        var newCategory by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCategoryPicker = false },
            title = { Text("Категория продукта") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (state.categories.isEmpty()) {
                        Text(
                            "Категорий пока нет. Заведите первую — например, «Овощи».",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    state.categories.forEach { category ->
                        TextButton(
                            onClick = {
                                viewModel.setCategory(category.id)
                                showCategoryPicker = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(category.name, modifier = Modifier.fillMaxWidth()) }
                    }
                    OutlinedTextField(
                        value = newCategory,
                        onValueChange = { newCategory = it },
                        label = { Text("Новая категория") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.createCategory(newCategory) { showCategoryPicker = false }
                    },
                    enabled = newCategory.isNotBlank()
                ) { Text("Добавить") }
            },
            dismissButton = {
                TextButton(onClick = { showCategoryPicker = false }) { Text("Закрыть") }
            }
        )
    }

    state.error?.let { message ->
        AlertDialog(
            onDismissRequest = { viewModel.clearError() },
            title = { Text("Не удалось сохранить") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { viewModel.clearError() }) { Text("Понятно") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDetailScreen(
    productId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit
) {
    val viewModel = skViewModel(key = "product_detail_$productId") { ProductsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val product = state.items.firstOrNull { it.id == productId }
    val context = LocalContext.current
    val usage by viewModel.usageCount(productId).collectAsStateWithLifecycle(initialValue = 0)
    val recipes by viewModel.recipesUsing(productId).collectAsStateWithLifecycle(initialValue = emptyList())
    var showPrice by remember { mutableStateOf(false) }
    var showStock by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(product?.name ?: "Продукт") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        viewModel.sharePrice(productId) { text ->
                            ShareActions.shareText(context, "Цена: ${product?.name ?: "продукт"}", text)
                        }
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = "Поделиться ценой")
                    }
                    TextButton(onClick = { onEdit(productId) }) { Text("Изменить") }
                }
            )
        }
    ) { padding ->
        if (product == null) {
            Column(Modifier.fillMaxSize().padding(padding)) {}
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(title = "Упаковка и цена") {
                    KeyValue("Упаковка", "${product.packQuantity.toPlainString()} ${product.packUnitTitle}")
                    KeyValue(
                        "Цена упаковки",
                        if (product.packPrice != null) Money.format(product.packPrice, state.currency) else "не указана"
                    )
                    product.pricePerBase?.let {
                        KeyValue("Цена за 1 ${product.baseUnitTitle}", Money.format(it, state.currency))
                    }
                    KeyValue("Производитель", product.manufacturer ?: "—")
                    KeyValue("Магазин", product.store ?: "—")
                    product.priceUpdatedAt?.let { KeyValue("Цена обновлена", formatDate(it)) }
                    TextButton(onClick = { showPrice = true }) { Text("Изменить цену") }
                }
            }

            item {
                SectionCard(title = "Фактический запас") {
                    KeyValue(
                        "Запас",
                        if (product.stockQuantity.signum() > 0) {
                            "${product.stockQuantity.toPlainString()} ${product.stockUnitTitle}"
                        } else {
                            "не указан"
                        }
                    )
                    Text(
                        "Запас появляется, когда купленную позицию переносят из списка покупок. " +
                            "Уточните его, если узнали точный вес или объём: история покупок при этом не меняется.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { showStock = true }) { Text("Уточнить запас") }
                }
            }

            item {
                SectionCard(title = "Связанные рецепты ($usage)") {
                    if (recipes.isEmpty()) {
                        Text(
                            "Продукт пока не используется в рецептах.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        recipes.forEach { recipe ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(recipe.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                AssistChip(onClick = {}, label = { Text(recipe.difficulty) })
                            }
                        }
                    }
                }
            }

            if (product.aliases.isNotEmpty()) {
                item {
                    SectionCard(title = "Альтернативные названия") {
                        product.aliases.forEach {
                            Text("• $it", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            if (product.notes.isNotBlank()) {
                item {
                    SectionCard(title = "Заметки") {
                        Text(product.notes, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }

    if (showPrice && product != null) {
        PriceDialog(
            product = product,
            currency = state.currency,
            onConfirm = { price ->
                viewModel.updatePrice(product.id, price)
                showPrice = false
            },
            onDismiss = { showPrice = false }
        )
    }

    if (showStock && product != null) {
        StockDialog(
            product = product,
            onConfirm = { quantity, unit ->
                viewModel.updateStock(product.id, quantity, unit)
                showStock = false
            },
            onDismiss = { showStock = false }
        )
    }
}

/**
 * Уточнение фактического запаса продукта.
 *
 * Купленную упаковку можно записать сразу в граммах или килограммах: единица
 * выбирается из привычного набора.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StockDialog(
    product: ProductUi,
    onConfirm: (BigDecimal, String) -> Unit,
    onDismiss: () -> Unit
) {
    var quantity by remember(product.id) {
        mutableStateOf(
            if (product.stockQuantity.signum() > 0) {
                product.stockQuantity.toPlainString().replace('.', ',')
            } else {
                "1"
            }
        )
    }
    var unit by remember(product.id) {
        mutableStateOf(if (product.stockUnit.isNotBlank()) product.stockUnit else ShoppingUnits.DEFAULT_CODE)
    }
    var unitMenuOpen by remember(product.id) { mutableStateOf(false) }
    var error by remember(product.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Запас: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = quantity,
                    onValueChange = {
                        quantity = it.replace(',', '.')
                        error = null
                    },
                    label = { Text("Количество") },
                    singleLine = true,
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth()
                )
                ExposedDropdownMenuBox(
                    expanded = unitMenuOpen,
                    onExpandedChange = { unitMenuOpen = it }
                ) {
                    OutlinedTextField(
                        value = ShoppingUnits.fullTitle(unit),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Единица измерения") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitMenuOpen)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = unitMenuOpen,
                        onDismissRequest = { unitMenuOpen = false }
                    ) {
                        ShoppingUnits.QUICK.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(ShoppingUnits.fullTitle(option.code)) },
                                onClick = {
                                    unit = option.code
                                    unitMenuOpen = false
                                    error = null
                                }
                            )
                        }
                    }
                }
                error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = ShoppingUnits.parseQuantity(quantity, unit)
                if (parsed == null) {
                    error = if (ShoppingUnits.allowsFractional(unit)) {
                        "Количество должно быть больше нуля"
                    } else {
                        "Для этой единицы — только целое число больше нуля"
                    }
                } else {
                    onConfirm(parsed, unit)
                }
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun KeyValue(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PriceDialog(
    product: ProductUi,
    currency: String,
    onConfirm: (BigDecimal?) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(product.packPrice?.toPlainString().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Цена: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.replace(',', '.') },
                    label = { Text("Цена упаковки, ${Money.symbol(currency)}") },
                    singleLine = true
                )
                Text(
                    "Связанные рецепты пересчитаются автоматически.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.toBigDecimalOrNull()) }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

internal fun formatDate(timestamp: Long): String =
    SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(timestamp))
