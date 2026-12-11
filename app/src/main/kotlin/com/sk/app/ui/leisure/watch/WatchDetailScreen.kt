package com.sk.app.ui.leisure.watch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import com.sk.app.domain.GenreLocale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.OmdbWork
import com.sk.app.ui.common.appContainer
import com.sk.app.ui.common.openExternalUrl
import com.sk.app.ui.common.skViewModel
import com.sk.app.ui.leisure.watchlist.MediaPoster

/**
 * Подробная карточка произведения из базы кино.
 *
 * Рейтинг IMDb — главный и самый заметный: он выводится крупно. Оценки
 * Rotten Tomatoes и Metacritic показываются, только если база их отдала.
 * Отсутствующие данные не выдумываются — вместо них либо ничего нет, либо
 * нейтральная надпись «Нет данных».
 */
@Composable
fun WatchOmdbDetailScreen(
    imdbId: String,
    modifier: Modifier = Modifier
) {
    val viewModel = skViewModel(key = "watch-omdb-detail") { WatchOmdbDetailViewModel(it) }
    val work by viewModel.work.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(imdbId) { viewModel.load(imdbId) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (busy && work == null) {
            LoadingState(Modifier.fillMaxWidth().padding(32.dp))
            return@Column
        }

        if (error != null && work == null) {
            EmptyState(
                modifier = Modifier.fillMaxWidth(),
                title = "Карточка не открылась",
                text = error.orEmpty(),
                actionLabel = "Повторить",
                onAction = { viewModel.load(imdbId, forceRefresh = true) }
            )
            return@Column
        }

        val current: OmdbWork = work ?: return@Column

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            OmdbPoster(
                url = current.posterUrl,
                title = current.title,
                modifier = Modifier.width(120.dp).aspectRatio(2f / 3f)
            )
            Column(
                modifier = Modifier.weight(1f).padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = current.titleRu ?: current.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (current.titleRu != null && current.titleRu != current.title) {
                    Text(current.title, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    text = listOfNotNull(
                        current.year?.toString(),
                        current.type.title.lowercase(),
                        current.released
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ImdbRating(current)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.load(imdbId, forceRefresh = true) }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Обновить данные")
                    }
                    Text(
                        text = "Обновить",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { viewModel.addToPlanned() }) { Text("Хочу посмотреть") }
            OutlinedButton(onClick = { viewModel.markWatched() }) { Text("Посмотрел") }
        }

        if (message != null) {
            Text(
                text = message.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        current.summaryRu?.let { InfoRow("Краткая справка Wikidata", it) }
        if (current.plot.isNotBlank()) {
            Text("Сюжет из OMDb", style = MaterialTheme.typography.labelLarge)
            Text(
                text = current.plot,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        InfoRow("Жанры", current.genres.joinToString(", ", transform = GenreLocale::russian).ifBlank { null })
        InfoRow("Продолжительность", current.runtimeMinutes?.let { "$it мин" } ?: current.runtimeText)
        InfoRow("Режиссёр", current.director)
        InfoRow("Актёры", current.actors)
        InfoRow("Возрастной рейтинг", current.rated)
        InfoRow("Дата выхода", current.released)
        InfoRow("Rotten Tomatoes", current.rottenTomatoes)
        InfoRow("Metacritic", current.metascore)
        InfoRow(
            "Сезоны и серии",
            when {
                current.totalSeasons == null -> null
                current.totalEpisodes == null -> "${current.totalSeasons} сезонов"
                else -> "${current.totalSeasons} сезонов, ${current.totalEpisodes} серий"
            }
        )
        InfoRow("IMDb ID", current.imdbId)

        OutlinedButton(
            onClick = { current.imdbUrl?.let { openExternalUrl(context, it) } },
            enabled = current.imdbUrl != null
        ) { Text("Открыть на IMDb") }
    }
}

/**
 * Рейтинг IMDb — самый заметный рейтинг карточки.
 */
@Composable
private fun ImdbRating(work: OmdbWork) {
    val rating = work.imdbRating
    if (rating == null) {
        Text(
            text = "Рейтинг IMDb: нет данных",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    Column {
        Text(
            text = formatRating(rating),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "рейтинг IMDb" + (work.imdbVotes?.let { " · $it голосов" } ?: ""),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Строка «параметр — значение».
 *
 * Если значения нет, показывается нейтральная надпись «Нет данных», если
 * такая надпись предусмотрена.
 */
@Composable
private fun InfoRow(label: String, value: String?, note: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value?.takeIf { it.isNotBlank() } ?: note ?: "Нет данных",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * Подробная карточка произведения из личной коллекции.
 *
 * Показывает личные данные пользователя — оценку, комментарий, статус — и
 * данные базы кино, если карточка с ними связана.
 */
@Composable
fun WatchTitleDetailScreen(
    titleId: Long,
    onOpenWork: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val container = appContainer()
    val title by container.media.observe(titleId).collectAsStateWithLifecycle(initialValue = null)
    val listViewModel = skViewModel(key = "watch-mylist") { WatchMyListViewModel(it) }
    val context = LocalContext.current

    val current: MediaTitle = title ?: return
    var editing by remember(titleId) { mutableStateOf(false) }
    var suggestedTitle by remember(titleId) { mutableStateOf<String?>(null) }
    LaunchedEffect(current.imdbId) {
        suggestedTitle = current.imdbId?.let { container.movieSearch.russianTitle(it) }
    }
    if (editing) {
        var name by remember { mutableStateOf(current.title) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Название в медиатеке") },
            text = {
                Column {
                    OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Название") })
                    suggestedTitle?.takeIf { it != name }?.let { suggestion ->
                        TextButton(onClick = { name = suggestion }) { Text("Использовать: $suggestion") }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    listViewModel.rename(titleId, name)
                    editing = false
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Отмена") } }
        )
    }


    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            MediaPoster(
                path = current.posterPath,
                title = current.title,
                modifier = Modifier.width(120.dp).aspectRatio(2f / 3f)
            )
            Column(
                modifier = Modifier.weight(1f).padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = current.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                current.originalTitle?.takeIf { it != current.title }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                Text(
                    text = listOfNotNull(
                        current.year?.toString(),
                        current.type.title.lowercase()
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                current.imdbRating?.let {
                    Text(
                        text = "IMDb: ${formatRating(it)}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "Статус: ${current.status.title}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (current.imdbId != null) {
                OutlinedButton(onClick = { onOpenWork(current.imdbId) }) { Text("Карточка в базе") }
            }
            if (current.status != MediaStatus.WATCHED) {
                Button(onClick = { listViewModel.markWatched(current.id) }) { Text("Посмотрел") }
            } else {
                OutlinedButton(onClick = { listViewModel.returnToPlanned(current.id) }) {
                    Text("Вернуть в планы")
                }
            }
        }

        OutlinedButton(onClick = { editing = true }) { Text("Изменить название") }
        if (current.status == MediaStatus.PLANNED) {
            OutlinedButton(onClick = { listViewModel.markWatching(titleId) }) { Text("В процессе") }
        }
        if (current.description.isNotBlank()) {
            Text(
                text = current.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        InfoRow("Жанры", current.genres.joinToString(", ", transform = GenreLocale::russian).ifBlank { null })
        InfoRow("Режиссёр", current.director)
        InfoRow("Актёры", current.actors)
        InfoRow("Моя оценка", current.rating?.let { "$it из 10" })
        InfoRow("Мой комментарий", current.comment.takeIf { it.isNotBlank() })
        MediaTierButton(current)
        current.importedRewatchCount?.let { Text("Повторные просмотры по импорту: $it") }
        DiaryTitleSection(current)
        InfoRow("Rotten Tomatoes", current.rottenTomatoes)
        InfoRow("Metacritic", current.metascore)
        InfoRow("IMDb ID", current.imdbId)

        if (current.imdbUrl != null) {
            OutlinedButton(onClick = { openExternalUrl(context, current.imdbUrl) }) {
                Text("Открыть на IMDb")
            }
        }
    }
}
