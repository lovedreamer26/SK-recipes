package com.sk.app.ui.leisure.watch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.data.omdb.OmdbSearchItem
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.OmdbType
import com.sk.app.ui.common.skViewModel

/**
 * Поиск произведений в базе кино.
 *
 * Строка поиска сверху, под ней — фильтр по типу. В строке поиска понимается
 * и название, и IMDb ID, и вставленная ссылка IMDb: в последнем случае
 * открывается сразу нужная карточка.
 */
@Composable
fun WatchSearchScreen(
    modifier: Modifier = Modifier,
    onOpenWork: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val viewModel = skViewModel(key = "watch-search") { WatchSearchViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = state.query,
            onValueChange = { viewModel.setQuery(it) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            label = { Text("Название, год или IMDb ID") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = state.type == null,
                onClick = { viewModel.setType(null) },
                label = { Text("Все") }
            )
            FilterChip(
                selected = state.type == OmdbType.MOVIE,
                onClick = { viewModel.setType(OmdbType.MOVIE) },
                label = { Text("Фильмы") }
            )
            FilterChip(
                selected = state.type == OmdbType.SERIES,
                onClick = { viewModel.setType(OmdbType.SERIES) },
                label = { Text("Сериалы") }
            )
        }

        if (state.message != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = state.message.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { viewModel.clearMessage() }) {
                    Icon(Icons.Filled.Check, contentDescription = "Понятно")
                }
            }
        }

        when {
            !state.hasKey -> EmptyState(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                title = "Подключите базу кино",
                text = "Чтобы искать произведения и смотреть рейтинги IMDb, нужен " +
                    "бесплатный ключ OMDb. Он вводится в настройках раздела и " +
                    "хранится только на этом устройстве.",
                actionLabel = "Подключить базу кино",
                onAction = onOpenSettings
            )

            state.isSearching -> LoadingState(Modifier.fillMaxWidth().padding(32.dp))

            state.error != null -> EmptyState(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                title = "Поиск не удался",
                text = state.error.orEmpty(),
                actionLabel = "Повторить",
                onAction = { viewModel.retry() }
            )

            state.hint != null -> EmptyState(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                title = "Ничего не нашлось",
                text = state.hint.orEmpty()
            )

            state.results.isEmpty() -> EmptyState(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                title = "Что посмотреть?",
                text = "Введите название фильма или сериала, IMDb ID или вставьте " +
                    "ссылку IMDb — приложение покажет карточку с рейтингом."
            )

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp, end = 16.dp, bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.results, key = { it.imdbID }) { item ->
                    SearchResultCard(
                        item = item,
                        saved = state.saved[item.imdbID],
                        onOpen = { onOpenWork(item.imdbID) },
                        onAdd = { viewModel.addToPlanned(item) },
                        onWatched = { viewModel.markWatched(item) }
                    )
                }
                if (state.canLoadMore) {
                    item {
                        OutlinedButton(
                            onClick = { viewModel.loadMore() },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !state.isLoadingMore
                        ) {
                            Text(if (state.isLoadingMore) "Загрузка…" else "Загрузить ещё")
                        }
                    }
                }
                if (state.totalResults > 0) {
                    item {
                        Text(
                            text = "Найдено: ${state.totalResults}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Карточка результата поиска.
 *
 * Рейтинг IMDb показывается, только если он уже загружен: в самом поиске
 * OMDb рейтингов не отдаёт.
 */
@Composable
private fun SearchResultCard(
    item: OmdbSearchItem,
    saved: MediaTitle?,
    onOpen: () -> Unit,
    onAdd: () -> Unit,
    onWatched: () -> Unit
) {
    val title = saved?.title ?: item.titleRu ?: item.Title
    val year = item.Year.takeIf { it.isNotBlank() }
    val type = if (item.Type.equals("series", ignoreCase = true)) "Сериал" else "Фильм"
    val rating = saved?.imdbRating

    Row(
        modifier = Modifier.fillMaxWidth().clickable { onOpen() },
        verticalAlignment = Alignment.Top
    ) {
        OmdbPoster(
            url = item.Poster,
            title = title,
            modifier = Modifier.width(84.dp).aspectRatio(2f / 3f)
        )
        Column(
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (item.Title.isNotBlank() && item.Title != title) {
                Text(item.Title, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                text = listOfNotNull(year, type).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (rating != null) {
                Text(
                    text = "IMDb: ${formatRating(rating)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = if (saved == null) "IMDb ID: ${item.imdbID}" else "Уже в коллекции",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onAdd,
                    enabled = saved == null,
                    modifier = Modifier.weight(1f)
                ) { Text("Хочу посмотреть") }
                OutlinedButton(
                    onClick = onWatched,
                    enabled = saved == null,
                    modifier = Modifier.weight(1f)
                ) { Text("Посмотрел") }
            }
        }
    }
}

/** Рейтинг IMDb: одна значащая цифра. */
fun formatRating(value: Double): String = String.format(java.util.Locale.ROOT, "%.1f", value)

/** Пустое состояние с действием. */
@Composable
fun EmptyState(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/** Состояние ожидания. */
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(modifier = Modifier.size(32.dp))
        Text(
            text = "Ищу в базе кино…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
