package com.sk.app.ui.leisure.watchlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.domain.MediaDraft
import com.sk.app.domain.MediaDuplicate
import com.sk.app.domain.MediaMatcher
import com.sk.app.domain.MediaStatus
import com.sk.app.domain.MediaTitle
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.skViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ быстрое добавление

/** Быстрое добавление по одному названию. */
data class QuickAddUiState(
    val title: String = "",
    val status: MediaStatus = MediaStatus.PLANNED,
    val isWorking: Boolean = false,
    val error: String? = null,
    val savedId: Long? = null
)

class QuickAddViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(QuickAddUiState())
    val state: StateFlow<QuickAddUiState> = _state.asStateFlow()

    fun setTitle(value: String) {
        _state.value = _state.value.copy(title = value, error = null)
    }

    fun setStatus(value: MediaStatus) {
        _state.value = _state.value.copy(status = value)
    }

    fun save(onSaved: (Long) -> Unit) {
        val current = _state.value
        val title = current.title.trim()
        if (title.isEmpty()) {
            _state.value = current.copy(error = "Введите название")
            return
        }
        _state.value = current.copy(isWorking = true, error = null)
        viewModelScope.launch {
            runCatching {
                container.media.save(
                    com.sk.app.data.repo.MediaTitleInput(title = title, status = current.status),
                    promptOnWatch = true
                )
            }.onSuccess { id ->
                _state.value = _state.value.copy(isWorking = false, savedId = id)
                onSaved(id)
            }.onFailure { error ->
                _state.value = _state.value.copy(
                    isWorking = false,
                    error = error.message ?: "Не удалось сохранить"
                )
            }
        }
    }
}

/** Экран быстрого добавления: только название. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddScreen(onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val viewModel = skViewModel(key = "media_quick_add") { QuickAddViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.error) {
        state.error?.let {
            snackbar.showSnackbar(it)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Быстрое добавление") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = state.title,
                onValueChange = viewModel::setTitle,
                label = { Text("Название произведения") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text("Статус", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MediaStatus.entries.toList()) { status ->
                    FilterChip(
                        selected = state.status == status,
                        onClick = { viewModel.setStatus(status) },
                        label = { Text(status.title) }
                    )
                }
            }
            Button(
                onClick = { viewModel.save(onSaved) },
                enabled = state.title.isNotBlank() && !state.isWorking,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Добавить") }
        }
    }
}

// ---------------------------------------------------------------- массовое добавление

/** Строка предварительного списка. */
data class BulkEntry(
    val title: String,
    val duplicate: MediaDuplicate? = null,
    val included: Boolean = true
)

/** Состояние массового добавления. */
data class BulkAddUiState(
    val text: String = "",
    val entries: List<BulkEntry> = emptyList(),
    val status: MediaStatus = MediaStatus.PLANNED,
    val isWorking: Boolean = false,
    val error: String? = null,
    val savedCount: Int = 0
)

class BulkAddViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(BulkAddUiState())
    val state: StateFlow<BulkAddUiState> = _state.asStateFlow()

    private var existing: List<MediaTitle> = emptyList()

    init {
        viewModelScope.launch {
            existing = container.media.allTitles()
        }
    }

    /** Разбор списка названий: одна строка — одно произведение. */
    fun setText(value: String) {
        _state.value = _state.value.copy(text = value, error = null)
        val parsed = value
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        _state.value = _state.value.copy(
            entries = parsed.map { title ->
                val duplicate = MediaMatcher.findDuplicate(
                    existing,
                    MediaDraft(title = title)
                )
                BulkEntry(title = title, duplicate = duplicate, included = duplicate == null)
            }
        )
    }

    fun setStatus(value: MediaStatus) {
        _state.value = _state.value.copy(status = value)
    }

    fun toggleEntry(title: String) {
        _state.value = _state.value.copy(
            entries = _state.value.entries.map { entry ->
                if (entry.title == title) entry.copy(included = !entry.included) else entry
            }
        )
    }

    fun save(onSaved: (Int) -> Unit) {
        val current = _state.value
        val selected = current.entries.filter { it.included }
        if (selected.isEmpty()) {
            _state.value = current.copy(error = "Выберите хотя бы одно произведение")
            return
        }
        _state.value = current.copy(isWorking = true, error = null)
        viewModelScope.launch {
            val outcome = container.media.importDrafts(
                selected.map { MediaDraft(title = it.title) },
                status = current.status
            )
            _state.value = _state.value.copy(
                isWorking = false,
                savedCount = outcome.created,
                error = outcome.errors.firstOrNull()
            )
            onSaved(outcome.created)
        }
    }
}

/** Экран массового добавления: список названий из текста. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BulkAddScreen(onBack: () -> Unit, onSaved: (Int) -> Unit) {
    val viewModel = skViewModel(key = "media_bulk_add") { BulkAddViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.error) {
        state.error?.let { snackbar.showSnackbar(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Массовое добавление") },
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
                    text = "Вставьте названия — по одному в строке.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                OutlinedTextField(
                    value = state.text,
                    onValueChange = viewModel::setText,
                    label = { Text("Список названий") },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Text("Статус для всех", style = MaterialTheme.typography.labelLarge)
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

            if (state.entries.isNotEmpty()) {
                item {
                    SectionCard(title = "Будет добавлено: ${state.entries.count { it.included }}") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            state.entries.forEach { entry ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Checkbox(
                                        checked = entry.included,
                                        onCheckedChange = { viewModel.toggleEntry(entry.title) }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.title, style = MaterialTheme.typography.bodyMedium)
                                        if (entry.duplicate != null) {
                                            Text(
                                                text = "${entry.duplicate.reason.title}: «${entry.duplicate.existing.title}»",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    if (entry.duplicate != null) {
                                        Icon(
                                            imageVector = Icons.Filled.Warning,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = { viewModel.save(onSaved) },
                    enabled = state.entries.any { it.included } && !state.isWorking,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Добавить выбранные") }
            }
        }
    }
}
