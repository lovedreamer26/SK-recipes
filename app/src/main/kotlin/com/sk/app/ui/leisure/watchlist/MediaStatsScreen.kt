package com.sk.app.ui.leisure.watchlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sk.app.domain.MediaStats
import com.sk.app.domain.MediaStatsCalculator
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.appContainer

/** Статистика коллекции: считается по локальной базе. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaStatsScreen(onBack: () -> Unit) {
    val container = appContainer()
    var stats by remember { mutableStateOf(MediaStats()) }

    LaunchedEffect(Unit) {
        stats = container.media.statistics()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Статистика") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(title = "Коллекция") {
                StatRow("Всего произведений", stats.total.toString())
                StatRow("Посмотрено", stats.watched.toString())
                StatRow("Запланировано", stats.planned.toString())
                StatRow("В процессе", stats.watching.toString())
                StatRow("В избранном", stats.favorite.toString())
            }
            SectionCard(title = "Просмотрено по типам") {
                StatRow("Фильмы", stats.watchedMovies.toString())
                StatRow("Сериалы", stats.watchedSeries.toString())
                StatRow("Аниме", stats.watchedAnime.toString())
            }
            SectionCard(title = "Оценки") {
                StatRow(
                    "Средняя оценка",
                    stats.averageRating?.let { String.format(java.util.Locale("ru"), "%.2f", it) } ?: "—"
                )
            }
            if (stats.topGenres.isNotEmpty()) {
                SectionCard(title = "Любимые жанры") {
                    stats.topGenres.forEach { (genre, count) ->
                        StatRow(genre.replaceFirstChar { it.uppercase() }, count.toString())
                    }
                }
            }
            if (stats.completedByMonth.isNotEmpty()) {
                SectionCard(title = "Завершено по месяцам") {
                    stats.completedByMonth.forEach { (month, count) ->
                        StatRow(MediaStatsCalculator.monthTitle(month), count.toString())
                    }
                }
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
