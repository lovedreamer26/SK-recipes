package com.sk.app.ui.leisure.watchlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.MediaDraft
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaType
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.skViewModel

/**
 * Импорт рекомендаций ChatGPT.
 *
 * Сначала пользователь вставляет ответ, затем видит предпросмотр: может
 * выбрать нужные произведения, поправить данные и исключить лишние.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MediaImportScreen(onBack: () -> Unit, onImported: () -> Unit) {
    val viewModel = skViewModel(key = "media_import") { MediaImportViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var editIndex by remember { mutableStateOf(-1) }

    LaunchedEffect(state.error) {
        state.error?.let {
            snackbar.showSnackbar(it)
            viewModel.clearError()
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            onImported()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Импорт рекомендаций") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "Вставьте технический ответ ChatGPT со списком произведений.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                OutlinedTextField(
                    value = state.text,
                    onValueChange = viewModel::setText,
                    label = { Text("Ответ ChatGPT") },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Вставить из буфера") },
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = 2.dp),
                        trailingIcon = {
                            IconButton(onClick = { viewModel.pasteFromClipboard(context) }) {
                                Icon(Icons.Filled.ContentPaste, contentDescription = "Вставить из буфера")
                            }
                        }
                    )
                }
            }
            item {
                Button(
                    onClick = { viewModel.parse() },
                    enabled = state.text.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Показать разобранное") }
            }

            if (state.parseErrors.isNotEmpty()) {
                item {
                    Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            state.parseErrors.forEach { message ->
                                Text(
                                    text = message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }

            if (state.isParsed) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Найдено: ${state.items.size}",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.selectAll(true) }) { Text("Выбрать все") }
                        TextButton(onClick = { viewModel.selectAll(false) }) { Text("Снять выбор") }
                    }
                }
                item {
                    Text("Статус для импортируемых", style = MaterialTheme.typography.labelLarge)
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(MediaStatus.entries.toList()) { status ->
                            FilterChip(
                                selected = state.status == status,
                                onClick = { viewModel.setStatus(status) },
                                label = { Text(status.title) }
                            )
                        }
                    }
                }
                items(state.items.size) { index ->
                    val item = state.items[index]
                    SectionCard {
                        Row(verticalAlignment = Alignment.Top) {
                            Checkbox(
                                checked = item.included,
                                onCheckedChange = { viewModel.toggleIncluded(index) }
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = item.draft.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val details = listOfNotNull(
                                    item.draft.year?.toString(),
                                    item.draft.type.title.lowercase()
                                ).joinToString(" · ")
                                if (details.isNotEmpty()) {
                                    Text(
                                        text = details,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (item.draft.originalTitle != null) {
                                    Text(
                                        text = item.draft.originalTitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (item.draft.genres.isNotEmpty()) {
                                    Text(
                                        text = item.draft.genres.joinToString(", "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (item.draft.description.isNotBlank()) {
                                    Text(
                                        text = item.draft.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (item.draft.reason.isNotBlank()) {
                                    Text(
                                        text = "Почему: ${item.draft.reason}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (item.duplicate != null) {
                                    Text(
                                        text = "${item.duplicate.reason.title}: «${item.duplicate.existing.title}»",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        DuplicateResolution.entries.forEach { resolution ->
                                            FilterChip(
                                                selected = item.resolution == resolution,
                                                onClick = { viewModel.setResolution(index, resolution) },
                                                label = { Text(resolution.title) }
                                            )
                                        }
                                    }
                                }
                            }
                            IconButton(onClick = { editIndex = index }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Изменить данные")
                            }
                        }
                    }
                }
                item {
                    Button(
                        onClick = { viewModel.import { onImported() } },
                        enabled = state.items.any { it.included } && !state.isWorking,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Импортировать выбранные")
                    }
                }
            }
        }
    }

    if (editIndex >= 0 && editIndex < state.items.size) {
        DraftEditDialog(
            draft = state.items[editIndex].draft,
            onDismiss = { editIndex = -1 },
            onSave = {
                viewModel.editDraft(editIndex, it)
                editIndex = -1
            }
        )
    }
}

/** Правка данных произведения перед импортом. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DraftEditDialog(
    draft: MediaDraft,
    onDismiss: () -> Unit,
    onSave: (MediaDraft) -> Unit
) {
    var title by remember { mutableStateOf(draft.title) }
    var originalTitle by remember { mutableStateOf(draft.originalTitle.orEmpty()) }
    var year by remember { mutableStateOf(draft.year?.toString().orEmpty()) }
    var genres by remember { mutableStateOf(draft.genres.joinToString(", ")) }
    var description by remember { mutableStateOf(draft.description) }
    var type by remember { mutableStateOf(draft.type) }
    var typeMenuOpen by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Изменить данные") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = originalTitle,
                    onValueChange = { originalTitle = it },
                    label = { Text("Оригинальное название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ExposedDropdownMenuBox(
                    expanded = typeMenuOpen,
                    onExpandedChange = { typeMenuOpen = it }
                ) {
                    OutlinedTextField(
                        value = type.title,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Тип") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuOpen) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = typeMenuOpen,
                        onDismissRequest = { typeMenuOpen = false }
                    ) {
                        MediaType.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.title) },
                                onClick = {
                                    type = option
                                    typeMenuOpen = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = year,
                    onValueChange = { year = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("Год выпуска") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = genres,
                    onValueChange = { genres = it },
                    label = { Text("Жанры — через запятую") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Описание") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    draft.copy(
                        title = title.trim(),
                        originalTitle = originalTitle.trim().takeIf { it.isNotEmpty() },
                        type = type,
                        year = year.toIntOrNull(),
                        genres = genres.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                        description = description.trim()
                    )
                )
            }) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
