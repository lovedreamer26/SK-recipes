package com.sk.app.ui.catalogs

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.catalog.BuiltInCatalogEntry
import com.sk.app.data.catalog.BuiltInCatalogs
import com.sk.app.domain.Catalog
import com.sk.app.domain.CatalogIds
import com.sk.app.ui.common.EmptyState
import com.sk.app.ui.common.skViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BuiltInCatalogsUiState(
    val entries: List<BuiltInCatalogEntry> = emptyList(),
    val importedIds: Set<String> = emptySet(),
    val isLoading: Boolean = true,
    val busyId: String? = null,
    val notice: String? = null
)

/**
 * Встроенная библиотека готовых сборников.
 *
 * Сборники поставляются с приложением и импортируются по желанию пользователя:
 * автоматической загрузки при первом запуске нет, интернет не нужен.
 */
class BuiltInCatalogsViewModel(private val container: AppContainer) : ViewModel() {

    private val builtIn = BuiltInCatalogs(container.appContext)
    private val _state = MutableStateFlow(BuiltInCatalogsUiState())
    val state: StateFlow<BuiltInCatalogsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val entries = builtIn.list()
            _state.value = _state.value.copy(entries = entries, isLoading = false)
        }
        // Каталоги наблюдаются: импорт из экрана просмотра сразу виден в списке —
        // метка «Импортирован» и кнопка «Обновить» появляются без перезахода.
        viewModelScope.launch {
            container.catalogs.observeCatalogs().collect { catalogs ->
                val imported = catalogs
                    .filter { it.id != CatalogIds.FAVORITES }
                    .mapNotNull { it.sourceCatalogId }
                    .toSet()
                _state.value = _state.value.copy(importedIds = imported)
            }
        }
    }

    /** Импортирует один готовый каталог. */
    fun import(id: String, onDone: (String?) -> Unit = {}) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busyId = id)
            val result = runCatching {
                val content = builtIn.read(id)
                container.catalogTransfer.importCatalog(content)
            }.getOrNull()
            val message = when {
                result == null -> "Не удалось импортировать каталог"
                !result.isSuccess -> result.error ?: "Не удалось импортировать каталог"
                result.isRepeatImport -> if (result.photosAttached > 0) {
                    "Каталог уже был импортирован — обновлены добавленные рецепты, " +
                        "добавлено фотографий: ${result.photosAttached}"
                } else {
                    "Каталог уже был импортирован — обновлены добавленные рецепты"
                }
                else -> "Импортировано рецептов: ${result.recipesAdded}"
            }
            _state.value = _state.value.copy(
                busyId = null,
                notice = message,
                importedIds = _state.value.importedIds + id
            )
            onDone(result?.catalogId)
        }
    }

    /** Импортирует все выбранные сборники разом. */
    fun importAll(ids: List<String>) {
        viewModelScope.launch {
            var total = 0
            ids.forEach { id ->
                _state.value = _state.value.copy(busyId = id)
                val result = runCatching {
                    val content = builtIn.read(id)
                    container.catalogTransfer.importCatalog(content)
                }.getOrNull()
                if (result != null && result.isSuccess) total += result.recipesAdded
            }
            _state.value = _state.value.copy(
                busyId = null,
                notice = "Импортировано рецептов: $total",
                importedIds = _state.value.importedIds + ids.toSet()
            )
        }
    }

    fun showNotice(text: String?) {
        _state.value = _state.value.copy(notice = text)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuiltInCatalogsScreen(
    onBack: () -> Unit,
    onOpenCatalog: (String) -> Unit,
    onOpenPreview: (String) -> Unit,
    onImportFromFile: () -> Unit
) {
    val viewModel = skViewModel { BuiltInCatalogsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbar.showSnackbar(it)
            viewModel.showNotice(null)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                title = { Text("Готовые сборники") }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { viewModel.importAll(selected.toList()) },
                    enabled = selected.isNotEmpty() && state.busyId == null,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        if (selected.isEmpty()) "Импортировать"
                        else "Импортировать (${selected.size})",
                        maxLines = 1
                    )
                }
                OutlinedButton(onClick = onImportFromFile, modifier = Modifier.weight(1f)) {
                    Icon(
                        Icons.Filled.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    SpacerGap()
                    Text("Из файла", maxLines = 1)
                }
            }

            if (state.entries.isEmpty() && !state.isLoading) {
                EmptyState(
                    title = "Сборников нет",
                    message = "Готовые каталоги поставляются вместе с приложением.",
                    icon = Icons.Filled.FolderOpen
                )
                return@Column
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.entries, key = { it.id }) { entry ->
                    BuiltInCatalogCard(
                        entry = entry,
                        imported = entry.id in state.importedIds,
                        selected = entry.id in selected,
                        busy = state.busyId == entry.id,
                        onSelect = {
                            selected = if (entry.id in selected) selected - entry.id
                            else selected + entry.id
                        },
                        onPreview = { onOpenPreview(entry.id) },
                        onImport = { viewModel.import(entry.id) { id -> id?.let(onOpenCatalog) } }
                    )
                }
            }
        }
    }
}

/** Карточка готового сборника. */
@Composable
private fun BuiltInCatalogCard(
    entry: BuiltInCatalogEntry,
    imported: Boolean,
    selected: Boolean,
    busy: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit,
    onImport: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
            ) {
                BuiltInCover(entry)
                if (imported) {
                    // Метка лежит на фотографии — без подложки её не прочитать.
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Импортирован",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(entry.name, style = MaterialTheme.typography.titleMedium)
                if (entry.description.isNotBlank()) {
                    Text(
                        text = entry.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                // Сборник можно посмотреть до импорта: рецепты, состав и шаги.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onPreview)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = pluralRecipes(entry.recipeCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "Посмотреть",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onImport,
                        enabled = !busy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (imported) "Обновить" else "Импортировать")
                    }
                    OutlinedButton(onClick = onSelect) {
                        Text(if (selected) "Выбрано" else "Выбрать")
                    }
                }
            }
        }
    }
}

/** Обложка готового сборника — из ресурсов приложения. */
@Composable
private fun BuiltInCover(entry: BuiltInCatalogEntry) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val bitmap = remember(entry.id) {
        val path = entry.cover ?: return@remember null
        runCatching {
            context.assets.open("catalogs/${entry.id}/$path").use {
                android.graphics.BitmapFactory.decodeStream(it)
            }
        }.getOrNull()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(0.dp))
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = entry.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
