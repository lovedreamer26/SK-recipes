package com.sk.app.ui.leisure.watch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sk.app.domain.MediaList
import com.sk.app.domain.MediaListProgressCalculator
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.TmdbType
import com.sk.app.ui.home.SectionAccents

/**
 * Главный экран раздела «Что посмотреть?».
 *
 * Сверху — то, что смотрите сейчас и что запланировано; ниже — витрины
 * TMDB и подборки. Витрины появляются, когда задан ключ; без ключа
 * приложение честно об этом сообщает и продолжает работать офлайн.
 */
@Composable
fun WatchHomeScreen(
    state: WatchUiState,
    browse: BrowseUiState,
    onOpenTitle: (Long) -> Unit,
    onOpenWork: (Int, TmdbType) -> Unit,
    onOpenLists: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            if (!browse.hasKey) {
                TmdbNotice(onOpenSettings = onOpenSettings)
            } else if (browse.error != null) {
                ErrorNotice(text = browse.error.orEmpty(), onRetry = onRefresh)
            }
        }

        if (state.continueWatching.isNotEmpty()) {
            item { ShelfHeader(title = "Продолжить просмотр") }
            item {
                PosterRow(
                    items = state.continueWatching.map { it.toPosterItem() },
                    onClick = { item -> item.titleId?.let(onOpenTitle) }
                )
            }
        }

        if (state.planned.isNotEmpty()) {
            item { ShelfHeader(title = "Хочу посмотреть") }
            item {
                PosterRow(
                    items = state.planned.map { it.toPosterItem() },
                    onClick = { item -> item.titleId?.let(onOpenTitle) }
                )
            }
        }

        if (browse.isLoading && browse.trending.isEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }
        }

        if (browse.popularMovies.isNotEmpty()) {
            item { ShelfHeader(title = "Популярные фильмы") }
            item {
                PosterRow(
                    items = browse.popularMovies.map { it.toPosterItem() },
                    onClick = { item ->
                        val id = item.tmdbId
                        val type = item.tmdbType
                        if (id != null && type != null) onOpenWork(id, type)
                    }
                )
            }
        }

        if (browse.popularSeries.isNotEmpty()) {
            item { ShelfHeader(title = "Популярные сериалы") }
            item {
                PosterRow(
                    items = browse.popularSeries.map { it.toPosterItem() },
                    onClick = { item ->
                        val id = item.tmdbId
                        val type = item.tmdbType
                        if (id != null && type != null) onOpenWork(id, type)
                    }
                )
            }
        }

        if (browse.anime.isNotEmpty()) {
            item { ShelfHeader(title = "Аниме") }
            item {
                PosterRow(
                    items = browse.anime.map { it.toPosterItem() },
                    onClick = { item ->
                        val id = item.tmdbId
                        val type = item.tmdbType
                        if (id != null && type != null) onOpenWork(id, type)
                    }
                )
            }
        }

        if (browse.trending.isNotEmpty()) {
            item { ShelfHeader(title = "Сейчас смотрят") }
            item {
                PosterRow(
                    items = browse.trending.map { it.toPosterItem() },
                    onClick = { item ->
                        val id = item.tmdbId
                        val type = item.tmdbType
                        if (id != null && type != null) onOpenWork(id, type)
                    }
                )
            }
        }

        item {
            ShelfHeader(
                title = "Мои подборки",
                action = {
                    Text(
                        text = "Все",
                        style = MaterialTheme.typography.labelLarge,
                        color = SectionAccents.Leisure,
                        modifier = Modifier.clickable { onOpenLists() }
                    )
                }
            )
        }
        if (state.lists.isEmpty()) {
            item {
                Text(
                    text = "Подборок пока нет. Их можно собрать в разделе «Подборки».",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        } else {
            item {
                PosterRow(
                    items = state.lists.map { list ->
                        PosterItem(
                            key = "list-${list.id}",
                            title = list.name,
                            subtitle = MediaListProgressCalculator.compute(emptyList()).label,
                            posterPath = list.coverPath
                        )
                    },
                    onClick = { onOpenLists() }
                )
            }
        }
    }
}

/**
 * Сообщение о том, что ключ TMDB не задан.
 *
 * Оно не мешает работать с локальной коллекцией: об этом сказано прямо.
 */
@Composable
private fun TmdbNotice(onOpenSettings: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Подключите базу TMDB",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Своя коллекция работает и без сети. Но постеры, описания, " +
                    "сезоны и подборки из интернета появятся, когда вы укажете " +
                    "свой ключ TMDB.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(text = "Указать ключ", modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

/** Сообщение об ошибке с кнопкой повтора. */
@Composable
private fun ErrorNotice(text: String, onRetry: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Не удалось обновить витрины",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onRetry) { Text("Повторить") }
        }
    }
}

/** Карточка подборки для главного экрана. */
@Composable
fun ListCard(
    list: MediaList,
    titles: List<MediaTitle>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = MediaListProgressCalculator.compute(titles)
    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = list.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (list.description.isNotBlank()) {
                Text(
                    text = list.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = progress.label,
                style = MaterialTheme.typography.labelSmall,
                color = SectionAccents.Leisure
            )
        }
    }
}
