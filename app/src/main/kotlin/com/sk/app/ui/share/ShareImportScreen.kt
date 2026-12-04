package com.sk.app.ui.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.data.share.ShareKind
import com.sk.app.data.share.ShareMessage
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.skViewModel
import kotlinx.coroutines.launch

/**
 * Получение содержимого от другого пользователя.
 *
 * Пользователь копирует сообщение из мессенджера и вставляет его сюда.
 * Приложение показывает, что именно пришло, и только после этого создаёт
 * список, рецепт или обновляет цены.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareImportScreen(
    onBack: () -> Unit,
    onShoppingImported: (Long) -> Unit,
    onRecipeImported: (Long) -> Unit,
    onPricesImported: () -> Unit
) {
    val viewModel = skViewModel { ShareImportViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Сообщение, пришедшее из мессенджера, подхватывается сразу.
    LaunchedEffect(Unit) {
        val incoming = viewModel.takeIncomingText()
        if (!incoming.isNullOrBlank()) {
            viewModel.setText(incoming)
            viewModel.parse()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Получить из сообщения") },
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
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionCard(title = "Что это") {
                Text(
                    "Скопируйте сообщение, которое прислал другой пользователь, " +
                        "и вставьте его в поле ниже. Приложение разберёт сообщение " +
                        "и покажет, что именно вы получите.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = state.text,
                onValueChange = viewModel::setText,
                label = { Text("Сообщение с данными") },
                placeholder = { Text("Вставьте сюда текст из мессенджера") },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.pasteFromClipboard(context) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Из буфера")
                }
                OutlinedButton(
                    onClick = { viewModel.setText("") },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Очистить")
                }
            }

            Button(
                onClick = { viewModel.parse() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Показать содержимое")
            }

            state.error?.let { message ->
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            state.packet?.let { packet ->
                SectionCard(title = "В сообщении") {
                    Text(
                        ShareMessage.summary(packet),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        explain(packet.kindValue),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(10.dp))
                    Text(
                        ShareMessage.preview(packet),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = {
                        viewModel.import { result ->
                            scope.launch {
                                when (ShareKind.from(result.kind)) {
                                    ShareKind.SHOPPING -> {
                                        val listId = result.shoppingListId
                                        if (listId != null) {
                                            snackbar.showSnackbar(
                                                "Список покупок добавлен: позиций — ${result.itemsAdded}"
                                            )
                                            onShoppingImported(listId)
                                        }
                                    }
                                    ShareKind.RECIPE -> {
                                        val recipeId = result.recipeIds.firstOrNull()
                                        if (recipeId != null) {
                                            snackbar.showSnackbar("Рецепт добавлен")
                                            onRecipeImported(recipeId)
                                        }
                                    }
                                    ShareKind.PRICES -> {
                                        snackbar.showSnackbar(
                                            "Цены обновлены: ${result.productsUpdated}, " +
                                                "новых продуктов: ${result.productsCreated}"
                                        )
                                        onPricesImported()
                                    }
                                    null -> Unit
                                }
                            }
                        }
                    },
                    enabled = !state.isImporting,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Send, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (state.isImporting) "Добавляю…" else "Добавить себе")
                }
            }
        }
    }
}

/** Что произойдёт после импорта — объяснение простыми словами. */
private fun explain(kind: ShareKind?): String = when (kind) {
    ShareKind.SHOPPING ->
        "Появится новый список покупок с теми же позициями, отметками «куплено» и ценами."
    ShareKind.RECIPE ->
        "Рецепт сохранится в «Мои блюда»: состав, шаги и таймеры. Продукты, которых " +
            "нет в базе, будут созданы без цены."
    ShareKind.PRICES ->
        "Цены обновятся у уже известных продуктов, а неизвестные продукты будут созданы " +
            "с этой ценой. Ваши собственные цены не пропадут, но новые их заменят."
    null -> "Содержимое определить не удалось."
}
