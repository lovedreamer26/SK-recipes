package com.sk.app.ui.leisure.watch

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sk.app.data.tmdb.TmdbClient
import com.sk.app.ui.common.appContainer
import com.sk.app.ui.home.SectionAccents
import com.sk.app.ui.leisure.watchlist.MediaPoster

/**
 * Загрузка картинок TMDB.
 *
 * Постеры и фоны скачиваются один раз и остаются в приватном каталоге
 * приложения: после этого карточки открываются без сети.
 */
@Composable
fun rememberTmdbImage(path: String?, size: String = "w342"): String? {
    val container = appContainer()
    return produceState<String?>(initialValue = null, path, size) {
        val url = TmdbClient.posterUrl(path, size)
        value = if (url == null) {
            null
        } else {
            container.tmdbImages.image(url)?.absolutePath
        }
    }.value
}

/** Локальный путь фонового изображения. */
@Composable
fun rememberTmdbBackdrop(path: String?): String? = rememberTmdbImage(path, "w780")

/**
 * Постер произведения из TMDB.
 *
 * Пока картинка качается — показывается аккуратная заглушка.
 */
@Composable
fun TmdbPoster(
    path: String?,
    title: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp
) {
    val local = rememberTmdbImage(path, "w342")
    MediaPoster(
        path = local,
        title = title,
        modifier = modifier,
        cornerRadius = cornerRadius
    )
}

/** Фоновое изображение карточки. */
@Composable
fun TmdbBackdrop(
    path: String?,
    title: String,
    modifier: Modifier = Modifier
) {
    val local = rememberTmdbBackdrop(path)
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, local) {
        value = local?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        SectionAccents.Leisure.copy(alpha = 0.35f),
                        SectionAccents.Leisure.copy(alpha = 0.10f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

/** Заглушка вместо кадра эпизода. */
@Composable
fun EpisodePlaceholder(
    title: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        SectionAccents.Leisure.copy(alpha = 0.25f),
                        SectionAccents.Leisure.copy(alpha = 0.08f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(6.dp)
        )
    }
}
