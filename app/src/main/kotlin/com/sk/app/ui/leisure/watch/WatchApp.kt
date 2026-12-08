package com.sk.app.ui.leisure.watch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.MediaWork
import com.sk.app.domain.TmdbType
import com.sk.app.ui.common.skViewModel
import com.sk.app.ui.home.SectionAccents
import com.sk.app.ui.leisure.watchlist.MediaPoster

/** Пункты нижней навигации раздела. */
enum class WatchTab(val title: String) {
    HOME("Главная"),
    SEARCH("Поиск"),
    COLLECTION("Коллекция"),
    LISTS("Подборки")
}

/**
 * Раздел «Что посмотреть?».
 *
 * Главный экран раздела: витрины, поиск, коллекция и подборки. Всё
 * локально; онлайн-витрины появляются, когда задан ключ TMDB.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun WatchApp(
    onBack: () -> Unit,
    onOpenTitle: (Long) -> Unit,
    onOpenWork: (Int, TmdbType) -> Unit,
    onOpenTool: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    var tab by remember { mutableStateOf(WatchTab.HOME) }
    var menuOpen by remember { mutableStateOf(false) }

    val viewModel = skViewModel(key = "watch") { WatchViewModel(it) }
    val browseViewModel = skViewModel(key = "watch-browse") { WatchBrowseViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val browse by browseViewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tab.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (tab == WatchTab.HOME || tab == WatchTab.SEARCH) {
                        IconButton(onClick = { browseViewModel.retry() }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Обновить")
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Ещё")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Добавить вручную") },
                                onClick = {
                                    menuOpen = false
                                    onOpenTool("quick")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Добавить списком") },
                                onClick = {
                                    menuOpen = false
                                    onOpenTool("bulk")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Подбор от ChatGPT") },
                                onClick = {
                                    menuOpen = false
                                    onOpenTool("recommend")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Импорт рекомендаций") },
                                onClick = {
                                    menuOpen = false
                                    onOpenTool("import")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Случайный выбор") },
                                onClick = {
                                    menuOpen = false
                                    onOpenTool("random")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Статистика") },
                                onClick = {
                                    menuOpen = false
                                    onOpenTool("stats")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Экспорт коллекции") },
                                onClick = {
                                    menuOpen = false
                                    onOpenTool("export")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Настройки TMDB") },
                                onClick = {
                                    menuOpen = false
                                    onOpenSettings()
                                }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                WatchTab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = {
                            Icon(
                                imageVector = when (item) {
                                    WatchTab.HOME -> Icons.Filled.Home
                                    WatchTab.SEARCH -> Icons.Filled.Search
                                    WatchTab.COLLECTION -> Icons.Filled.VideoLibrary
                                    WatchTab.LISTS -> Icons.Filled.PlaylistPlay
                                },
                                contentDescription = item.title
                            )
                        },
                        label = { Text(item.title) }
                    )
                }
            }
        }
    ) { padding ->
        when (tab) {
            WatchTab.HOME -> WatchHomeScreen(
                modifier = Modifier.padding(padding),
                state = state,
                browse = browse,
                onOpenTitle = onOpenTitle,
                onOpenWork = onOpenWork,
                onOpenLists = { tab = WatchTab.LISTS },
                onOpenSettings = onOpenSettings,
                onRefresh = { browseViewModel.retry() }
            )
            WatchTab.SEARCH -> WatchSearchScreen(
                modifier = Modifier.padding(padding),
                browse = browse,
                viewModel = browseViewModel,
                onOpenWork = onOpenWork
            )
            WatchTab.COLLECTION -> WatchCollectionScreen(
                modifier = Modifier.padding(padding),
                state = state,
                viewModel = viewModel,
                onOpenTitle = onOpenTitle
            )
            WatchTab.LISTS -> WatchListsScreen(
                modifier = Modifier.padding(padding),
                state = state,
                viewModel = viewModel,
                onOpenTitle = onOpenTitle
            )
        }
    }
}

/** Заголовок витрины с действием справа. */
@Composable
fun ShelfHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        action?.invoke()
    }
}

/**
 * Ряд постеров.
 *
 * Карточки прокручиваются горизонтально — так же, как устроены витрины
 * в привычных приложениях-медиатеках.
 */
@Composable
fun PosterRow(
    items: List<PosterItem>,
    onClick: (PosterItem) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: Int = 16
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = contentPadding.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items, key = { it.key }) { item ->
            Column(
                modifier = Modifier.width(116.dp).clickable { onClick(item) },
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (item.isTmdb) {
                    TmdbPoster(
                        path = item.posterPath,
                        title = item.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                    )
                } else {
                    MediaPoster(
                        path = item.posterPath,
                        title = item.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                    )
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.subtitle.isNotEmpty()) {
                    Text(
                        text = item.subtitle,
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

/** Элемент витрины. */
data class PosterItem(
    val key: String,
    val title: String,
    val subtitle: String = "",
    val posterPath: String? = null,
    val titleId: Long? = null,
    val tmdbId: Int? = null,
    val tmdbType: TmdbType? = null,
    /** Путь постера ведёт в базу TMDB, а не в локальный файл. */
    val isTmdb: Boolean = false
)

/** Постер произведения из коллекции. */
fun MediaTitle.toPosterItem(): PosterItem = PosterItem(
    key = "local-${id}",
    title = title,
    subtitle = listOfNotNull(
        year?.toString(),
        type.title.lowercase(),
        rating?.let { "$it/10" }
    ).joinToString(" · "),
    posterPath = posterPath,
    titleId = id
)

/** Постер произведения из TMDB. */
fun MediaWork.toPosterItem(): PosterItem = PosterItem(
    key = "tmdb-${tmdbType.code}-$tmdbId",
    title = title,
    subtitle = listOfNotNull(
        year?.toString(),
        mediaType.title.lowercase(),
        voteAverage?.let { String.format(java.util.Locale.ROOT, "%.1f", it) }
    ).joinToString(" · "),
    posterPath = posterPath,
    tmdbId = tmdbId,
    tmdbType = tmdbType,
    isTmdb = true
)

/** Кнопка «в избранное» для карточек коллекции. */
@Composable
fun FavoriteButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = if (isFavorite) "Убрать из избранного" else "В избранное",
            tint = if (isFavorite) SectionAccents.Leisure else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Плашка с подписью. */
@Composable
fun InfoChip(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
