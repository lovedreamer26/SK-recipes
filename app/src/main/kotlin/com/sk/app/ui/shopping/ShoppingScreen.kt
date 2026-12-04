package com.sk.app.ui.shopping

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.Money
import com.sk.app.domain.ShoppingMerger
import com.sk.app.domain.Units
import com.sk.app.ui.common.EmptyState
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.skViewModel
import com.sk.app.ui.share.ShareActions
import kotlinx.coroutines.launch
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingListsScreen(
    onOpenList: (Long) -> Unit,
    onCreateList: () -> Unit,
    onImportShared: () -> Unit = {}
) {
    val viewModel = skViewModel { ShoppingListsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<com.sk.app.data.db.entity.ShoppingListEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<com.sk.app.data.db.entity.ShoppingListEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Покупки") },
                actions = {
                    IconButton(onClick = onImportShared) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = "Получить из сообщения")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.lists.isEmpty()) {
                item {
                    EmptyState(
                        title = "Списков покупок пока нет",
                        message = "Создайте список вручную или добавьте ингредиенты из рецепта.",
                        icon = Icons.Filled.Inventory2
                    ) {
                        TextButton(onClick = { showCreate = true }) { Text("Создать список") }
                    }
                }
            }
            items(state.lists, key = { it.id }) { list ->
                ShoppingListCard(
                    name = list.name,
                    isArchived = list.isArchived,
                    isCompleted = list.isCompleted,
                    updatedAt = list.updatedAt,
                    onOpen = { onOpenList(list.id) },
                    onRename = { renameTarget = list },
                    onDuplicate = { viewModel.duplicate(list.id) },
                    onArchive = { viewModel.setArchived(list, !list.isArchived) },
                    onComplete = { viewModel.setCompleted(list, !list.isCompleted) },
                    onShare = {
                        viewModel.share(list.id) { text ->
                            ShareActions.shareText(context, "Список покупок: ${list.name}", text)
                        }
                    },
                    onDelete = { deleteTarget = list }
                )
            }
            item {
                Button(
                    onClick = { showCreate = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Создать список")
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Новый список покупок") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Название") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = newName.ifBlank { "Список покупок" }
                    viewModel.createList(name) { id ->
                        showCreate = false
                        newName = ""
                        onOpenList(id)
                    }
                }) { Text("Создать") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Отмена") } }
        )
    }

    renameTarget?.let { list ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Переименовать список") },
            text = {
                OutlinedTextField(
                    value = list.name,
                    onValueChange = { value -> renameTarget = list.copy(name = value) },
                    label = { Text("Название") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.rename(list.id, renameTarget?.name.orEmpty())
                    renameTarget = null
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Отмена") } }
        )
    }

    deleteTarget?.let { list ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Удалить список?") },
            text = { Text("«${list.name}» будет удалён безвозвратно.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(list.id)
                    deleteTarget = null
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun ShoppingListCard(
    name: String,
    isArchived: Boolean,
    isCompleted: Boolean,
    updatedAt: Long,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onArchive: () -> Unit,
    onComplete: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleSmall,
                    textDecoration = if (isCompleted) TextDecoration.LineThrough else null
                )
                Text(
                    buildString {
                        if (isCompleted) append("Завершён · ")
                        if (isArchived) append("В архиве · ")
                        append("обновлён ${com.sk.app.ui.products.formatDate(updatedAt)}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            androidx.compose.material3.TextButton(onClick = onOpen) { Text("Открыть") }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.Edit, contentDescription = "Ещё")
                }
                androidx.compose.material3.DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Переименовать") },
                        onClick = { menuOpen = false; onRename() }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Дублировать") },
                        onClick = { menuOpen = false; onDuplicate() }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(if (isArchived) "Вернуть из архива" else "В архив") },
                        onClick = { menuOpen = false; onArchive() }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(if (isCompleted) "Открыть заново" else "Завершить") },
                        onClick = { menuOpen = false; onComplete() }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Поделиться") },
                        onClick = { menuOpen = false; onShare() }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Удалить") },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingListScreen(
    listId: Long,
    onBack: () -> Unit,
    onAddFromRecipe: () -> Unit
) {
    val viewModel = skViewModel(key = "shopping_$listId") { ShoppingListViewModel(it, listId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recipes by viewModel.recipes.collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showAddItem by remember { mutableStateOf(false) }
    var showRecipePicker by remember { mutableStateOf(false) }
    var priceTarget by remember { mutableStateOf<ShoppingItemUi?>(null) }
    var homeTarget by remember { mutableStateOf<ShoppingItemUi?>(null) }
    var noteTarget by remember { mutableStateOf<ShoppingItemUi?>(null) }
    var productPriceTarget by remember { mutableStateOf<Pair<ShoppingItemUi, BigDecimal>?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.list?.name ?: "Список") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        viewModel.share { text ->
                            ShareActions.shareText(context, "Список покупок: ${state.list?.name ?: "Список"}", text)
                        }
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = "Поделиться")
                    }
                    IconButton(onClick = {
                        viewModel.share { text ->
                            ShareActions.copyToClipboard(context, "Список покупок", text)
                            scope.launch { snackbar.showSnackbar("Список скопирован в буфер") }
                        }
                    }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Копировать")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddItem = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Позиция") }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                SectionCard(title = "Расходы") {
                    val summary = state.summary
                    MoneyRow("Ожидаемые расходы", Money.format(summary?.expectedTotal, state.currency))
                    MoneyRow("Фактически потрачено", Money.format(summary?.actualTotal, state.currency))
                    MoneyRow("Ожидаемая стоимость остатка", Money.format(summary?.expectedRemaining, state.currency))
                    MoneyRow(
                        "Разница по купленным позициям",
                        Money.format(summary?.difference, state.currency)
                    )
                    HorizontalDivider()
                    Text(
                        "Куплено ${summary?.boughtCount ?: 0} из ${summary?.totalCount ?: 0} позиций",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (summary != null && summary.totalCount > 0) {
                        val progress = summary.boughtCount.toFloat() / summary.totalCount
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = { showRecipePicker = true },
                        modifier = Modifier.weight(1f)
                    ) { Text("Из рецепта") }
                    androidx.compose.material3.OutlinedButton(
                        onClick = { showAddItem = true },
                        modifier = Modifier.weight(1f)
                    ) { Text("Вручную") }
                }
            }

            if (state.items.isEmpty()) {
                item {
                    EmptyState(
                        title = "Список пуст",
                        message = "Добавьте ингредиенты из рецепта или введите позиции вручную.",
                        icon = Icons.Filled.Inventory2
                    )
                }
            }

            items(state.items, key = { it.id }) { item ->
                ShoppingItemCard(
                    item = item,
                    currency = state.currency,
                    onToggleBought = { bought ->
                        val entity = state.items.firstOrNull { it.id == item.id }
                        viewModel.toggleBought(
                            com.sk.app.data.db.entity.ShoppingListItemEntity(
                                id = item.id,
                                listId = listId,
                                productId = item.productId,
                                name = item.name,
                                quantityNeeded = item.quantityNeeded,
                                unit = item.unit,
                                packQuantity = item.packQuantity,
                                packUnit = item.packUnit,
                                packPrice = item.packPrice,
                                atHomeQuantity = item.atHomeQuantity,
                                isBought = bought,
                                actualPrice = item.actualPrice,
                                note = item.note
                            ),
                            bought
                        )
                    },
                    onSetAtHome = { homeTarget = item },
                    onSetPrice = { priceTarget = item },
                    onSetNote = { noteTarget = item },
                    onDelete = { viewModel.deleteItem(item.id) }
                )
            }

            item { Spacer(Modifier.height(80.dp)) }
        }
    }

    if (showAddItem) {
        ManualItemDialog(
            onConfirm = { name, quantity, unit ->
                viewModel.addManualItem(name, quantity, unit)
                showAddItem = false
            },
            onDismiss = { showAddItem = false }
        )
    }

    if (showRecipePicker) {
        RecipePickerDialog(
            recipes = recipes,
            onAdd = { recipeId, servings ->
                viewModel.addRecipe(recipeId, servings)
                showRecipePicker = false
            },
            onDismiss = { showRecipePicker = false }
        )
    }

    priceTarget?.let { item ->
        ActualPriceDialog(
            item = item,
            currency = state.currency,
            onConfirm = { price ->
                viewModel.setActualPrice(item.id, price)
                priceTarget = null
                if (price != null && item.productId != null) {
                    productPriceTarget = item to price
                }
            },
            onDismiss = { priceTarget = null }
        )
    }

    productPriceTarget?.let { (item, price) ->
        AlertDialog(
            onDismissRequest = { productPriceTarget = null },
            title = { Text("Обновить цену в базе?") },
            text = {
                Text(
                    "Обновить цену «${item.name}» в общей базе продуктов до ${Money.format(price, state.currency)}? " +
                        "Остальные товары не изменятся."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    item.productId?.let { viewModel.updateProductPrice(it, price) }
                    productPriceTarget = null
                }) { Text("Обновить") }
            },
            dismissButton = {
                TextButton(onClick = { productPriceTarget = null }) { Text("Не сейчас") }
            }
        )
    }

    homeTarget?.let { item ->
        AtHomeDialog(
            item = item,
            onConfirm = { quantity ->
                viewModel.setAtHome(item.id, quantity)
                homeTarget = null
            },
            onDismiss = { homeTarget = null }
        )
    }

    noteTarget?.let { item ->
        NoteDialog(
            item = item,
            onConfirm = { note ->
                viewModel.setNote(item.id, note)
                noteTarget = null
            },
            onDismiss = { noteTarget = null }
        )
    }
}

