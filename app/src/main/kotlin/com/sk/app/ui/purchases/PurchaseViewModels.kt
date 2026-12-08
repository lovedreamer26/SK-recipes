package com.sk.app.ui.purchases

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.data.import.DuplicateResolution
import com.sk.app.data.import.ImportEngine
import com.sk.app.data.import.ImportResult
import com.sk.app.data.import.ImportStatus
import com.sk.app.data.import.ImageDownloader
import com.sk.app.data.import.ImportedProduct
import com.sk.app.data.repo.PurchaseRepository
import com.sk.app.domain.PurchaseCatalog
import com.sk.app.domain.PurchaseComparison
import com.sk.app.domain.PurchaseGoal
import com.sk.app.domain.PurchaseHistoryRecord
import com.sk.app.domain.PurchaseItem
import com.sk.app.domain.PurchaseJson
import com.sk.app.domain.PurchasePriceRecord
import com.sk.app.domain.PurchasePriority
import com.sk.app.domain.PurchasePrompt
import com.sk.app.domain.PurchaseStatus
import com.sk.app.domain.PurchaseSummary
import com.sk.app.domain.purchaseSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Главный экран раздела: товары, каталоги и сводка. */
class PurchasesViewModel(private val repository: PurchaseRepository) : ViewModel() {

    val items: StateFlow<List<PurchaseItem>> = repository.observeItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val catalogs: StateFlow<List<PurchaseCatalog>> = repository.observeCatalogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val goals: StateFlow<List<PurchaseGoal>> = repository.observeGoals()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Сводка планируемых покупок считается из сохранённых карточек. */
    val summary: StateFlow<PurchaseSummary> = combine(items, goals) { list, goalList ->
        purchaseSummary(list, goalList)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PurchaseSummary(emptyMap(), 0, 0, 0))
}

/** Фильтры и сортировка списка покупок. */
enum class PurchaseSort(val title: String) {
    PRICE("По цене"),
    TITLE("По названию"),
    ADDED("По дате добавления"),
    PRIORITY("По приоритету"),
    PLANNED("По планируемой дате")
}

/** Фильтры списка покупок. */
data class PurchaseFilters(
    val query: String = "",
    val catalogId: Long? = null,
    val onlyUnassigned: Boolean = false,
    val status: PurchaseStatus? = null,
    val priority: PurchasePriority? = null,
    val shop: String? = null,
    val minPrice: String = "",
    val maxPrice: String = "",
    val onlyFavorite: Boolean = false,
    val sort: PurchaseSort = PurchaseSort.ADDED
)

/** Список покупок с поиском, фильтрами и сортировкой. */
class PurchaseItemsViewModel(private val repository: PurchaseRepository) : ViewModel() {

    private val _filters = MutableStateFlow(PurchaseFilters())
    val filters: StateFlow<PurchaseFilters> = _filters.asStateFlow()

    private val _viewMode = MutableStateFlow(ViewMode.CARDS)
    val viewMode: StateFlow<ViewMode> = _viewMode.asStateFlow()

