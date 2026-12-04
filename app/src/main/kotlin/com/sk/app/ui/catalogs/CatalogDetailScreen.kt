package com.sk.app.ui.catalogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.data.repo.RecipeListItem
import com.sk.app.data.settings.RecipeSort
import com.sk.app.data.settings.RecipeViewMode
import com.sk.app.domain.Catalog
import com.sk.app.ui.common.EmptyState
import com.sk.app.ui.common.RecipePhoto
import com.sk.app.ui.common.skViewModel
import com.sk.app.ui.recipes.FiltersSheet
import com.sk.app.ui.recipes.RecipeCardItem
import com.sk.app.ui.recipes.RecipeRowItem
import com.sk.app.ui.recipes.RecipesViewModel
import kotlinx.coroutines.launch

/**
 * Экран каталога: рецепты одного каталога.
 *
 * Поиск, фильтры и сортировка работают внутри каталога. Рецепт можно перенести
 * в другой каталог или убрать, не удаляя его из остальных.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogDetailScreen(
    catalogId: String,
    currency: String,
    onBack: () -> Unit,
    onOpenRecipe: (Long) -> Unit,
    onCreateRecipe: () -> Unit,
    onOpenCooking: (Long) -> Unit,
    onEditCatalog: () -> Unit,
    onExportCatalog: () -> Unit
) {
    val viewModel = skViewModel(key = "catalog_$catalogId") { RecipesViewModel(it, catalogId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var showFilters by remember { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<RecipeListItem?>(null) }
    var orphanTarget by remember { mutableStateOf<RecipeListItem?>(null) }
    var orphanCatalogs by remember { mutableStateOf<List<Catalog>>(emptyList()) }
    val catalog by viewModel.catalogInfo.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                title = {
                    Text(
                        text = catalog?.name ?: "Каталог",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    IconButton(onClick = { showSort = true }) {
                        Icon(Icons.Filled.Sort, contentDescription = "Сортировка")
                    }
                    IconButton(onClick = { showFilters = true }) {
                        Icon(Icons.Filled.FilterList, contentDescription = "Фильтры")
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Ещё")
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Изменить каталог") },
                                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onEditCatalog()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Экспортировать в файл") },
                                leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onExportCatalog()
                                }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddSheet = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Добавить рецепт") }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val current = catalog
            if (current != null) {
                CatalogHeader(current)
            }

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
                    androidx.compose.material3.AssistChip(
                        onClick = viewModel::resetFilters,
                        label = { Text("Сбросить фильтры") },
                        leadingIcon = {
                            Icon(Icons.Filled.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.items.isEmpty() && !state.isLoading) {
                    item {
                        if (state.totalCount == 0) {
                            EmptyState(
                                title = "В каталоге пусто",
                                message = "Добавьте рецепты из других каталогов или создайте новый.",
                                icon = Icons.Filled.Favorite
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
                        val onRemove: () -> Unit = {
                            scope.launch {
                                val others = viewModel.catalogsOf(item.id).filter { it.id != catalogId }
                                if (others.isEmpty()) {
                                    orphanTarget = item
                                    orphanCatalogs = viewModel.otherCatalogsOf(item.id)
                                } else {
                                    viewModel.removeFromCatalog(item.id)
                                }
                            }
                        }
                        if (state.viewMode == RecipeViewMode.CARDS) {
                            RecipeCardItem(
                                item = item,
                                currency = currency,
                                onClick = { onOpenRecipe(item.id) },
                                onToggleFavorite = { viewModel.toggleFavorite(item) },
                                onDuplicate = { viewModel.duplicateRecipe(item.id) },
                                onDelete = { deleteTarget = item },
                                onAddToCatalog = { showAddSheet = true },
                                onRemoveFromCatalog = onRemove,
                                extraMenuItems = listOf("Готовить" to { onOpenCooking(item.id) })
                            )
                        } else {
                            RecipeRowItem(
                                item = item,
                                currency = currency,
                                onClick = { onOpenRecipe(item.id) },
                                onToggleFavorite = { viewModel.toggleFavorite(item) },
                                onDuplicate = { viewModel.duplicateRecipe(item.id) },
                                onDelete = { deleteTarget = item },
                                onAddToCatalog = { showAddSheet = true },
                                onRemoveFromCatalog = onRemove,
                                extraMenuItems = listOf("Готовить" to { onOpenCooking(item.id) })
                            )
                        }
                    }
                }
            }
        }
    }

    // ---- сортировка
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
                    }
                }
            }
        }
    }

    // ---- фильтры
    if (showFilters) {
        FiltersSheet(
            state = state,
            onDismiss = { showFilters = false },
            onCategory = viewModel::setCategory,
            onDifficulty = viewModel::setDifficulty,
            onMaxCost = viewModel::setMaxPortionCost,
            onMaxTime = viewModel::setMaxTime,
            onOnlyCompleteCost = viewModel::setOnlyCompleteCost,
            onReset = viewModel::resetFilters
        )
    }

    // ---- добавление рецептов
    if (showAddSheet) {
        AddRecipesSheet(
            catalogId = catalogId,
            onDismiss = { showAddSheet = false },
            onCreateNew = {
                showAddSheet = false
                onCreateRecipe()
            },
            onAdd = { ids ->
                ids.forEach { viewModel.addToCatalog(it, catalogId) }
                showAddSheet = false
                scope.launch {
                    snackbar.showSnackbar("Добавлено рецептов: ${ids.size}")
                }
            }
        )
    }

    // ---- удаление рецепта
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Удалить рецепт?") },
            text = {
                Text("«${target.name}» будет удалён из всех каталогов безвозвратно.")
            },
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

    // ---- рецепт, который больше нигде не числится
    orphanTarget?.let { target ->
        var chosen by remember(target.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { orphanTarget = null },
            title = { Text("Куда перенести рецепт?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "«${target.name}» больше не числится ни в одном каталоге. " +
                            "Рецептов без каталога не бывает — выберите другой каталог " +
                            "или удалите рецепт."
                    )
                    orphanCatalogs.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { chosen = option.id }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = chosen == option.id,
                                onCheckedChange = { chosen = option.id }
                            )
                            Text(option.name, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val fallback = chosen
                    if (fallback != null) {
                        viewModel.removeFromCatalog(target.id, fallbackCatalogId = fallback)
                    } else {
                        viewModel.removeFromCatalog(target.id, deleteRecipe = true)
                    }
                    orphanTarget = null
                }) { Text(if (chosen == null) "Удалить рецепт" else "Перенести") }
            },
            dismissButton = {
                TextButton(onClick = { orphanTarget = null }) { Text("Отмена") }
            }
        )
    }
}

/** Шапка каталога: обложка, описание, количество рецептов. */
@Composable
private fun CatalogHeader(catalog: Catalog) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RecipePhoto(
            path = catalog.effectiveCover,
            modifier = Modifier.size(76.dp),
            cornerRadius = 14.dp,
            contentDescription = catalog.name
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = pluralRecipes(catalog.recipeCount),
                style = MaterialTheme.typography.titleSmall
            )
            if (catalog.description.isNotBlank()) {
                Text(
                    text = catalog.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
