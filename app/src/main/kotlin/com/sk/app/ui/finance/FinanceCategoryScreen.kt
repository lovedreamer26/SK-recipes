package com.sk.app.ui.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.data.db.entity.FinanceExpenseCategoryEntity
import com.sk.app.ui.common.skViewModel

/**
 * Категории расходов: стандартные и пользовательские.
 *
 * Удаление категории не удаляет операции: их можно перенести в другую
 * категорию или оставить без неё. Категорию можно и архивировать — тогда она
 * скрывается из списков, а операции остаются на месте.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceCategoryScreen(onBack: () -> Unit) {
    val viewModel = skViewModel { FinanceCategoryViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var showAdd by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<FinanceExpenseCategoryEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<FinanceExpenseCategoryEntity?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Категории расходов") },
                navigationIcon = { FinanceBackButton(onBack) }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Добавить категорию")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    text = "Категорию можно переименовать, сменить иконку и цвет, " +
                        "архивировать или удалить. Операции при этом не пропадают.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(state.categories, key = { it.id }) { category ->
                FinanceCategoryRow(
                    category = category,
                    usage = state.usage[category.id] ?: 0,
                    onEdit = { editTarget = category },
                    onArchive = { viewModel.archive(category, !category.isArchived) },
                    onDelete = { deleteTarget = category }
                )
            }
        }
    }

    if (showAdd) {
        FinanceCategoryEditorDialog(
            title = "Новая категория",
            onDismiss = { showAdd = false },
            onSave = { name, icon, color ->
                viewModel.add(name, icon, color)
                showAdd = false
            }
        )
    }

    editTarget?.let { target ->
        FinanceCategoryEditorDialog(
            title = "Категория",
            initial = target,
            onDismiss = { editTarget = null },
            onSave = { name, icon, color ->
                viewModel.rename(target, name)
                viewModel.changeIcon(target, icon, color)
                editTarget = null
            }
        )
    }

    deleteTarget?.let { target ->
        FinanceDeleteCategoryDialog(
            category = target,
            categories = state.categories.filter { it.id != target.id && !it.isArchived },
            onDismiss = { deleteTarget = null },
            onDelete = { moveTo ->
                viewModel.delete(target, moveTo)
                deleteTarget = null
            }
        )
    }
}

@Composable
private fun FinanceCategoryRow(
    category: FinanceExpenseCategoryEntity,
    usage: Int,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        Color(category.colorArgb.toInt()).copy(alpha = 0.18f),
                        RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = financeIcon(category.iconKey),
                    contentDescription = null,
                    tint = Color(category.colorArgb.toInt()),
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = buildString {
                        append("Операций: $usage")
                        if (category.isBuiltIn) append(" · стандартная")
                        if (category.isArchived) append(" · в архиве")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "Изменить категорию")
            }
            IconButton(onClick = onArchive) {
                Icon(
                    imageVector = if (category.isArchived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                    contentDescription = if (category.isArchived) "Вернуть из архива" else "В архив"
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Удалить категорию")
            }
        }
    }
}

@Composable
private fun FinanceCategoryEditorDialog(
    title: String,
    initial: FinanceExpenseCategoryEntity? = null,
    onDismiss: () -> Unit,
    onSave: (String, String, Long) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var iconKey by remember { mutableStateOf(initial?.iconKey ?: "receipt") }
    var colorArgb by remember { mutableStateOf(initial?.colorArgb ?: FinanceCategoryColors.first()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text("Название") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Иконка",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FinanceCategoryIcons.chunked(7).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { key ->
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(
                                            if (key == iconKey) {
                                                Color(colorArgb.toInt()).copy(alpha = 0.22f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { iconKey = key },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = financeIcon(key),
                                        contentDescription = key,
                                        tint = if (key == iconKey) {
                                            Color(colorArgb.toInt())
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    text = "Цвет",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FinanceCategoryColors.chunked(7).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { color ->
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(Color(color.toInt()), RoundedCornerShape(10.dp))
                                        .clickable { colorArgb = color }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isBlank()) {
                    error = "Введите название"
                } else {
                    onSave(name.trim(), iconKey, colorArgb)
                }
            }) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun FinanceDeleteCategoryDialog(
    category: FinanceExpenseCategoryEntity,
    categories: List<FinanceExpenseCategoryEntity>,
    onDismiss: () -> Unit,
    onDelete: (Long?) -> Unit
) {
    var moveTo by remember { mutableStateOf<Long?>(null) }
    var showChoices by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Удалить категорию?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Финансовые операции останутся на месте. Их можно оставить без категории " +
                        "или перенести в другую."
                )
                OutlinedButton(
                    onClick = { showChoices = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Перенести в: " + (categories.firstOrNull { it.id == moveTo }?.name ?: "без категории")
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDelete(moveTo) }) { Text("Удалить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
    if (showChoices) {
        FinanceChoiceDialog(
            title = "Перенести операции",
            items = categories,
            selected = categories.firstOrNull { it.id == moveTo },
            label = { it.name },
            onDismiss = { showChoices = false },
            onPick = { moveTo = it.id },
            extra = {
                TextButton(onClick = {
                    moveTo = null
                    showChoices = false
                }) { Text("Оставить без категории") }
            }
        )
    }
}
