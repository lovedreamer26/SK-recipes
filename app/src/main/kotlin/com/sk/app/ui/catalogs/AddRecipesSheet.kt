package com.sk.app.ui.catalogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.AppContainer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.ui.common.skViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class AddRecipesUiState(
    val items: List<AddableRecipe> = emptyList(),
    val query: String = "",
    val isLoading: Boolean = true
)

data class AddableRecipe(
    val id: Long,
    val name: String,
    val categoryName: String?
)

/** Список рецептов, которые можно добавить в каталог. */
class AddRecipesViewModel(
    private val container: AppContainer,
    private val catalogId: String
) : ViewModel() {

    private val query = MutableStateFlow("")

    val state: StateFlow<AddRecipesUiState> = combine(
        container.recipes.observeRecipes(),
        container.recipes.observeCategories(),
        query
    ) { recipes, categories, currentQuery ->
        val inside = container.catalogs.catalogsOfRecipes(recipes.map { it.recipe.id })
        val categoryMap = categories.associate { it.id to it.name }
        val all = recipes.map { with ->
            AddableRecipe(
                id = with.recipe.id,
                name = with.recipe.name,
                categoryName = with.recipe.categoryId?.let { categoryMap[it] }
            )
        }
        val available = all.filter { recipe ->
            inside[recipe.id].orEmpty().none { it == catalogId }
        }
        val needle = currentQuery.trim()
        val filtered = if (needle.isEmpty()) available else available.filter {
            it.name.contains(needle, ignoreCase = true)
        }
        AddRecipesUiState(items = filtered, query = currentQuery, isLoading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AddRecipesUiState())

    fun setQuery(value: String) {
        query.value = value
    }
}

/**
 * Массовое добавление рецептов в каталог.
 *
 * Показываются только рецепты, которых в каталоге ещё нет: повторное
 * добавление того же рецепта не создаёт дублей.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRecipesSheet(
    catalogId: String,
    onDismiss: () -> Unit,
    onCreateNew: () -> Unit,
    onAdd: (List<Long>) -> Unit
) {
    val viewModel = skViewModel(key = "add_recipes_$catalogId") { AddRecipesViewModel(it, catalogId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Добавить рецепты в каталог", style = MaterialTheme.typography.titleMedium)

            Button(onClick = onCreateNew, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                SpacerGap()
                Text("Создать новый рецепт в этом каталоге")
            }

            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Очистить")
                        }
                    }
                },
                placeholder = { Text("Поиск по названию") },
                modifier = Modifier.fillMaxWidth()
            )

            if (state.items.isEmpty()) {
                Text(
                    text = "Все рецепты уже в этом каталоге.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(state.items, key = { it.id }) { recipe ->
                    val checked = recipe.id in selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selected = if (checked) selected - recipe.id else selected + recipe.id
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                selected = if (checked) selected - recipe.id else selected + recipe.id
                            }
                        )
                        Column(modifier = Modifier.padding(start = 8.dp)) {
                            Text(
                                text = recipe.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            recipe.categoryName?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("Отмена") }
                TextButton(
                    onClick = { onAdd(selected.toList()) },
                    enabled = selected.isNotEmpty()
                ) { Text("Добавить (${selected.size})") }
            }
        }
    }
}
