package com.sk.app.ui.receipts

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.receipts.PlanEntry
import com.sk.app.data.receipts.ReceiptPlan
import com.sk.app.domain.ReceiptJson
import com.sk.app.domain.ReceiptPrompt
import com.sk.app.ui.share.ShareActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal

/** Карточка чека в списке. */
data class ReceiptUi(
    val id: Long,
    val photoPath: String?,
    val store: String,
    val purchasedAt: Long?,
    val total: BigDecimal?,
    val currency: String,
    val isRecognized: Boolean,
    val itemCount: Int
)

/** Состояние списка чеков. */
data class ReceiptsUiState(
    val items: List<ReceiptUi> = emptyList(),
    val currency: String = "RUB",
    val isLoading: Boolean = true
)

/** Раздел «Чеки»: список загруженных чеков. */
class ReceiptsViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(ReceiptsUiState())
    val state: StateFlow<ReceiptsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            container.receipts.observeReceipts().collect { summaries ->
                _state.value = _state.value.copy(
                    items = summaries.map { summary ->
                        ReceiptUi(
                            id = summary.id,
                            photoPath = summary.photoPath,
                            store = summary.store,
                            purchasedAt = summary.purchasedAt,
                            total = summary.total,
                            currency = summary.currency,
                            isRecognized = summary.isRecognized,
                            itemCount = summary.itemCount
                        )
                    },
                    isLoading = false
                )
            }
        }
    }

    /**
     * Загрузка фотографии чека.
     *
     * Файл копируется внутрь приложения: ссылка на внешний Uri не пережила бы
     * очистку кэша галереи.
     */
    fun addReceipt(uri: Uri, onCreated: (Long) -> Unit, onFailure: () -> Unit) {
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) { container.photoStorage.saveReceiptImage(uri) }
            if (path == null) {
                onFailure()
                return@launch
            }
            val receiptId = try {
                container.receipts.createReceipt(photoPath = path)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                withContext(Dispatchers.IO) { container.photoStorage.delete(path) }
                onFailure()
                return@launch
            }
            onCreated(receiptId)
        }
    }

    fun deleteReceipt(id: Long) {
        viewModelScope.launch {
            val receipt = container.receipts.getReceipt(id)
            container.receipts.deleteReceipt(id)
            container.photoStorage.delete(receipt?.photoPath)
        }
    }


}

/** Состояние разбора ответа ChatGPT и подготовки импорта. */
data class ReceiptImportUiState(
    val text: String = "",
    /** Разобранный чек — предпросмотр перед импортом. */
    val receipt: ReceiptJson.Receipt? = null,
    /** Что произойдёт с каждой позицией. */
    val plan: ReceiptPlan? = null,
    val error: com.sk.app.domain.ImportError? = null,
    val isWorking: Boolean = false,
    /** Итог импорта: сколько продуктов создано и обновлено. */
    val imported: com.sk.app.data.receipts.ReceiptImporter.Result? = null,
    /** Промт, который приложение скопировало в буфер. */
    val copiedPrompt: String? = null
)

/**
 * Экран вставки ответа ChatGPT по чеку.
 *
 * Пользователь возвращается из ChatGPT с распознанным чеком, вставляет его
 * и подтверждает импорт: приложение создаёт недостающие продукты и записывает
 * цены.
 */