    val items: StateFlow<List<PurchaseItem>> = repository.observeItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val catalogs: StateFlow<List<PurchaseCatalog>> = repository.observeCatalogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Отфильтрованный и отсортированный список. */
    val visible: StateFlow<List<PurchaseItem>> = combine(items, _filters) { list, filter ->
        applyFilters(list, filter)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setQuery(value: String) = update { it.copy(query = value) }

    fun setCatalog(catalogId: Long?) = update { it.copy(catalogId = catalogId, onlyUnassigned = false) }

    fun setUnassigned(value: Boolean) =
        update { it.copy(onlyUnassigned = value, catalogId = if (value) null else it.catalogId) }

    fun setStatus(value: PurchaseStatus?) = update { it.copy(status = value) }

    fun setPriority(value: PurchasePriority?) = update { it.copy(priority = value) }

    fun setShop(value: String?) = update { it.copy(shop = value) }

    fun setPriceRange(min: String, max: String) = update { it.copy(minPrice = min, maxPrice = max) }

    fun setFavoriteOnly(value: Boolean) = update { it.copy(onlyFavorite = value) }

    fun setSort(value: PurchaseSort) = update { it.copy(sort = value) }

    fun toggleViewMode() {
        _viewMode.value = if (_viewMode.value == ViewMode.CARDS) ViewMode.LIST else ViewMode.CARDS
    }

    fun reset() {
        _filters.value = PurchaseFilters()
    }

    private fun update(block: (PurchaseFilters) -> PurchaseFilters) {
        _filters.value = block(_filters.value)
    }

    companion object {
        /** Режим отображения: карточками или компактным списком. */
        enum class ViewMode { CARDS, LIST }

        /** Поиск, фильтрация и сортировка выполняются в памяти. */
        fun applyFilters(items: List<PurchaseItem>, filter: PurchaseFilters): List<PurchaseItem> {
            val query = filter.query.trim().lowercase()
            val min = filter.minPrice.trim().toBigDecimalOrNull()
            val max = filter.maxPrice.trim().toBigDecimalOrNull()

            val filtered = items.filter { item ->
                if (query.isNotEmpty()) {
                    val matches = item.title.lowercase().contains(query) ||
                        item.shopName.lowercase().contains(query) ||
                        (item.sku?.lowercase()?.contains(query) == true) ||
                        item.comment.lowercase().contains(query)
                    if (!matches) return@filter false
                }
                if (filter.onlyUnassigned && item.catalogId != null) return@filter false
                if (filter.catalogId != null && item.catalogId != filter.catalogId) return@filter false
                if (filter.status != null && item.status != filter.status) return@filter false
                if (filter.priority != null && item.priority != filter.priority) return@filter false
                if (filter.shop != null && item.shopName != filter.shop) return@filter false
                if (filter.onlyFavorite && !item.isFavorite) return@filter false
                val price = item.price.amount
                if (min != null && (price == null || price < min)) return@filter false
                if (max != null && (price == null || price > max)) return@filter false
                true
            }

            return when (filter.sort) {
                PurchaseSort.PRICE -> filtered.sortedBy { it.price.amount ?: java.math.BigDecimal.ZERO }
                PurchaseSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
                PurchaseSort.ADDED -> filtered.sortedByDescending { it.addedAt }
                PurchaseSort.PRIORITY -> filtered.sortedWith(
                    compareBy({ it.priority.order }, { -it.addedAt })
                )

                PurchaseSort.PLANNED -> filtered.sortedBy { it.plannedDate ?: Long.MAX_VALUE }
            }
        }
    }
}

/** Карточка товара: импортированные данные, личные поля и действия. */
class PurchaseDetailViewModel(
    private val repository: PurchaseRepository,
    private val engine: ImportEngine,
    private val imageDownloader: ImageDownloader
) : ViewModel() {

    private val _itemId = MutableStateFlow(0L)

    val item: StateFlow<PurchaseItem?> = _itemId
        .map { id -> if (id > 0) repository.item(id) else null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val catalogs: StateFlow<List<PurchaseCatalog>> = repository.observeCatalogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _priceRecords = MutableStateFlow<List<PurchasePriceRecord>>(emptyList())
    val priceRecords: StateFlow<List<PurchasePriceRecord>> = _priceRecords.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun load(id: Long) {
        _itemId.value = id
        viewModelScope.launch { _priceRecords.value = repository.priceRecords(id) }
    }

    /** Ручное обновление данных: личные поля и история цен сохраняются. */
    fun refresh() {
        val current = item.value ?: return
        if (current.url.isBlank()) {
            _message.value = "У карточки нет ссылки — обновить данные нельзя."
            return
        }
        viewModelScope.launch {
            _refreshing.value = true
            val result = engine.refresh(current.url)
            val draft = result.draft
            if (draft != null && (draft.title.isNotBlank() || draft.price.isKnown)) {
                repository.applyRefreshedData(current.id, draft)
                _priceRecords.value = repository.priceRecords(current.id)
                _message.value = "Данные обновлены"
            } else {
                _message.value = result.message.ifBlank { "Не удалось обновить данные" }
            }
            _refreshing.value = false
        }
    }

    fun setStatus(status: PurchaseStatus) = viewModelScope.launch {
        repository.setStatus(item.value?.id ?: return@launch, status)
    }

    fun setPriority(priority: PurchasePriority) = viewModelScope.launch {
        repository.setPriority(item.value?.id ?: return@launch, priority)
    }

    fun moveTo(catalogId: Long?) = viewModelScope.launch {
        repository.moveItem(item.value?.id ?: return@launch, catalogId)
    }

    fun toggleFavorite() = viewModelScope.launch {
        val current = item.value ?: return@launch
        repository.updateItem(current.copy(isFavorite = !current.isFavorite))
    }

    /** Отметка как купленный: карточка переносится в историю покупок. */
    fun markPurchased(actualPrice: java.math.BigDecimal?, quantity: Int, purchasedAt: Long, comment: String) =
        viewModelScope.launch {
            val current = item.value ?: return@launch
            repository.setStatus(current.id, PurchaseStatus.PURCHASED)
            repository.addHistory(
                PurchaseHistoryRecord(
                    itemId = current.id,
                    title = current.title,
                    shopName = current.shopName,
                    actualPrice = actualPrice ?: current.price.amount,
                    currency = current.price.currency,
                    quantity = quantity,
                    purchasedAt = purchasedAt,
                    comment = comment
                )
            )
            _message.value = "Покупка записана в историю"
        }

    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        item.value?.let { repository.deleteItem(it) }
        onDone()
    }

    fun consumeMessage() {
        _message.value = null
    }

    /** Короткое уведомление пользователю. */
    fun notify(text: String) {
        _message.value = text
    }
}

/** Создание и правка карточки вручную. */
class PurchaseEditorViewModel(private val repository: PurchaseRepository) : ViewModel() {

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    val catalogs: StateFlow<List<PurchaseCatalog>> = repository.observeCatalogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var editing: PurchaseItem? = null

