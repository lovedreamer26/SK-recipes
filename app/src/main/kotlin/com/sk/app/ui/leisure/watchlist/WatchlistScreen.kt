/*
 * Устаревший экран: раздел «Досуг» заменён на «Что посмотреть?» 2.0
 * (см. ui/leisure/watch). Этот файл оставлен как запасной вариант прежней
 * коллекции: маршрут снят, экран не открывается из навигации.
 */package com.sk.app.ui.leisure.watchlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.InsertChart
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.data.settings.MediaViewMode
import com.sk.app.domain.MediaFilter
import com.sk.app.domain.MediaSort
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaType
import com.sk.app.ui.common.EmptyState
import com.sk.app.ui.common.skViewModel

/**
 * Коллекция «Что посмотреть?».
 *
 * Три вкладки — по статусам просмотра, поиск, фильтры, сортировка и два
 * режима показа: сетка карточек и компактный список.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchlistScreen(
    onBack: () -> Unit,
    onOpenTitle: (Long) -> Unit,
    onCreateTitle: () -> Unit,
    onQuickAdd: () -> Unit,
    onBulkAdd: () -> Unit,
    onRecommend: () -> Unit,
    onImport: () -> Unit,
    onRandom: () -> Unit,
    onStats: () -> Unit,
    onExport: () -> Unit
) {
    val viewModel = skViewModel(key = "watchlist") { WatchlistViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showFilters by remember { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Что посмотреть?") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = onRandom) {
                        Icon(Icons.Filled.Casino, contentDescription = "Что посмотреть сегодня?")
                    }
                    IconButton(onClick = onRecommend) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = "Подобрать тайтлы")
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Ещё")
                        }
                        DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Импорт из ChatGPT") },
                                onClick = { showMoreMenu = false; onImport() }
                            )
                            DropdownMenuItem(
                                text = { Text("Копировать список") },
                                onClick = { showMoreMenu = false; onExport() }
                            )
                            DropdownMenuItem(
                                text = { Text("Статистика") },
                                onClick = { showMoreMenu = false; onStats() }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            Box {
                ExtendedFloatingActionButton(
                    onClick = { showAddMenu = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Добавить") }
                )
                DropdownMenu(
                    expanded = showAddMenu,
                    onDismissRequest = { showAddMenu = false },
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    DropdownMenuItem(
                        text = { Text("Полная карточка") },
                        onClick = { showAddMenu = false; onCreateTitle() }
                    )
                    DropdownMenuItem(
                        text = { Text("Только название") },
                        onClick = { showAddMenu = false; onQuickAdd() }
                    )
                    DropdownMenuItem(
                        text = { Text("Массовое добавление") },
                        onClick = { showAddMenu = false; onBulkAdd() }
                    )
                }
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
                label = { Text("Поиск по названию") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            ScrollableTabRow(
                selectedTabIndex = MediaStatus.entries.indexOf(state.status),
                edgePadding = 12.dp
            ) {
                MediaStatus.entries.forEach { status ->
                    val count = state.counts[status] ?: 0
                    Tab(
                        selected = state.status == status,
                        onClick = { viewModel.setStatus(status) },
                        text = { Text("${status.title} · $count") }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = state.hasFilters,
                    onClick = { showFilters = true },
                    label = { Text("Фильтры") },
                    leadingIcon = { Icon(Icons.Filled.FilterList, contentDescription = null) }
                )
                Box {
                    AssistChip(
                        onClick = { showSort = true },
                        label = { Text(state.sort.title) },
                        leadingIcon = { Icon(Icons.Filled.Sort, contentDescription = null) }
                    )
                    DropdownMenu(expanded = showSort, onDismissRequest = { showSort = false }) {
                        MediaSort.entries.forEach { sort ->
                            DropdownMenuItem(
                                text = { Text(sort.title) },
                                onClick = {
                                    showSort = false
                                    viewModel.setSort(sort)
                                }
                            )
                        }
                        HorizontalDividerItem()
                        DropdownMenuItem(
                            text = { Text(if (state.ascending) "По убыванию" else "По возрастанию") },
                            onClick = {
                                showSort = false
                                viewModel.setSort(state.sort, !state.ascending)
                            }
                        )
                    }
                }
                IconButton(
                    onClick = {
                        viewModel.setViewMode(
                            if (state.viewMode == MediaViewMode.GRID) MediaViewMode.LIST else MediaViewMode.GRID
                        )
                    }
                ) {
                    Icon(
                        imageVector = if (state.viewMode == MediaViewMode.GRID) Icons.Filled.List else Icons.Filled.GridView,
                        contentDescription = if (state.viewMode == MediaViewMode.GRID) "Список" else "Сетка"
                    )
                }
            }

            if (state.hasFilters) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Фильтры применены",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { viewModel.resetFilter() }) { Text("Сбросить") }
                }
            }

            if (state.items.isEmpty()) {
                EmptyState(
                    title = emptyTitle(state.status),
                    message = emptyMessage(state.status),
                    icon = Icons.Filled.Search
                )
            } else if (state.viewMode == MediaViewMode.GRID) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.items, key = { it.id }) { title ->
                        MediaGridCard(
                            title = title,
                            onClick = { onOpenTitle(title.id) },
                            onFavorite = { viewModel.toggleFavorite(title.id, !title.isFavorite) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.items, key = { it.id }) { title ->
                        MediaListRow(title = title, onClick = { onOpenTitle(title.id) })
                    }
                }
            }
        }
    }

    if (showFilters) {
        FilterDialog(
            state = state,
            onApply = { viewModel.setFilter(it) },
            onDismiss = { showFilters = false }
        )
    }
}

/** Разделитель внутри выпадающего меню. */
@Composable
private fun HorizontalDividerItem() {
    androidx.compose.material3.HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
private fun emptyTitle(status: MediaStatus): String = when (status) {
    MediaStatus.WATCHED -> "Здесь пока пусто"
    MediaStatus.PLANNED -> "Пока не запланировано"
    MediaStatus.WATCHING -> "Сейчас ничего не смотрите"
    MediaStatus.DEFERRED -> "Отложенных нет"
    MediaStatus.DROPPED -> "Брошенных нет"
}

@Composable
private fun emptyMessage(status: MediaStatus): String = when (status) {
    MediaStatus.WATCHED -> "Добавьте то, что уже посмотрели, — с оценкой и комментарием."
    MediaStatus.PLANNED -> "Добавьте фильмы и сериалы, которые хотите посмотреть. Можно списком."
    MediaStatus.WATCHING -> "Перенесите сюда то, что смотрите сейчас, и отмечайте серии."
    MediaStatus.DEFERRED -> "Отложите то, к чему вернётесь позже."
    MediaStatus.DROPPED -> "Отметьте то, что не стали досматривать."
}

/** Диалог фильтров: тип, жанр, годы, оценка, избранное. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterDialog(
    state: WatchlistUiState,
    onApply: (MediaFilter) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf(state.filter) }
    var yearFrom by remember { mutableStateOf(state.filter.yearFrom?.toString().orEmpty()) }
    var yearTo by remember { mutableStateOf(state.filter.yearTo?.toString().orEmpty()) }
    var minRating by remember { mutableStateOf(state.filter.minRating) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Фильтры") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Тип произведения", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MediaType.entries.toList()) { type ->
                        FilterChip(
                            selected = type in draft.types,
                            onClick = {
                                draft = draft.copy(
                                    types = if (type in draft.types) draft.types - type else draft.types + type
                                )
                            },
                            label = { Text(type.title) }
                        )
                    }
                }
                if (state.genres.isNotEmpty()) {
                    Text("Жанр", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.genres) { genre ->
                            FilterChip(
                                selected = draft.genres.any { it.equals(genre, ignoreCase = true) },
                                onClick = {
                                    draft = draft.copy(
                                        genres = if (draft.genres.any { it.equals(genre, ignoreCase = true) }) {
                                            draft.genres.filterNot { it.equals(genre, ignoreCase = true) }.toSet()
                                        } else {
                                            draft.genres + genre
                                        }
                                    )
                                },
                                label = { Text(genre) }
                            )
                        }
                    }
                }
                Text("Год выпуска: с … по …", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = yearFrom,
                        onValueChange = { yearFrom = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("с") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = yearTo,
                        onValueChange = { yearTo = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("по") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Оценка не ниже", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items((1..10).toList()) { value ->
                        FilterChip(
                            selected = minRating == value,
                            onClick = { minRating = if (minRating == value) null else value },
                            label = { Text("$value") }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Switch(
                        checked = draft.favoriteOnly,
                        onCheckedChange = { draft = draft.copy(favoriteOnly = it) }
                    )
                    Text(
                        text = "  Только избранное",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(
                        draft.copy(
                            yearFrom = yearFrom.toIntOrNull(),
                            yearTo = yearTo.toIntOrNull(),
                            minRating = minRating
                        )
                    )
                    onDismiss()
                }
            ) { Text("Применить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
