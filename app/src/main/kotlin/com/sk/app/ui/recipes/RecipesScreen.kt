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
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.data.repo.RecipeListItem
import com.sk.app.data.settings.RecipeSort
import com.sk.app.data.settings.RecipeViewMode
import com.sk.app.domain.Money
import com.sk.app.ui.common.CostBadge
import com.sk.app.ui.common.EmptyState
import com.sk.app.ui.common.RecipePhoto
import com.sk.app.ui.common.skViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipesScreen(
    currency: String,
    onOpenRecipe: (Long) -> Unit,
    onCreateRecipe: () -> Unit,
    onOpenCooking: (Long) -> Unit
) {
    val viewModel = skViewModel { RecipesViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showFilters by remember { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<RecipeListItem?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Рецепты") },
                actions = {
                    IconButton(onClick = { showSort = true }) {
                        Icon(Icons.Filled.Sort, contentDescription = "Сортировка")
                    }
                    IconButton(onClick = { showFilters = true }) {
                        Icon(Icons.Filled.FilterList, contentDescription = "Фильтры")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedTextField(
                value = state.filter.query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.filter.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Очистить")
                        }
                    }
                },
                placeholder = { Text("Название, ингредиент, тег…") }
            )

            if (viewModel.hasActiveFilters()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = { viewModel.resetFilters() },
                        label = { Text("Сбросить фильтры") },
                        leadingIcon = { Icon(Icons.Filled.Clear, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.items.isEmpty() && !state.isLoading) {
                    item {
                        if (state.totalCount == 0) {
                            EmptyState(
                                title = "Пока нет рецептов",
                                message = "Создайте первый рецепт вручную или получите его от ChatGPT.",
                                icon = Icons.Filled.Kitchen
                            ) {
                                TextButton(onClick = onCreateRecipe) { Text("Создать рецепт") }
                            }
                        } else {
                            EmptyState(
                                title = "Ничего не найдено",
                                message = "Измените запрос или сбросьте фильтры.",
                                icon = Icons.Filled.Search
                            )
                        }
                    }
                } else {
                    items(state.items, key = { it.id }) { item ->
                        if (state.viewMode == RecipeViewMode.CARDS) {
                            RecipeCardItem(
                                item = item,
                                currency = currency,
                                onClick = { onOpenRecipe(item.id) },
                                onToggleFavorite = { viewModel.toggleFavorite(item) },
                                onDuplicate = { viewModel.duplicateRecipe(item.id) },
                                onDelete = { deleteTarget = item }
                            )
                        } else {
                            RecipeRowItem(
                                item = item,
                                currency = currency,
                                onClick = { onOpenRecipe(item.id) },
                                onToggleFavorite = { viewModel.toggleFavorite(item) },
                                onDuplicate = { viewModel.duplicateRecipe(item.id) },
                                onDelete = { deleteTarget = item }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSort) {
        ModalBottomSheet(onDismissRequest = { showSort = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Сортировка", style = MaterialTheme.typography.titleMedium)
                RecipeSort.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.setSort(option)
                                showSort = false
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = state.sort == option,
                            onClick = {
                                viewModel.setSort(option)
                                showSort = false
                            },
                            label = { Text(option.title) }
                        )
                        Spacer(Modifier.width(8.dp))
                        if (state.sort == option) {
                            Text(
                                text = if (state.ascending) "по возрастанию" else "по убыванию",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showFilters) {
        FiltersSheet(
            state = state,
            onDismiss = { showFilters = false },
            onCategory = viewModel::setCategory,
            onFavorites = viewModel::toggleFavoritesOnly,
            onDifficulty = viewModel::setDifficulty,
            onMaxCost = viewModel::setMaxPortionCost,
            onMaxTime = viewModel::setMaxTime,
            onOnlyComplete = viewModel::setOnlyCompleteCost,
            onReset = viewModel::resetFilters
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Удалить рецепт?") },
            text = { Text("«${target.name}» будет удалён безвозвратно.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteRecipe(target.id)
                    deleteTarget = null
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun RecipeCardItem(
    item: RecipeListItem,
    currency: String,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            Box {
                RecipePhoto(
                    path = item.photoPath,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp),
                    cornerRadius = 0.dp,
                    contentDescription = item.name
                )
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Icon(
                        imageVector = if (item.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (item.isFavorite) "Убрать из избранного" else "В избранное",
                        tint = if (item.isFavorite) MaterialTheme.colorScheme.tertiary
                        else MaterialTheme.colorScheme.surface
                    )
                }
                Box(modifier = Modifier.align(Alignment.BottomStart)) {
                    RecipeMenu(onExpand = { menuOpen = true }, onDuplicate = onDuplicate, onDelete = onDelete)
                }
            }

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item.categoryName?.let {
                        CostBadge(text = it, incomplete = false)
                    }
                    CostBadge(
                        text = "${item.totalTimeMinutes} мин",
                        incomplete = false
                    )
                    CostBadge(text = "${item.baseServings} порц.", incomplete = false)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CostBadge(
                        text = "Блюдо: ${Money.formatShort(item.totalCost, currency)}",
                        incomplete = !item.isCostComplete
                    )
                    CostBadge(
                        text = "Порция: ${Money.formatShort(item.portionCost, currency)}",
                        incomplete = !item.isCostComplete
                    )
                }
                if (!item.isCostComplete) {
                    Text(
                        text = "Расчёт неполный: нет цены у ${item.missingPrices} ингр.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun RecipeRowItem(
    item: RecipeListItem,
    currency: String,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RecipePhoto(
            path = item.photoPath,
            modifier = Modifier.size(64.dp),
            cornerRadius = 12.dp,
            contentDescription = item.name
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${item.totalTimeMinutes} мин · ${item.baseServings} порц. · " +
                    Money.formatShort(item.portionCost, currency) + " / порция",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!item.isCostComplete) {
                Text(
                    text = "неполный расчёт",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (item.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = null,
                tint = if (item.isFavorite) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        RecipeMenu(onExpand = { menuOpen = true }, onDuplicate = onDuplicate, onDelete = onDelete)
    }
}

@Composable
private fun RecipeMenu(onExpand: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true; onExpand() }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Ещё")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Дублировать") },
                leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                onClick = { open = false; onDuplicate() }
            )
            DropdownMenuItem(
                text = { Text("Удалить") },
                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                onClick = { open = false; onDelete() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FiltersSheet(
    state: RecipesUiState,
    onDismiss: () -> Unit,
    onCategory: (Long?) -> Unit,
    onFavorites: () -> Unit,
    onDifficulty: (String?) -> Unit,
    onMaxCost: (java.math.BigDecimal?) -> Unit,
    onMaxTime: (Int?) -> Unit,
    onOnlyComplete: (Boolean) -> Unit,
    onReset: () -> Unit
) {
    var maxCostText by remember { mutableStateOf(state.filter.maxPortionCost?.toPlainString().orEmpty()) }
    var maxTimeText by remember { mutableStateOf(state.filter.maxTimeMinutes?.toString().orEmpty()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Фильтры", style = MaterialTheme.typography.titleMedium)

            Text("Категория", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.filter.categoryId == null,
                    onClick = { onCategory(null) },
                    label = { Text("Все") }
                )
                FilterChip(
                    selected = state.filter.onlyFavorites,
                    onClick = { onFavorites() },
                    label = { Text("Избранное") },
                    leadingIcon = { Icon(Icons.Filled.Favorite, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.categories) { category ->
                    FilterChip(
                        selected = state.filter.categoryId == category.id,
                        onClick = {
                            onCategory(if (state.filter.categoryId == category.id) null else category.id)
                        },
                        label = { Text(category.name) }
                    )
                }
            }

            Text("Сложность", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("easy" to "Легко", "medium" to "Средне", "hard" to "Сложно").forEach { (value, title) ->
                    FilterChip(
                        selected = state.filter.difficulty == value,
                        onClick = { onDifficulty(if (state.filter.difficulty == value) null else value) },
                        label = { Text(title) }
                    )
                }
            }

            OutlinedTextField(
                value = maxCostText,
                onValueChange = {
                    maxCostText = it
                    onMaxCost(Money.parse(it))
                },
                label = { Text("Максимальная цена порции") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = maxTimeText,
                onValueChange = {
                    maxTimeText = it
                    onMaxTime(it.trim().toIntOrNull())
                },
                label = { Text("Максимальное время, мин") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            FilterChip(
                selected = state.filter.onlyCompleteCost,
                onClick = { onOnlyComplete(!state.filter.onlyCompleteCost) },
                label = { Text("Только с полным расчётом") }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { onReset(); onDismiss() }) { Text("Сбросить") }
                TextButton(onClick = onDismiss) { Text("Готово") }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
