package com.sk.app.ui.leisure.watch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.repo.MediaTitleInput
import com.sk.app.data.repo.toInput
import com.sk.app.data.tmdb.TmdbCollectionRef
import com.sk.app.data.tmdb.TmdbMapper
import com.sk.app.data.tmdb.TmdbResult
import com.sk.app.data.tmdb.TmdbSettings
import com.sk.app.domain.MediaFranchise
import com.sk.app.domain.MediaEpisode
import com.sk.app.domain.MediaList
import com.sk.app.domain.MediaMatchCandidate
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.MediaType
import com.sk.app.domain.MediaWork
import com.sk.app.domain.TmdbType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Состояние раздела «Что посмотреть?». */
data class WatchUiState(
    val titles: List<MediaTitle> = emptyList(),
    val counts: Map<MediaStatus, Int> = emptyMap(),
    val lists: List<MediaList> = emptyList(),
    val franchises: List<MediaFranchise> = emptyList(),
    val tmdb: TmdbSettings = TmdbSettings(),
    val isLoading: Boolean = true,
    /** Состав подборок: идентификатор подборки — её карточки. */
    val listMembers: Map<String, List<MediaTitle>> = emptyMap()
) {
    /** Тайтлы в процессе просмотра — для «Продолжить просмотр». */
    val continueWatching: List<MediaTitle>
        get() = titles.filter { it.status == MediaStatus.WATCHING || it.hasProgress }

    /** Тайтлы, запланированные к просмотру. */
    val planned: List<MediaTitle>
        get() = titles.filter { it.status == MediaStatus.PLANNED }

    /** Избранное — отдельно от статусов. */
    val favorites: List<MediaTitle>
        get() = titles.filter { it.isFavorite }
}

/**
 * Раздел «Что посмотреть?»: коллекция, подборки, франшизы и настройки TMDB.
 */
class WatchViewModel(private val container: AppContainer) : ViewModel() {

    val state: StateFlow<WatchUiState> = combine(
        container.media.observeTitles(),
        container.mediaLists.observeLists(),
        container.mediaLists.observeAllItems(),
        container.mediaFranchises.observeAll(),
        container.tmdb.settings
    ) { titles, lists, items, franchises, tmdb ->
        val byId = titles.associateBy { it.id }
        val members = items
            .groupBy { it.listId }
            .mapValues { (_, rows) -> rows.mapNotNull { byId[it.titleId] } }
        WatchUiState(
            titles = titles,
            counts = MediaStatus.entries.associateWith { code -> titles.count { it.status == code } },
            lists = lists,
            franchises = franchises,
            tmdb = tmdb,
            isLoading = false,
            listMembers = members
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WatchUiState())

    // ------------------------------------------------------------ коллекция

    fun setStatus(id: Long, status: MediaStatus) {
        viewModelScope.launch { container.media.setStatus(id, status) }
    }

    fun toggleFavorite(id: Long, value: Boolean) {
        viewModelScope.launch { container.media.setFavorite(id, value) }
    }

    fun deleteTitle(id: Long) {
        viewModelScope.launch { container.media.delete(id) }
    }

    /** Обновление личной оценки и комментария. */
    fun updatePersonal(id: Long, rating: Int?, comment: String) {
        viewModelScope.launch {
            val current = container.media.get(id) ?: return@launch
            container.media.save(
                MediaTitleInput(
                    id = current.id,
                    title = current.title,
                    originalTitle = current.originalTitle,
                    type = current.type,
                    year = current.year,
                    genres = current.genres,
                    description = current.description,
                    reason = current.reason,
                    status = current.status,
                    rating = rating,
                    comment = comment,
                    currentSeason = current.currentSeason,
                    currentEpisode = current.currentEpisode,
                    totalEpisodes = current.totalEpisodes,
                    posterPath = current.posterPath,
                    isFavorite = current.isFavorite,
                    startedAt = current.startedAt,
                    finishedAt = current.finishedAt,
                    tmdbId = current.tmdbId,
                    tmdbType = current.tmdbType,
                    backdropPath = current.backdropPath,
                    voteAverage = current.voteAverage,
                    voteCount = current.voteCount,
                    runtime = current.runtime,
                    originalLanguage = current.originalLanguage,
                    tmdbStatus = current.tmdbStatus,
                    collectionId = current.collectionId,
                    collectionName = current.collectionName,
                    matchCandidates = current.matchCandidates
                )
            )
        }
    }

    /** Добавление произведения из TMDB в коллекцию. */
    suspend fun addWork(work: MediaWork, status: MediaStatus = MediaStatus.PLANNED): Long =
        container.media.createFromWork(work, status)

    /** Обновление карточки данными из TMDB. */
    suspend fun refreshFromTmdb(id: Long, work: MediaWork) {
        container.media.linkToWork(id, work)
    }

    /** Выбор одного из найденных вариантов. */
    fun applyMatchCandidate(titleId: Long, candidate: MediaMatchCandidate) {
        viewModelScope.launch { container.media.applyMatchCandidate(titleId, candidate) }
    }

    // -------------------------------------------------------------- эпизоды

    fun setEpisodeWatched(titleId: Long, season: Int, episode: Int, watched: Boolean) {
        viewModelScope.launch {
            container.media.setEpisodeWatched(titleId, season, episode, watched)
        }
    }

    fun setSeasonWatched(titleId: Long, season: Int, episodeCount: Int, watched: Boolean) {
        viewModelScope.launch {
            container.media.setSeasonWatched(titleId, season, episodeCount, watched)
        }
    }

    // ------------------------------------------------------------- подборки

    fun createList(name: String, description: String, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            val id = container.mediaLists.create(name, description)
            onDone(id)
        }
    }

