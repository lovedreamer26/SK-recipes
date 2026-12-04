package com.sk.app.ui.recipes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sk.app.data.repo.RecipeListItem
import com.sk.app.domain.Money
import com.sk.app.ui.common.CostBadge
import com.sk.app.ui.common.RecipePhoto

/**
 * Карточка рецепта в виде плитки.
 *
 * Сердце в углу отмечает рецепт как избранный: копия не создаётся, меняется
 * только связь с системным каталогом «Избранное».
 */
@Composable
fun RecipeCardItem(
    item: RecipeListItem,
    currency: String,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onAddToCatalog: (() -> Unit)? = null,
    onRemoveFromCatalog: (() -> Unit)? = null,
    extraMenuItems: List<Pair<String, () -> Unit>> = emptyList()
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
                    RecipeMenu(
                        onExpand = { menuOpen = true },
                        onDuplicate = onDuplicate,
                        onDelete = onDelete,
                        onAddToCatalog = onAddToCatalog,
                        onRemoveFromCatalog = onRemoveFromCatalog,
                        extraMenuItems = extraMenuItems
                    )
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
                    CostBadge(text = "${item.totalTimeMinutes} мин", incomplete = false)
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

/** Компактная строка рецепта. */
@Composable
fun RecipeRowItem(
    item: RecipeListItem,
    currency: String,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onAddToCatalog: (() -> Unit)? = null,
    onRemoveFromCatalog: (() -> Unit)? = null,
    extraMenuItems: List<Pair<String, () -> Unit>> = emptyList()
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
                contentDescription = if (item.isFavorite) "Убрать из избранного" else "В избранное",
                tint = if (item.isFavorite) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        RecipeMenu(
            onExpand = { menuOpen = true },
            onDuplicate = onDuplicate,
            onDelete = onDelete,
            onAddToCatalog = onAddToCatalog,
            onRemoveFromCatalog = onRemoveFromCatalog,
            extraMenuItems = extraMenuItems
        )
    }
}

/** Контекстное меню карточки рецепта. */
@Composable
fun RecipeMenu(
    onExpand: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onAddToCatalog: (() -> Unit)? = null,
    onRemoveFromCatalog: (() -> Unit)? = null,
    extraMenuItems: List<Pair<String, () -> Unit>> = emptyList()
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true; onExpand() }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Ещё")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            extraMenuItems.forEach { (title, action) ->
                DropdownMenuItem(
                    text = { Text(title) },
                    onClick = { open = false; action() }
                )
            }
            if (onAddToCatalog != null) {
                DropdownMenuItem(
                    text = { Text("Добавить в каталог") },
                    onClick = { open = false; onAddToCatalog() }
                )
            }
            if (onRemoveFromCatalog != null) {
                DropdownMenuItem(
                    text = { Text("Убрать из каталога") },
                    onClick = { open = false; onRemoveFromCatalog() }
                )
            }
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

/** Панель фильтров каталога. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiltersSheet(
    state: RecipesUiState,
    onDismiss: () -> Unit,
    onCategory: (Long?) -> Unit,
    onDifficulty: (String?) -> Unit,
    onMaxCost: (java.math.BigDecimal?) -> Unit,
    onMaxTime: (Int?) -> Unit,
    onOnlyCompleteCost: (Boolean) -> Unit,
    onReset: () -> Unit,
    favoritesOnlyAvailable: Boolean = false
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
                onClick = { onOnlyCompleteCost(!state.filter.onlyCompleteCost) },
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

/** Кнопка «Сбросить фильтры» — используется над списком рецептов. */
@Composable
fun ResetFiltersChip(onReset: () -> Unit) {
    AssistChip(
        onClick = onReset,
        label = { Text("Сбросить фильтры") },
        leadingIcon = {
            Icon(
                androidx.compose.material.icons.Icons.Filled.Clear,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        }
    )
}
