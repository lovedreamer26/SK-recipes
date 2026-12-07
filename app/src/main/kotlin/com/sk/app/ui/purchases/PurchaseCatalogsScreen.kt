package com.sk.app.ui.purchases

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.PurchaseCatalog
import com.sk.app.ui.common.skViewModel

/**
 * Каталоги покупок: создание, переименование, иконка, цвет, порядок и удаление.
 *
 * При удалении каталога товары не пропадают: пользователь решает, оставить их
 * в «Нераспределённых» или удалить вместе с каталогом.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseCatalogsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: PurchaseCatalogsViewModel = skViewModel { PurchaseCatalogsViewModel(it.purchases) }
    val catalogs by viewModel.catalogs.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()

    var editing by remember { mutableStateOf<PurchaseCatalog?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<PurchaseCatalog?>(null) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Каталоги покупок") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Создать каталог")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(text = "Нераспределённые", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Системный каталог для товаров без своего каталога. " +
                                "Их всегда ${items.count { it.catalogId == null }}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            items(catalogs, key = { it.id }) { catalog ->
                val count = items.count { it.catalogId == catalog.id }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    catalogColor(catalog),
                                    RoundedCornerShape(12.dp)
                                )
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(text = catalog.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Товаров: $count",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { viewModel.move(catalog, -1) }) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Выше")
                        }
                        IconButton(onClick = { viewModel.move(catalog, 1) }) {
                            Icon(Icons.Filled.ArrowDownward, contentDescription = "Ниже")
                        }
                        IconButton(onClick = { editing = catalog }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Изменить")
                        }
                        IconButton(onClick = { deleting = catalog }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Удалить")
                        }
                    }
                }
            }
        }
    }

    if (creating) {
        CatalogEditorDialog(
            title = "Новый каталог",
            initial = null,
            onDismiss = { creating = false },
            onSave = { title, icon, color ->
                viewModel.create(title, icon, color)
                creating = false
            }
        )
    }

    editing?.let { catalog ->
        CatalogEditorDialog(
            title = "Изменить каталог",
            initial = catalog,
            onDismiss = { editing = null },
            onSave = { title, icon, color ->
                viewModel.update(catalog, title, icon, color)
                editing = null
            }
        )
    }

    deleting?.let { catalog ->
        val count = items.count { it.catalogId == catalog.id }
        var keepItems by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Удалить каталог «${catalog.title}»?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "В каталоге $count товаров. Сами товары не удаляются.")
                    androidx.compose.material3.Checkbox(
                        checked = keepItems,
                        onCheckedChange = { keepItems = it }
                    )
                    Text(
                        text = if (keepItems) {
                            "Перенести товары в «Нераспределённые»"
                        } else {
                            "Удалить товары вместе с каталогом"
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(catalog.id, keepItems)
                    deleting = null
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Отмена") } }
        )
    }
}

/** Цвета каталогов. */
private val catalogPalette = listOf(
    0xFFE07B39, 0xFF2E9E6B, 0xFF7A5AF8, 0xFFD64545, 0xFF3E7BD6, 0xFFB58B00
)

/** Цвет каталога по его сохранённому значению. */
@Composable
fun catalogColor(catalog: PurchaseCatalog): Color {
    val argb = catalog.colorArgb
    return if (argb != 0L) Color(argb.toInt()) else MaterialTheme.colorScheme.primary
}

/** Диалог создания и правки каталога. */
@Composable
private fun CatalogEditorDialog(
    title: String,
    initial: PurchaseCatalog?,
    onDismiss: () -> Unit,
    onSave: (String, String, Long) -> Unit
) {
    var name by remember { mutableStateOf(initial?.title.orEmpty()) }
    var color by remember { mutableStateOf(initial?.colorArgb ?: catalogPalette.first()) }
    var icon by remember { mutableStateOf(initial?.iconKey ?: "shopping_bag") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название") },
                    singleLine = true
                )
                Text(text = "Цвет", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    catalogPalette.forEach { value ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .background(Color(value.toInt()), RoundedCornerShape(10.dp))
                                .clickable { color = value }
                        )
                    }
                }
                Text(text = "Иконка", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("shopping_bag", "devices", "checkroom", "chair", "kitchen", "home").forEach { key ->
                        FilterPill(
                            text = key,
                            selected = icon == key,
                            onClick = { icon = key }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim().ifBlank { "Каталог" }, icon, color) },
                enabled = name.isNotBlank()
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

/** Небольшой переключатель-«таблетка». */
@Composable
private fun FilterPill(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
