package com.sk.app.ui.leisure.watch

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sk.app.ui.common.appContainer
import com.sk.app.ui.leisure.watchlist.MediaPoster

/**
 * Загрузка постеров OMDb.
 *
 * Постеры скачиваются один раз и остаются в приватном каталоге приложения:
 * карточка открывается без сети, а лимит запросов к базе кино не тратится на
 * картинки.
 */
@Composable
fun rememberOmdbImage(url: String?): String? {
    val container = appContainer()
    var path by remember(url) { mutableStateOf<String?>(null) }
    LaunchedEffect(url) {
        path = container.omdbImages.image(url)?.absolutePath
    }
    return path
}

/**
 * Постер произведения из базы кино.
 *
 * Пока картинка качается — показывается аккуратная заглушка.
 */
@Composable
fun OmdbPoster(
    url: String?,
    title: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp
) {
    val local = rememberOmdbImage(url)
    MediaPoster(
        path = local,
        title = title,
        modifier = modifier,
        cornerRadius = cornerRadius
    )
}

/** Заглушка вместо картинки. */
@Composable
fun OmdbPosterPlaceholder(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Icon(
            imageVector = Icons.Filled.Movie,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
            modifier = Modifier.size(32.dp)
        )
    }
}
