package com.sk.app.ui.catalogs

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.catalog.CatalogArchiveContent
import com.sk.app.data.catalog.CatalogArchiveIO
import com.sk.app.data.catalog.CatalogPreview
import com.sk.app.ui.common.EmptyState
import com.sk.app.ui.common.skViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CatalogImportUiState(
    val preview: CatalogPreview? = null,
    val error: String? = null,
    val isBusy: Boolean = false,
    val importedCatalogId: String? = null
)

/**
 * Импорт каталога из файла.
 *
 * Файл сначала разбирается и проверяется, пользователь видит предпросмотр
 * (название, обложка, число рецептов, возможные дубли) и только потом решает,
 * импортировать ли его.
 */
class CatalogImportViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(CatalogImportUiState())
    val state: StateFlow<CatalogImportUiState> = _state.asStateFlow()

    private var content: CatalogArchiveContent? = null

    /** Читает и проверяет выбранный файл. */
    fun readFile(uri: Uri) {
        viewModelScope.launch {
            _state.value = CatalogImportUiState(isBusy = true)
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = container.appContext.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Не удалось открыть файл")
                    stream.use { CatalogArchiveIO.read(it) }
                }
            }
            parsed.onSuccess { archive ->
                content = archive
                val preview = container.catalogTransfer.preview(archive)
                _state.value = CatalogImportUiState(preview = preview, isBusy = false)
            }.onFailure { error ->
                content = null
                _state.value = CatalogImportUiState(
                    error = error.message ?: "Не удалось прочитать файл каталога",
                    isBusy = false
                )
            }
        }
    }

    /** Импортирует разобранный каталог. */
    fun import(onDone: (String) -> Unit) {
        val archive = content ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(isBusy = true)
            val result = container.catalogTransfer.importCatalog(archive)
            if (result.isSuccess) {
                _state.value = CatalogImportUiState(importedCatalogId = result.catalogId)
                onDone(result.catalogId)
            } else {
                _state.value = CatalogImportUiState(
                    error = result.error ?: "Не удалось импортировать каталог"
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogImportScreen(
    onBack: () -> Unit,
    onOpenCatalog: (String) -> Unit
) {
    val viewModel = skViewModel { CatalogImportViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.readFile(uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                title = { Text("Импорт каталога") }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedButton(
                onClick = { filePicker.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null)
                SpacerGap()
                Text("Выбрать файл каталога")
            }

            state.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            val preview = state.preview
            if (preview == null) {
                if (state.error == null) {
                    EmptyState(
                        title = "Файл не выбран",
                        message = "Выберите файл каталога — приложение покажет, что внутри, " +
                            "до того как добавлять рецепты.",
                        icon = Icons.Filled.FolderOpen
                    )
                }
                return@Column
            }

            Text(preview.name, style = MaterialTheme.typography.titleLarge)
            if (preview.description.isNotBlank()) {
                Text(
                    text = preview.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = pluralRecipes(preview.recipeCount),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "Формат файла: ${preview.format}, версия ${preview.version}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (preview.duplicates.isNotEmpty()) {
                Text(
                    text = "Часть рецептов уже есть в приложении (${preview.duplicates.size} шт.). " +
                        "Они не создадутся заново: сохранятся ваши правки, восстановится только " +
                        "связь с каталогом.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            Text("Состав каталога", style = MaterialTheme.typography.titleSmall)
            preview.recipeNames.forEach { name ->
                Text(
                    text = "• $name",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = { viewModel.import(onOpenCatalog) },
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (state.isBusy) "Импорт…" else "Импортировать каталог")
            }
        }
    }
}
