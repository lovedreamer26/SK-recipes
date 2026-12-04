package com.sk.app.ui.catalogs

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.catalog.CatalogArchiveIO
import com.sk.app.data.settings.CatalogViewMode
import com.sk.app.domain.Catalog
import com.sk.app.domain.CatalogIds
import com.sk.app.domain.CatalogRules
import com.sk.app.domain.DeletionPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CatalogsUiState(
    val catalogs: List<Catalog> = emptyList(),
    val viewMode: CatalogViewMode = CatalogViewMode.GRID,
    val isLoading: Boolean = true,
    val notice: String? = null
)

/**
 * Экран каталогов.
 *
 * Каталоги — единственная точка входа в библиотеку рецептов: общего списка
 * «все рецепты» нет, рецепт всегда принадлежит хотя бы одному каталогу.
 */
class CatalogsViewModel(private val container: AppContainer) : ViewModel() {

    private val notice = MutableStateFlow<String?>(null)

    val state: StateFlow<CatalogsUiState> = combine(
        container.catalogs.observeCatalogs(),
        container.settings.settings,
        notice
    ) { catalogs, settings, message ->
        CatalogsUiState(
            catalogs = catalogs,
            viewMode = settings.catalogViewMode,
            isLoading = false,
            notice = message
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CatalogsUiState())

    fun setViewMode(mode: CatalogViewMode) {
        viewModelScope.launch { container.settings.setCatalogViewMode(mode) }
    }

    fun showNotice(text: String?) {
        notice.value = text
    }

    /** Создаёт каталог и сообщает его идентификатор. */
    fun createCatalog(name: String, description: String, onCreated: (String) -> Unit = {}) {
        viewModelScope.launch {
            val id = container.catalogs.createCatalog(name, description)
            onCreated(id)
        }
    }

    fun renameCatalog(id: String, name: String, description: String? = null) {
        viewModelScope.launch {
            container.catalogs.renameCatalog(id, name, description)
            notice.value = "Каталог переименован"
        }
    }

    fun setCover(id: String, uri: Uri) {
        viewModelScope.launch {
            val saved = container.photoStorage.saveImage(uri, id)
            if (saved == null) {
                notice.value = "Не удалось сохранить обложку"
            } else {
                container.catalogs.setCover(id, saved)
                notice.value = "Обложка обновлена"
            }
        }
    }

    fun removeCover(id: String) {
        viewModelScope.launch {
            val catalog = container.catalogs.catalogById(id)
            container.photoStorage.delete(catalog?.coverPath)
            container.catalogs.setCover(id, null)
            notice.value = "Обложка удалена"
        }
    }

    /**
     * Удаляет каталог.
     *
     * Рецепты, которые есть и в других каталогах, теряют только связь.
     * Рецепты, оставшиеся только здесь, переносятся в выбранный каталог
     * либо удаляются после подтверждения.
     */
    fun deleteCatalog(
        id: String,
        targetCatalogIds: List<String> = emptyList(),
        deleteOrphans: Boolean = false
    ) {
        viewModelScope.launch {
            val result = container.catalogs.deleteCatalog(id, targetCatalogIds, deleteOrphans)
            notice.value = when {
                result.deletedWithCatalog > 0 ->
                    "Каталог удалён. Рецептов удалено: ${result.deletedWithCatalog}"
                result.movedToTarget > 0 ->
                    "Каталог удалён. Рецептов перенесено: ${result.movedToTarget}"
                else -> "Каталог удалён"
            }
        }
    }

    /** Перемещение каталога вверх или вниз по списку. «Избранное» остаётся первым. */
    fun moveCatalog(id: String, up: Boolean) {
        viewModelScope.launch {
            val current = container.catalogs.allCatalogs()
            val ids = current.map { it.id }.toMutableList()
            val index = ids.indexOf(id)
            if (index < 0) return@launch
            val target = if (up) index - 1 else index + 1
            if (target < 0 || target >= ids.size) return@launch
            // «Избранное» не переставляется: оно всегда первое.
            if (ids[target] == CatalogIds.FAVORITES) return@launch
            ids.removeAt(index)
            ids.add(target, id)
            container.catalogs.reorder(ids)
        }
    }

    /** Выгрузка каталога в файл. */
    fun exportCatalog(id: String, uri: Uri, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val content = container.catalogTransfer.exportCatalog(id) ?: return@runCatching false
                    val stream = container.appContext.contentResolver.openOutputStream(uri)
                        ?: return@runCatching false
                    stream.use {
                        CatalogArchiveIO.writeTo(
                            out = it,
                            manifest = content.manifest,
                            catalog = content.catalog,
                            recipes = content.recipes,
                            photos = content.photos
                        )
                    }
                    true
                }.getOrDefault(false)
            }
            notice.value = if (ok) "Каталог выгружен в файл" else "Не удалось выгрузить каталог"
            onDone(ok)
        }
    }

    /** Проверка имени каталога на совпадение с существующим. */
    suspend fun isDuplicateName(name: String, exceptId: String? = null): Boolean =
        CatalogRules.duplicateName(container.catalogs.allCatalogs(), name, exceptId)

    /** Разбор последствий удаления каталога: что переносить, что удалять. */
    suspend fun deletionPlan(catalogId: String): DeletionPlan {
        val ids = container.catalogs.recipeIdsInCatalog(catalogId)
        val map = container.catalogs.catalogsOfRecipes(ids)
        return CatalogRules.planDeletion(catalogId, ids, map)
    }

    /** Каталоги, доступные для переноса рецептов (кроме удаляемого). */
    suspend fun otherCatalogs(catalogId: String): List<Catalog> =
        container.catalogs.allCatalogs().filter { it.id != catalogId && !it.isFavorites }
}