    fun load(id: Long) {
        if (id <= 0) return
        viewModelScope.launch { editing = repository.item(id) }
    }

    fun save(
        title: String,
        shopName: String,
        url: String,
        price: java.math.BigDecimal?,
        currency: String,
        catalogId: Long?,
        status: PurchaseStatus,
        priority: PurchasePriority,
        plannedDate: Long?,
        plannedBudget: java.math.BigDecimal?,
        desiredPrice: java.math.BigDecimal?,
        quantity: Int,
        comment: String,
        isFavorite: Boolean
    ) {
        viewModelScope.launch {
            val current = editing
            if (current == null) {
                val id = repository.createItem(
                    title = title,
                    shopName = shopName,
                    url = url,
                    price = price,
                    currency = currency,
                    catalogId = catalogId,
                    comment = comment
                )
                if (price != null) {
                    repository.recordPrice(id, price, currency, com.sk.app.domain.PurchasePriceKind.NORMAL)
                }
            } else {
                repository.updateItem(
                    current.copy(
                        title = title,
                        shopName = shopName,
                        url = url,
                        normalizedUrl = com.sk.app.domain.PurchaseLink.normalize(url),
                        price = com.sk.app.domain.PurchasePrice(price, currency, com.sk.app.domain.PurchasePriceKind.NORMAL),
                        catalogId = catalogId,
                        status = status,
                        priority = priority,
                        plannedDate = plannedDate,
                        plannedBudget = plannedBudget,
                        desiredPrice = desiredPrice,
                        quantity = quantity,
                        comment = comment,
                        isFavorite = isFavorite
                    )
                )
            }
            _saved.value = true
        }
    }
}

/** Каталоги покупок. */
class PurchaseCatalogsViewModel(private val repository: PurchaseRepository) : ViewModel() {

    val catalogs: StateFlow<List<PurchaseCatalog>> = repository.observeCatalogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val items: StateFlow<List<PurchaseItem>> = repository.observeItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun create(title: String, iconKey: String, colorArgb: Long) = viewModelScope.launch {
        repository.createCatalog(title, iconKey, colorArgb)
    }

    fun rename(catalog: PurchaseCatalog, title: String) = viewModelScope.launch {
        repository.renameCatalog(catalog, title)
    }

    fun update(catalog: PurchaseCatalog, title: String, iconKey: String, colorArgb: Long) = viewModelScope.launch {
        repository.updateCatalog(catalog.copy(title = title, iconKey = iconKey, colorArgb = colorArgb))
    }