class ReceiptImportViewModel(
    private val container: AppContainer,
    private val savedState: SavedStateHandle
) : ViewModel() {

    private val _state = MutableStateFlow(ReceiptImportUiState(text = savedState["receiptText"] ?: ""))
    fun observePhoto(receiptId: Long) = container.receipts.observeReceipt(receiptId)
    suspend fun buildPrompt(receiptId: Long): String = container.receiptPrompts.build(receiptId)

    fun editResponse() {
        _state.value = _state.value.copy(plan = null, receipt = null, imported = null, error = null)
    }
    val state: StateFlow<ReceiptImportUiState> = _state.asStateFlow()

    fun setText(value: String) {
        // Промт, который приложение скопировало, ответом не является.
        if (ReceiptPrompt.isOwnPrompt(value, _state.value.copiedPrompt)) return
        savedState["receiptText"] = value
        _state.value = _state.value.copy(text = value, error = null, receipt = null, plan = null)
    }

    /** Вставка из буфера обмена. */
    fun pasteFromClipboard(context: Context) {
        val text = ShareActions.readClipboard(context)
        if (text.isNullOrBlank()) {
            _state.value = _state.value.copy(error = error("В буфере обмена нет текста"))
            return
        }
        if (ReceiptPrompt.isOwnPrompt(text, _state.value.copiedPrompt)) {
            _state.value = _state.value.copy(
                error = error(
                    "В буфере обмена находится промт, а не распознанный чек. " +
                        "Скопируйте ответ ChatGPT и вставьте его ещё раз"
                )
            )
            return
        }
        setText(text)
    }

    /** Разбор ответа и подготовка плана импорта. */
    fun parse() {
        if (_state.value.isWorking) return
        val text = _state.value.text
        if (text.isBlank()) {
            _state.value = _state.value.copy(error = error("Вставьте распознанный чек из ChatGPT"))
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(isWorking = true, error = null)
            when (val result = ReceiptJson.parse(text)) {
                is ReceiptJson.Result.Success -> {
                    val plan = try {
                        container.receiptPlanner.plan(result.receipt)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        _state.value = _state.value.copy(isWorking = false, error = error("Не удалось подготовить проверку чека"))
                        return@launch
                    }
                    _state.value = _state.value.copy(
                        isWorking = false,
                        receipt = result.receipt,
                        plan = plan,
                        error = null
                    )
                }

                is ReceiptJson.Result.Failure -> {
                    _state.value = _state.value.copy(
                        isWorking = false,
                        receipt = null,
                        plan = null,
                        error = result.error
                    )
                }
            }
        }
    }

    /**
     * Импорт: создание продуктов и запись цен.
     */
    fun import(receiptId: Long, onDone: (com.sk.app.data.receipts.ReceiptImporter.Result) -> Unit) {
        val plan = _state.value.plan ?: return
        if (_state.value.isWorking) return
        viewModelScope.launch {
            _state.value = _state.value.copy(isWorking = true, error = null)
            val result = container.receiptImporter.apply(plan)
            if (result.isSuccess) {
                // Позиции чека сохраняются вместе с ценами — чек остаётся историей покупки.
                container.receipts.replaceItems(
                    receiptId,
                    result.applied.mapIndexed { index, applied ->
                        com.sk.app.data.db.entity.ReceiptItemEntity(
                            receiptId = receiptId,
                            productId = applied.productId,
                            name = applied.item.name,
                            quantity = applied.item.quantity,
                            unit = applied.item.unit,
                            packQuantity = applied.item.packQuantity,
                            packUnit = applied.item.packUnit,
                            price = applied.price,
                            isNewProduct = applied.isNewProduct,
                            sortOrder = index
                        )
                    }
                )
                container.receipts.markRecognized(
                    id = receiptId,
                    store = plan.receipt.store,
                    purchasedAt = plan.receipt.date.toEpochMillis(),
                    total = plan.receipt.total
                )
            }
            _state.value = _state.value.copy(isWorking = false, imported = result, error = result.error?.let(::error))
            if (result.isSuccess) onDone(result)
        }
    }

    /** Приложение скопировало промт: запоминаем его, чтобы отличить от ответа. */
    fun markPromptCopied(prompt: String) {
        _state.value = _state.value.copy(copiedPrompt = prompt)
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    private fun error(message: String) = com.sk.app.domain.ImportError(
        kind = com.sk.app.domain.ImportErrorKind.STRUCTURE,
        title = message,
        details = message
    )
}

/** Строка плана импорта для предпросмотра. */
data class PlanRow(
    val name: String,
    val quantity: String,
    val packText: String,
    val price: BigDecimal,
    /** Продукт уже был в базе — обновится его цена. */
    val isExisting: Boolean,
    val productName: String,
    val priceChanged: Boolean,
    val aliasAdded: Boolean,
    /** Упаковка продукта меняется на упаковку из чека. */
    val packChanged: Boolean = false,
    /** Новая упаковка продукта: «1 кг», «5 л». */
    val newPackText: String = ""
)

/** План импорта в виде строк предпросмотра. */
fun ReceiptPlan.rows(): List<PlanRow> = entries.map { entry ->
    when (entry) {
        is PlanEntry.Existing -> PlanRow(
            name = entry.item.name,
            quantity = entry.item.quantity.stripTrailingZeros().toPlainString(),
            packText = "${entry.item.packQuantity.stripTrailingZeros().toPlainString()} " +
                com.sk.app.domain.Units.title(entry.item.packUnit),
            price = entry.newPrice,
            isExisting = true,
            productName = entry.productName,
            priceChanged = entry.priceChanged,
            aliasAdded = entry.aliasAdded,
            packChanged = entry.packChanged,
            newPackText = "${entry.newPackQuantity.stripTrailingZeros().toPlainString()} " +
                com.sk.app.domain.Units.title(entry.newPackUnit)
        )

        is PlanEntry.New -> PlanRow(
            name = entry.item.name,
            quantity = entry.item.quantity.stripTrailingZeros().toPlainString(),
            packText = "${entry.item.packQuantity.stripTrailingZeros().toPlainString()} " +
                com.sk.app.domain.Units.title(entry.item.packUnit),
            price = entry.item.price,
            isExisting = false,
            productName = entry.productName,
            priceChanged = true,
            aliasAdded = false
        )
    }
}

/** Дата в формате ISO из распознанного чека. */
fun String.toEpochMillis(): Long? {
    val text = trim()
    if (text.isEmpty()) return null
    val parts = text.split("-")
    if (parts.size != 3) return null
    val year = parts[0].toIntOrNull() ?: return null
    val month = parts[1].toIntOrNull() ?: return null
    val day = parts[2].toIntOrNull() ?: return null
    if (month !in 1..12 || day !in 1..31) return null
    return runCatching {
        java.util.Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day, 12, 0, 0)
        }.timeInMillis
    }.getOrNull()
}

