package com.sk.app.ui.leisure.watch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.omdb.OmdbErrorKind
import com.sk.app.data.omdb.OmdbResult
import com.sk.app.data.omdb.OmdbSearchItem
import com.sk.app.domain.ImdbIds
import com.sk.app.domain.MediaSort
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.OmdbType
import com.sk.app.domain.OmdbWork
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Состояние поиска в базе кино.
 *
 * @param results найденные произведения.
 * @param saved карточки, уже сохранённые в коллекции: IMDb ID — карточка.
 * @param hint подсказка, когда по запросу ничего не нашлось.
 */
data class WatchSearchUiState(
    val query: String = "",
    val type: OmdbType? = null,
    val results: List<OmdbSearchItem> = emptyList(),
    val totalResults: Int = 0,
    val page: Int = 1,
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val hasKey: Boolean = false,
    val saved: Map<String, MediaTitle> = emptyMap(),
    val hint: String? = null,
    val message: String? = null
) {
    /** Можно ли загрузить следующую страницу. */
    val canLoadMore: Boolean get() = results.isNotEmpty() && page * 10 < totalResults && page < 100
}

/**
 * Поиск произведений в базе кино OMDb.
 *
 * Запрос уходит после паузы в наборе: не на каждую букву. Устаревшие запросы
 * отменяются, одинаковые запросы объединяются клиентом, а ответы берутся из
 * кэша, пока он свежий — лимит в 1000 запросов в сутки не расходуется зря.
 */
class WatchSearchViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(WatchSearchUiState())
    val state: StateFlow<WatchSearchUiState> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            combine(
                container.omdb.settings,
                container.media.observeTitles()
            ) { settings, titles ->
                settings.hasKey to titles.associateBy { it.imdbId ?: "" }
            }.collect { (hasKey, saved) ->
                _state.value = _state.value.copy(
                    hasKey = hasKey,
                    saved = saved.filterKeys { it.isNotBlank() }
                )
            }
        }
    }

    /** Ввод поискового запроса: название, IMDb ID или ссылка IMDb. */
    fun setQuery(value: String) {
        _state.value = _state.value.copy(query = value, message = null)
        searchJob?.cancel()
        val text = value.trim()
        _state.value = _state.value.copy(results = emptyList(), totalResults = 0, page = 1, isLoadingMore = false, isSearching = false)
        if (text.isEmpty()) {
            _state.value = _state.value.copy(
                results = emptyList(),
                totalResults = 0,
                page = 1,
                isSearching = false,
                error = null,
                hint = null
            )
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DELAY_MS)
            runSearch(text, _state.value.type, 1, replace = true)
        }
    }

    /** Смена фильтра по типу: всё, фильмы или сериалы. */
    fun setType(type: OmdbType?) {
        _state.value = _state.value.copy(type = type, results = emptyList(), totalResults = 0, page = 1, isLoadingMore = false, isSearching = false)
        val query = _state.value.query.trim()
        if (query.isEmpty()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DELAY_MS)
            runSearch(query, type, 1, replace = true)
        }
    }

    /** Загрузка следующей страницы результатов. */
    fun loadMore() {
        val current = _state.value
        if (current.isSearching || current.isLoadingMore || !current.canLoadMore) return
        searchJob = viewModelScope.launch {
            _state.value = current.copy(isLoadingMore = true)
            runSearch(current.query.trim(), current.type, current.page + 1, replace = false)
        }
    }

    /** Повторный поиск — по кнопке. */
    fun retry() {
        val query = _state.value.query.trim()
        if (query.isEmpty()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch { runSearch(query, _state.value.type, 1, replace = true) }
    }

    /** Сам поиск. */
    private suspend fun runSearch(query: String, type: OmdbType?, page: Int, replace: Boolean) {
        _state.value = _state.value.copy(
            isSearching = replace,
            isLoadingMore = !replace,
            error = null,
            hint = null
        )

        val parts = Regex("^(.*?)[ (]+((?:18|19|20)[0-9]{2})[)]?$").matchEntire(query)
            ?.takeIf { it.groupValues[2].toInt() <= java.time.Year.now().value + 2 }
        val titleQuery = parts?.groupValues?.get(1)?.trim().orEmpty().ifBlank { query }
        val year = parts?.groupValues?.get(2)?.toIntOrNull()
        val imdbId = ImdbIds.extract(query)
        val result = if (imdbId != null) {
            // Введён IMDb ID или ссылка IMDb: грузим карточку напрямую.
            when (val details = container.movieSearch.details(imdbId)) {
                is OmdbResult.Ok -> {
                    val item = details.value.toSearchItem()
                    _state.value = _state.value.copy(
                        results = listOf(item),
                        totalResults = 1,
                        page = 1,
                        isSearching = false,
                        isLoadingMore = false
                    )
                    return
                }
                is OmdbResult.Err -> details
            }
        } else {
            container.movieSearch.search(titleQuery, page, type, year)
        }

        when (result) {
            is OmdbResult.Ok -> {
                val page = result.value
                val items = page.items
                val merged = if (replace) {
                    items
                } else {
                    val known = _state.value.results.map { it.imdbID }.toSet()
                    _state.value.results + items.filter { it.imdbID !in known }
                }
                _state.value = _state.value.copy(
                    results = merged,
                    totalResults = page.totalResults,
                    page = page.page,
                    isSearching = false,
                    isLoadingMore = false,
                    error = null,
                    hint = if (merged.isEmpty()) emptyHint(query) else null
                )
            }
            is OmdbResult.Err -> {
                val fallback = _state.value.results
                _state.value = _state.value.copy(
                    results = if (replace) emptyList() else fallback,
                    isSearching = false,
                    isLoadingMore = false,
                    error = result.message,
                    hint = null
                )
            }
        }
    }

    /**
     * Подсказка, когда по запросу ничего не нашлось.
     *
     * Если запрос русский, то одноимённое произведение может искаться по
     * оригинальному названию или по IMDb ID — оба варианта вводятся в то же поле.
     */
    private fun emptyHint(query: String): String {
        val russian = query.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.CYRILLIC }
        return if (russian) {
            "По запросу «$query» ничего не нашлось. Попробуйте оригинальное название " +
                "или IMDb ID вида tt0111161 — вставьте ссылку IMDb, и карточка откроется сразу."
        } else {
            "По запросу «$query» ничего не нашлось. Проверьте название или введите " +
                "IMDb ID вида tt0111161."
        }
    }

    /**
     * Добавление произведения в список «Хочу посмотреть».
     *
     * Если карточка с таким IMDb ID уже есть — дубликат не создаётся, а
     * пользователю показывается её прежний статус.
     */
    fun addToPlanned(item: OmdbSearchItem) {
        viewModelScope.launch {
            val existing = container.media.findByImdb(item.imdbID)
            if (existing != null) {
                _state.value = _state.value.copy(
                    message = "«${existing.title}» уже ${statusWord(existing.status)}"
                )
                return@launch
            }
            val work = when (val result = container.movieSearch.details(item.imdbID)) {
                is OmdbResult.Ok -> result.value
                is OmdbResult.Err -> {
                    _state.value = _state.value.copy(message = result.message)
                    return@launch
                }
            }
            container.media.createFromOmdb(work, MediaStatus.PLANNED)
            _state.value = _state.value.copy(message = "«${work.title}» — в списке «Хочу посмотреть»")
        }
    }

    /** Отметка произведения просмотренным прямо из результатов поиска. */
    fun markWatched(item: OmdbSearchItem) {
        viewModelScope.launch {
            val existing = container.media.findByImdb(item.imdbID)
            if (existing != null) {
                container.media.setStatus(existing.id, MediaStatus.WATCHED)
                _state.value = _state.value.copy(message = "«${existing.title}» — в списке «Посмотрел»")
                return@launch
            }
            val work = when (val result = container.movieSearch.details(item.imdbID)) {
                is OmdbResult.Ok -> result.value
                is OmdbResult.Err -> {
                    _state.value = _state.value.copy(message = result.message)
                    return@launch
                }
            }
            container.media.createFromOmdb(work, MediaStatus.WATCHED)
            _state.value = _state.value.copy(message = "«${work.title}» — в списке «Посмотрел»")
        }
    }

    /** Очистка сообщения. */
    fun clearMessage() {
        _state.value = _state.value.copy(message = null)
    }

    companion object {
        /** Пауза перед запросом: не ищем на каждую букву. */
        const val SEARCH_DELAY_MS = 500L
    }
}

