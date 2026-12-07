package com.sk.app.ui.leisure.watchlist

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaType
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.skViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Редактор карточки произведения.
 *
 * Обязательно только название: остальные поля заполняются по желанию.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaEditorScreen(
    titleId: Long?,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit
) {
    val viewModel = skViewModel(key = "media_editor_${titleId ?: -1}") {
        MediaEditorViewModel(it, titleId)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var typeMenuOpen by remember { mutableStateOf(false) }
    var showUrlDialog by remember { mutableStateOf(false) }
    var urlText by remember { mutableStateOf("") }
    var showAddedDate by remember { mutableStateOf(false) }
    var showStartedDate by remember { mutableStateOf(false) }
    var showFinishedDate by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.pickPoster(uri)
    }

    LaunchedEffect(state.error) {
        state.error?.let {
            snackbar.showSnackbar(it)
            viewModel.clearError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.id == null) "Новое произведение" else "Произведение") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    TextButton(
                        onClick = { viewModel.save(onSaved) },
                        enabled = state.title.isNotBlank() && !state.isWorking
                    ) { Text("Сохранить") }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(title = "Постер") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MediaPoster(
                        path = state.posterPath,
                        title = state.title.ifBlank { "Постер" },
                        modifier = Modifier.size(width = 84.dp, height = 126.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !state.isWorking
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("  Из галереи")
                        }
                        OutlinedButton(
                            onClick = { showUrlDialog = true },
                            enabled = !state.isWorking
                        ) {
                            Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("  По ссылке")
                        }
                        if (state.posterPath != null) {
                            TextButton(onClick = { viewModel.removePoster() }) { Text("Убрать постер") }
                        }
                    }
                }
            }

            SectionCard(title = "Основное") {
                OutlinedTextField(
                    value = state.title,
                    onValueChange = viewModel::setTitle,
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.originalTitle,
                    onValueChange = viewModel::setOriginalTitle,
                    label = { Text("Оригинальное название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ExposedDropdownMenuBox(
                    expanded = typeMenuOpen,
                    onExpandedChange = { typeMenuOpen = it }
                ) {
                    OutlinedTextField(
                        value = state.type.title,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Тип произведения") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuOpen) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = typeMenuOpen,
                        onDismissRequest = { typeMenuOpen = false }
                    ) {
                        MediaType.entries.forEach { type ->
                            DropdownMenuItem(
                                text = { Text(type.title) },
                                onClick = {
                                    viewModel.setType(type)
                                    typeMenuOpen = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = state.year,
                    onValueChange = viewModel::setYear,
                    label = { Text("Год выпуска") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.genres,
                    onValueChange = viewModel::setGenres,
                    label = { Text("Жанры — через запятую") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.description,
                    onValueChange = viewModel::setDescription,
                    label = { Text("Краткое описание") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.reason.isNotBlank()) {
                    OutlinedTextField(
                        value = state.reason,
                        onValueChange = {},
                        label = { Text("Почему рекомендуют") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            SectionCard(title = "Статус просмотра") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MediaStatus.entries.toList()) { status ->
                        FilterChip(
                            selected = state.status == status,
                            onClick = { viewModel.setStatus(status) },
                            label = { Text(status.title) }
                        )
                    }
                }
                Text(
                    text = "Дата добавления",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = formatDate(state.addedAt),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(text = "Дата начала просмотра", style = MaterialTheme.typography.labelLarge)
                OutlinedButton(onClick = { showStartedDate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(state.startedAt?.let { formatDate(it) } ?: "не задана")
                }
                Text(text = "Дата завершения", style = MaterialTheme.typography.labelLarge)
                OutlinedButton(onClick = { showFinishedDate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(state.finishedAt?.let { formatDate(it) } ?: "не задана")
                }
            }

            SectionCard(title = "Оценка и комментарий") {
                Text(text = "Личная оценка", style = MaterialTheme.typography.labelLarge)
                // Ряд прокручивается к выбранной оценке: иначе оценка 8–10
                // не видна при открытии карточки.
                val ratingListState = rememberLazyListState()
                LaunchedEffect(state.rating) {
                    val current = state.rating
                    if (current != null) {
                        ratingListState.animateScrollToItem((current - 1).coerceAtLeast(0))
                    }
                }
                LazyRow(
                    state = ratingListState,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items((1..10).toList()) { value ->
                        FilterChip(
                            selected = state.rating == value,
                            onClick = { viewModel.setRating(if (state.rating == value) null else value) },
                            label = { Text("$value") }
                        )
                    }
                }
                OutlinedTextField(
                    value = state.comment,
                    onValueChange = viewModel::setComment,
                    label = { Text("Личный комментарий") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Switch(
                        checked = state.isFavorite,
                        onCheckedChange = { viewModel.toggleFavorite() }
                    )
                    Text("  В избранное", style = MaterialTheme.typography.bodyMedium)
                }
            }

            SectionCard(title = "Прогресс просмотра") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.currentSeason,
                        onValueChange = viewModel::setCurrentSeason,
                        label = { Text("Сезон") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = state.currentEpisode,
                        onValueChange = viewModel::setCurrentEpisode,
                        label = { Text("Серия") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = state.totalEpisodes,
                        onValueChange = viewModel::setTotalEpisodes,
                        label = { Text("Всего") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Button(
                onClick = { viewModel.save(onSaved) },
                enabled = state.title.isNotBlank() && !state.isWorking,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Сохранить")
            }
        }
    }

    if (showUrlDialog) {
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            title = { Text("Постер по ссылке") },
            text = {
                OutlinedTextField(
                    value = urlText,
                    onValueChange = { urlText = it },
                    label = { Text("Ссылка на изображение") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUrlDialog = false
                        viewModel.posterFromUrl(urlText)
                        urlText = ""
                    }
                ) { Text("Загрузить") }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDialog = false }) { Text("Отмена") }
            }
        )
    }

    if (showAddedDate) {
        DateFieldDialog(
            initial = state.addedAt,
            onDismiss = { showAddedDate = false },
            onPick = { showAddedDate = false }
        )
    }
    if (showStartedDate) {
        DateFieldDialog(
            initial = state.startedAt,
            onDismiss = { showStartedDate = false },
            onPick = { viewModel.setStartedAt(it) }
        )
    }
    if (showFinishedDate) {
        DateFieldDialog(
            initial = state.finishedAt,
            onDismiss = { showFinishedDate = false },
            onPick = { viewModel.setFinishedAt(it) }
        )
    }
}

/** Диалог выбора даты. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateFieldDialog(
    initial: Long?,
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit
) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    pickerState.selectedDateMillis?.let(onPick)
                    onDismiss()
                }
            ) { Text("Ок") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    ) {
        DatePicker(state = pickerState)
    }
}

/** Дата в понятном виде: «7 декабря 2026». */
fun formatDate(time: Long?): String {
    if (time == null || time <= 0L) return "не задана"
    val format = SimpleDateFormat("d MMMM yyyy", Locale("ru"))
    return format.format(Date(time))
}
