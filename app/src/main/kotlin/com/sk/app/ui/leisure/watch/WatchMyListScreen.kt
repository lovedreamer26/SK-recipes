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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.sk.app.domain.MediaSort
import com.sk.app.domain.MediaTitle
import com.sk.app.ui.common.skViewModel
import com.sk.app.ui.leisure.watchlist.MediaPoster

/**
 * Личный список произведений.
 *
 * Одна и та же разметка обслуживает оба списка: «Хочу посмотреть» и
 * «Посмотрел». Различаются доступные действия.
 *
 * @param watched true — список «Посмотрел», false — «Хочу посмотреть».
 */
@Composable
fun WatchMyListScreen(
    watched: Boolean,
    modifier: Modifier = Modifier,
    onOpenTitle: (Long) -> Unit,
    onOpenWork: (String) -> Unit
) {
    val viewModel = skViewModel(key = "watch-mylist") { WatchMyListViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val items = if (watched) state.watched else state.planned

    var sortOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MediaTitle?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Сортировка: ${state.sort.title}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            BoxSortMenu(
                expanded = sortOpen,
                onToggle = { sortOpen = !sortOpen },
                onDismiss = { sortOpen = false },
                current = state.sort,
                onSelect = {
                    viewModel.setSort(it)
                    sortOpen = false
                }
            )
        }

        if (items.isEmpty()) {
            EmptyState(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                title = if (watched) "Список «Посмотрел» пуст" else "Список «Хочу посмотреть» пуст",
                text = if (watched) {
                    "Здесь собираются произведения, которые вы уже посмотрели. " +
                        "Отметить просмотренным можно прямо в результатах поиска."
                } else {
                    "Добавьте произведение из поиска одним нажатием — и оно появится здесь."
                }
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items, key = { it.id }) { title ->
                MyListCard(
                    title = title,
                    watched = watched,
                    onOpen = { onOpenTitle(title.id) },
                    onMarkWatched = { viewModel.markWatched(title.id) },
                    onReturnToPlanned = { viewModel.returnToPlanned(title.id) },
                    onEdit = { editing = title },
                    onDelete = { viewModel.remove(title.id) }
                )
            }
        }
    }

    val target = editing
    if (target != null) {
        PersonalDialog(
            title = target,
            onDismiss = { editing = null },
            onSave = { rating, comment ->
                viewModel.updatePersonal(target.id, rating, comment)
                editing = null
            }
        )
    }
}

/**
 * Карточка произведения в личном списке.
 */
@Composable
private fun MyListCard(
    title: MediaTitle,
    watched: Boolean,
    onOpen: () -> Unit,
    onMarkWatched: () -> Unit,
    onReturnToPlanned: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onOpen() },
        verticalAlignment = Alignment.Top
    ) {
        MediaPoster(
            path = title.posterPath,
            title = title.title,
            modifier = Modifier.width(76.dp).aspectRatio(2f / 3f)
        )
        Column(
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOfNotNull(
                    title.year?.toString(),
                    title.type.title.lowercase(),
                    "В процессе".takeIf { title.status == com.sk.app.domain.MediaStatus.WATCHING },
                    title.imdbRating?.let { "IMDb ${formatRating(it)}" }
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (title.status == com.sk.app.domain.MediaStatus.PLANNED) {
                Text(when (title.watchPriority) { 1 -> "Высокий приоритет"; -1 -> "Низкий приоритет"; else -> "Обычный приоритет" },
                    style = MaterialTheme.typography.labelMedium)
            }
            if (title.rating != null) {
                Text(
                    text = "Моя оценка: ${title.rating}/10",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (title.comment.isNotBlank()) {
                Text(
                    text = title.comment,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (watched) {
                    OutlinedButton(onClick = onReturnToPlanned) { Text("Вернуть в планы") }
                } else {
                    OutlinedButton(onClick = onMarkWatched) { Text("Посмотрел") }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = "Оценка и комментарий")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Удалить")
                }
            }
        }
    }
}

/** Меню выбора сортировки. */
@Composable
private fun BoxSortMenu(
    expanded: Boolean,
    onToggle: () -> Unit,
    onDismiss: () -> Unit,
    current: MediaSort,
    onSelect: (MediaSort) -> Unit
) {
    androidx.compose.foundation.layout.Box {
        OutlinedButton(onClick = onToggle) { Text("Сортировать") }
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
            MediaSort.entries.forEach { sort ->
                DropdownMenuItem(
                    text = { Text(sort.title) },
                    onClick = { onSelect(sort) },
                    trailingIcon = {
                        if (sort == current) {
                            Icon(Icons.Filled.Check, contentDescription = null)
                        }
                    }
                )
            }
        }
    }
}

/**
 * Диалог личной оценки и комментария.
 *
 * Личная оценка хранится отдельно от рейтинга IMDb: это оценка пользователя,
 * а не оценка базы.
 */
@Composable
private fun PersonalDialog(
    title: MediaTitle,
    onDismiss: () -> Unit,
    onSave: (Int?, String) -> Unit
) {
    var rating by remember { mutableStateOf(title.rating) }
    var comment by remember { mutableStateOf(title.comment) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Моя оценка",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    (1..10).forEach { value ->
                        FilterChip(
                            selected = rating == value,
                            onClick = { rating = if (rating == value) null else value },
                            label = { Text("$value") }
                        )
                    }
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Комментарий") },
                    minLines = 2
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(rating, comment) }) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
