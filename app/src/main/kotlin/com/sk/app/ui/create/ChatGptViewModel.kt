package com.sk.app.ui.create

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.domain.ChatGpt
import com.sk.app.domain.ImportResult
import com.sk.app.domain.PromptRequest
import com.sk.app.domain.RecipeDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ChatGptUiState(
    val dish: String = "",
    val servings: String = "",
    val difficulty: String = "",
    val maxMinutes: String = "",
    val availableProducts: String = "",
    val excludedProducts: String = "",
    val budget: String = "",
    val cuisine: String = "",
    val wishes: String = "",
    val prompt: String = "",
    val response: String = "",
    val error: String? = null,
    val parsedDraft: RecipeDraft? = null,
    val isParsing: Boolean = false
)

class ChatGptViewModel(private val container: AppContainer) : ViewModel() {

    private val state = MutableStateFlow(ChatGptUiState())
    val uiState: StateFlow<ChatGptUiState> = state.asStateFlow()

    init {
        regeneratePrompt()
    }

    fun setDish(value: String) = update { copy(dish = value) }
    fun setServings(value: String) = update { copy(servings = value.filter { it.isDigit() }) }
    fun setDifficulty(value: String) = update { copy(difficulty = value) }
    fun setMaxMinutes(value: String) = update { copy(maxMinutes = value.filter { it.isDigit() }) }
    fun setAvailableProducts(value: String) = update { copy(availableProducts = value) }
    fun setExcludedProducts(value: String) = update { copy(excludedProducts = value) }
    fun setBudget(value: String) = update { copy(budget = value) }
    fun setCuisine(value: String) = update { copy(cuisine = value) }
    fun setWishes(value: String) = update { copy(wishes = value) }
    fun setPrompt(value: String) = update { copy(prompt = value) }
    fun setResponse(value: String) = update { copy(response = value, error = null) }
    fun clearError() = update { copy(error = null) }

    /** Пересборка промта по текущим полям. */
    fun regeneratePrompt() {
        val current = state.value
        val request = PromptRequest(
            dish = current.dish,
            servings = current.servings.toIntOrNull() ?: 0,
            difficulty = current.difficulty,
            maxMinutes = current.maxMinutes.toIntOrNull() ?: 0,
            availableProducts = current.availableProducts,
            excludedProducts = current.excludedProducts,
            budget = current.budget,
            cuisine = current.cuisine,
            wishes = current.wishes
        )
        state.value = current.copy(prompt = ChatGpt.buildPrompt(request))
    }

    /** Разбор ответа ChatGPT. */
    fun parseResponse(onParsed: (RecipeDraft) -> Unit) {
        val text = state.value.response
        state.value = state.value.copy(isParsing = true)
        viewModelScope.launch {
            when (val result = ChatGpt.parse(text)) {
                is ImportResult.Success -> {
                    state.value = state.value.copy(isParsing = false, parsedDraft = result.draft, error = null)
                    onParsed(result.draft)
                }

                is ImportResult.Failure -> {
                    state.value = state.value.copy(isParsing = false, error = result.message)
                }
            }
        }
    }

    private fun update(transform: ChatGptUiState.() -> ChatGptUiState) {
        state.value = state.value.transform()
    }
}
