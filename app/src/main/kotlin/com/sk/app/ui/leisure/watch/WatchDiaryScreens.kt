package com.sk.app.ui.leisure.watch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.data.db.entity.WatchHistoryEntry
import com.sk.app.domain.*
import com.sk.app.ui.common.appContainer
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val tags = listOf("Захватывающий", "Атмосферный", "Весёлый", "Трогательный",
    "Необычный", "Заставляет задуматься", "Страшный", "Скучный", "Затянутый", "Разочаровал")
private val dateText = DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.forLanguageTag("ru"))
private val monthText = DateTimeFormatter.ofPattern("LLLL uuuu", Locale.forLanguageTag("ru"))

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WatchEventDialog(entry: WatchHistoryEntry, onClose: () -> Unit,
    afterRating: (@Composable () -> Unit)? = null, onSave: (WatchHistoryEntry) -> Unit) {
    var date by remember(entry.id) { mutableStateOf(entry.watchedAt?.watchDate()?.toString().orEmpty()) }
    var rating by remember(entry.id) { mutableStateOf(entry.rating?.toString().orEmpty()) }
    var review by remember(entry.id) { mutableStateOf(entry.review) }
    var impressions by remember(entry.id) { mutableStateOf(entry.impressions.toSet()) }
    var preference by remember(entry.id) { mutableStateOf(entry.rewatchPreference) }
    val parsed = runCatching { LocalDate.parse(date.trim()) }.getOrNull()
    val parsedRating = rating.toIntOrNull()?.takeIf { it in 1..10 }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Впечатления от просмотра") },
        text = {
            Column(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { OutlinedTextField(date, { date = it }, label = { Text("Дата (ГГГГ-ММ-ДД)") }, singleLine = true,
                        supportingText = { Text("Можно оставить пустой") },
                        isError = date.isNotBlank() && (parsed == null || parsed > LocalDate.now())) }
                    item { OutlinedTextField(rating, { rating = it }, label = { Text("Моя оценка от 1 до 10") },
                        singleLine = true, isError = rating.isNotBlank() && parsedRating == null) }
                    if (afterRating != null) item { afterRating() }
                    item {
                        Text("Впечатления")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            (tags + entry.impressions).distinct().forEach { tag ->
                                FilterChip(tag in impressions, {
                                    impressions = if (tag in impressions) impressions - tag else impressions + tag
                                }, { Text(tag) })
                            }
                        }
                    }
                    item {
                        Text("Пересмотрел бы ещё раз?")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("Да", "Возможно", "Нет", null).forEach { choice ->
                                FilterChip(preference == choice, { preference = choice }, { Text(choice ?: "Не указано") })
                            }
                        }
                    }
                    item { OutlinedTextField(review, { review = it }, label = { Text("Мои впечатления") }, minLines = 2) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = (date.isBlank() || parsed != null && parsed <= LocalDate.now()) &&
                    (rating.isBlank() || parsedRating != null),
                onClick = {
                    val millis = if (parsed == entry.watchedAt?.watchDate()) entry.watchedAt
                        else parsed?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
                    onSave(entry.copy(watchedAt = millis, rating = parsedRating, review = review.trim(),
                        impressions = impressions.toList(), rewatchPreference = preference))
                }
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Пропустить") } }
    )
}

