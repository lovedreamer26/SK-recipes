package com.sk.app.ui.leisure.watch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sk.app.domain.TmdbType
import com.sk.app.ui.common.EmptyState
import com.sk.app.ui.leisure.watchlist.MediaGridCard
import com.sk.app.ui.leisure.watchlist.MediaListRow
import com.sk.app.domain.MediaTitle

/**
 * Поиск по базе TMDB.
 *
 * Запрос уходит после паузы в наборе: так приложение не спрашивает базу
 * на каждую букву. Тип произведения меняется прямо во время поиска.
 */
@Composable
fun WatchSearchScreen(
    browse: BrowseUiState,
    viewModel: WatchBrowseViewModel,
    onOpenWork: (Int, TmdbType) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        OutlinedTextField(
            value = browse.query,
            onValueChange = { viewModel.setQuery(it) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            singleLine = true,
            label = { Text("Найти фильм или сериал") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (browse.query.isNotEmpty()) {
                    IconButton(onClick = { viewModel.setQuery("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Очистить")
                    }
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = browse.type == null,
                onClick = { viewModel.setType(null) },
                label = { Text("Все") }
            )
            FilterChip(
                selected = browse.type == TmdbType.MOVIE,
                onClick = { viewModel.setType(TmdbType.MOVIE) },
                label = { Text("Фильмы") }
            )
            FilterChip(
                selected = browse.type == TmdbType.TV,
                onClick = { viewModel.setType(TmdbType.TV) },
                label = { Text("Сериалы") }
            )
        }

        when {
            browse.isSearching -> Row(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(26.dp))
            }

            browse.error != null -> EmptyState(
                title = "Поиск не удался",
                message = browse.error.orEmpty(),
                action = {
                    androidx.compose.material3.TextButton(onClick = { viewModel.retry() }) {
                        Text("Повторить")
                    }
                }
            )

            browse.query.isBlank() -> EmptyState(
                title = "Что посмотреть?",
                message = "Введите название — поиск идёт по базе TMDB. " +
                    "Подсказки появляются по мере набора."
            )

            browse.searchResults.isEmpty() -> EmptyState(
                title = "Ничего не найдено",
                message = "Попробуйте другое название или другой тип произведения."
            )

            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 120.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(browse.searchResults, key = { "${it.tmdbType.code}-${it.tmdbId}" }) { work ->
                    Column(
                        modifier = Modifier.clickable { onOpenWork(work.tmdbId, work.tmdbType) },
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TmdbPoster(
                            path = work.posterPath,
                            title = work.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                        )
                        Text(
                            text = work.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOfNotNull(
                                work.year?.toString(),
                                work.mediaType.title.lowercase(),
                                work.voteAverage?.let { String.format(java.util.Locale.ROOT, "%.1f", it) }
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/** Строка локального произведения с постером — используется в списках. */
@Composable
fun LocalTitleRow(title: MediaTitle, onClick: () -> Unit) {
    MediaListRow(title = title, onClick = onClick)
}