@Composable
private fun ShoppingItemCard(
    item: ShoppingItemUi,
    currency: String,
    onToggleBought: (Boolean) -> Unit,
    onSetAtHome: () -> Unit,
    onSetPrice: () -> Unit,
    onSetNote: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = item.isBought,
                    onCheckedChange = onToggleBought
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleSmall,
                        textDecoration = if (item.isBought) TextDecoration.LineThrough else null
                    )
                    Text(
                        buildString {
                            append("Купить: ")
                            append(ShoppingMerger.prettyQuantity(item.toBuy))
                            append(' ')
                            append(item.unitTitle)
                            if (item.atHomeQuantity.signum() > 0) {
                                append(" (дома ")
                                append(ShoppingMerger.prettyQuantity(item.atHomeQuantity))
                                append(' ')
                                append(item.unitTitle)
                                append(')')
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.packQuantity != null) {
                        Text(
                            "Упаковка ${ShoppingMerger.prettyQuantity(item.packQuantity)} ${Units.title(item.packUnit ?: item.unit)}" +
                                " · нужно упаковок: ${item.packsNeeded}" +
                                (item.remainder?.let { " · остаток ${ShoppingMerger.prettyQuantity(it)}" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (item.note.isNotBlank()) {
                        Text(
                            item.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        if (item.actualPrice != null) Money.format(item.actualPrice, currency)
                        else Money.format(item.expectedCost, currency),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    if (item.actualPrice == null) {
                        Text(
                            "ожидаемая",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                androidx.compose.material3.TextButton(onClick = onSetAtHome) { Text("Дома") }
                androidx.compose.material3.TextButton(onClick = onSetPrice) { Text("Цена") }
                androidx.compose.material3.TextButton(onClick = onSetNote) { Text("Заметка") }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Удалить позицию")
                }
            }
        }
    }
}

@Composable
private fun MoneyRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun RecipePickerDialog(
    recipes: List<com.sk.app.data.db.dao.RecipeWithDetails>,
    onAdd: (Long, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var servings by remember { mutableIntStateOf(2) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить из рецепта") },
        text = {
            if (recipes.isEmpty()) {
                Text("В библиотеке пока нет рецептов.")
            } else {
                Column(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    recipes.forEach { with ->
                        androidx.compose.material3.FilterChip(
                            selected = selectedId == with.recipe.id,
                            onClick = {
                                selectedId = with.recipe.id
                                servings = with.recipe.baseServings.coerceAtLeast(1)
                            },
                            label = { Text(with.recipe.name) }
                        )
                    }
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Порции:", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.width(8.dp))
                        androidx.compose.material3.OutlinedButton(
                            onClick = { if (servings > 1) servings-- },
                            modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 40.dp)
                        ) { Text("−") }
                        Text(" $servings ", style = MaterialTheme.typography.titleMedium)
                        androidx.compose.material3.OutlinedButton(
                            onClick = { servings++ },
                            modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 40.dp)
                        ) { Text("+") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { selectedId?.let { onAdd(it, servings) } },
                enabled = selectedId != null
            ) { Text("Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun ManualItemDialog(
    onConfirm: (String, BigDecimal, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf("g") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая позиция") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название") }, singleLine = true)
                OutlinedTextField(value = quantity, onValueChange = { quantity = it.replace(',', '.') }, label = { Text("Количество") }, singleLine = true)
                OutlinedTextField(
                    value = unit,
                    onValueChange = { value ->
                        val code = Units.byCode(value)?.code ?: value.trim()
                        if (Units.isValid(code)) unit = code
                    },
                    label = { Text("Ед. изм.") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val qty = quantity.replace(',', '.').toBigDecimalOrNull() ?: BigDecimal.ONE
                    onConfirm(name, qty, unit)
                },
                enabled = name.isNotBlank()
            ) { Text("Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun ActualPriceDialog(
    item: ShoppingItemUi,
    currency: String,
    onConfirm: (BigDecimal?) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(item.actualPrice?.toPlainString().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Фактическая цена: ${item.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.replace(',', '.') },
                    label = { Text("Цена в магазине, ${Money.symbol(currency)}") },
                    singleLine = true
                )
                item.expectedCost?.let {
                    Text(
                        "Ожидаемая цена: ${Money.format(it, currency)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.toBigDecimalOrNull()) }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun AtHomeDialog(
    item: ShoppingItemUi,
    onConfirm: (BigDecimal) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(ShoppingMerger.prettyQuantity(item.atHomeQuantity)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Сколько есть дома: ${item.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.replace(',', '.') },
                    label = { Text("Количество, ${item.unitTitle}") },
                    singleLine = true
                )
                Text(
                    "Это количество вычтется из необходимого к покупке.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.toBigDecimalOrNull() ?: BigDecimal.ZERO) }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun NoteDialog(
    item: ShoppingItemUi,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(item.note) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Заметка: ${item.name}") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                minLines = 2,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

private fun String.toBigDecimalOrNull(): BigDecimal? =
    runCatching { BigDecimal(this.trim().replace(',', '.')) }.getOrNull()