/** Completion persists first. Closing the optional form leaves the event intact. */
@Composable
fun WatchCompletionPrompt() {
    val media = appContainer().media
    val pending by media.pendingWatch.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    pending?.let { entry ->
        val flow = remember(entry.mediaId) { media.observe(entry.mediaId) }
        val title by flow.collectAsStateWithLifecycle(null)
        WatchEventDialog(entry, { media.dismissWatch(entry.id) },
            afterRating = { title?.let { MediaTierButton(it) } }) { changed ->
            scope.launch {
                media.saveWatchImpressions(changed, updatePersonalRating = true)
                media.dismissWatch(entry.id)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiaryTitleSection(title: MediaTitle) {
    val media = appContainer().media
    val scope = rememberCoroutineScope()
    val profiles by remember(media) { media.diary.observeProfiles() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val events by remember(media) { media.diary.observeHistory() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val profile = profiles.firstOrNull { it.mediaId == title.id }
    val history = events.filter { it.mediaId == title.id }
    val context = androidx.compose.ui.platform.LocalContext.current
    var showRating by remember(title.id) { mutableStateOf(false) }
    var showNote by remember(title.id) { mutableStateOf(false) }
    var showLink by remember(title.id) { mutableStateOf(false) }
    var selected by remember(title.id) { mutableStateOf<WatchHistoryEntry?>(null) }
    Text("Мой кинодневник", style = MaterialTheme.typography.titleLarge)
    if (title.status == MediaStatus.PLANNED) {
        Text("Приоритет")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1 to "Высокий", 0 to "Обычный", -1 to "Низкий").forEach { (value, label) ->
                FilterChip((profile?.priority ?: 0) == value, {
                    scope.launch { media.updateDiary(title.id) { it.copy(priority = value) } }
                }, { Text(label) })
            }
        }
    }
    OutlinedButton(onClick = { showRating = true }) { Text("Изменить личную оценку") }
    profile?.note?.takeIf(String::isNotBlank)?.let { Text(it) }
    OutlinedButton(onClick = { showNote = true }) { Text("Личная заметка") }
    profile?.links.orEmpty().forEach { url ->
        if (MoviePlatforms.approvedUrl(url)) {
            Row {
                TextButton(onClick = { openMoviePage(context, url) }, modifier = Modifier.weight(1f)) {
                    Text(java.net.URI(url).host)
                }
                TextButton(onClick = { scope.launch { media.updateDiary(title.id) { it.copy(links = it.links - url) } } }) {
                    Text("Убрать ссылку")
                }
            }
        }
    }
    OutlinedButton(onClick = { showLink = true }) { Text("Добавить ссылку") }
    if (title.status == MediaStatus.WATCHED || history.isNotEmpty()) {
        Button(onClick = { scope.launch { media.addRewatch(title.id) } }) {
            Text(if (history.isEmpty()) "Записать просмотр" else "Посмотрел снова")
        }
    }
    if (history.isNotEmpty()) Text("Просмотров: ${history.size}", style = MaterialTheme.typography.titleMedium)
    history.forEach { entry ->
        TextButton(onClick = { selected = entry }) { Text(eventSummary(entry)) }
        if (entry.review.isNotBlank()) Text(entry.review)
    }
    if (showRating) DiaryTextDialog("Оценка от 1 до 10", title.rating?.toString().orEmpty(), { showRating = false },
        { value -> value.isBlank() || value.toIntOrNull() in 1..10 }) { value ->
        scope.launch { media.updatePersonal(title.id, value.trim().toIntOrNull(), title.comment) }
        showRating = false
    }
    if (showNote) DiaryTextDialog("Личная заметка", profile?.note.orEmpty(), { showNote = false }) { value ->
        scope.launch { media.updateDiary(title.id) { it.copy(note = value.trim()) } }
        showNote = false
    }
    if (showLink) DiaryTextDialog("Ссылка на фильм", "", { showLink = false }, MoviePlatforms::approvedUrl) { url ->
        scope.launch { media.updateDiary(title.id) { it.copy(links = (it.links + url.trim()).distinct()) } }
        showLink = false
    }
    selected?.let { entry ->
        WatchEventDialog(entry, { selected = null }) { edited ->
            scope.launch { media.saveWatchImpressions(edited) }
            selected = null
        }
    }
}

@Composable
private fun DiaryTextDialog(title: String, initial: String, onClose: () -> Unit,
                            valid: (String) -> Boolean = { true }, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = onClose, title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, isError = !valid(text.trim()) && text.isNotBlank()) },
        confirmButton = { TextButton(onClick = { onSave(text) }, enabled = valid(text.trim())) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Отмена") } })
}

private fun eventSummary(entry: WatchHistoryEntry) = listOfNotNull(
    entry.watchedAt?.watchDate()?.format(dateText) ?: "Дата неизвестна",
    if (entry.isRewatch) "Повторный просмотр" else "Первый просмотр",
    entry.rating?.let { "$it/10" },
    entry.impressions.joinToString(", ").takeIf(String::isNotBlank)
).joinToString(" · ")

@Composable
fun WatchHistoryScreen(onBack: () -> Unit, onOpenTitle: (Long) -> Unit) {
    val media = appContainer().media
    val titles by remember(media) { media.observeTitles() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val entries by remember(media) { media.diary.observeHistory() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val index = remember(titles) { titles.associateBy { it.id } }
    val scope = rememberCoroutineScope()
    var edit by remember { mutableStateOf<WatchHistoryEntry?>(null) }
    var delete by remember { mutableStateOf<WatchHistoryEntry?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { DiaryHeading("История просмотров", onBack) }
        if (entries.isEmpty()) item { Text("История появится после первого просмотра.") }
        entries.groupBy { it.watchedAt?.watchDate()?.format(monthText) ?: "Дата неизвестна" }.forEach { (month, rows) ->
            item { Text(month, style = MaterialTheme.typography.titleLarge) }
            items(rows, key = { it.id }) { row ->
                val title = index[row.mediaId] ?: return@items
                ElevatedCard {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Column(Modifier.fillMaxWidth().clickable { onOpenTitle(title.id) }) {
                            Text(title.title, style = MaterialTheme.typography.titleMedium)
                            Text(eventSummary(row))
                            if (row.review.isNotBlank()) Text(row.review)
                        }
                        Row {
                            TextButton(onClick = { edit = row }) { Text("Изменить") }
                            TextButton(onClick = { delete = row }) { Text("Удалить") }
                        }
                    }
                }
            }
        }
    }
    edit?.let { entry -> WatchEventDialog(entry, { edit = null }) { edited ->
        scope.launch { media.saveWatchImpressions(edited) }; edit = null
    } }
    delete?.let { row ->
        AlertDialog(onDismissRequest = { delete = null }, title = { Text("Удалить запись о просмотре?") },
            confirmButton = { TextButton(onClick = { scope.launch { media.diary.delete(row.id) }; delete = null }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { delete = null }) { Text("Отмена") } })
    }
}

@Composable
internal fun DiaryHeading(title: String, onBack: () -> Unit) {
    TextButton(onClick = onBack) { Text("Назад") }
    Text(title, style = MaterialTheme.typography.headlineSmall)
}
