package com.sk.app.ui.leisure.watchlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.domain.MediaFilter
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.MediaType
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.skViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Состояние случайного выбора. */
data class RandomPickUiState(
    val picked: MediaTitle? = null,
    val candidates: List<MediaTitle> = emptyList(),
    val genres: List<String> = emptyList(),
    val types: Set<MediaType> = emptySet(),
    val selectedGenres: Set<String> = emptySet(),
    val isWorking: Boolean = false
)

class RandomPickViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(RandomPickUiState())
    val state: StateFlow<RandomPickUiState> = _state.asStateFlow()

    init {
        reload()
    }

    private fun reload() {
        viewModelScope.launch {
            val planned = container.media.allTitles().filter { it.status == MediaStatus.PLANNED }
            _state.value = _state.value.copy(
                candidates = planned,
                genres = planned.flatMap { it.genres }.distinct().sorted()
            )
        }
    }

    fun toggleType(type: MediaType) {
        val current = _state.value
        _state.value = current.copy(
            types = if (type in current.types) current.types - type else current.types + type
        )
    }

    fun toggleGenre(genre: String) {
        val current = _state.value
        _state.value = current.copy(
            selectedGenres = if (genre in current.selectedGenres) {
                current.selectedGenres - genre
            } else {
                current.selectedGenres + genre
            }
        )
    }

    /** Случайный выбор из запланированных с учётом фильтров. */
    fun pick() {
        val current = _state.value
        val filtered = current.candidates.filter { title ->
            val matchesType = current.types.isEmpty() || title.type in current.types
            val matchesGenre = current.selectedGenres.isEmpty() || title.genres.any { genre ->
                current.selectedGenres.any { it.equals(genre, ignoreCase = true) }
            }
            matchesType && matchesGenre
        }
        _state.value = current.copy(
            picked = if (filtered.isEmpty()) null else filtered.random()
        )
    }

    /** Перевод выбранного произведения в статус «В процессе». */
    fun startWatching(onDone: () -> Unit) {
        val picked = _state.value.picked ?: return
        viewModelScope.launch {
            container.media.setStatus(picked.id, MediaStatus.WATCHING)
            _state.value = _state.value.copy(picked = null)
            reload()
            onDone()
        }
    }
}

/** Экран «Что посмотреть сегодня?». */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RandomPickScreen(onBack: () -> Unit) {
    val viewModel = skViewModel(key = "media_random") { RandomPickViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Что посмотреть сегодня?") },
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(title = "Фильтры") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MediaType.entries.toList()) { type ->
                        FilterChip(
                            selected = type in state.types,
                            onClick = { viewModel.toggleType(type) },
                            label = { Text(type.title) }
                        )
                    }
                }
                if (state.genres.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.genres) { genre ->
                            FilterChip(
                                selected = genre in state.selectedGenres,
                                onClick = { viewModel.toggleGenre(genre) },
                                label = { Text(genre) }
                            )
                        }
                    }
                }
                Text(
                    text = "В списке «Хочу посмотреть»: ${state.candidates.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val picked = state.picked
            if (picked == null) {
                Text(
                    text = "Нажмите кнопку — приложение выберет произведение из списка «Хочу посмотреть».",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MediaPoster(
                            path = picked.posterPath,
                            title = picked.title,
                            modifier = Modifier.size(width = 84.dp, height = 126.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = picked.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = subtitleOf(picked),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (picked.description.isNotBlank()) {
                                Text(
                                    text = picked.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.pick() }, modifier = Modifier.weight(1f)) {
                        Text("Повторить")
                    }
                    Button(
                        onClick = { viewModel.startWatching {} },
                        modifier = Modifier.weight(1f)
                    ) { Text("Смотрю") }
                }
            }

            Button(
                onClick = { viewModel.pick() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Casino, contentDescription = null)
                Text("  Выбрать")
            }
        }
    }
}
