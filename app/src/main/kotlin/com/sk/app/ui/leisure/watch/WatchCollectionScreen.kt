package com.sk.app.ui.leisure.watch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.sk.app.domain.MediaCollection
import com.sk.app.domain.MediaFilter
import com.sk.app.domain.MediaSort
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaType
import com.sk.app.ui.common.EmptyState
import com.sk.app.ui.leisure.watchlist.MediaGridCard

/**
 * Коллекция «Что посмотреть?».
 *
 * Фильтры, сортировка и статусы работают поверх локальной базы: всё
 * применяется на устройстве, без обращения к базе TMDB.
 */
@Composable
fun WatchCollectionScreen(
    state: WatchUiState,
    viewModel: WatchViewModel,
    onOpenTitle: (Long) -> Unit,
    modifier: Modifier = Modifier,
    initialWatching: Boolean = false,
    initialFavorites: Boolean = false
) {
    var status by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(if (initialWatching) MediaStatus.WATCHING else null)
    }
    var favoritesOnly by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initialFavorites) }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var filter by remember { mutableStateOf(MediaFilter()) }
    var sort by remember { mutableStateOf(MediaSort.NAME) }
    var ascending by remember { mutableStateOf(true) }
    var showFilter by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }

    val base = when {
        favoritesOnly -> state.favorites
        status != null -> state.titles.filter { it.status == status }
        else -> state.titles
    }
    val items = MediaCollection.apply(
        base,
        filter.copy(query = query),
        sort,
        ascending
    )

    Column(modifier = modifier.fillMaxSize()) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = status == null && !favoritesOnly,
                    onClick = {
                        status = null
                        favoritesOnly = false
                    },
                    label = { Text("Все (${state.titles.size})") }
                )
            }
            items(MediaStatus.entries.toList()) { item ->
                FilterChip(
                    selected = status == item && !favoritesOnly,
                    onClick = {
                        status = item
                        favoritesOnly = false
                    },
                    label = { Text("${item.title} (${state.counts[item] ?: 0})") }
                )
            }
            item {
                FilterChip(
                    selected = favoritesOnly,
                    onClick = {
                        favoritesOnly = !favoritesOnly
                        if (favoritesOnly) status = null
                    },
                    label = { Text("Избранное (${state.favorites.size})") }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Поиск в коллекции") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Очистить")
                        }
                    }
                }
            )
            IconButton(onClick = { showFilter = true }) {
                Icon(Icons.Filled.FilterList, contentDescription = "Фильтры")
            }
            Column {
                IconButton(onClick = { sortOpen = true }) {
                    Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Сортировка")
                }
                DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                    MediaSort.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.title) },
                            onClick = {
                                sort = option
                                sortOpen = false
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(if (ascending) "По убыванию" else "По возрастанию") },
                        onClick = {
                            ascending = !ascending
                            sortOpen = false
                        }
                    )
                }
            }
        }

        if (items.isEmpty()) {
            EmptyState(
                title = "Пока пусто",
                message = "Добавьте фильмы и сериалы через поиск или вручную — " +
                    "карточки останутся в коллекции и будут доступны без сети."
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 120.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items, key = { it.id }) { title ->
                    MediaGridCard(
                        title = title,
                        onClick = { onOpenTitle(title.id) },
                        onFavorite = { viewModel.toggleFavorite(title.id, !title.isFavorite) }
                    )
                }
            }
        }
    }

    if (showFilter) {
        FilterDialog(
            state = state,
            filter = filter,
            onApply = {
                filter = it
                showFilter = false
            },
            onDismiss = { showFilter = false }
        )
    }
}

/**
 * Диалог фильтров коллекции.
 *
 * Фильтры задаются один раз и применяются к локальным данным: год, жанр,
 * тип и оценка.
 */
@Composable
private fun FilterDialog(
    state: WatchUiState,
    filter: MediaFilter,
    onApply: (MediaFilter) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf(filter) }
    val genres = remember(state.titles) { MediaCollection.allGenres(state.titles) }
    val years = remember(state.titles) { MediaCollection.allYears(state.titles) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Фильтры") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Тип",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MediaType.entries.toList()) { type ->
                        FilterChip(
                            selected = type in draft.types,
                            onClick = {
                                val types = if (type in draft.types) {
                                    draft.types - type
                                } else {
                                    draft.types + type
                                }
                                draft = draft.copy(types = types)
                            },
                            label = { Text(type.title) }
                        )
                    }
                }
                Text(
                    text = "Жанр",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(genres) { genre ->
                        FilterChip(
                            selected = genre in draft.genres,
                            onClick = {
                                val selected = draft.genres.any { it.equals(genre, ignoreCase = true) }
                                draft = draft.copy(
                                    genres = if (selected) {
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
                if (years.isNotEmpty()) {
                    Text(
                        text = "Год выпуска: от ${draft.yearFrom ?: years.last()} " +
                            "до ${draft.yearTo ?: years.first()}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(years) { year ->
                            FilterChip(
                                selected = draft.yearFrom == year || draft.yearTo == year,
                                onClick = {
                                    draft = if (draft.yearFrom == year) {
                                        draft.copy(yearFrom = null)
                                    } else {
                                        draft.copy(yearFrom = year)
                                    }
                                },
                                label = { Text(year.toString()) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(draft) }) { Text("Применить") }
        },
        dismissButton = {
            TextButton(onClick = { onDismiss() }) { Text("Отмена") }
        }
    )
}
