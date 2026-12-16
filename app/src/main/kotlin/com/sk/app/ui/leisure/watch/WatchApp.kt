package com.sk.app.ui.leisure.watch

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.ElevatedCard
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.MediaWork
import com.sk.app.domain.TmdbType
import com.sk.app.ui.common.skViewModel
import com.sk.app.ui.home.SectionAccents
import com.sk.app.ui.leisure.watchlist.MediaPoster

/** Пункты нижней навигации раздела. */
private enum class WatchTab(val title: String) {
    HOME("Что посмотреть?"), SEARCH("Поиск произведений"), PLANNED("Хочу посмотреть"),
    WATCHED("Посмотренное"), COLLECTION("Вся медиатека"), ACTIVE("В процессе"), FAVORITES("Избранное")
}

private data class Tool(val title: String, val icon: ImageVector, val route: String)

private val catalog = listOf(
    "Моя медиатека" to listOf(
        Tool("Хочу посмотреть", Icons.AutoMirrored.Filled.PlaylistAdd, "PLANNED"),
        Tool("Посмотренное", Icons.Filled.Visibility, "WATCHED"),
        Tool("В процессе", Icons.Filled.PlayCircle, "ACTIVE"),
        Tool("Избранное", Icons.Filled.Favorite, "FAVORITES"),
        Tool("Вся медиатека", Icons.Filled.Movie, "COLLECTION"),
        Tool("Мои подборки", Icons.Filled.Collections, "lists"),
        Tool("Мои предпочтения", Icons.Filled.Star, "preferences")
    ),
    "Поиск и рекомендации" to listOf(
        Tool("Поиск произведений", Icons.Filled.Search, "SEARCH"),
        Tool("Внешние ресурсы", Icons.Filled.Public, "manual"),
        Tool("Подбор от ChatGPT", Icons.Filled.AutoAwesome, "recommend"),
        Tool("Импорт рекомендаций", Icons.Filled.FileDownload, "import")
    ),
    "Добавление и обмен" to listOf(
        Tool("Добавить вручную", Icons.Filled.Add, "quick"),
        Tool("Добавить списком", Icons.Filled.PostAdd, "bulk"),
        Tool("Массовый импорт", Icons.Filled.LibraryAdd, "library"),
        Tool("Экспорт коллекции", Icons.Filled.Share, "export")
    ),
    "Аналитика" to listOf(
        Tool("История просмотров", Icons.Filled.History, "history"),
        Tool("Личная статистика", Icons.Filled.BarChart, "statistics")
    ),
    "Настройки" to listOf(Tool("Подключение базы кино", Icons.Filled.Settings, "settings"))
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun WatchApp(
    onBack: () -> Unit,
    onOpenTitle: (Long) -> Unit,
    onOpenWork: (String) -> Unit,
    onOpenTool: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(WatchTab.HOME) }
    val pages = rememberSaveableStateHolder()
    fun back() {
        if (tab == WatchTab.HOME) onBack() else tab = WatchTab.HOME
    }
    BackHandler(enabled = tab != WatchTab.HOME) { back() }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(tab.title) }, navigationIcon = {
                IconButton(onClick = ::back) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                }
            })
        }
    ) { padding ->
        pages.SaveableStateProvider(tab.name) {
            when (tab) {
                WatchTab.HOME -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2), modifier = Modifier.padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    catalog.forEach { (heading, tools) ->
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(heading, style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(vertical = 6.dp))
                        }
                        items(tools, key = { it.route }) { tool ->
                            ElevatedCard(onClick = {
                                val page = WatchTab.entries.find { it.name == tool.route }
                                when {
                                    page != null -> tab = page
                                    tool.route == "settings" -> onOpenSettings()
                                    else -> onOpenTool(tool.route)
                                }
                            }) {
                                Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(tool.icon, null, tint = MaterialTheme.colorScheme.primary)
                                    Text(tool.title, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
                WatchTab.COLLECTION, WatchTab.ACTIVE, WatchTab.FAVORITES -> {
                    val vm = skViewModel { WatchViewModel(it) }
                    val state by vm.state.collectAsStateWithLifecycle()
                    WatchCollectionScreen(state, vm, onOpenTitle, Modifier.padding(padding),
                        initialWatching = tab == WatchTab.ACTIVE, initialFavorites = tab == WatchTab.FAVORITES)
                }
                WatchTab.SEARCH -> WatchSearchScreen(
                    modifier = Modifier.padding(padding),
                    onOpenWork = onOpenWork,
                    onOpenSettings = onOpenSettings
                )
                WatchTab.PLANNED -> WatchMyListScreen(
                    watched = false,
                    modifier = Modifier.padding(padding),
                    onOpenTitle = onOpenTitle,
                    onOpenWork = onOpenWork
                )
                WatchTab.WATCHED -> WatchMyListScreen(
                    watched = true,
                    modifier = Modifier.padding(padding),
                    onOpenTitle = onOpenTitle,
                    onOpenWork = onOpenWork
                )
            }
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
