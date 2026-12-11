package com.sk.app.ui.receipts

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.Money
import com.sk.app.ui.common.appContainer
import com.sk.app.ui.create.openChatGpt
import kotlinx.coroutines.launch

/**
 * Экран вставки распознанного чека.
 *
 * Пользователь возвращается из ChatGPT, вставляет полученный ответ, и
 * приложение показывает, что именно будет сделано: у каких продуктов
 * обновится цена и какие продукты будут созданы. Только после подтверждения
 * цены записываются в базу.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptPasteScreen(
    receiptId: Long,
    onBack: () -> Unit,
    onImported: () -> Unit
) {
    val container = appContainer()
    val factory = remember(container) {
        viewModelFactory { initializer { ReceiptImportViewModel(container, createSavedStateHandle()) } }
    }
    val viewModel: ReceiptImportViewModel = viewModel(key = "receipt_paste_$receiptId", factory = factory)
    val receiptPhoto by remember(receiptId) { viewModel.observePhoto(receiptId) }
        .collectAsStateWithLifecycle(initialValue = null)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val reviewing = state.plan != null
    val back = {
        if (!state.isWorking) {
            if (reviewing) viewModel.editResponse() else onBack()
        }
    }
    BackHandler(enabled = reviewing || state.isWorking, onBack = back)
    val scroll = remember(reviewing) { androidx.compose.foundation.ScrollState(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (reviewing) "Проверка чека" else "Обработка чека через ChatGPT") },
                navigationIcon = {
                    IconButton(onClick = back, enabled = !state.isWorking) {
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
                .verticalScroll(scroll)
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!reviewing) {
                val path = receiptPhoto?.photoPath
                if (path != null) ReceiptPhoto(path, Modifier.fillMaxWidth().height(160.dp))
                else Text("Фотография чека недоступна")

                Text("Шаг 1. Скопируйте промпт", style = MaterialTheme.typography.titleMedium)
                FilledTonalButton(onClick = {
                    scope.launch {
                        val prompt = viewModel.buildPrompt(receiptId)
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("Промпт для чека", prompt))
                        viewModel.markPromptCopied(prompt)
                        snackbar.showSnackbar("Промпт скопирован")
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Скопировать промпт") }

                Text("Шаг 2. Обработайте чек", style = MaterialTheme.typography.titleMedium)
                Text("Отправьте в ChatGPT скопированный промпт вместе с фотографией.")
                FilledTonalButton(onClick = { openChatGpt(context) },
                    modifier = Modifier.fillMaxWidth()) { Text("Открыть ChatGPT") }
                FilledTonalButton(onClick = {
                    if (path != null && !shareReceiptPhoto(context, path)) {
                        scope.launch { snackbar.showSnackbar("Не удалось поделиться фотографией") }
                    }
                }, enabled = path != null, modifier = Modifier.fillMaxWidth()) { Text("Поделиться фотографией") }

                Text("Шаг 3. Вставьте результат", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = state.text, onValueChange = viewModel::setText,
                    label = { Text("Ответ ChatGPT") }, enabled = !state.isWorking,
                    minLines = 4, maxLines = 10, modifier = Modifier.fillMaxWidth()
                )
                FilledTonalButton(onClick = { viewModel.pasteFromClipboard(context) },
                    enabled = !state.isWorking, modifier = Modifier.fillMaxWidth()) { Text("Вставить из буфера") }
                Button(onClick = viewModel::parse, enabled = state.text.isNotBlank() && !state.isWorking,
                    modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.isWorking) "Проверка…" else "Обработать результат")
                }
            }

            state.error?.let { error ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = error.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = error.details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            val plan = state.plan
            if (plan != null) {
                HorizontalDivider()

                state.receipt?.let { receipt ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = receipt.store.ifBlank { "Магазин не указан" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Позиций: ${plan.entries.size} · " +
                                    "Итого: ${Money.format(plan.total, receipt.currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Новых продуктов: ${plan.newCount} · " +
                                    "обновление цены: ${plan.existingCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                plan.rows().forEach { row ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = row.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = Money.format(row.price, state.receipt?.currency ?: "RUB"),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = if (row.isExisting) {
                                "Обновит цену у «${row.productName}»" +
                                    if (row.packChanged) ", упаковка станет ${row.newPackText}" else "" +
                                    if (row.aliasAdded) " и сохранит название из чека как синоним" else ""
                            } else {
                                "Создаст новый продукт «${row.productName}»"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                state.receipt?.skipped?.takeIf { it.isNotEmpty() }?.let { skipped ->
                    Text(
                        text = "Пропущено позиций: ${skipped.size}. " + skipped.joinToString("; "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }

                Button(
                    onClick = {
                        viewModel.import(receiptId) { result ->
                            scope.launch {
                                snackbar.showSnackbar(
                                    "Записано: новых продуктов ${result.productsCreated}, " +
                                        "обновлено цен ${result.pricesChanged}"
                                )
                                onImported()
                            }
                        }
                    },
                    enabled = !state.isWorking,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = if (state.isWorking) "Записываю…" else "Записать цены в продукты",
                        maxLines = 2,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
