package com.sk.app.ui.leisure.watchlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.domain.MediaPrompt
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.MediaType
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.skViewModel
import com.sk.app.ui.create.openChatGpt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Параметры подбора на экране. */
data class RecommendUiState(
    val scenario: MediaPrompt.Scenario = MediaPrompt.Scenario.DEFAULT,
    val types: Set<MediaType> = emptySet(),
    val genres: String = "",
    val excludedGenres: String = "",
    val count: Int = 10,
    val period: String = "",
    val wishes: String = "",
    val useHistory: Boolean = true,
    val usePersonalRatings: Boolean = false,
    val usePersonalComments: Boolean = false,
    val useImpressions: Boolean = false,
    val useRewatchPreference: Boolean = false,
    val usePlanned: Boolean = false,
    val useWatching: Boolean = false,
    val useFavorites: Boolean = false,
    val excludeWatched: Boolean = true,
    val titles: List<MediaTitle> = emptyList()
)

class RecommendViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(RecommendUiState())
    val state: StateFlow<RecommendUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state.value = _state.value.copy(titles = container.media.allTitles())
        }
    }

    private var events: Map<Long, List<com.sk.app.data.db.entity.WatchHistoryEntry>> = emptyMap()

    init {
        viewModelScope.launch {
            container.media.diary.observeHistory().collect { history -> events = history.groupBy { it.mediaId } }
        }
    }

    fun setUsePersonalRatings(value: Boolean) { _state.value = _state.value.copy(usePersonalRatings = value) }
    fun setUsePersonalComments(value: Boolean) { _state.value = _state.value.copy(usePersonalComments = value) }
    fun setUseImpressions(value: Boolean) { _state.value = _state.value.copy(useImpressions = value) }
    fun setUseRewatchPreference(value: Boolean) { _state.value = _state.value.copy(useRewatchPreference = value) }

    fun setTypes(value: Set<MediaType>) {
        _state.value = _state.value.copy(types = value)
    }

    fun setGenres(value: String) {
        _state.value = _state.value.copy(genres = value)
    }

    fun setExcludedGenres(value: String) {
        _state.value = _state.value.copy(excludedGenres = value)
    }

    fun setCount(value: Int) {
        _state.value = _state.value.copy(count = value)
    }

    fun setPeriod(value: String) {
        _state.value = _state.value.copy(period = value)
    }

    fun setWishes(value: String) {
        _state.value = _state.value.copy(wishes = value)
    }

    fun setUseHistory(value: Boolean) {
        _state.value = _state.value.copy(useHistory = value)
    }

    fun setUsePlanned(value: Boolean) {
        _state.value = _state.value.copy(usePlanned = value)
    }

    fun setUseWatching(value: Boolean) {
        _state.value = _state.value.copy(useWatching = value)
    }

    fun setUseFavorites(value: Boolean) {
        _state.value = _state.value.copy(useFavorites = value)
    }

    fun setExcludeWatched(value: Boolean) {
        _state.value = _state.value.copy(excludeWatched = value)
    }

    /**
     * Выбор сценария.
     *
     * Сценарий задаёт основу подбора; отдельные настройки можно поправить
     * вручную после выбора.
     */
    fun setScenario(value: MediaPrompt.Scenario) {
        _state.value = _state.value.copy(
            scenario = value,
            types = value.types.toSet(),
            genres = value.genres.joinToString(", "),
            count = value.count,
            period = value.period,
            wishes = value.wishes,
            useHistory = value.useHistory,
            usePlanned = value.usePlanned,
            useWatching = value.useWatching,
            useFavorites = value.useFavorites
        )
    }

    /** Промт первого этапа: читаемые рекомендации. */
    fun buildPrompt(): String {
        val current = _state.value
        val request = MediaPrompt.Request(
            scenario = current.scenario,
            types = current.types.toList(),
            genres = splitList(current.genres),
            excludedGenres = splitList(current.excludedGenres),
            count = current.count,
            period = current.period,
            wishes = current.wishes,
            useHistory = current.useHistory,
            usePlanned = current.usePlanned,
            useWatching = current.useWatching,
            useFavorites = current.useFavorites,
            excludeWatched = current.excludeWatched
        )
        return MediaPrompt.buildPrompt(request, context())
    }

    /** Промт второго этапа: технический ответ для импорта. */
    fun buildImportPrompt(chosen: List<String>): String = MediaPrompt.buildImportPrompt(chosen)

    /** Данные коллекции для промта. */
    private fun context(): MediaPrompt.Context {
        val titles = _state.value.titles
        val watched = titles.filter { it.status == MediaStatus.WATCHED }
        val genres = titles
            .flatMap { it.genres }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .groupingBy { it.lowercase() }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(6)
            .map { it.key }
        return MediaPrompt.Context(
            existingTitles = titles.map { it.title },
            watched = watched.map { describe(it) },
            planned = titles.filter { it.status == MediaStatus.PLANNED }.map { it.title },
            watching = titles.filter { it.status == MediaStatus.WATCHING }.map { it.title },
            favorites = titles.filter { it.isFavorite }.map { it.title },
            topGenres = genres,
            watchedTitles = watched.map { it.title }
        )
    }

    /** Строка истории просмотров: название, год, жанры, оценка, комментарий. */
    private fun describe(title: MediaTitle): String = buildString {
        append(title.title)
        title.year?.let { append(" ($it)") }
        if (title.genres.isNotEmpty()) append(" — ${title.genres.joinToString(", ")}")
        val options = _state.value
        val latest = events[title.id]?.firstOrNull()
        if (options.usePersonalRatings) title.rating?.let { append(" — оценка $it/10") }
        if (options.usePersonalComments) {
            (latest?.review?.takeIf { it.isNotBlank() } ?: title.comment.takeIf { it.isNotBlank() })
                ?.let { append(" — ${it.trim()}") }
        }
        if (options.useImpressions) latest?.impressions?.takeIf { it.isNotEmpty() }?.let {
            append(" — впечатления: ${it.joinToString(", ")}")
        }
        if (options.useRewatchPreference) latest?.rewatchPreference?.let { append(" — пересмотр: $it") }
    }

    private fun splitList(value: String): List<String> = value
        .split(',')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
}

