/*
 * Устаревший экран: раздел «Досуг» заменён на «Что посмотреть?» 2.0
 * (см. ui/leisure/watch). Этот файл оставлен как запасной вариант прежней
 * коллекции: маршрут снят, экран не открывается из навигации.
 */package com.sk.app.ui.leisure.watchlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.settings.MediaViewMode
import com.sk.app.domain.MediaCollection
import com.sk.app.domain.MediaFilter
import com.sk.app.domain.MediaSort
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.MediaType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Состояние экрана коллекции. */
data class WatchlistUiState(
    val status: MediaStatus = MediaStatus.PLANNED,
    val items: List<MediaTitle> = emptyList(),
    val counts: Map<MediaStatus, Int> = emptyMap(),
    val query: String = "",
    val filter: MediaFilter = MediaFilter(),
    val sort: MediaSort = MediaSort.NAME,
    val ascending: Boolean = true,
    val viewMode: MediaViewMode = MediaViewMode.GRID,
    val genres: List<String> = emptyList(),
    val years: List<Int> = emptyList(),
    val total: Int = 0,
    val isLoading: Boolean = true
) {
    /** Применены ли фильтры — показываем кнопку сброса. */
    val hasFilters: Boolean
        get() = filter.types.isNotEmpty() || filter.genres.isNotEmpty() ||
            filter.yearFrom != null || filter.yearTo != null ||
            filter.minRating != null || filter.favoriteOnly
}

/** Экран коллекции «Что посмотреть?». */
class WatchlistViewModel(private val container: AppContainer) : ViewModel() {

    private val query = MutableStateFlow("")
    private val status = MutableStateFlow(MediaStatus.PLANNED)
    private val filter = MutableStateFlow(MediaFilter())

    val state: StateFlow<WatchlistUiState> = combine(
        container.media.observeTitles(),
        container.settings.settings,
        query,
        status,
        filter
    ) { titles, settings, currentQuery, currentStatus, currentFilter ->
        val byStatus = titles.filter { it.status == currentStatus }
        val items = MediaCollection.apply(byStatus, currentFilter, settings.mediaSort, settings.mediaSortAscending)
        WatchlistUiState(
            status = currentStatus,
            items = items,
            counts = MediaStatus.entries.associateWith { code ->
                titles.count { it.status == code }
            },
            query = currentQuery,
            filter = currentFilter,
            sort = settings.mediaSort,
            ascending = settings.mediaSortAscending,
            viewMode = settings.mediaViewMode,
            genres = MediaCollection.allGenres(titles),
            years = MediaCollection.allYears(titles),
            total = titles.size,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WatchlistUiState())

    fun setQuery(value: String) {
        query.value = value
    }

    fun setStatus(value: MediaStatus) {
        status.value = value
    }

    fun setFilter(value: MediaFilter) {
        filter.value = value
    }

    fun toggleTypeFilter(type: MediaType) {
        val current = filter.value
        val types = if (type in current.types) current.types - type else current.types + type
        setFilter(current.copy(types = types))
    }

    fun toggleGenreFilter(genre: String) {
        val current = filter.value
        val genres = if (current.genres.any { it.equals(genre, ignoreCase = true) }) {
            current.genres.filterNot { it.equals(genre, ignoreCase = true) }.toSet()
        } else {
            current.genres + genre
        }
        setFilter(current.copy(genres = genres))
    }

    fun resetFilter() {
        filter.value = MediaFilter(query = query.value)
    }

    /** Режим показа сохраняется: пользовательский выбор переживает перезапуск. */
    fun setViewMode(mode: MediaViewMode) {
        viewModelScope.launch { container.settings.setMediaViewMode(mode) }
    }

    /** Сортировка сохраняется вместе с направлением. */
    fun setSort(sort: MediaSort, ascending: Boolean = state.value.ascending) {
        viewModelScope.launch { container.settings.setMediaSort(sort, ascending) }
    }

    fun toggleFavorite(id: Long, value: Boolean) {
        viewModelScope.launch { container.media.setFavorite(id, value) }
    }

    fun changeStatus(id: Long, newStatus: MediaStatus) {
        viewModelScope.launch { container.media.setStatus(id, newStatus) }
    }

    fun deleteTitle(id: Long) {
        viewModelScope.launch { container.media.delete(id) }
    }
}
