package com.sk.app.ui.recipes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.Money
import com.sk.app.ui.common.CostBadge
import com.sk.app.ui.common.RecipePhoto
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.skViewModel
import com.sk.app.ui.catalogs.CatalogPickerSheet
import com.sk.app.ui.share.ShareActions
import java.math.BigDecimal

private enum class DetailTab(val title: String) {
    INGREDIENTS("Ингредиенты"),
    STEPS("Приготовление"),
    COST("Стоимость")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeDetailScreen(
    recipeId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onCooking: (Long) -> Unit,
    onOpenShoppingList: (Long) -> Unit
) {
    val viewModel = skViewModel(key = "recipe_$recipeId") { RecipeDetailViewModel(it, recipeId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lists by viewModel.shoppingLists.collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current

    var tab by remember { mutableIntStateOf(0) }
    var showDelete by remember { mutableStateOf(false) }
    var showCatalogPicker by remember { mutableStateOf(false) }
    var showShopping by remember { mutableStateOf(false) }
    var showActual by remember { mutableStateOf(false) }
    var showServings by remember { mutableStateOf(false) }
    var costTarget by remember { mutableStateOf<IngredientUi?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.recipe?.name ?: "Рецепт", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    val recipe = state.recipe
                    if (recipe != null) {
                        IconButton(onClick = {
                            viewModel.share { text ->
                                ShareActions.shareText(context, "Рецепт: ${recipe.name}", text)
                            }
                        }) {
                            Icon(Icons.Filled.Share, contentDescription = "Поделиться")
                        }
                        IconButton(onClick = { viewModel.toggleFavorite(recipe.isFavorite) }) {
                            Icon(
                                imageVector = if (recipe.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Избранное",
                                tint = if (recipe.isFavorite) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = { showCatalogPicker = true }) {
                            Icon(Icons.Filled.FolderCopy, contentDescription = "Каталоги")
                        }
                        IconButton(onClick = { onEdit(recipeId) }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Редактировать")
                        }
                        IconButton(onClick = { showDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Удалить")
                        }
                    }
                }
            )
        }
    ) { padding ->
        val recipe = state.recipe
        if (recipe == null) {
            Box(Modifier.fillMaxSize().padding(padding))
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                RecipePhoto(
                    path = recipe.photoPath,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                    cornerRadius = 0.dp,
                    contentDescription = recipe.name
                )
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(recipe.name, style = MaterialTheme.typography.headlineSmall)
                    if (recipe.description.isNotBlank()) {
                        Text(
                            recipe.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.categoryName?.let { CostBadge(it, false) }
                        CostBadge("${state.baseServings} порц.", false)
                        CostBadge("${recipe.prepTimeMinutes + recipe.cookTimeMinutes} мин", false)
                        CostBadge(
                            when (recipe.difficulty) {
                                "easy" -> "Легко"
                                "medium" -> "Средне"
                                else -> "Сложно"
                            },
                            false
                        )
                    }

                    Button(
                        onClick = { onCooking(recipeId) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Начать приготовление", style = MaterialTheme.typography.titleMedium)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { showShopping = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Filled.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("В покупки")
                        }
                        OutlinedButton(
                            onClick = { showServings = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Порции: ${state.servings}")
                        }
                    }
                }
            }

            item {
                TabRow(
                    selectedTabIndex = tab,
                    containerColor = MaterialTheme.colorScheme.background
                ) {
                    DetailTab.entries.forEachIndexed { index, item ->
                        Tab(
                            selected = tab == index,
                            onClick = { tab = index },
                            text = { Text(item.title, style = MaterialTheme.typography.labelLarge) }
                        )
                    }
                }
            }

            when (DetailTab.entries[tab]) {
                DetailTab.INGREDIENTS -> {
                    items(state.ingredients, key = { it.id }) { ingredient ->
                        IngredientRow(
                            ingredient = ingredient,
                            currency = state.currency,
                            onEditCost = { costTarget = ingredient },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                DetailTab.STEPS -> {
                    items(state.steps, key = { it.id }) { step ->
                        StepCard(
                            step = step,
                            currency = state.currency,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                DetailTab.COST -> {
                    item {
                        CostSection(
                            state = state,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }
    }

    if (showCatalogPicker) {
        CatalogPickerSheet(
            selected = state.recipeCatalogIds.toSet(),
            onDismiss = { showCatalogPicker = false },
            onConfirm = { ids ->
                viewModel.setCatalogs(ids.toList())
                showCatalogPicker = false
            }
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Удалить рецепт?") },
            text = { Text("Рецепт и его ингредиенты будут удалены безвозвратно.") },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    viewModel.delete(onBack)
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Отмена") } }
        )
    }

    if (showShopping) {
        ShoppingListChooser(
            lists = lists.map { it.id to it.name },
            onPick = { listId ->
                showShopping = false
                viewModel.addToShoppingList(listId, state.servings)
                onOpenShoppingList(listId)
            },
            onDismiss = { showShopping = false }
        )
    }

    if (showServings) {
        ServingsDialog(
            current = state.servings,
            base = state.baseServings,
            currency = state.currency,
            portionCost = state.portionCost,
            onConfirm = { value ->
                showServings = false
                viewModel.setServings(value)
            },
            onDismiss = { showServings = false }
        )
    }

    if (showActual) {
        ActualResultDialog(
            actualServings = state.actualServings,
            actualCost = state.actualTotalCost,
            currency = state.currency,
            onConfirm = { servings, cost ->
                showActual = false
                viewModel.setActualResult(servings, cost)
            },
            onDismiss = { showActual = false }
        )
    }

    costTarget?.let { ingredient ->
        ManualCostDialog(
            ingredient = ingredient,
            currency = state.currency,
            onConfirm = { value ->
                viewModel.setManualCost(ingredient.id, value)
                costTarget = null
            },
            onDismiss = { costTarget = null }
        )
    }
}

@Composable
private fun IngredientRow(
    ingredient: IngredientUi,
    currency: String,
    onEditCost: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(title = "", modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    ingredient.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    "${ingredient.quantity.toPlainString()} ${ingredient.unitTitle}" +
                        if (ingredient.isOptional) " · по желанию" else "" +
                        if (ingredient.isToTaste) " · по вкусу" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (ingredient.note.isNotBlank()) {
                    Text(
                        ingredient.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (ingredient.isFractionalPiece) {
                    Text(
                        "Дробное количество штук — при необходимости уточните на месте",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    Money.format(ingredient.cost, currency),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (ingredient.hasPrice) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.tertiary
                )
                if (!ingredient.hasPrice) {
                    Text(
                        "нет цены",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                TextButton(onClick = onEditCost) {
                    Text(
                        if (ingredient.manualCost != null) "Сбросить" else "Своя цена",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun StepCard(
    step: StepUi,
    currency: String,
    modifier: Modifier = Modifier
) {
    SectionCard(title = "Шаг ${step.order}. ${step.title}", modifier = modifier) {
        Text(step.description, style = MaterialTheme.typography.bodyLarge)
        if (step.ingredients.isNotEmpty()) {
            HorizontalDivider()
            step.ingredients.forEach { ingredient ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "• ${ingredient.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${ingredient.quantity.toPlainString()} ${ingredient.unitTitle}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (step.timers.isNotEmpty()) {
            HorizontalDivider()
            step.timers.forEach { timer ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${timer.name} — ${timer.durationSeconds / 60} мин ${timer.durationSeconds % 60} с",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun CostSection(state: RecipeDetailUiState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionCard(title = "Себестоимость блюда") {
            CostRow("Сумма стоимости ингредиентов", Money.format(state.totalCost, state.currency))
            CostRow("Стоимость одной порции", Money.format(state.portionCost, state.currency))
            CostRow(
                "Стоимость закупки с нуля",
                if (state.purchaseTotal != null) Money.format(state.purchaseTotal, state.currency) else "—"
            )
            if (!state.isCostComplete) {
                Text(
                    "Расчёт неполный: нет цены у ${state.missingCount} ингредиентов. " +
                        "Укажите цены в базе продуктов или введите свою стоимость.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }

        SectionCard(title = "Фактические расходы") {
            CostRow(
                "Фактически получилось порций",
                state.actualServings?.toString() ?: "—"
            )
            CostRow(
                "Фактическая себестоимость",
                if (state.actualTotalCost != null) Money.format(state.actualTotalCost, state.currency) else "—"
            )
            CostRow(
                "Фактическая стоимость порции",
                if (state.actualPortionCost != null) Money.format(state.actualPortionCost, state.currency) else "—"
            )
        }
    }
}

@Composable
private fun CostRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServingsDialog(
    current: Int,
    base: Int,
    currency: String,
    portionCost: BigDecimal?,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember { mutableIntStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Количество порций") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Базовое количество порций в рецепте: $base",
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconButton(onClick = { if (value > 1) value-- }) {
                        Icon(Icons.Filled.Remove, contentDescription = "Меньше")
                    }
                    Text("$value", style = MaterialTheme.typography.headlineSmall)
                    IconButton(onClick = { value++ }) {
                        Icon(Icons.Filled.Add, contentDescription = "Больше")
                    }
                }
                portionCost?.let {
                    Text(
                        "Стоимость порции: ${Money.format(it, currency)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Text(
                    "Ингредиенты пересчитываются автоматически. Время приготовления не меняется.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(value) }) { Text("Применить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun ActualResultDialog(
    actualServings: Int?,
    actualCost: BigDecimal?,
    currency: String,
    onConfirm: (Int?, BigDecimal?) -> Unit,
    onDismiss: () -> Unit
) {
    var servingsText by remember { mutableStateOf(actualServings?.toString().orEmpty()) }
    var costText by remember { mutableStateOf(actualCost?.toPlainString().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Фактический результат") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = servingsText,
                    onValueChange = { servingsText = it.filter { c -> c.isDigit() } },
                    label = { Text("Фактически получилось порций") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = costText,
                    onValueChange = { costText = it },
                    label = { Text("Фактически потрачено, ${Money.symbol(currency)}") },
                    singleLine = true
                )
                Text(
                    "Фактическая стоимость не изменяет цены в базе продуктов.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(servingsText.toIntOrNull(), Money.parse(costText))
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun ManualCostDialog(
    ingredient: IngredientUi,
    currency: String,
    onConfirm: (BigDecimal?) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(ingredient.manualCost?.toPlainString().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Стоимость: ${ingredient.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Своя стоимость, ${Money.symbol(currency)}") },
                    singleLine = true
                )
                Text(
                    if (ingredient.manualCost != null)
                        "Ручная стоимость имеет приоритет над базой продуктов. Оставьте поле пустым, чтобы вернуться к автоматическому расчёту."
                    else "Ручная стоимость имеет приоритет над базой продуктов.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(Money.parse(text)) }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun ShoppingListChooser(
    lists: List<Pair<Long, String>>,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить в список покупок") },
        text = {
            Column {
                if (lists.isEmpty()) {
                    Text("Списков пока нет. Создайте список в разделе «Покупки».")
                } else {
                    lists.forEach { (id, name) ->
                        TextButton(
                            onClick = { onPick(id) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(name, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