/**
 * Экран «Подобрать тайтлы».
 *
 * Технический промт на экране не показывается: он копируется в буфер и
 * открывает ChatGPT. Все настройки необязательны.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecommendScreen(
    onBack: () -> Unit,
    onOpenResponse: () -> Unit,
    onOpenPreferences: () -> Unit
) {
    val viewModel = skViewModel(key = "media_recommend") { RecommendViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Подобрать тайтлы") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(onOpenPreferences, Modifier.fillMaxWidth()) { Text("Рекомендации по предпочтениям") }
            SectionCard(title = "Сценарий") {
                Text(
                    text = state.scenario.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MediaPrompt.Scenario.entries.toList()) { scenario ->
                        FilterChip(
                            selected = state.scenario == scenario,
                            onClick = { viewModel.setScenario(scenario) },
                            label = { Text(scenario.title) }
                        )
                    }
                }
            }

            SectionCard(title = "Тип произведений") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MediaType.entries.toList()) { type ->
                        FilterChip(
                            selected = type in state.types,
                            onClick = {
                                viewModel.setTypes(
                                    if (type in state.types) state.types - type else state.types + type
                                )
                            },
                            label = { Text(type.title) }
                        )
                    }
                }
            }

            SectionCard(title = "Жанры") {
                OutlinedTextField(
                    value = state.genres,
                    onValueChange = viewModel::setGenres,
                    label = { Text("Желаемые — через запятую") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.excludedGenres,
                    onValueChange = viewModel::setExcludedGenres,
                    label = { Text("Нежелательные — через запятую") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            SectionCard(title = "Сколько и когда") {
                Text("Количество рекомендаций: ${state.count}", style = MaterialTheme.typography.bodyMedium)
                androidx.compose.material3.Slider(
                    value = state.count.toFloat(),
                    onValueChange = { viewModel.setCount(it.toInt()) },
                    valueRange = 1f..30f,
                    steps = 28
                )
                OutlinedTextField(
                    value = state.period,
                    onValueChange = viewModel::setPeriod,
                    label = { Text("Предпочтительный период — например, «последние 5 лет»") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.wishes,
                    onValueChange = viewModel::setWishes,
                    label = { Text("Дополнительные пожелания") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            SectionCard(title = "Что учитывать") {
                ToggleRow("Историю просмотров", state.useHistory, viewModel::setUseHistory)
                if (state.useHistory) {
                    ToggleRow("Личные оценки", state.usePersonalRatings, viewModel::setUsePersonalRatings)
                    ToggleRow("Личные комментарии", state.usePersonalComments, viewModel::setUsePersonalComments)
                    ToggleRow("Теги впечатлений", state.useImpressions, viewModel::setUseImpressions)
                    ToggleRow("Желание пересмотреть", state.useRewatchPreference, viewModel::setUseRewatchPreference)
                }
                ToggleRow("Запланированные произведения", state.usePlanned, viewModel::setUsePlanned)
                ToggleRow("Текущие просмотры", state.useWatching, viewModel::setUseWatching)
                ToggleRow("Избранное", state.useFavorites, viewModel::setUseFavorites)
                ToggleRow("Не предлагать уже просмотренное", state.excludeWatched, viewModel::setExcludeWatched)
            }

            Button(
                onClick = {
                    val prompt = viewModel.buildPrompt()
                    clipboard.setText(AnnotatedString(prompt))
                    scope.launch {
                        snackbar.showSnackbar(
                            "Промт скопирован",
                            duration = androidx.compose.material3.SnackbarDuration.Short
                        )
                        delay(1100)
                        openChatGpt(context)
                        onOpenResponse()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                Text("  Создать и скопировать промт")
            }

            SectionCard(title = "Второй шаг") {
                Text(
                    text = "После того как ChatGPT покажет рекомендации, выберите нужные и " +
                        "попросите технический ответ. Здесь можно сразу подготовить промт для этого.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = chosen,
                    onValueChange = { chosen = it },
                    label = { Text("Выбранные произведения — через запятую") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        val list = chosen.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                        clipboard.setText(AnnotatedString(viewModel.buildImportPrompt(list)))
                        scope.launch { snackbar.showSnackbar("Промт скопирован") }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Скопировать промт для импорта") }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
