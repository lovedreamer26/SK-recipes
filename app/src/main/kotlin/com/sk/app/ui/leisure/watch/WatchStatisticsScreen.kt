package com.sk.app.ui.leisure.watch

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.*
import com.sk.app.ui.common.appContainer
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WatchStatisticsScreen(onBack: () -> Unit, onOpenTitle: (Long) -> Unit) {
    val media = appContainer().media
    val titles by remember(media) { media.observeTitles() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val entries by remember(media) { media.diary.observeHistory() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val now = LocalDate.now()
    val month = YearMonth.from(now)
    val previousMonth = month.minusMonths(1)
    val periods = listOf(
        "Месяц" to DiaryPeriod(month.atDay(1), month.atEndOfMonth()),
        "Прошлый месяц" to DiaryPeriod(previousMonth.atDay(1), previousMonth.atEndOfMonth()),
        "Год" to DiaryPeriod(LocalDate.of(now.year, 1, 1), LocalDate.of(now.year, 12, 31)),
        "Прошлый год" to DiaryPeriod(LocalDate.of(now.year - 1, 1, 1), LocalDate.of(now.year - 1, 12, 31)),
        "Всё время" to DiaryPeriod()
    )
    var selected by remember { mutableStateOf("Всё время") }
    var period by remember { mutableStateOf(DiaryPeriod()) }
    var custom by remember { mutableStateOf(false) }
    val stats = remember(titles, entries, period) { calculateDiary(titles, entries, period) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { DiaryHeading("Личная статистика", onBack) }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                periods.forEach { (label, range) ->
                    FilterChip(selected == label, { selected = label; period = range }, { Text(label) })
                }
                FilterChip(selected == "Свой период", { custom = true }, { Text("Свой период") })
            }
            if (selected == "Свой период") Text("${period.start} — ${period.end}")
        }
        item {
            ElevatedCard {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("В медиатеке", style = MaterialTheme.typography.titleMedium)
                    listOf(MediaStatus.PLANNED, MediaStatus.WATCHING, MediaStatus.DROPPED).forEach { status ->
                        Text("${status.title}: ${titles.count { it.status == status }}")
                    }
                }
            }
        }
        item { PreferenceStatisticsSection(titles) }
        if (stats.total == 0) {
            item { Text("За выбранный период просмотров нет.") }
        } else {
            item {
                ElevatedCard {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Всего просмотров: ${stats.total}")
                        Text("Фильмы: ${stats.movies} · Сериалы: ${stats.series}")
                        Text("Повторные просмотры: ${stats.rewatches}")
                        Text("Известное время: " + (stats.minutes?.let { "${it / 60} ч ${it % 60} мин" } ?: "нет данных"))
                        Text("Средняя оценка: ${rating(stats.rating)}")
                    }
                }
            }
            item { DiaryBars("Активность просмотра", stats.activity) }
            item { DiaryBars("Распределение оценок", (1..10).associate { it.toString() to (stats.ratings[it] ?: 0) }) }
            item { DiaryBars("Впечатления", stats.impressions.entries.sortedByDescending { it.value }.associate { it.toPair() }) }
            item {
                Text("Жанры", style = MaterialTheme.typography.titleLarge)
                if (stats.genres.isEmpty()) Text("Жанры не указаны.")
                stats.genres.entries.sortedByDescending { it.value.count }.forEach { (genre, data) ->
                    Text("$genre · ${data.count} · средняя оценка ${rating(data.rating)}")
                }
            }
            item {
                Text("Лучшие произведения", style = MaterialTheme.typography.titleLarge)
                if (stats.best.isEmpty()) Text("Пока нет личных оценок.")
                stats.best.forEach { title ->
                    TextButton(onClick = { onOpenTitle(title.id) }) { Text("${title.title} · ${title.rating}/10") }
                }
            }
        }
    }
    if (custom) {
        var start by remember { mutableStateOf(period.start?.toString().orEmpty()) }
        var end by remember { mutableStateOf(period.end?.toString().orEmpty()) }
        val from = runCatching { LocalDate.parse(start.trim()) }.getOrNull()
        val to = runCatching { LocalDate.parse(end.trim()) }.getOrNull()
        AlertDialog(onDismissRequest = { custom = false }, title = { Text("Произвольный период") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(start, { start = it }, label = { Text("Начало (ГГГГ-ММ-ДД)") })
                    OutlinedTextField(end, { end = it }, label = { Text("Конец (ГГГГ-ММ-ДД)") })
                }
            },
            confirmButton = {
                TextButton(enabled = from != null && to != null && from <= to, onClick = {
                    period = DiaryPeriod(from, to)
                    selected = "Свой период"
                    custom = false
                }) { Text("Показать") }
            },
            dismissButton = { TextButton(onClick = { custom = false }) { Text("Отмена") } })
    }
}

private fun rating(value: Double?): String =
    value?.let { String.format(Locale.forLanguageTag("ru"), "%.1f/10", it) } ?: "нет данных"

@Composable
private fun DiaryBars(title: String, data: Map<String, Int>) {
    Text(title, style = MaterialTheme.typography.titleLarge)
    if (data.isEmpty()) Text("Нет данных")
    val peak = (data.values.maxOrNull() ?: 1).coerceAtLeast(1)
    data.forEach { (label, count) ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label); Text(count.toString())
        }
        LinearProgressIndicator(progress = { count.toFloat() / peak }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
    }
}