    fun renameList(list: MediaList, name: String, description: String) {
        viewModelScope.launch {
            container.mediaLists.update(list.copy(name = name, description = description))
        }
    }

    fun deleteList(id: String) {
        viewModelScope.launch { container.mediaLists.delete(id) }
    }

    fun addToList(listId: String, titleId: Long) {
        viewModelScope.launch {
            container.mediaLists.addTitle(listId, titleId)
            container.mediaLists.refreshCover(listId)
        }
    }

    fun removeFromList(listId: String, titleId: Long) {
        viewModelScope.launch {
            container.mediaLists.removeTitle(listId, titleId)
            container.mediaLists.refreshCover(listId)
        }
    }

    fun moveInList(listId: String, titleId: Long, newIndex: Int) {
        viewModelScope.launch { container.mediaLists.moveTitle(listId, titleId, newIndex) }
    }

    // ------------------------------------------------------------ франшизы

    fun saveFranchise(franchise: MediaFranchise) {
        viewModelScope.launch { container.mediaFranchises.save(franchise) }
    }

    fun deleteFranchise(id: Int) {
        viewModelScope.launch { container.mediaFranchises.delete(id) }
    }

    fun addToFranchise(franchiseId: Int, titleId: Long) {
        viewModelScope.launch { container.mediaFranchises.addTitle(franchiseId, titleId) }
    }

    /** Поиск кинофраншиз в базе TMDB. */
    suspend fun searchFranchises(query: String): List<TmdbCollectionRef> =
        when (val result = container.tmdb.searchCollection(query)) {
            is TmdbResult.Ok -> result.value
            is TmdbResult.Err -> emptyList()
        }

    /** Части кинофраншизы. */
    suspend fun franchiseParts(collectionId: Int): List<MediaWork> =
        when (val result = container.tmdb.collection(collectionId)) {
            is TmdbResult.Ok -> result.value.parts.map {
                TmdbMapper.work(it, TmdbType.byCode(it.mediaType))
            }
            is TmdbResult.Err -> emptyList()
        }

    // ---------------------------------------------------------- настройки

