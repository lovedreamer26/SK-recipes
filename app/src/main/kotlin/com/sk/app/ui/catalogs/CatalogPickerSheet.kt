package com.sk.app.ui.catalogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.domain.Catalog
import com.sk.app.domain.CatalogIds
import com.sk.app.ui.common.skViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CatalogPickerUiState(
    val catalogs: List<Catalog> = emptyList(),
    val isLoading: Boolean = true
)

/** Список каталогов для выбора. */
class CatalogPickerViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(CatalogPickerUiState())
    val state: StateFlow<CatalogPickerUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val catalogs = container.catalogs.allCatalogs().filter { it.id != CatalogIds.FAVORITES }
            _state.value = CatalogPickerUiState(catalogs = catalogs, isLoading = false)
        }
    }

    /** Создаёт новый каталог прямо во время выбора. */
    fun create(name: String, onCreated: (Catalog) -> Unit) {
        viewModelScope.launch {
            val id = container.catalogs.createCatalog(name)
            val catalog = container.catalogs.catalogById(id)
            if (catalog != null) {
                _state.value = _state.value.copy(catalogs = _state.value.catalogs + catalog)
                onCreated(catalog)
            }
        }
    }
}

/**
 * Выбор каталогов для рецепта.
 *
 * Рецепт обязан принадлежать хотя бы одному каталогу, поэтому кнопку сохранения
 * без выбранного каталога нажать нельзя.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogPickerSheet(
    selected: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
    title: String = "Каталоги рецепта"
) {
    val viewModel = skViewModel { CatalogPickerViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf(selected) }
    var newName by remember { mutableStateOf("") }
    var showNew by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(state.catalogs, key = { it.id }) { catalog ->
                    val checked = catalog.id in chosen
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                chosen = if (checked) chosen - catalog.id else chosen + catalog.id
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                chosen = if (checked) chosen - catalog.id else chosen + catalog.id
                            }
                        )
                        Column(modifier = Modifier.padding(start = 8.dp)) {
                            Text(
                                text = catalog.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = pluralRecipes(catalog.recipeCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (showNew) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Название нового каталога") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val trimmed = newName.trim()
                        if (trimmed.isEmpty()) return@Button
                        viewModel.create(trimmed) { catalog ->
                            chosen = chosen + catalog.id
                            newName = ""
                            showNew = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Создать каталог") }
            } else {
                TextButton(onClick = { showNew = true }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    SpacerGap()
                    Text("Создать новый каталог")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("Отмена") }
                TextButton(
                    onClick = { onConfirm(chosen) },
                    enabled = chosen.isNotEmpty()
                ) { Text("Готово") }
            }
        }
    }
}