    fun move(catalog: PurchaseCatalog, offset: Int) = viewModelScope.launch {
        val list = catalogs.value.toMutableList()
        val index = list.indexOfFirst { it.id == catalog.id }
        val target = index + offset
        if (index < 0 || target !in list.indices) return@launch
        val moved = list.removeAt(index)
        list.add(target, moved)
        list.forEachIndexed { position, item -> repository.moveCatalog(item.id, position) }
    }

    fun delete(catalogId: Long, moveItemsToUnassigned: Boolean) = viewModelScope.launch {
        repository.deleteCatalog(catalogId, moveItemsToUnassigned)
    }
}

/** Состояние экрана импорта. */
sealed interface ImportUiState {
    data object Idle : ImportUiState
    data object Loading : ImportUiState
    data class Ready(val result: ImportResult) : ImportUiState
    data object Saving : ImportUiState
}

/** Импорт товара по ссылке. */
class PurchaseImportViewModel(
    private val engine: ImportEngine,
    private val repository: PurchaseRepository,
    private val imageDownloader: ImageDownloader
) : ViewModel() {

    private val _state = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    /** Идентификатор сохранённой карточки — по нему открывается карточка. */
    private val _savedItemId = MutableStateFlow<Long?>(null)
    val savedItemId: StateFlow<Long?> = _savedItemId.asStateFlow()

    val catalogs: StateFlow<List<PurchaseCatalog>> = repository.observeCatalogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var lastInput: String = ""

    fun import(text: String) {
        lastInput = text
        viewModelScope.launch {
            _state.value = ImportUiState.Loading
            val result = engine.import(text)
            _state.value = ImportUiState.Ready(result)
        }
    }

    fun retry() = import(lastInput)

    /** Сохранение карточки: фотографии скачиваются локально. */
    fun save(catalogId: Long?, resolution: DuplicateResolution = DuplicateResolution.ADD_SEPARATE) {
        val ready = _state.value as? ImportUiState.Ready ?: return
        val draft = ready.result.draft ?: return
        viewModelScope.launch {
            _state.value = ImportUiState.Saving
            val existing = ready.result.duplicate
            val itemId = when {
                existing != null && resolution == DuplicateResolution.OPEN_EXISTING -> {
                    _state.value = ImportUiState.Idle
                    return@launch
                }

                existing != null && resolution == DuplicateResolution.UPDATE_EXISTING -> {
                    repository.applyRefreshedData(existing.itemId, draft)
                    existing.itemId
                }

                else -> {
                    val id = repository.saveImported(draft, catalogId)
                    val (main, extra) = imageDownloader.download(
                        draft.mainImageUrl,
                        draft.extraImageUrls,
                        id
                    )
                    if (main != null || extra.isNotEmpty()) {
                        val item = repository.item(id)
                        if (item != null) {
                            repository.updateItem(
                                item.copy(mainPhotoPath = main, extraPhotoPaths = extra)
                            )
                        }
                    }
                    id
                }
            }
            _savedItemId.value = itemId
            _state.value = ImportUiState.Idle
        }
    }

    /** Забрать идентификатор сохранённой карточки: открыть её нужно один раз. */
    fun consumeSavedItemId(): Long? {
        val id = _savedItemId.value
        _savedItemId.value = null
        return id
    }
}

/** Сравнение товаров и цели покупки. */
class PurchaseCompareViewModel(private val repository: PurchaseRepository) : ViewModel() {

    val goals: StateFlow<List<PurchaseGoal>> = repository.observeGoals()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val comparisons: StateFlow<List<PurchaseComparison>> = repository.observeComparisons()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val items: StateFlow<List<PurchaseItem>> = repository.observeItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _comparisonItems = MutableStateFlow<List<Long>>(emptyList())
    val comparisonItems: StateFlow<List<Long>> = _comparisonItems.asStateFlow()

    fun createGoal(title: String, budget: java.math.BigDecimal?, currency: String) = viewModelScope.launch {
        repository.createGoal(title, budget, currency)
    }

    fun closeGoal(goalId: Long, winnerItemId: Long?) = viewModelScope.launch {
        repository.setGoalWinner(goalId, winnerItemId)
    }

