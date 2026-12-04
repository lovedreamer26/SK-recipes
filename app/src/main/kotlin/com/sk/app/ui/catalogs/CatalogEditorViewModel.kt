package com.sk.app.ui.catalogs

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CatalogEditorUiState(
    val loaded: Boolean = false,
    val name: String = "",
    val description: String = "",
    val coverPath: String? = null,
    val fallbackPhoto: String? = null
)

/** Создание и изменение каталога. */
class CatalogEditorViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(CatalogEditorUiState())
    val state: StateFlow<CatalogEditorUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val default = container.catalogs.catalogById(com.sk.app.domain.CatalogIds.MY_DISHES)
            _state.value = CatalogEditorUiState(
                loaded = true,
                fallbackPhoto = default?.fallbackPhoto
            )
        }
    }

    /** Загружает данные каталога для правки. */
    fun load(catalogId: String) {
        viewModelScope.launch {
            val catalog = container.catalogs.catalogById(catalogId) ?: return@launch
            _state.value = CatalogEditorUiState(
                loaded = true,
                name = catalog.name,
                description = catalog.description,
                coverPath = catalog.coverPath,
                fallbackPhoto = catalog.fallbackPhoto
            )
        }
    }

    /** Сохраняет выбранную обложку в память приложения. */
    fun pickCover(uri: Uri, onReady: (String?) -> Unit) {
        viewModelScope.launch {
            onReady(container.photoStorage.saveImage(uri, "editor"))
        }
    }

    /**
     * Создаёт каталог или сохраняет изменения.
     *
     * Название обязательно; совпадение с именем существующего каталога не допускается.
     */
    fun save(
        id: String?,
        name: String,
        description: String,
        coverPath: String?,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) {
                onError("Введите название каталога")
                return@launch
            }
            if (container.catalogs.allCatalogs().any {
                    it.id != id && it.name.trim().equals(trimmed, ignoreCase = true)
                }
            ) {
                onError("Каталог с таким названием уже есть")
                return@launch
            }
            if (id == null) {
                val newId = container.catalogs.createCatalog(trimmed, description, coverPath)
                onResult(newId)
            } else {
                val current = container.catalogs.catalogById(id)
                if (current != null) {
                    container.catalogs.updateCatalog(
                        current.copy(
                            name = trimmed,
                            description = description.trim(),
                            coverPath = coverPath ?: current.coverPath
                        )
                    )
                }
                onResult(id)
            }
        }
    }
}
