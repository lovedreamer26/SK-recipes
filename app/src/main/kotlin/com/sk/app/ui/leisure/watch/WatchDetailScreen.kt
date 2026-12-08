package com.sk.app.ui.leisure.watch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.sk.app.domain.MediaEpisode
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.MediaWork
import com.sk.app.domain.TmdbType
import com.sk.app.ui.common.EmptyState
import com.sk.app.ui.common.appContainer
import com.sk.app.ui.home.SectionAccents
import com.sk.app.ui.leisure.watchlist.MediaPoster
import kotlinx.coroutines.launch

/**
 * Карточка произведения.
 *
 * Локальная карточка показывает личные данные: статус, оценку, прогресс
 * и отметки о просмотре. Карточка из базы TMDB — описание, актёров, сезоны,
 * похожие и франшизу.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchDetailScreen(
    titleId: Long?,
    tmdbId: Int?,
    tmdbType: TmdbType?,
    onBack: () -> Unit,
    onOpenTitle: (Long) -> Unit,
    onOpenWork: (Int, TmdbType) -> Unit,
    onOpenLists: () -> Unit
) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    val viewModel = androidx.lifecycle.viewmodel.compose.viewModel<WatchDetailViewModel>()
    val mainViewModel = androidx.lifecycle.viewmodel.compose.viewModel<WatchViewModel>()

    val local by remember(titleId) {
        if (titleId != null) container.media.observe(titleId) else kotlinx.coroutines.flow.flowOf(null)
    }.collectAsStateWithLifecycle(initialValue = null)
    val work by viewModel.work.collectAsStateWithLifecycle()
    val similar by viewModel.similar.collectAsStateWithLifecycle()
    val parts by viewModel.parts.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()

    var seasonSheet by remember { mutableStateOf<Int?>(null) }
    var addToListFor by remember { mutableStateOf<Long?>(null) }
    var listsMenuOpen by remember { mutableStateOf(false) }

    val localTitle = local
    val effectiveWork = work ?: localTitle?.let { title ->
        MediaWork(
            tmdbId = title.tmdbId ?: 0,
            tmdbType = title.tmdbType ?: TmdbType.MOVIE,
            title = title.title,
            originalTitle = title.originalTitle,
            year = title.year,
            overview = title.description,
            genres = title.genres,
            runtime = title.runtime,
            voteAverage = title.voteAverage,
            voteCount = title.voteCount,
            posterPath = title.posterPath,
            backdropPath = title.backdropPath,
            collectionId = title.collectionId,
            collectionName = title.collectionName,
            tmdbStatus = title.tmdbStatus,
            originalLanguage = title.originalLanguage,
            mediaType = title.type
        )
    }

    LaunchedEffect(tmdbId, tmdbType) {
        if (tmdbId != null && tmdbType != null) viewModel.load(tmdbId, tmdbType)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(effectiveWork?.title?.take(40) ?: "Что посмотреть?") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        if (effectiveWork == null) {
            Box(modifier = Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                if (busy) CircularProgressIndicator() else EmptyState(
                    title = "Карточка не найдена",
                    message = "Произведение не найдено в коллекции. Проверьте ссылку " +
                        "или добавьте его через поиск."
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                TmdbBackdrop(
                    path = effectiveWork.backdropPath,
                    title = effectiveWork.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .padding(horizontal = 16.dp)
                )
            }

            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = effectiveWork.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val original = effectiveWork.originalTitle
                    if (!original.isNullOrBlank() && original != effectiveWork.title) {
                        Text(
                            text = original,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        effectiveWork.year?.let { InfoChip(text = it.toString()) }
                        InfoChip(text = effectiveWork.mediaType.title.lowercase())
                        effectiveWork.runtime?.let { InfoChip(text = "$it мин") }
                        effectiveWork.ratingLabel?.let { InfoChip(text = it) }
                        effectiveWork.tmdbStatus?.let { InfoChip(text = it) }
                    }
                }
            }

            // ---------------------------------------------------- действия
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (localTitle == null && effectiveWork.tmdbId > 0) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val id = viewModel.addToCollection(effectiveWork)
                                    onOpenTitle(id)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Добавить в коллекцию") }
                    } else if (localTitle != null) {
                        StatusRow(
                            status = localTitle.status,
                            onStatus = { mainViewModel.setStatus(localTitle.id, it) }
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FavoriteButton(
                                isFavorite = localTitle.isFavorite,
                                onClick = {
                                    mainViewModel.toggleFavorite(localTitle.id, !localTitle.isFavorite)
                                }
                            )
                            Text(
                                text = if (localTitle.isFavorite) "В избранном" else "В избранное",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                TextButton(onClick = { listsMenuOpen = true }) {
                                    Text("Добавить в подборку")
                                }
                                DropdownMenu(
                                    expanded = listsMenuOpen,
                                    onDismissRequest = { listsMenuOpen = false }
                                ) {
                                    mainViewModel.state.value.lists.forEach { list ->
                                        DropdownMenuItem(
                                            text = { Text(list.name) },
                                            onClick = {
                                                listsMenuOpen = false
                                                mainViewModel.addToList(list.id, localTitle.id)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        if (localTitle.rating != null || localTitle.comment.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    localTitle.rating?.let {
                                        Text(
                                            text = "Ваша оценка: $it/10",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (localTitle.comment.isNotBlank()) {
                                        Text(
                                            text = localTitle.comment,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ------------------------------- неоднозначное совпадение с TMDB
            if (localTitle != null && localTitle.matchCandidates.isNotEmpty()) {
                item { ShelfHeader(title = "Найдено несколько вариантов") }
                item {
                    Text(
                        text = "Выберите, какое произведение имеется в виду: карточка " +
                            "заполнится его данными из TMDB.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                items(localTitle.matchCandidates, key = { "${it.tmdbType.code}-${it.tmdbId}" }) { candidate ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clickable { mainViewModel.applyMatchCandidate(localTitle.id, candidate) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TmdbPoster(
                                path = candidate.posterPath,
                                title = candidate.title,
                                modifier = Modifier.size(width = 44.dp, height = 66.dp),
                                cornerRadius = 8.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = candidate.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = listOfNotNull(
                                        candidate.year?.toString(),
                                        candidate.originalTitle
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // -------------------------------------------------- описание
            if (effectiveWork.overview.isNotBlank()) {                item {
                    Text(
                        text = effectiveWork.overview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // ---------------------------------------------------- жанры
            if (effectiveWork.genres.isNotEmpty()) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(effectiveWork.genres) { genre -> InfoChip(text = genre) }
                    }
                }
            }

            // --------------------------------------------------- сезоны
            if (effectiveWork.seasons.isNotEmpty()) {
                item { ShelfHeader(title = "Сезоны") }
                items(effectiveWork.seasons, key = { it.number }) { season ->
                    SeasonRow(
                        name = season.name.ifBlank { "Сезон ${season.number}" },
                        number = season.number,
                        episodeCount = season.episodeCount,
                        enabled = localTitle != null && localTitle.tmdbId != null,
                        onClick = {
                            if (localTitle != null && localTitle.tmdbId != null) {
                                seasonSheet = season.number
                                viewModel.loadSeason(localTitle.tmdbId, season.number)
                            }
                        }
                    )
                }
            }

            // --------------------------------------------------- актёры
            if (effectiveWork.cast.isNotEmpty()) {
                item { ShelfHeader(title = "В ролях") }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(effectiveWork.cast, key = { it.id }) { person ->
                            Column(
                                modifier = Modifier.width(96.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                TmdbPoster(
                                    path = person.profilePath,
                                    title = person.name,
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 140.dp)
                                )
                                Text(
                                    text = person.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                person.character?.let {
                                    Text(
                                        text = it,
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
                effectiveWork.director?.let { director ->
                    item {
                        Text(
                            text = "Режиссёр: $director",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }

            // -------------------------------------------------- франшиза
            if (parts.isNotEmpty()) {
                item { ShelfHeader(title = effectiveWork.collectionName ?: "Кинофраншиза") }
                item {
                    PosterRow(
                        items = parts.map { it.toPosterItem() },
                        onClick = { item ->
                            val id = item.tmdbId
                            val type = item.tmdbType
                            if (id != null && type != null) onOpenWork(id, type)
                        }
                    )
                }
            }

            // ---------------------------------------------------- похожие
            if (similar.isNotEmpty()) {
                item { ShelfHeader(title = "Похожие") }
                item {
                    PosterRow(
                        items = similar.map { it.toPosterItem() },
                        onClick = { item ->
                            val id = item.tmdbId
                            val type = item.tmdbType
                            if (id != null && type != null) onOpenWork(id, type)
                        }
                    )
                }
            }

            if (error != null) {
                item {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------- эпизоды
    val sheetSeason = seasonSheet
    if (sheetSeason != null && localTitle != null && localTitle.tmdbId != null) {
        val watched by viewModel.watchedEpisodes(localTitle.id).collectAsStateWithLifecycle(
            initialValue = emptySet()
        )
        val episodes by viewModel.episodes.collectAsStateWithLifecycle()
        EpisodeSheet(
            season = sheetSeason,
            episodes = episodes,
            watched = watched,
            onToggle = { episode, value ->
                mainViewModel.setEpisodeWatched(
                    localTitle.id,
                    episode.seasonNumber,
                    episode.episodeNumber,
                    value
                )
            },
            onToggleSeason = { value ->
                mainViewModel.setSeasonWatched(
                    localTitle.id,
                    sheetSeason,
                    episodes.count { it.seasonNumber == sheetSeason },
                    value
                )
            },
            onDismiss = { seasonSheet = null }
        )
    }
}

/** Ряд статусов просмотра. */
@Composable
private fun StatusRow(status: MediaStatus, onStatus: (MediaStatus) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(MediaStatus.entries.toList()) { item ->
            Surface(
                modifier = Modifier.clickable { onStatus(item) },
                shape = RoundedCornerShape(20.dp),
                color = if (item == status) {
                    SectionAccents.Leisure.copy(alpha = 0.20f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (item == status) {
                        SectionAccents.Leisure
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

/** Строка сезона. */
@Composable
private fun SeasonRow(
    name: String,
    number: Int,
    episodeCount: Int?,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = if (enabled) SectionAccents.Leisure else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (episodeCount != null) {
                        "$episodeCount серий" + if (enabled) "" else " — добавьте в коллекцию, чтобы отмечать"
                    } else {
                        if (enabled) "Отметки серий" else "Добавьте в коллекцию, чтобы отмечать серии"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!enabled) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Лист отметок серий.
 *
 * Можно отметить одну серию, несколько или весь сезон — и снять отметку.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EpisodeSheet(
    season: Int,
    episodes: List<MediaEpisode>,
    watched: Set<Pair<Int, Int>>,
    onToggle: (MediaEpisode, Boolean) -> Unit,
    onToggleSeason: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val seasonEpisodes = episodes.filter { it.seasonNumber == season }
    val allWatched = seasonEpisodes.isNotEmpty() &&
        seasonEpisodes.all { (season to it.episodeNumber) in watched }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Сезон $season",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(onClick = { onToggleSeason(!allWatched) }) {
                    Text(if (allWatched) "Снять все" else "Отметить сезон")
                }
            }
            if (seasonEpisodes.isEmpty()) {
                Text(
                    text = "Список серий недоступен: нет связи с базой TMDB или нет сети.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(seasonEpisodes, key = { it.episodeNumber }) { episode ->
                        val isWatched = (season to episode.episodeNumber) in watched
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggle(episode, !isWatched) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Checkbox(
                                    checked = isWatched,
                                    onCheckedChange = { onToggle(episode, it) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${episode.episodeNumber}. ${episode.name}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val date = episode.airDate
                                    if (!date.isNullOrBlank()) {
                                        Text(
                                            text = date,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Text(
                text = "Отметки серий хранятся в вашей коллекции и видны без сети.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        }
    }
}