    fun createComparison(title: String, goalId: Long?, itemIds: List<Long>) = viewModelScope.launch {
        repository.createComparison(title, goalId, itemIds)
    }

    fun addToComparison(comparisonId: Long, itemId: Long) = viewModelScope.launch {
        repository.addItemToComparison(comparisonId, itemId)
    }

    fun removeFromComparison(comparisonId: Long, itemId: Long) = viewModelScope.launch {
        repository.removeItemFromComparison(comparisonId, itemId)
    }

    fun chooseWinner(comparisonId: Long, itemId: Long?) = viewModelScope.launch {
        repository.setComparisonWinner(comparisonId, itemId)
    }

    fun setLocalItems(ids: List<Long>) {
        _comparisonItems.value = ids
    }
}

/** Помощник ChatGPT: промт, ответ и импорт рекомендаций. */
class PurchaseChatGptViewModel(
    private val repository: PurchaseRepository,
    private val engine: ImportEngine,
    private val imageDownloader: ImageDownloader
) : ViewModel() {

    private val _scenario = MutableStateFlow(PurchasePromptHolder.SCENARIOS.first())
    val scenario = _scenario.asStateFlow()

    private val _requirements = MutableStateFlow(PurchasePrompt.Requirements())
    val requirements = _requirements.asStateFlow()

    private val _prompt = MutableStateFlow("")
    val prompt: StateFlow<String> = _prompt.asStateFlow()

    private val _drafts = MutableStateFlow<List<PurchaseJson.Draft>>(emptyList())
    val drafts: StateFlow<List<PurchaseJson.Draft>> = _drafts.asStateFlow()

    private val _errors = MutableStateFlow<List<String>>(emptyList())
    val errors: StateFlow<List<String>> = _errors.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    val items: StateFlow<List<PurchaseItem>> = repository.observeItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setScenario(value: PurchasePrompt.Scenario) {
        _scenario.value = value
    }

    fun setRequirements(value: PurchasePrompt.Requirements) {
        _requirements.value = value
    }

    /** Сборка промта по сохранённым карточкам. */
    fun buildPrompt() {
        val data = items.value.map {
            PurchasePrompt.ItemData(
                title = it.title,
                url = it.url,
                shop = it.shopName,
                marketplace = com.sk.app.domain.Marketplace.fromId(it.marketplace)?.title.orEmpty(),
                price = it.price.amount?.toPlainString().orEmpty(),
                priceDate = it.lastFetchedAt.toDateText(),
                condition = it.condition.orEmpty(),
                warranty = it.warranty.orEmpty(),
                seller = listOfNotNull(it.sellerName?.takeIf { name -> name.isNotBlank() },
                    it.sellerType?.takeIf { type -> type.isNotBlank() })
                    .joinToString(", "),
                characteristics = it.characteristics,
                comment = it.comment
            )
        }
        _prompt.value = PurchasePromptHolder.build(_scenario.value, _requirements.value, data)
    }

    fun buildStructuredPrompt() {
        _prompt.value = PurchasePromptHolder.buildStructured(_drafts.value.map { it.title })
    }

    fun parseResponse(text: String) {
        when (val parsed = PurchasePromptHolder.parse(text)) {
            is PurchaseJson.Result.Success -> {
                _drafts.value = parsed.drafts
                _errors.value = parsed.errors
                _notice.value = null
            }

            is PurchaseJson.Result.Failure -> {
                _drafts.value = emptyList()
                _errors.value = listOf(parsed.message)
            }
        }
    }

    /**
     * Импорт выбранных рекомендаций.
     *
     * Если у рекомендации есть ссылка на поддерживаемый магазин, реальные
     * данные товара подтягиваются движком импорта; рекомендация ChatGPT при
     * этом остаётся отдельной: её плюсы и минусы не выдаются за данные
     * магазина.
     */
    fun importSelected(selected: List<PurchaseJson.Draft>, catalogId: Long?) {
        viewModelScope.launch {
            var imported = 0
            var fetched = 0
            selected.forEach { draft ->
                val url = draft.url
                var product: ImportedProduct? = null
                if (url.isNotBlank()) {
                    val result = engine.import(url)
                    product = result.draft
                    if (product != null) fetched++
                }
                val base = product ?: ImportedProduct(
                    title = draft.title,
                    shopName = draft.shop.ifBlank { "ChatGPT" },
                    url = draft.url,
                    sku = draft.sku,
                    price = com.sk.app.domain.PurchasePrice(draft.price, draft.currency, com.sk.app.domain.PurchasePriceKind.NORMAL),
                    description = draft.description,
                    characteristics = draft.characteristics,
                    rating = draft.rating,
                    reviewCount = draft.reviews,
                    source = "chatgpt"
                )
                val merged = base.copy(
                    title = base.title.ifBlank { draft.title },
                    shopName = base.shopName.ifBlank { draft.shop.ifBlank { "ChatGPT" } },
                    description = base.description.ifBlank { draft.description },
                    characteristics = base.characteristics.ifEmpty { draft.characteristics },
                    rating = base.rating ?: draft.rating,
                    reviewCount = base.reviewCount ?: draft.reviews
                )
                val id = repository.saveImported(merged, catalogId)
                val (main, extra) = imageDownloader.download(merged.mainImageUrl, merged.extraImageUrls, id)
                if (main != null || extra.isNotEmpty()) {
                    repository.item(id)?.let { item ->
                        repository.updateItem(item.copy(mainPhotoPath = main, extraPhotoPaths = extra))
                    }
                }
                repository.updateItem(
                    (repository.item(id) ?: return@forEach).copy(
                        pros = draft.pros,
                        cons = draft.cons,
                        recommendationReason = draft.reason,
                        source = com.sk.app.domain.PurchaseItem.SOURCE_CHATGPT
                    )
                )
                imported++
            }
            _notice.value = "Добавлено товаров: ${imported}. Данные из магазина получены для: $fetched."
            _drafts.value = emptyList()
        }
    }
}

/** История покупок и история цен. */
class PurchaseHistoryViewModel(private val repository: PurchaseRepository) : ViewModel() {