/** Произведение в виде результата поиска. */
fun OmdbWork.toSearchItem(): OmdbSearchItem = OmdbSearchItem(
    Title = title,
    Year = year?.toString().orEmpty(),
    imdbID = imdbId,
    Type = type.code,
    Poster = posterUrl,
    titleRu = titleRu
)

/** Слово о статусе для сообщения. */
private fun statusWord(status: MediaStatus): String = when (status) {
    MediaStatus.WATCHED -> "в списке «Посмотрел»"
    MediaStatus.PLANNED -> "в списке «Хочу посмотреть»"
    MediaStatus.WATCHING -> "в процессе просмотра"
    MediaStatus.DEFERRED -> "отложено"
    MediaStatus.DROPPED -> "брошено"
}


/**
 * Личные списки раздела: «Хочу посмотреть» и «Посмотрел».
 *
 * Списки хранятся локально и доступны без сети; сортировка переключается
 * пользователем.
 */
class WatchMyListViewModel(private val container: AppContainer) : ViewModel() {

    private val _sort = MutableStateFlow(MediaSort.ADDED)
    val sort: StateFlow<MediaSort> = _sort.asStateFlow()

    private val _state = MutableStateFlow(WatchMyListUiState())
    val state: StateFlow<WatchMyListUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(container.media.observeTitles(), _sort) { titles, sort ->
                WatchMyListUiState(
                    planned = titles.filter { it.status == MediaStatus.PLANNED || it.status == MediaStatus.WATCHING }.sorted(sort),
                    watched = titles.filter { it.status == MediaStatus.WATCHED }.sorted(sort),
                    sort = sort
                )
            }.collect { _state.value = it }
        }
    }

    /** Смена сортировки. */
    fun setSort(value: MediaSort) {
        _sort.value = value
    }

    /** Перенос произведения в список «Посмотрел». */
    fun markWatching(id: Long) {
        viewModelScope.launch { container.media.setStatus(id, MediaStatus.WATCHING) }
    }

    fun markWatched(id: Long) {
        viewModelScope.launch { container.media.setStatus(id, MediaStatus.WATCHED) }
    }

    /** Возврат произведения в список «Хочу посмотреть». */
    fun returnToPlanned(id: Long) {
        viewModelScope.launch { container.media.setStatus(id, MediaStatus.PLANNED) }
    }

    /** Удаление произведения из личной медиатеки. */
    fun remove(id: Long) {
        viewModelScope.launch { container.media.delete(id) }
    }

    /** Личная оценка от 1 до 10 и комментарий. */
    fun rename(id: Long, title: String) {
        viewModelScope.launch { container.media.renameTitle(id, title) }
    }

    fun updatePersonal(id: Long, rating: Int?, comment: String) {
        viewModelScope.launch {
            container.media.updatePersonal(id, rating, comment)
        }
    }
}

/** Состояние личных списков. */
data class WatchMyListUiState(
    val planned: List<MediaTitle> = emptyList(),
    val watched: List<MediaTitle> = emptyList(),
    val sort: MediaSort = MediaSort.ADDED
)

/**
 * Сортировка списка произведений.
 *
 * Произведения без рейтинга IMDb уходят в конец — сортировка по рейтингу не
 * должна прятать их совсем.
 */
fun List<MediaTitle>.sorted(sort: MediaSort): List<MediaTitle> = when (sort) {
    MediaSort.PRIORITY -> sortedByDescending { it.watchPriority }
    MediaSort.NAME -> sortedBy { it.title.lowercase() }
    MediaSort.ADDED -> sortedByDescending { it.addedAt }
    MediaSort.FINISHED -> sortedByDescending { it.finishedAt ?: 0L }
    MediaSort.RATING -> sortedByDescending { it.rating ?: 0 }
    MediaSort.IMDB_RATING -> sortedWith(
        compareByDescending<MediaTitle> { it.imdbRating ?: -1.0 }
            .thenBy { it.title.lowercase() }
    )
    MediaSort.YEAR -> sortedWith(
        compareByDescending<MediaTitle> { it.year ?: 0 }
            .thenBy { it.title.lowercase() }
    )
}

/**
 * Подробная карточка произведения из базы кино.
 */
class WatchOmdbDetailViewModel(private val container: AppContainer) : ViewModel() {

