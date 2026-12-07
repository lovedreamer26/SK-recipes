package com.sk.app.ui.purchases

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.PurchaseJson
import com.sk.app.ui.common.skViewModel

/**
 * Помощник ChatGPT.
 *
 * API не подключается: приложение готовит текст запроса, пользователь
 * копирует его в чат и возвращает ответ. Работает в два этапа: сначала
 * человеческий ответ с разбором вариантов, затем — по запросу — структурированный
 * JSON по схеме `sk-purchase` для импорта.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseChatGptScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: PurchaseChatGptViewModel = skViewModel {
        PurchaseChatGptViewModel(it.purchases, it.importEngine, it.imageDownloader)
    }
    val scenario by viewModel.scenario.collectAsStateWithLifecycle()
    val requirements by viewModel.requirements.collectAsStateWithLifecycle()
    val prompt by viewModel.prompt.collectAsStateWithLifecycle()
    val drafts by viewModel.drafts.collectAsStateWithLifecycle()
    val errors by viewModel.errors.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()

    val clipboard = LocalClipboardManager.current
    var showResponseDialog by remember { mutableStateOf(false) }
    var responseText by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<Int>()) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Помощник ChatGPT") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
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
                Text(
                    text = "Выберите задачу. Приложение подготовит текст запроса — скопируйте " +
                        "его в ChatGPT и вернитесь сюда с ответом.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item {
                SectionTitle("Сценарий")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PurchasePromptHolder.SCENARIOS) { value ->
                        FilterChip(
                            selected = value == scenario,
                            onClick = { viewModel.setScenario(value) },
                            label = { Text(value.title) }
                        )
                    }
                }
                Text(
                    text = scenario.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                SectionTitle("Требования")
            }
            item {
                OutlinedTextField(
                    value = requirements.what,
                    onValueChange = { viewModel.setRequirements(requirements.copy(what = it)) },
                    label = { Text("Что необходимо купить") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedTextField(
                    value = requirements.maxBudget,
                    onValueChange = { viewModel.setRequirements(requirements.copy(maxBudget = it)) },
                    label = { Text("Максимальный бюджет") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedTextField(
                    value = requirements.requiredSpecs,
                    onValueChange = { viewModel.setRequirements(requirements.copy(requiredSpecs = it)) },
                    label = { Text("Обязательные характеристики") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedTextField(
                    value = requirements.preferredBrands,
                    onValueChange = { viewModel.setRequirements(requirements.copy(preferredBrands = it)) },
                    label = { Text("Предпочтительные бренды") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedTextField(
                    value = requirements.unwantedBrands,
                    onValueChange = { viewModel.setRequirements(requirements.copy(unwantedBrands = it)) },
                    label = { Text("Нежелательные бренды") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedTextField(
                    value = requirements.notes,
                    onValueChange = { viewModel.setRequirements(requirements.copy(notes = it)) },
                    label = { Text("Дополнительные пожелания") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Button(
                    onClick = { viewModel.buildPrompt() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Создать запрос") }
            }

            if (prompt.isNotBlank()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ) {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { clipboard.setText(AnnotatedString(prompt)) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Скопировать") }
                        OutlinedButton(
                            onClick = {
                                showResponseDialog = true
                                responseText = ""
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Вставить ответ") }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { viewModel.buildStructuredPrompt() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Запросить JSON для импорта") }
                }
                item {
                    Text(
                        text = "Второй этап: скопируйте JSON-запрос и вставьте ответ — приложение " +
                            "покажет предпросмотр перед добавлением товаров.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (errors.isNotEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            errors.forEach { message ->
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

            if (drafts.isNotEmpty()) {
                item {
                    SectionTitle("Предпросмотр импорта (${drafts.size})")
                }
                items(drafts.size) { index ->
                    val draft = drafts[index]
                    DraftCard(
                        draft = draft,
                        checked = index in selected,
                        onChecked = {
                            selected = if (index in selected) selected - index else selected + index
                        }
                    )
                }
                item {
                    Button(
                        onClick = {
                            val chosen = drafts.filterIndexed { index, _ -> index in selected }
                                .ifEmpty { drafts }
                            viewModel.importSelected(chosen, null)
                            selected = emptySet()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Добавить выбранные в раздел") }
                }
            }

            if (notice != null) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    ) {
                        Text(
                            text = notice.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (items.isNotEmpty()) {
                item {
                    Text(
                        text = "В запрос попадут ${items.size} сохранённых карточек: их названия, " +
                            "цены, ссылки и характеристики.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showResponseDialog) {
        AlertDialog(
            onDismissRequest = { showResponseDialog = false },
            title = { Text("Ответ ChatGPT") },
            text = {
                OutlinedTextField(
                    value = responseText,
                    onValueChange = { responseText = it },
                    label = { Text("Вставьте ответ сюда") },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.parseResponse(responseText)
                        showResponseDialog = false
                    }
                ) { Text("Разобрать") }
            },
            dismissButton = { TextButton(onClick = { showResponseDialog = false }) { Text("Отмена") } }
        )
    }
}

/** Карточка предпросмотра: рекомендация ChatGPT до добавления в раздел. */
@Composable
private fun DraftCard(
    draft: PurchaseJson.Draft,
    checked: Boolean,
    onChecked: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Checkbox(checked = checked, onCheckedChange = { onChecked() })
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = draft.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val price = draft.price?.formatMoney(draft.currency) ?: "цена неизвестна"
                Text(
                    text = buildString {
                        append(price)
                        if (draft.shop.isNotBlank()) append(" · ${draft.shop}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (draft.url.isNotBlank()) {
                    Text(
                        text = draft.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (draft.pros.isNotEmpty()) {
                    Text(
                        text = "Плюсы: " + draft.pros.joinToString("; "),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (draft.cons.isNotEmpty()) {
                    Text(
                        text = "Минусы: " + draft.cons.joinToString("; "),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (draft.reason.isNotBlank()) {
                    Text(
                        text = "Причина: " + draft.reason,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}
