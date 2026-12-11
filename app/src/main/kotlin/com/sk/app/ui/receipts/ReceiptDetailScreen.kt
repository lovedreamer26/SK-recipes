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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.Money
import com.sk.app.domain.Units
import com.sk.app.ui.common.skViewModel

/** Карточка чека с фотографией и сохранёнными покупками. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptDetailScreen(
    receiptId: Long,
    onBack: () -> Unit,
    onProcessReceipt: () -> Unit
) {
    val viewModel = skViewModel(key = "receipt_$receiptId") { ReceiptDetailViewModel(it, receiptId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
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
        }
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
                onClick = onProcessReceipt,
                enabled = receipt != null,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            ) { Text("Обработать чек через ChatGPT") }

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
