package com.sk.app.ui.leisure.watchlist

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.domain.MediaDraft
import com.sk.app.domain.MediaDuplicate
import com.sk.app.domain.MediaJson
import com.sk.app.domain.MediaMatcher
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaTitle
import com.sk.app.ui.create.readClipboard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Что делать с вероятным дубликатом. */
enum class DuplicateResolution(val title: String) {
    SKIP("Пропустить"),
    MERGE("Дополнить карточку"),
    SEPARATE("Добавить отдельно")
}

/** Одна запись предпросмотра импорта. */
data class ImportItem(
    val draft: MediaDraft,
    val included: Boolean = true,
    val duplicate: MediaDuplicate? = null,
    val resolution: DuplicateResolution = DuplicateResolution.SKIP
)

/** Состояние экрана импорта рекомендаций. */
data class MediaImportUiState(
    val text: String = "",
    val items: List<ImportItem> = emptyList(),
    val parseErrors: List<String> = emptyList(),
    val status: MediaStatus = MediaStatus.PLANNED,
    val isParsed: Boolean = false,
    val isWorking: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val copiedPrompt: String? = null
)

/** Импорт рекомендаций ChatGPT в коллекцию. */
class MediaImportViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(MediaImportUiState())
    val state: StateFlow<MediaImportUiState> = _state.asStateFlow()

    private var existing: List<MediaTitle> = emptyList()

    init {
        viewModelScope.launch {
            existing = container.media.allTitles()
        }
    }

    fun setText(value: String) {
        _state.value = _state.value.copy(text = value, error = null)
    }

    /** Вставка из буфера обмена — по явному действию пользователя. */
    fun pasteFromClipboard(context: Context) {
        val text = readClipboard(context)
        if (text.isNullOrBlank()) {
            _state.value = _state.value.copy(error = "В буфере обмена нет текста")
            return
        }
        if (MediaJson.isOwnPrompt(text, _state.value.copiedPrompt)) {
            _state.value = _state.value.copy(
                error = "В буфере обмена находится промт, а не ответ. " +
                    "Скопируйте ответ ChatGPT и вставьте его ещё раз"
            )
            return
        }
        _state.value = _state.value.copy(text = text, error = null)
        parse()
    }

    /** Разбор ответа. */
    fun parse() {
        val text = _state.value.text
        if (text.isBlank()) {
            _state.value = _state.value.copy(error = "Вставьте ответ ChatGPT")
            return
        }
        when (val result = MediaJson.parse(text)) {
            is MediaJson.Result.Failure -> {
                _state.value = _state.value.copy(
                    isParsed = false,
                    items = emptyList(),
                    error = result.message
                )
            }

            is MediaJson.Result.Success -> {
                val items = result.titles.map { draft ->
                    val duplicate = MediaMatcher.findDuplicate(existing, draft)
                    ImportItem(
                        draft = draft,
                        included = duplicate == null,
                        duplicate = duplicate,
                        resolution = if (duplicate == null) {
                            DuplicateResolution.SEPARATE
                        } else {
                            DuplicateResolution.SKIP
                        }
                    )
                }
                _state.value = _state.value.copy(
                    items = items,
                    parseErrors = result.errors,
                    isParsed = true,
                    error = null
                )
            }
        }
    }

    fun toggleIncluded(index: Int) {
        val items = _state.value.items.toMutableList()
        val item = items.getOrNull(index) ?: return
        items[index] = item.copy(included = !item.included)
        _state.value = _state.value.copy(items = items)
    }

    fun selectAll(included: Boolean) {
        _state.value = _state.value.copy(
            items = _state.value.items.map { item ->
                if (item.duplicate != null && item.resolution == DuplicateResolution.SKIP) {
                    item
                } else {
                    item.copy(included = included)
                }
            }
        )
    }

    fun setResolution(index: Int, resolution: DuplicateResolution) {
        val items = _state.value.items.toMutableList()
        val item = items.getOrNull(index) ?: return
        items[index] = item.copy(
            resolution = resolution,
            included = resolution != DuplicateResolution.SKIP
        )
        _state.value = _state.value.copy(items = items)
    }

    /** Правка данных карточки до импорта. */
    fun editDraft(index: Int, draft: MediaDraft) {
        val items = _state.value.items.toMutableList()
        if (index !in items.indices) return
        items[index] = items[index].copy(draft = draft)
        _state.value = _state.value.copy(items = items)
    }

    fun setStatus(status: MediaStatus) {
        _state.value = _state.value.copy(status = status)
    }

    /** Импорт выбранных произведений. */
    fun import(onImported: (Int) -> Unit) {
        val current = _state.value
        val selected = current.items.filter { it.included }
        if (selected.isEmpty()) {
            _state.value = current.copy(error = "Выберите хотя бы одно произведение")
            return
        }
        _state.value = current.copy(isWorking = true, error = null)
        viewModelScope.launch {
            var created = 0
            var merged = 0
            var skipped = 0
            var filled = 0
            var ambiguous = 0
            selected.forEach { item ->
                when {
                    item.duplicate != null && item.resolution == DuplicateResolution.SKIP -> skipped++
                    item.duplicate != null && item.resolution == DuplicateResolution.MERGE -> {
                        val id = container.media.mergeInto(item.duplicate.existing, item.draft)
                        merged++
                        when (container.mediaEnricher.enrich(id, item.draft)) {
                            com.sk.app.data.repo.MediaEnrichOutcome.FILLED -> filled++
                            com.sk.app.data.repo.MediaEnrichOutcome.AMBIGUOUS -> ambiguous++
                            else -> Unit
                        }
                    }

                    else -> {
                        val id = container.media.save(
                            com.sk.app.data.repo.MediaTitleInput(
                                title = item.draft.title,
                                originalTitle = item.draft.originalTitle,
                                type = item.draft.type,
                                year = item.draft.year,
                                genres = item.draft.genres,
                                description = item.draft.description,
                                reason = item.draft.reason,
                                status = current.status,
                                rating = item.draft.rating
                            )
                        )
                        created++
                        // Сразу ищем произведение в базе кино и заполняем карточку.
                        when (container.mediaEnricher.enrich(id, item.draft)) {
                            com.sk.app.data.repo.MediaEnrichOutcome.FILLED -> filled++
                            com.sk.app.data.repo.MediaEnrichOutcome.AMBIGUOUS -> ambiguous++
                            else -> Unit
                        }
                    }
                }
            }
            val parts = mutableListOf<String>()
            if (created > 0) parts += "добавлено $created"
            if (merged > 0) parts += "дополнено $merged"
            if (skipped > 0) parts += "пропущено $skipped"
            if (filled > 0) parts += "уточнено по TMDB $filled"
            if (ambiguous > 0) parts += "нужен выбор для $ambiguous"
            _state.value = _state.value.copy(
                isWorking = false,
                message = parts.joinToString(", ").ifEmpty { "Импортировано" },
                items = emptyList(),
                isParsed = false,
                text = ""
            )
            onImported(created + merged)
        }
    }

    fun clearError() = _state.value.copy(error = null)
}
