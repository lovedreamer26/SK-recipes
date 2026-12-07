package com.sk.app.ui.purchases

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.PurchasePriority
import com.sk.app.domain.PurchaseStatus
import com.sk.app.ui.common.skViewModel

/**
 * Список покупок: поиск, фильтры, сортировка и два вида отображения.
 *
 * Фильтрация выполняется в памяти: данных мало, а список реагирует мгновенно.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseItemsScreen(
    catalogId: Long?,
    onBack: () -> Unit,
    onOpenItem: (Long) -> Unit,
    onAddByLink: () -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: PurchaseItemsViewModel = skViewModel { PurchaseItemsViewModel(it.purchases) }
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val visible by viewModel.visible.collectAsStateWithLifecycle()
    val catalogs by viewModel.catalogs.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()

    var showFilters by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }

    // Каталог, заданный при переходе, применяется один раз.
    remember(catalogId) {
        if (catalogId != null) {
            if (catalogId == UNASSIGNED_CATALOG) viewModel.setUnassigned(true)
            else viewModel.setCatalog(catalogId)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when {
                            catalogId == UNASSIGNED_CATALOG -> "Нераспределённые"
                            catalogId != null -> catalogs.firstOrNull { it.id == catalogId }?.title ?: "Покупки"
                            else -> "Запланированные покупки"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = { showFilters = !showFilters }) {
                        Icon(Icons.Filled.FilterList, contentDescription = "Фильтры")
                    }
                    IconButton(onClick = { sortMenu = true }) {
                        Icon(Icons.Filled.SwapVert, contentDescription = "Сортировка")
                    }
                    IconButton(onClick = { viewModel.toggleViewMode() }) {
                        Icon(
                            imageVector = if (viewMode == PurchaseItemsViewModel.Companion.ViewMode.CARDS) {
                                Icons.Filled.ViewAgenda
                            } else {
                                Icons.Filled.ViewCarousel
                            },
                            contentDescription = "Вид списка"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddByLink) {
                Icon(Icons.Filled.Add, contentDescription = "Добавить товар")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedTextField(
                value = filters.query,
                onValueChange = viewModel::setQuery,
                label = { Text("Поиск: название, магазин, артикул, комментарий") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            if (showFilters) {
                FiltersPanel(
                    filters = filters,
                    catalogs = catalogs,
                    onCatalog = viewModel::setCatalog,
                    onUnassigned = viewModel::setUnassigned,
                    onStatus = viewModel::setStatus,
                    onPriority = viewModel::setPriority,
                    onPriceRange = viewModel::setPriceRange,
                    onFavoriteOnly = viewModel::setFavoriteOnly,
                    onReset = viewModel::reset
                )
            }

            if (visible.isEmpty()) {
                EmptyState(text = "Ничего не найдено")
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visible, key = { it.id }) { item ->
                        if (viewMode == PurchaseItemsViewModel.Companion.ViewMode.CARDS) {
                            PurchaseItemCard(item = item, onClick = { onOpenItem(item.id) })
                        } else {
                            PurchaseItemRow(item = item, onClick = { onOpenItem(item.id) })
                        }
                    }
                }
            }
        }

        if (sortMenu) {
            DropdownMenu(
                expanded = sortMenu,
                onDismissRequest = { sortMenu = false }
            ) {
                PurchaseSort.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.title) },
                        onClick = {
                            viewModel.setSort(option)
                            sortMenu = false
                        }
                    )
                }
            }
        }
    }
}

/** Панель фильтров. */
@Composable
private fun FiltersPanel(
    filters: PurchaseFilters,
    catalogs: List<com.sk.app.domain.PurchaseCatalog>,
    onCatalog: (Long?) -> Unit,
    onUnassigned: (Boolean) -> Unit,
    onStatus: (PurchaseStatus?) -> Unit,
    onPriority: (PurchasePriority?) -> Unit,
    onPriceRange: (String, String) -> Unit,
    onFavoriteOnly: (Boolean) -> Unit,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilterChip(
                    selected = filters.onlyUnassigned,
                    onClick = { onUnassigned(!filters.onlyUnassigned) },
                    label = { Text("Нераспределённые") }
                )
            }
            items(catalogs, key = { it.id }) { catalog ->
                FilterChip(
                    selected = filters.catalogId == catalog.id,
                    onClick = { onCatalog(if (filters.catalogId == catalog.id) null else catalog.id) },
                    label = { Text(catalog.title) }
                )
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilterChip(
                    selected = filters.status != null,
                    onClick = { onStatus(if (filters.status != null) null else PurchaseStatus.PLANNING) },
                    label = { Text("Статус: ${filters.status?.title ?: "любой"}") }
                )
            }
            item {
                FilterChip(
                    selected = filters.priority != null,
                    onClick = { onPriority(if (filters.priority != null) null else PurchasePriority.URGENT) },
                    label = { Text("Приоритет: ${filters.priority?.title ?: "любой"}") }
                )
            }
            item {
                FilterChip(
                    selected = filters.onlyFavorite,
                    onClick = { onFavoriteOnly(!filters.onlyFavorite) },
                    label = { Text("Только избранные") }
                )
            }
            item {
                Text(
                    text = "Сбросить",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable(onClick = onReset)
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = filters.minPrice,
                onValueChange = { onPriceRange(it, filters.maxPrice) },
                label = { Text("Цена от") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = filters.maxPrice,
                onValueChange = { onPriceRange(filters.minPrice, it) },
                label = { Text("Цена до") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
