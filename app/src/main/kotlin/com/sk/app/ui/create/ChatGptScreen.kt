package com.sk.app.ui.create

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.RecipeDraft
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.skViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatGptScreen(
    onBack: () -> Unit,
    onImported: (RecipeDraft) -> Unit
) {
    val viewModel = skViewModel { ChatGptViewModel(it) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Рецепт из ChatGPT") },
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
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(title = "Что приготовить") {
                OutlinedTextField(
                    value = state.dish,
                    onValueChange = {
                        viewModel.setDish(it)
                        viewModel.regeneratePrompt()
                    },
                    label = { Text("Желаемое блюдо или имеющиеся продукты") },
                    minLines = 2,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.servings,
                    onValueChange = {
                        viewModel.setServings(it)
                        viewModel.regeneratePrompt()
                    },
                    label = { Text("Количество порций") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("easy" to "Легко", "medium" to "Средне", "hard" to "Сложно").forEach { (value, title) ->
                        androidx.compose.material3.FilterChip(
                            selected = state.difficulty == value,
                            onClick = {
                                viewModel.setDifficulty(if (state.difficulty == value) "" else value)
                                viewModel.regeneratePrompt()
                            },
                            label = { Text(title) }
                        )
                    }
                }
                OutlinedTextField(
                    value = state.maxMinutes,
                    onValueChange = {
                        viewModel.setMaxMinutes(it)
                        viewModel.regeneratePrompt()
                    },
                    label = { Text("Максимальное время, мин") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.availableProducts,
                    onValueChange = {
                        viewModel.setAvailableProducts(it)
                        viewModel.regeneratePrompt()
                    },
                    label = { Text("Имеющиеся продукты") },
                    minLines = 2,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.excludedProducts,
                    onValueChange = {
                        viewModel.setExcludedProducts(it)
                        viewModel.regeneratePrompt()
                    },
                    label = { Text("Исключаемые продукты") },
                    minLines = 2,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.budget,
                    onValueChange = {
                        viewModel.setBudget(it)
                        viewModel.regeneratePrompt()
                    },
                    label = { Text("Желаемый бюджет") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.cuisine,
                    onValueChange = {
                        viewModel.setCuisine(it)
                        viewModel.regeneratePrompt()
                    },
                    label = { Text("Предпочтительная кухня") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.wishes,
                    onValueChange = {
                        viewModel.setWishes(it)
                        viewModel.regeneratePrompt()
                    },
                    label = { Text("Дополнительные пожелания") },
                    minLines = 2,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            SectionCard(title = "Промт для ChatGPT") {
                OutlinedTextField(
                    value = state.prompt,
                    onValueChange = viewModel::setPrompt,
                    minLines = 6,
                    // Без ограничения поле растёт на всю длину промта и выдавливает
                    // кнопки «Скопировать» и «Открыть ChatGPT» за пределы экрана.
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(state.prompt))
                            scope.launch { snackbar.showSnackbar("Промт скопирован") }
                        },
                        modifier = Modifier.weight(0.9f),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        // Подпись в одну строку: в узкой кнопке она переносилась.
                        Text(
                            text = "Скопировать",
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    FilledTonalButton(
                        onClick = { openChatGpt(context) },
                        // Шире второй кнопки: подпись «Открыть ChatGPT» длиннее и не помещалась.
                        modifier = Modifier.weight(1.1f),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Открыть ChatGPT",
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
                TextButton(onClick = { viewModel.regeneratePrompt() }) { Text("Пересобрать промт") }
            }

            SectionCard(title = "Ответ ChatGPT") {
                OutlinedTextField(
                    value = state.response,
                    onValueChange = viewModel::setResponse,
                    label = { Text("Вставьте полученный JSON") },
                    minLines = 6,
                    // Тот же случай: длинный JSON растягивал поле и уводил кнопки.
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            val text = readClipboard(context)
                            if (text.isNullOrBlank()) {
                                scope.launch { snackbar.showSnackbar("В буфере обмена нет текста") }
                            } else {
                                viewModel.setResponse(text)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Из буфера",
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Button(
                        onClick = { viewModel.parseResponse(onImported) },
                        modifier = Modifier.weight(1f),
                        enabled = state.response.isNotBlank() && !state.isParsing,
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Text(
                            text = if (state.isParsing) "Разбор…" else "Импортировать",
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
                Text(
                    "Рецепт сохранится только после проверки и подтверждения на экране предпросмотра.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    state.error?.let { message ->
        AlertDialog(
            onDismissRequest = { viewModel.clearError() },
            title = { Text("Не удалось разобрать ответ") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { viewModel.clearError() }) { Text("Понятно") } }
        )
    }
}

/** Открытие официального приложения или сайта ChatGPT. */
private fun openChatGpt(context: Context) {
    val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse("chatgpt://")).apply {
        setPackage("com.openai.chat")
    }
    try {
        context.startActivity(appIntent)
        return
    } catch (_: ActivityNotFoundException) {
        // Приложение не установлено — открываем официальный сайт.
    }
    val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://chat.openai.com/"))
    try {
        context.startActivity(webIntent)
    } catch (_: ActivityNotFoundException) {
        // Браузера нет — сообщаем пользователю.
        android.widget.Toast.makeText(
            context,
            "Не найдено приложение или браузер для открытия ChatGPT",
            android.widget.Toast.LENGTH_LONG
        ).show()
    }
}

private fun readClipboard(context: Context): String? {
    val manager = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

/** Подготовка черновика к передаче между экранами. */
fun encodeDraft(draft: RecipeDraft): String =
    Json { encodeDefaults = true }.encodeToString(RecipeDraft.serializer(), draft)
