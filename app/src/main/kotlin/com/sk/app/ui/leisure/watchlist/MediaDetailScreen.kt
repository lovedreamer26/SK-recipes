/*
 * Устаревший экран: раздел «Досуг» заменён на «Что посмотреть?» 2.0
 * (см. ui/leisure/watch). Этот файл оставлен как запасной вариант прежней
 * коллекции: маршрут снят, экран не открывается из навигации.
 */package com.sk.app.ui.leisure.watchlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaTitle
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.skViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** Данные карточки произведения. */
class MediaDetailViewModel(
    private val container: AppContainer,
    private val titleId: Long
) : ViewModel() {

    private val _title = MutableStateFlow<MediaTitle?>(null)
    val title: StateFlow<MediaTitle?> = _title.asStateFlow()

    init {
        // Карточка читает запись потоком: после правки в редакторе
        // и после смены статуса данные обновляются сами.
        viewModelScope.launch {
            container.media.observe(titleId).collect { _title.value = it }
        }
    }

    fun setStatus(status: MediaStatus) {
        viewModelScope.launch {
            container.media.setStatus(titleId, status)
        }
    }

    fun toggleFavorite() {
        val current = _title.value ?: return
        viewModelScope.launch {
            container.media.setFavorite(titleId, !current.isFavorite)
        }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            container.media.delete(titleId)
            onDeleted()
        }
    }
}

/**
 * Карточка произведения.
 *
 * Здесь же — перенос между статусами, отметка «избранное», правка и удаление.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MediaDetailScreen(
    titleId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onDeleted: () -> Unit
) {
    val viewModel = skViewModel(key = "media_detail_$titleId") { MediaDetailViewModel(it, titleId) }
    val title by viewModel.title.collectAsStateWithLifecycle()
    var showDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title?.title.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.toggleFavorite() }) {
                        Icon(
                            imageVector = if (title?.isFavorite == true) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (title?.isFavorite == true) "Убрать из избранного" else "В избранное"
                        )
                    }
                    IconButton(onClick = { onEdit(titleId) }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Изменить")
                    }
                    IconButton(onClick = { showDelete = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Удалить")
                    }
                }
            )
        }
    ) { padding ->
        val current = title
        if (current == null) {
            Column(modifier = Modifier.padding(padding).fillMaxWidth()) {
                Text("Произведение не найдено", modifier = Modifier.padding(24.dp))
            }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                MediaPoster(
                    path = current.posterPath,
                    title = current.title,
                    modifier = Modifier.size(width = 120.dp, height = 180.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!current.originalTitle.isNullOrBlank()) {
                        Text(
                            text = current.originalTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = listOfNotNull(
                            current.year?.toString(),
                            current.type.title.lowercase()
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (current.genres.isNotEmpty()) {
                        Text(
                            text = current.genres.joinToString(", "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (current.rating != null) {
                        Text(
                            text = "Оценка: ${current.rating}/10",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            SectionCard(title = "Статус просмотра") {
                // Чипы переносятся на новую строку: в узком экране три подписи
                // в одну строку не помещаются и последняя сжималась в столбик.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MediaStatus.entries.forEach { status ->
                        FilterChip(
                            selected = current.status == status,
                            onClick = { viewModel.setStatus(status) },
                            label = { Text(status.title) }
                        )
                    }
                }
                Text(
                    text = "Дата добавления: ${formatDate(current.addedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Дата начала: ${formatDate(current.startedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Дата завершения: ${formatDate(current.finishedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (current.description.isNotBlank()) {
                SectionCard(title = "Описание") {
                    Text(
                        text = current.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (current.reason.isNotBlank()) {
                SectionCard(title = "Почему рекомендуют") {
                    Text(
                        text = current.reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (current.comment.isNotBlank()) {
                SectionCard(title = "Личный комментарий") {
                    Text(
                        text = current.comment,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (current.hasProgress || current.totalEpisodes != null) {
                SectionCard(title = "Прогресс просмотра") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        current.currentSeason?.let {
                            AssistChip(onClick = {}, label = { Text("Сезон $it") })
                        }
                        current.currentEpisode?.let {
                            AssistChip(onClick = {}, label = { Text("Серия $it") })
                        }
                        current.totalEpisodes?.let {
                            AssistChip(onClick = {}, label = { Text("Всего $it") })
                        }
                    }
                }
            }
        }
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Удалить произведение?") },
            text = {
                Text(
                    "«${title?.title.orEmpty()}» будет удалено вместе с постером. " +
                        "Действие необратимо."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showDelete = false
                    viewModel.delete(onDeleted)
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("Отмена") }
            }
        )
    }
}