    val history: StateFlow<List<PurchaseHistoryRecord>> = repository.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _period = MutableStateFlow(PurchasePeriod.MONTH)
    val period: StateFlow<PurchasePeriod> = _period.asStateFlow()

    private val _priceRecords = MutableStateFlow<List<PurchasePriceRecord>>(emptyList())
    val priceRecords: StateFlow<List<PurchasePriceRecord>> = _priceRecords.asStateFlow()

    /** Сумма покупок за выбранный период — по валютам. */
    val totals: StateFlow<Map<String, java.math.BigDecimal>> =
        combine(history, _period) { records, period ->
            val from = period.startMillis()
            records.filter { it.purchasedAt >= from }
                .groupBy { it.currency }
                .mapValues { (_, list) -> list.mapNotNull { it.actualPrice }.fold(java.math.BigDecimal.ZERO) { acc, v -> acc.add(v) } }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun setPeriod(value: PurchasePeriod) {
        _period.value = value
    }

    fun loadPriceHistory(itemId: Long) = viewModelScope.launch {
        _priceRecords.value = repository.priceRecords(itemId)
    }

    /** Все записи истории цен раздела — нужны для графика по любому товару. */
    private val _allPriceRecords = MutableStateFlow<List<PurchasePriceRecord>>(emptyList())
    val allPriceRecords: StateFlow<List<PurchasePriceRecord>> = _allPriceRecords.asStateFlow()

    fun loadAllPriceHistory() = viewModelScope.launch {
        _allPriceRecords.value = repository.allPriceRecords()
    }

    fun delete(id: Long) = viewModelScope.launch { repository.deleteHistory(id) }
}

/** Период суммы покупок. */
enum class PurchasePeriod(val title: String) {
    WEEK("Неделя"),
    MONTH("Месяц"),
    QUARTER("Квартал"),
    YEAR("Год"),
    ALL("Всё время");

    fun startMillis(): Long {
        val now = System.currentTimeMillis()
        return when (this) {
            WEEK -> now - 7L * 24 * 60 * 60 * 1000
            MONTH -> now - 30L * 24 * 60 * 60 * 1000
            QUARTER -> now - 90L * 24 * 60 * 60 * 1000
            YEAR -> now - 365L * 24 * 60 * 60 * 1000
            ALL -> 0L
        }
    }
}
