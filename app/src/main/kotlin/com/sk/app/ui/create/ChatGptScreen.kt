package com.sk.app.ui.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.ChatGpt
import com.sk.app.domain.PromptRequest
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.appContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Экран «Рецепт из ChatGPT» — форма запроса.
 *
 * Показывает только необходимые пользователю поля. Технический промт
 * формируется автоматически, копируется в буфер обмена и пользователю
 * не показывается.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatGptScreen(
    onBack: () -> Unit,
    onOpenResponse: () -> Unit
) {
    val session = appContainer().chatGptSession
    val state by session.state.collectAsStateWithLifecycle()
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
                // Клавиатура не должна закрывать кнопку внизу.
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(title = "Что приготовить") {
                OutlinedTextField(
                    value = state.dish,
                    onValueChange = session::setDish,
                    label = { Text("Что хотите приготовить?") },
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.availableProducts,
                    onValueChange = session::setAvailableProducts,
                    label = { Text("Имеющиеся продукты") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.excludedProducts,
                    onValueChange = session::setExcludedProducts,
                    label = { Text("Исключаемые продукты") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.budget,
                    onValueChange = session::setBudget,
                    label = { Text("Желаемый бюджет") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.wishes,
                    onValueChange = session::setWishes,
                    label = { Text("Дополнительные пожелания") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Обязательно укажите блюдо или имеющиеся продукты. " +
                        "Количество порций, сложность, время приготовления и кухню " +
                        "можно обсудить с ChatGPT.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                onClick = {
                    val request = PromptRequest(
                        dish = state.dish,
                        availableProducts = state.availableProducts,
                        excludedProducts = state.excludedProducts,
                        budget = state.budget,
                        wishes = state.wishes
                    )
                    val problem = ChatGpt.validateRequest(request)
                    if (problem != null) {
                        scope.launch { snackbar.showSnackbar(problem) }
                        return@Button
                    }
                    // Технический промт пользователю не показываем — сразу в буфер.
                    val prompt = ChatGpt.buildPrompt(request)
                    // Запоминаем промт: система может вставить буфер в пустое поле ответа.
                    session.markPromptCopied(prompt)
                    clipboard.setText(AnnotatedString(prompt))
                    scope.launch {
                        launch {
                            snackbar.showSnackbar("Промт скопирован", duration = SnackbarDuration.Short)
                        }
                        // Даём уведомлению показаться до перехода на следующий экран.
                        delay(1100)
                        onOpenResponse()
                    }
                },
                enabled = state.hasMinimalData,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "Создать и скопировать промт",
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