    fun setApiKey(value: String) {
        viewModelScope.launch { container.tmdb.setApiKey(value) }
    }

    fun setLanguage(value: String) {
        viewModelScope.launch { container.tmdb.setLanguage(value) }
    }

    /** Проверка связи с TMDB. */
    suspend fun checkTmdb(): String = when (val result = container.tmdb.check()) {
        is TmdbResult.Ok -> result.value
        is TmdbResult.Err -> result.message
    }
}

/** Состояние витрин и поиска TMDB. */
data class BrowseUiState(
    val trending: List<MediaWork> = emptyList(),
    val popularMovies: List<MediaWork> = emptyList(),
    val popularSeries: List<MediaWork> = emptyList(),
    val anime: List<MediaWork> = emptyList(),
    val searchResults: List<MediaWork> = emptyList(),
    val query: String = "",
    val type: TmdbType? = null,
    val isSearching: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val hasKey: Boolean = false
)

/**
 * Витрины и поиск TMDB.
 *
 * Без ключа запросы не выполняются: приложение показывает локальную
 * коллекцию и честное сообщение о том, что ключ не задан.
 */
class WatchBrowseViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(BrowseUiState())
    val state: StateFlow<BrowseUiState> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            container.tmdb.settings.collect { settings ->
                _state.value = _state.value.copy(hasKey = settings.hasKey)
                if (settings.hasKey) loadShowcase() else clearRemote()
            }
        }
    }

    /** Загрузка витрин главного экрана. */
    fun loadShowcase() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, error = null)
            val trending = container.tmdb.trending()
            val movies = container.tmdb.popularMovies()
            val series = container.tmdb.popularSeries()
            val anime = container.tmdb.anime()
            val error = listOf(trending, movies, series, anime)
                .filterIsInstance<TmdbResult.Err>()
                .firstOrNull()
                ?.message
            _state.value = _state.value.copy(
                trending = (trending as? TmdbResult.Ok)?.value.orEmpty(),
                popularMovies = (movies as? TmdbResult.Ok)?.value.orEmpty(),
                popularSeries = (series as? TmdbResult.Ok)?.value.orEmpty(),
                anime = (anime as? TmdbResult.Ok)?.value.orEmpty(),
                isLoading = false,
                error = error
            )
        }
    }

    /** Очистка витрин: ключ не задан или сеть недоступна. */
    private fun clearRemote() {
        _state.value = _state.value.copy(
            trending = emptyList(),
            popularMovies = emptyList(),
            popularSeries = emptyList(),
            anime = emptyList(),
            searchResults = emptyList(),
            isLoading = false,
            error = null
        )
    }

    /** Поиск с задержкой: запрос уходит после паузы в наборе букв. */
    fun setQuery(value: String) {
        _state.value = _state.value.copy(query = value)
        searchJob?.cancel()
        if (value.isBlank()) {
            _state.value = _state.value.copy(searchResults = emptyList(), isSearching = false, error = null)
            return
        }
        searchJob = viewModelScope.launch {
            delay(450)
            runSearch(value, _state.value.type)
        }
    }

    /** Смена типа поиска: фильм, сериал или все сразу. */
    fun setType(type: TmdbType?) {
        _state.value = _state.value.copy(type = type)
        val query = _state.value.query
        if (query.isNotBlank()) {
            searchJob?.cancel()
            searchJob = viewModelScope.launch {
                delay(300)
                runSearch(query, type)
            }
        }
    }

    /** Повторный поиск — по кнопке. */
    fun retry() {
        val query = _state.value.query
        if (query.isBlank()) {
            loadShowcase()
        } else {
            viewModelScope.launch { runSearch(query, _state.value.type) }
        }
    }

    /** Сам поиск. */
    private suspend fun runSearch(query: String, type: TmdbType?) {
        _state.value = _state.value.copy(isSearching = true, error = null)
        when (val result = container.tmdb.search(query, type)) {
            is TmdbResult.Ok -> _state.value = _state.value.copy(
                searchResults = result.value,
                isSearching = false
            )
            is TmdbResult.Err -> _state.value = _state.value.copy(
                searchResults = emptyList(),
                isSearching = false,
                error = result.message
            )
        }
    }
}