/** Позиция чека для экрана деталей. */
data class ReceiptItemUi(
    val id: Long,
    val name: String,
    val productId: Long?,
    val productName: String?,
    val quantity: BigDecimal,
    val unit: String,
    val packQuantity: BigDecimal,
    val packUnit: String,
    val price: BigDecimal,
    val isNewProduct: Boolean
)

/** Состояние экрана чека. */
data class ReceiptDetailUiState(
    val receipt: ReceiptUi? = null,
    val items: List<ReceiptItemUi> = emptyList(),
    val currency: String = "RUB",
    val isLoading: Boolean = true
)

/** Экран одного чека: фотография, распознавание и состав покупки. */
class ReceiptDetailViewModel(
    private val container: AppContainer,
    private val receiptId: Long
) : ViewModel() {

    private val _state = MutableStateFlow(ReceiptDetailUiState())
    val state: StateFlow<ReceiptDetailUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                container.receipts.observeReceipt(receiptId),
                container.receipts.observeItems(receiptId)
            ) { summary, items -> summary to items }.collect { (summary, items) ->
                _state.value = _state.value.copy(
                    receipt = summary?.let {
                        ReceiptUi(
                            id = it.id,
                            photoPath = it.photoPath,
                            store = it.store,
                            purchasedAt = it.purchasedAt,
                            total = it.total,
                            currency = it.currency,
                            isRecognized = it.isRecognized,
                            itemCount = items.size
                        )
                    },
                    items = items.map { item ->
                        ReceiptItemUi(
                            id = item.id,
                            name = item.name,
                            productId = item.productId,
                            productName = null,
                            quantity = item.quantity,
                            unit = item.unit,
                            packQuantity = item.packQuantity,
                            packUnit = item.packUnit,
                            price = item.price,
                            isNewProduct = item.isNewProduct
                        )
                    },
                    isLoading = false
                )
            }
        }
    }

    /**
     * Промт распознавания чека.
     *
     * В промт попадают названия продуктов, которые уже есть в базе: если
     * ChatGPT назовёт товар так же, приложение обновит цену существующего
     * продукта, а не создаст дубль.
     */
}