    private val _work = MutableStateFlow<OmdbWork?>(null)
    val work: StateFlow<OmdbWork?> = _work.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /** Загрузка карточки по IMDb ID. */
    fun load(imdbId: String, forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _busy.value = true
            _error.value = null
            when (val result = container.movieSearch.details(imdbId, forceRefresh)) {
                is OmdbResult.Ok -> {
                    val saved = container.media.findByImdb(imdbId)
                    _work.value = result.value.copy(titleRu = saved?.title ?: result.value.titleRu)
                }
                is OmdbResult.Err -> _error.value = result.message
            }
            _busy.value = false
        }
    }

    /** Добавление в список «Хочу посмотреть». */
    fun addToPlanned() {
        val work = _work.value ?: return
        viewModelScope.launch {
            val existing = container.media.findByImdb(work.imdbId)
            if (existing != null) {
                _message.value = "«${existing.title}» уже ${statusWord(existing.status)}"
                return@launch
            }
            container.media.createFromOmdb(work, MediaStatus.PLANNED)
            _message.value = "«${work.title}» — в списке «Хочу посмотреть»"
        }
    }

    /** Отметка просмотренным. */
    fun markWatched() {
        val work = _work.value ?: return
        viewModelScope.launch {
            val existing = container.media.findByImdb(work.imdbId)
            if (existing != null) {
                container.media.setStatus(existing.id, MediaStatus.WATCHED)
                _message.value = "«${existing.title}» — в списке «Посмотрел»"
                return@launch
            }
            container.media.createFromOmdb(work, MediaStatus.WATCHED)
            _message.value = "«${work.title}» — в списке «Посмотрел»"
        }
    }

    /** Очистка сообщения. */
    fun clearMessage() {
        _message.value = null
    }
}

/**
 * Подключение к базе кино OMDb.
 */
class WatchOmdbSettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(WatchOmdbSettingsUiState())
    val state: StateFlow<WatchOmdbSettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            container.omdb.settings.collect { settings ->
                _state.value = _state.value.copy(hasKey = settings.hasKey)
            }
        }
    }

    /** Сохраняет ключ и проверяет его реальным запросом, минуя кэш. */
    fun saveAndCheck(value: String) {
        if (value.isBlank() || _state.value.isChecking) return
        viewModelScope.launch {
            _state.value = _state.value.copy(isChecking = true, isConnected = false, message = null)
            try {
                container.omdb.setApiKey(value)
                container.omdb.clearCache()
                verifyConnection()
            } finally {
                _state.value = _state.value.copy(isChecking = false)
            }
        }
    }

    fun check() {
        if (_state.value.isChecking) return
        viewModelScope.launch {
            _state.value = _state.value.copy(isChecking = true, isConnected = false, message = null)
            try {
                verifyConnection()
            } finally {
                _state.value = _state.value.copy(isChecking = false)
            }
        }
    }

    private suspend fun verifyConnection() {
        when (val result = container.omdb.check()) {
            is OmdbResult.Ok -> _state.value = _state.value.copy(isConnected = true, message = result.value)
            is OmdbResult.Err -> _state.value = _state.value.copy(isConnected = false, message = result.message)
        }
    }

    fun deleteKey() {
        if (_state.value.isChecking) return
        viewModelScope.launch {
            container.omdb.clearApiKey()
            container.omdb.clearCache()
            _state.value = WatchOmdbSettingsUiState(message = "Ключ удалён")
        }
    }
}

/** Сохранённый ключ и успешная проверка — разные состояния. */
data class WatchOmdbSettingsUiState(
    val hasKey: Boolean = false,
    val isChecking: Boolean = false,
    val isConnected: Boolean = false,
    val message: String? = null
)
/**
 * Причина, по которой подключение к базе кино недоступно.
 *
 * Используется в пустых состояниях, чтобы отличить «нет ключа» от «нет сети».
 */
fun OmdbErrorKind.explanation(): String = when (this) {
    OmdbErrorKind.NO_KEY -> "Не задан ключ OMDb."
    OmdbErrorKind.INVALID_KEY -> "OMDb не принял ключ."
    OmdbErrorKind.NETWORK -> "Нет связи с OMDb."
    OmdbErrorKind.RATE_LIMIT -> "Исчерпан суточный лимит запросов."
    OmdbErrorKind.NOT_FOUND -> "Произведение не найдено."
    OmdbErrorKind.PARSE -> "Ответ не удалось разобрать."
    OmdbErrorKind.SERVER -> "OMDb ответил ошибкой."
}
