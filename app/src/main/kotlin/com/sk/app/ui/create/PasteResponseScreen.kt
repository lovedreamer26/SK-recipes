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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste

import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.ChatGpt
import com.sk.app.domain.ImportResult
import com.sk.app.domain.RecipeDraft
import com.sk.app.domain.isOwnPrompt
import com.sk.app.ui.common.appContainer
import kotlinx.coroutines.launch

/**
 * Экран «Вставить ответ ChatGPT».
 *
 * Пользователь вставляет технический ответ, полученный в ChatGPT, и импортирует
 * его в приложение. Вставленный ответ не очищается при ошибке, состояние
 * сохраняется при возврате из ChatGPT и сворачивании приложения.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasteResponseScreen(
    onBack: () -> Unit,
    onImported: (draft: RecipeDraft, repaired: Boolean, repairs: List<String>) -> Unit
) {
    val session = appContainer().chatGptSession
    val state by session.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var detailsExpanded by rememberSaveable { mutableStateOf(false) }
    // Значение поля живёт здесь, а состояние сеанса — источник правды:
    // ответ переживает навигацию, а поле синхронизируется с ним.
    // rememberSaveable здесь неприменим: TextFieldValue не умеет сохраняться
    // в Bundle, а ответ и так сохраняется в DataStore сеанса.
    var fieldValue by remember { mutableStateOf(TextFieldValue(state.response)) }
    LaunchedEffect(state.response) {
        if (fieldValue.text != state.response) {
            fieldValue = TextFieldValue(state.response)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Вставить ответ ChatGPT") },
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
                // Открытая клавиатура не должна закрывать нижние кнопки.
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Вставьте скопированный запрос в ChatGPT. Выберите блюдо, " +
                    "обсудите рецепт и утвердите его. Скопируйте полученный код рецепта " +
                    "и вставьте его сюда",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FilledTonalButton(
                onClick = { openChatGpt(context) },
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.height(0.dp))
                Text(
                    text = "Открыть ChatGPT",
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            OutlinedTextField(
                value = fieldValue,
                onValueChange = { newValue ->
                    // Промт, который приложение скопировало, ответом не является:
                    // система могла вставить буфер в пустое поле — не даём этому
                    // произойти и не путаем пользователя.
                    if (isOwnPrompt(newValue.text, state.copiedPrompt)) {
                        return@OutlinedTextField
                    }
                    fieldValue = newValue
                    session.setResponse(newValue.text)
                },
                label = { Text("Ответ ChatGPT") },
                minLines = 6,
                // Без ограничения поле растёт на всю длину ответа и выдавливает
                // кнопки «Вставить из буфера» и «Импортировать рецепт» за экран.
                maxLines = 12,
                modifier = Modifier.fillMaxWidth()
            )

            FilledTonalButton(
                onClick = {
                    val text = readClipboard(context)
                    if (text.isNullOrBlank()) {
                        scope.launch { snackbar.showSnackbar("В буфере обмена нет текста") }
                    } else if (isOwnPrompt(text, state.copiedPrompt)) {
                        // В буфере лежит наш же промт, а не ответ ChatGPT.
                        scope.launch {
                            snackbar.showSnackbar(
                                "В буфере обмена находится промт, а не ответ. " +
                                    "Скопируйте ответ ChatGPT и вставьте его ещё раз"
                            )
                        }
                    } else {
                        session.setResponse(text)
                        scope.launch { snackbar.showSnackbar("Ответ вставлен из буфера") }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Icon(
                    Icons.Filled.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Вставить из буфера",
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Button(
                onClick = {
                    val text = state.response
                    if (text.isBlank()) {
                        scope.launch { snackbar.showSnackbar("Вставьте ответ ChatGPT") }
                        return@Button
                    }
                    when (val result = ChatGpt.parse(text)) {
                        is ImportResult.Success -> onImported(result.draft, result.repaired, result.repairs)

                        is ImportResult.Failure -> {
                            // Поле ответа при ошибке не очищаем.
                            session.setError(result.error)
                            detailsExpanded = false
                        }
                    }
                },
                enabled = state.response.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "Импортировать рецепт",
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge
                )
            }

            state.error?.let { error ->
                HorizontalDivider()
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = error.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "Ответ можно отредактировать в поле выше или вставить заново " +
                                "из буфера.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        TextButton(
                            onClick = { detailsExpanded = !detailsExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (detailsExpanded) {
                                    "Скрыть подробности ошибки"
                                } else {
                                    "Подробности ошибки"
                                },
                                maxLines = 1,
                                softWrap = false,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (detailsExpanded) {
                            Text(
                                text = error.details,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            TextButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(error.details))
                                    scope.launch { snackbar.showSnackbar("Подробности ошибки скопированы") }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    Icons.Filled.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Скопировать подробности",
                                    maxLines = 1,
                                    softWrap = false,
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.padding(start = 8.dp),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                        Button(
                            onClick = {
                                val request = ChatGpt.buildRepairRequest(state.response, error.details)
                                clipboard.setText(AnnotatedString(request))
                                scope.launch {
                                    snackbar.showSnackbar("Запрос на исправление скопирован")
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "Скопировать запрос на исправление",
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
