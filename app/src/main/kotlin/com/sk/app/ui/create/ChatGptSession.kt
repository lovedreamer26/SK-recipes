package com.sk.app.ui.create

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sk.app.domain.ChatGpt
import com.sk.app.domain.ImportError
import com.sk.app.domain.RecipeDraft
import com.sk.app.domain.isOwnPrompt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.chatGptSessionStore: DataStore<Preferences> by preferencesDataStore(
    name = "sk_chatgpt_session"
)

/** Состояние сеанса обмена с ChatGPT. */
data class ChatGptSessionState(
    val dish: String = "",
    val availableProducts: String = "",
    val excludedProducts: String = "",
    val budget: String = "",
    val wishes: String = "",
    val response: String = "",
    val error: ImportError? = null,
    /** Временное уведомление для экрана предпросмотра. */
    val previewNotice: String? = null,
    /**
     * Промт, который приложение скопировало в буфер обмена.
     *
     * Ответом ChatGPT он быть не может: системная клавиатура умеет вставлять
     * содержимое буфера в пустое поле, и без этой проверки промт попал бы
     * в поле ответа и сохранился бы как «ответ».
     */
    val copiedPrompt: String? = null
) {
    /** Минимально необходимое условие: блюдо или имеющиеся продукты. */
    val hasMinimalData: Boolean
        get() = dish.isNotBlank() || availableProducts.isNotBlank()
}

/**
 * Общее состояние сеанса импорта из ChatGPT.
 *
 * Хранится в контейнере приложения, поэтому переживает переходы между
 * экранами, сворачивание приложения и возврат из ChatGPT: ранее введённые
 * поля и вставленный ответ остаются на месте. Дублируется в DataStore,
 * чтобы ответ не пропал при пересоздании процесса.
 */
class ChatGptSession(context: Context) {

    private val store = context.applicationContext.chatGptSessionStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var persistJob: Job? = null

    private val _state = MutableStateFlow(ChatGptSessionState())
    val state: StateFlow<ChatGptSessionState> = _state.asStateFlow()

    init {
        scope.launch {
            val prefs = runCatching { store.data.first() }.getOrNull() ?: return@launch
            val current = _state.value
            val copiedPrompt = prefs[KEY_PROMPT]
            // Восстанавливаем только незаполненные поля: пользователь мог
            // уже начать вводить данные, пока шла загрузка.
            val restoredResponse = current.response.ifBlank { prefs[KEY_RESPONSE].orEmpty() }
            _state.value = current.copy(
                dish = current.dish.ifBlank { prefs[KEY_DISH].orEmpty() },
                availableProducts = current.availableProducts.ifBlank { prefs[KEY_AVAILABLE].orEmpty() },
                excludedProducts = current.excludedProducts.ifBlank { prefs[KEY_EXCLUDED].orEmpty() },
                budget = current.budget.ifBlank { prefs[KEY_BUDGET].orEmpty() },
                wishes = current.wishes.ifBlank { prefs[KEY_WISHES].orEmpty() },
                copiedPrompt = copiedPrompt ?: current.copiedPrompt,
                // Промт не является ответом: ранее сохранённый промт в поле ответа не восстанавливаем.
                response = if (isOwnPrompt(restoredResponse, copiedPrompt)) {
                    ""
                } else {
                    restoredResponse
                }
            )
        }
    }

    fun setDish(value: String) = update(persist = true) { copy(dish = value) }

    fun setAvailableProducts(value: String) = update(persist = true) { copy(availableProducts = value) }

    fun setExcludedProducts(value: String) = update(persist = true) { copy(excludedProducts = value) }

    fun setBudget(value: String) = update(persist = true) { copy(budget = value) }

    fun setWishes(value: String) = update(persist = true) { copy(wishes = value) }

    /**
     * Ответ пользователя не очищается при ошибке разбора — ошибка сбрасывается.
     *
     * Текст, совпадающий со скопированным промтом, ответом не считается:
     * системная клавиатура может вставить буфер в пустое поле, и такой текст
     * не должен ни показываться, ни сохраняться.
     */
    fun setResponse(value: String) {
        if (isOwnPrompt(value, _state.value.copiedPrompt)) return
        update(persist = true) { copy(response = value, error = null) }
    }

    /** Приложение скопировало промт в буфер: запоминаем его, чтобы отличить от ответа. */
    fun markPromptCopied(prompt: String) = update(persist = true) { copy(copiedPrompt = prompt) }

    fun setError(error: ImportError?) = update(persist = false) { copy(error = error) }

    fun clearError() = setError(null)

    /** Уведомление о восстановлении формата показывается на экране предпросмотра. */
    fun setPreviewNotice(text: String?) = update(persist = false) { copy(previewNotice = text) }

    /**
     * Черновик, ожидающий предпросмотра.
     *
     * Держится в памяти: маршрут навигации не должен нести весь рецепт
     * (большой JSON не помещается в аргументы маршрута).
     */
    @Volatile
    var pendingDraft: RecipeDraft? = null
        private set

    fun setPendingDraft(draft: RecipeDraft?) {
        pendingDraft = draft
    }

    fun takePendingDraft(): RecipeDraft? {
        val draft = pendingDraft
        pendingDraft = null
        return draft
    }

    private fun update(
        persist: Boolean,
        transform: ChatGptSessionState.() -> ChatGptSessionState
    ) {
        _state.value = _state.value.transform()
        if (persist) schedulePersist()
    }

    /** Запись в хранилище откладывается: ввод в поле не должен дёргать диск. */
    private fun schedulePersist() {
        persistJob?.cancel()
        persistJob = scope.launch {
            delay(400)
            val current = _state.value
            runCatching {
                store.edit { prefs ->
                    prefs[KEY_DISH] = current.dish
                    prefs[KEY_AVAILABLE] = current.availableProducts
                    prefs[KEY_EXCLUDED] = current.excludedProducts
                    prefs[KEY_BUDGET] = current.budget
                    prefs[KEY_WISHES] = current.wishes
                    prefs[KEY_RESPONSE] = current.response
                    current.copiedPrompt?.let { prefs[KEY_PROMPT] = it }
                }
            }
        }
    }

    private companion object {
        val KEY_DISH = stringPreferencesKey("dish")
        val KEY_AVAILABLE = stringPreferencesKey("available_products")
        val KEY_EXCLUDED = stringPreferencesKey("excluded_products")
        val KEY_BUDGET = stringPreferencesKey("budget")
        val KEY_WISHES = stringPreferencesKey("wishes")
        val KEY_RESPONSE = stringPreferencesKey("response")
        val KEY_PROMPT = stringPreferencesKey("copied_prompt")
    }
}
