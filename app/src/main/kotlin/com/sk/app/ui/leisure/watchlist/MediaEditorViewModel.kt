package com.sk.app.ui.leisure.watchlist

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.repo.MediaTitleInput
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Состояние редактора тайтла. */
data class MediaEditorUiState(
    val id: Long? = null,
    val title: String = "",
    val originalTitle: String = "",
    val type: MediaType = MediaType.MOVIE,
    val year: String = "",
    val genres: String = "",
    val description: String = "",
    val reason: String = "",
    val status: MediaStatus = MediaStatus.PLANNED,
    val rating: Int? = null,
    val comment: String = "",
    val currentSeason: String = "",
    val currentEpisode: String = "",
    val totalEpisodes: String = "",
    val posterPath: String? = null,
    val isFavorite: Boolean = false,
    val addedAt: Long = 0,
    val startedAt: Long? = null,
    val finishedAt: Long? = null,
    val isLoaded: Boolean = false,
    val isWorking: Boolean = false,
    val error: String? = null,
    val savedId: Long? = null
)

/** Редактор карточки произведения. */
class MediaEditorViewModel(
    private val container: AppContainer,
    private val titleId: Long?
) : ViewModel() {

    private val _state = MutableStateFlow(MediaEditorUiState())
    val state: StateFlow<MediaEditorUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            if (titleId != null && titleId > 0) {
                val current = container.media.get(titleId)
                if (current != null) {
                    _state.value = MediaEditorUiState(
                        id = current.id,
                        title = current.title,
                        originalTitle = current.originalTitle.orEmpty(),
                        type = current.type,
                        year = current.year?.toString().orEmpty(),
                        genres = current.genres.joinToString(", "),
                        description = current.description,
                        reason = current.reason,
                        status = current.status,
                        rating = current.rating,
                        comment = current.comment,
                        currentSeason = current.currentSeason?.toString().orEmpty(),
                        currentEpisode = current.currentEpisode?.toString().orEmpty(),
                        totalEpisodes = current.totalEpisodes?.toString().orEmpty(),
                        posterPath = current.posterPath,
                        isFavorite = current.isFavorite,
                        addedAt = current.addedAt,
                        startedAt = current.startedAt,
                        finishedAt = current.finishedAt,
                        isLoaded = true
                    )
                } else {
                    _state.value = _state.value.copy(isLoaded = true, error = "Произведение не найдено")
                }
            } else {
                _state.value = _state.value.copy(isLoaded = true)
            }
        }
    }

    fun setTitle(value: String) = update { copy(title = value) }
    fun setOriginalTitle(value: String) = update { copy(originalTitle = value) }
    fun setType(value: MediaType) = update { copy(type = value) }
    fun setYear(value: String) = update { copy(year = value.filter { it.isDigit() }.take(4)) }
    fun setGenres(value: String) = update { copy(genres = value) }
    fun setDescription(value: String) = update { copy(description = value) }
    fun setComment(value: String) = update { copy(comment = value) }
    fun setCurrentSeason(value: String) = update { copy(currentSeason = value.filter { it.isDigit() }.take(3)) }
    fun setCurrentEpisode(value: String) = update { copy(currentEpisode = value.filter { it.isDigit() }.take(5)) }
    fun setTotalEpisodes(value: String) = update { copy(totalEpisodes = value.filter { it.isDigit() }.take(5)) }
    fun toggleFavorite() = update { copy(isFavorite = !isFavorite) }
    fun setRating(value: Int?) = update { copy(rating = value) }

    fun setStatus(value: MediaStatus) = update { copy(status = value) }

    fun setStartedAt(value: Long?) = update { copy(startedAt = value) }
    fun setFinishedAt(value: Long?) = update { copy(finishedAt = value) }

    /** Постер выбран из галереи: файл сохраняется сразу, путь — в состоянии. */
    fun pickPoster(uri: Uri) {
        update { copy(isWorking = true, error = null) }
        viewModelScope.launch {
            val key = state.value.id ?: 0L
            // Чтение и сжатие картинки — в фоновом потоке.
            val path = withContext(Dispatchers.IO) { container.photoStorage.savePoster(uri, key) }
            if (path == null) {
                update { copy(isWorking = false, error = "Не удалось загрузить изображение") }
            } else {
                val previous = state.value.posterPath
                if (previous != null && previous != path) container.photoStorage.delete(previous)
                update { copy(posterPath = path, isWorking = false) }
            }
        }
    }

    /** Постер загружается по прямой ссылке. */
    fun posterFromUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
            update { copy(error = "Введите ссылку на изображение") }
            return
        }
        update { copy(isWorking = true, error = null) }
        viewModelScope.launch {
            // Сеть и сжатие — только в фоновом потоке: в главном потоке
            // Android запрещает сетевые запросы.
            val bytes = withContext(Dispatchers.IO) { container.photoStorage.downloadImage(trimmed) }
            if (bytes == null) {
                update { copy(isWorking = false, error = "Не удалось загрузить изображение по ссылке") }
                return@launch
            }
            val key = state.value.id ?: 0L
            val path = withContext(Dispatchers.IO) { container.photoStorage.savePosterBytes(bytes, key) }
            if (path == null) {
                update { copy(isWorking = false, error = "Не удалось сохранить изображение") }
            } else {
                val previous = state.value.posterPath
                if (previous != null && previous != path) container.photoStorage.delete(previous)
                update { copy(posterPath = path, isWorking = false) }
            }
        }
    }

    /** Удаление постера из карточки. */
    fun removePoster() {
        val previous = state.value.posterPath
        viewModelScope.launch {
            container.photoStorage.delete(previous)
            update { copy(posterPath = null) }
        }
    }

    /** Сохранение карточки. Только название обязательно. */
    fun save(onSaved: (Long) -> Unit) {
        val current = state.value
        if (current.title.isBlank()) {
            update { copy(error = "Укажите название произведения") }
            return
        }
        update { copy(isWorking = true, error = null) }
        viewModelScope.launch {
            runCatching {
                container.media.save(
                    MediaTitleInput(
                        id = current.id,
                        title = current.title,
                        originalTitle = current.originalTitle,
                        type = current.type,
                        year = current.year.toIntOrNull(),
                        genres = current.genres.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                        description = current.description,
                        reason = current.reason,
                        status = current.status,
                        rating = current.rating,
                        comment = current.comment,
                        currentSeason = current.currentSeason.toIntOrNull(),
                        currentEpisode = current.currentEpisode.toIntOrNull(),
                        totalEpisodes = current.totalEpisodes.toIntOrNull(),
                        posterPath = current.posterPath,
                        isFavorite = current.isFavorite,
                        startedAt = current.startedAt,
                        finishedAt = current.finishedAt
                    ),
                    promptOnWatch = true
                )
            }.onSuccess { id ->
                update { copy(isWorking = false, savedId = id) }
                onSaved(id)
            }.onFailure { error ->
                update { copy(isWorking = false, error = error.message ?: "Не удалось сохранить") }
            }
        }
    }

    fun clearError() = update { copy(error = null) }

    private fun update(transform: MediaEditorUiState.() -> MediaEditorUiState) {
        _state.value = _state.value.transform()
    }
}
