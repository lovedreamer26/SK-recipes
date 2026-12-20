package com.sk.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.db.entity.RecipeCategoryEntity
import com.sk.app.data.repo.BackupResult
import com.sk.app.data.settings.AppSettings
import com.sk.app.data.settings.RecipeSort
import com.sk.app.data.settings.RecipeViewMode
import com.sk.app.data.settings.ThemeMode
import com.sk.app.domain.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val recipeCategories: List<RecipeCategoryEntity> = emptyList(),
    val productCategories: List<com.sk.app.data.db.entity.ProductCategoryEntity> = emptyList(),
    val recipeCount: Int = 0,
    val productCount: Int = 0,
    val listCount: Int = 0,
    val dbSizeBytes: Long = 0,
    val hasPrices: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val isBusy: Boolean = false
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val stats = MutableStateFlow(Triple(0, 0, 0))
    private val message = MutableStateFlow<String?>(null)
    private val error = MutableStateFlow<String?>(null)
    private val busy = MutableStateFlow(false)
    private val _recoveryFiles = MutableStateFlow<List<String>>(emptyList())
    val recoveryFiles = _recoveryFiles.asStateFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        container.settings.settings,
        container.recipes.observeCategories(),
        container.products.observeProductCategories(),
        stats,
        combine(message, error, busy) { m, e, b -> Triple(m, e, b) }
    ) { settings, recipeCategories, productCategories, counts, status ->
        SettingsUiState(
            settings = settings,
            recipeCategories = recipeCategories,
            productCategories = productCategories,
            recipeCount = counts.first,
            productCount = counts.second,
            listCount = counts.third,
            dbSizeBytes = container.backup.databaseSize(),
            hasPrices = counts.second > 0,
            message = status.first,
            error = status.second,
            isBusy = status.third
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init {
        refreshStats()
        refreshRecoveryFiles()
    }

    fun refreshStats() {
        viewModelScope.launch {
            stats.value = Triple(
                container.recipes.count(),
                container.products.count(),
                container.shopping.countLists()
            )
        }
    }

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { container.settings.setThemeMode(mode) }
    }

    fun setViewMode(mode: RecipeViewMode) {
        viewModelScope.launch { container.settings.setViewMode(mode) }
    }

    fun setSort(field: RecipeSort, ascending: Boolean) {
        viewModelScope.launch { container.settings.setSort(field, ascending) }
    }

    fun setCurrency(code: String) {
        viewModelScope.launch { container.settings.setCurrency(code) }
    }

    fun setCustomCurrency(code: String) {
        viewModelScope.launch { container.settings.setCustomCurrency(code) }
    }

    fun setKeepScreenOn(value: Boolean) {
        viewModelScope.launch { container.settings.setKeepScreenOn(value) }
    }

    fun setTimerSound(value: Boolean) {
        viewModelScope.launch { container.settings.setTimerSound(value) }
    }

    fun setTimerVibration(value: Boolean) {
        viewModelScope.launch { container.settings.setTimerVibration(value) }
    }

    fun setTimerNotifications(value: Boolean) {
        viewModelScope.launch { container.settings.setTimerNotifications(value) }
    }

    // ------------------------------------------------------------ категории

    fun addRecipeCategory(name: String) {
        viewModelScope.launch { container.recipes.insertCategory(name) }
    }

    fun renameRecipeCategory(category: RecipeCategoryEntity, name: String) {
        viewModelScope.launch { container.recipes.updateCategory(category.copy(name = name)) }
    }

    fun deleteRecipeCategory(id: Long) {
        viewModelScope.launch { container.recipes.deleteCategory(id) }
    }

    fun addProductCategory(name: String) {
        viewModelScope.launch { container.products.insertCategory(name) }
    }

    fun deleteProductCategory(id: Long) {
        viewModelScope.launch { container.products.deleteCategory(id) }
    }

    // -------------------------------------------------------- резервные копии

    fun exportBackup(uri: android.net.Uri, password: CharArray = charArrayOf()) {
        if (busy.value) { password.fill('\u0000'); return }
        busy.value = true
        viewModelScope.launch {
            try {
                when (val result = container.backup.exportToUri(uri, password)) {
                    is BackupResult.Success -> message.value = result.message
                    is BackupResult.Failure -> error.value = result.message
                }
            } finally { password.fill('\u0000'); busy.value = false }
        }
    }

    fun importBackup(uri: android.net.Uri, password: CharArray = charArrayOf()) {
        if (busy.value) { password.fill('\u0000'); return }
        busy.value = true
        viewModelScope.launch {
            try {
                when (val result = container.backup.importFromUri(uri, password)) {
                    is BackupResult.Success -> { message.value = result.message; refreshStats() }
                    is BackupResult.Failure -> error.value = result.message
                }
            } finally { password.fill('\u0000'); busy.value = false; refreshRecoveryFiles() }
        }
    }

    fun refreshRecoveryFiles() {
        viewModelScope.launch { _recoveryFiles.value = container.backup.recoveryFiles() }
    }

    fun exportRecovery(name: String, uri: android.net.Uri) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                when (val result = container.backup.exportRecoveryToUri(name, uri)) {
                    is BackupResult.Success -> message.value = result.message
                    is BackupResult.Failure -> error.value = result.message
                }
            } finally { busy.value = false }
        }
    }

    fun clearData() {
        viewModelScope.launch {
            busy.value = true
            try {
                container.database.clearAllTables()
                message.value = "Данные очищены"
                refreshStats()
            } catch (e: Exception) {
                error.value = "Не удалось очистить данные: ${e.message}"
            }
            busy.value = false
        }
    }

    fun clearMessage() {
        message.value = null
        error.value = null
    }

    fun currencySymbol(code: String) = Money.symbol(code)

    fun parseAmount(text: String): BigDecimal? = Money.parse(text)
}