/** Тип произведения по данным TMDB для фильтра поиска. */
fun MediaType.toTmdbType(): TmdbType? = when (this) {
    MediaType.MOVIE, MediaType.CARTOON -> TmdbType.MOVIE
    MediaType.SERIES, MediaType.ANIMATED_SERIES -> TmdbType.TV
    MediaType.ANIME -> TmdbType.TV
    MediaType.OTHER -> null
}

/**
 * Данные карточки произведения.
 *
 * Карточка бывает двух видов: локальная (уже в коллекции) и из базы TMDB.
 * Локальная показывает личные данные, база — описание, сезоны, похожие
 * и франшизу.
 */
class WatchDetailViewModel(private val container: AppContainer) : ViewModel() {

    private val _work = MutableStateFlow<MediaWork?>(null)
    val work: StateFlow<MediaWork?> = _work.asStateFlow()

    private val _similar = MutableStateFlow<List<MediaWork>>(emptyList())
    val similar: StateFlow<List<MediaWork>> = _similar.asStateFlow()

    private val _parts = MutableStateFlow<List<MediaWork>>(emptyList())
    val parts: StateFlow<List<MediaWork>> = _parts.asStateFlow()

    private val _episodes = MutableStateFlow<List<MediaEpisode>>(emptyList())
    val episodes: StateFlow<List<MediaEpisode>> = _episodes.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** Отметки о просмотренных эпизодах. */
    fun watchedEpisodes(titleId: Long) =
        container.media.observeWatchedEpisodes(titleId).map { rows ->
            rows.map { it.seasonNumber to it.episodeNumber }.toSet()
        }

    /** Загрузка карточки из TMDB. */
    fun load(tmdbId: Int, type: TmdbType) {
        viewModelScope.launch {
            _busy.value = true
            _error.value = null
            when (val result = container.tmdb.details(tmdbId, type)) {
                is TmdbResult.Ok -> {
                    _work.value = result.value
                    loadSimilar(tmdbId, type)
                    val collectionId = result.value.collectionId
                    if (collectionId != null) loadParts(collectionId)
                }
                is TmdbResult.Err -> _error.value = result.message
            }
            _busy.value = false
        }
    }

    /** Похожие произведения. */
    fun loadSimilar(tmdbId: Int, type: TmdbType) {
        viewModelScope.launch {
            when (val result = container.tmdb.similar(tmdbId, type)) {
                is TmdbResult.Ok -> _similar.value = result.value
                is TmdbResult.Err -> Unit
            }
        }
    }

    /** Части кинофраншизы. */
    fun loadParts(collectionId: Int) {
        viewModelScope.launch {
            when (val result = container.tmdb.collection(collectionId)) {
                is TmdbResult.Ok -> _parts.value = result.value.parts.map {
                    TmdbMapper.work(it, TmdbType.byCode(it.mediaType))
                }
                is TmdbResult.Err -> Unit
            }
        }
    }

    /** Эпизоды сезона. */
    fun loadSeason(tmdbId: Int, season: Int) {
        viewModelScope.launch {
            when (val result = container.tmdb.seasonEpisodes(tmdbId, season)) {
                is TmdbResult.Ok -> _episodes.value = result.value
                is TmdbResult.Err -> _error.value = result.message
            }
        }
    }

    /** Добавление произведения в коллекцию. */
    suspend fun addToCollection(work: MediaWork, status: MediaStatus = MediaStatus.PLANNED): Long =
        container.media.createFromWork(work, status)

    /** Сверка локальной карточки с TMDB. */
    suspend fun refresh(titleId: Long, work: MediaWork) =
        container.media.linkToWork(titleId, work)
}
