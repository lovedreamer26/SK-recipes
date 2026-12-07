package com.sk.app.ui.receipts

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.Money
import com.sk.app.domain.Units
import com.sk.app.ui.common.skViewModel
import com.sk.app.ui.create.openChatGpt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Экран чека: фотография, состав покупки и распознавание через ChatGPT.
 *
 * Кнопка «Опознать чек через ChatGPT» копирует готовый промт в буфер и
 * открывает чат: пользователь вставляет промт и прикладывает фотографию чека.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptDetailScreen(
    receiptId: Long,
    onBack: () -> Unit,
    onPasteResponse: () -> Unit
) {
    val viewModel = skViewModel(key = "receipt_$receiptId") { ReceiptDetailViewModel(it, receiptId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val receipt = state.receipt

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(receipt?.store?.ifBlank { "Чек" } ?: "Чек") },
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            receipt?.photoPath?.let { ReceiptPhoto(path = it) }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = receipt?.store?.ifBlank { "Магазин не распознан" } ?: "Чек",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = receipt?.purchasedAt?.let { formatDate(it) } ?: "Дата не распознана",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (receipt?.total != null) {
                            "Итого: ${Money.format(receipt.total, receipt.currency)}"
                        } else {
                            "Итоговая сумма не распознана"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Button(
                onClick = {
                    scope.launch {
                        val prompt = viewModel.buildPrompt()
                        clipboard.setText(AnnotatedString(prompt))
                        // Промт копируется в буфер: пользователь вставляет его в чат
                        // и прикладывает фотографию чека.
                        snackbar.showSnackbar("Промт скопирован — вставьте его в чат и прикрепите фото чека")
                        delay(1200)
                        openChatGpt(context)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Опознать чек через ChatGPT",
                    maxLines = 2,
                    style = MaterialTheme.typography.labelLarge
                )
            }

            OutlinedButton(
                onClick = onPasteResponse,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Вставить результат из ChatGPT",
                    maxLines = 2,
                    style = MaterialTheme.typography.labelLarge
                )
            }

            if (state.items.isNotEmpty()) {
                HorizontalDivider()
                Text("Состав покупки", style = MaterialTheme.typography.titleMedium)
                state.items.forEach { item ->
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
                                text = item.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = Money.format(item.price, receipt?.currency ?: "RUB"),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = buildString {
                                append(
                                    "Упаковка: " +
                                        "${item.packQuantity.stripTrailingZeros().toPlainString()} " +
                                        Units.title(item.packUnit)
                                )
                                if (item.quantity.compareTo(java.math.BigDecimal.ONE) != 0) {
                                    append(" · количество: ${item.quantity.stripTrailingZeros().toPlainString()}")
                                }
                                if (item.isNewProduct) {
                                    append(" · создан новый продукт")
                                } else {
                                    append(" · обновлена цена продукта")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Фотография чека во весь экран ширины. */
@Composable
private fun ReceiptPhoto(path: String) {
    val bitmap = remember(path) {
        java.io.File(path).takeIf { it.exists() }?.let { file ->
            runCatching { android.graphics.BitmapFactory.decodeFile(file.path) }.getOrNull()
        }
    }
    if (bitmap == null) {
        Text(
            text = "Фотография чека не найдена",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    androidx.compose.foundation.Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = "Фотография чека",
        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
        modifier = Modifier
            .fillMaxWidth()
            .height(320.dp)
            .clip(RoundedCornerShape(16.dp))
    )
}
