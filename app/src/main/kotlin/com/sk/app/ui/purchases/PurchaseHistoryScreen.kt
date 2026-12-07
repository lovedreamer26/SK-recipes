package com.sk.app.ui.purchases

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.PurchaseHistoryRecord
import com.sk.app.domain.PurchasePriceRecord
import com.sk.app.ui.common.skViewModel
import java.math.BigDecimal

/**
 * История покупок и история цен.
 *
 * Суммы считаются по валютам отдельно: складывать рубли с долларами нельзя.
 * История цен показывается по одному товару: первая, последняя, минимальная и
 * максимальная цена, а также изменение между первой и последней.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseHistoryScreen(
    onBack: () -> Unit,
    onOpenItem: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: PurchaseHistoryViewModel = skViewModel { PurchaseHistoryViewModel(it.purchases) }
    val history by viewModel.history.collectAsStateWithLifecycle()
    val totals by viewModel.totals.collectAsStateWithLifecycle()
    val period by viewModel.period.collectAsStateWithLifecycle()
    val allPriceRecords by viewModel.allPriceRecords.collectAsStateWithLifecycle()

    var selectedItemId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadAllPriceHistory()
    }

    // Товары, у которых есть история цен, — в порядке последнего изменения.
    val itemsWithHistory = remember(allPriceRecords) {
        allPriceRecords.groupBy { it.itemId }
            .filterKeys { it > 0 }
            .mapValues { (_, records) -> records.maxByOrNull { it.recordedAt } }
            .entries
            .sortedByDescending { it.value?.recordedAt ?: 0L }
    }

    val selectedRecords: List<PurchasePriceRecord> = selectedItemId
        ?.let { id -> allPriceRecords.filter { it.itemId == id } }
        .orEmpty()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("История покупок и цен") },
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
                SectionTitle("Период")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PurchasePeriod.entries) { value ->
                        FilterChip(
                            selected = value == period,
                            onClick = { viewModel.setPeriod(value) },
                            label = { Text(value.title) }
                        )
                    }
                }
            }

            item {
                SectionTitle("Сумма покупок за период")
            }
            if (totals.isEmpty()) {
                item {
                    EmptyState("За выбранный период покупок нет.")
                }
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        totals.forEach { (currency, amount) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = amount.formatMoney(currency),
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionTitle("История цен по товарам")
            }
            if (itemsWithHistory.isEmpty()) {
                item {
                    EmptyState("История цен появится после импорта товара или его обновления.")
                }
            } else {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(itemsWithHistory) { entry ->
                            FilterChip(
                                selected = entry.key == selectedItemId,
                                onClick = {
                                    selectedItemId = if (entry.key == selectedItemId) null else entry.key
                                    viewModel.loadPriceHistory(entry.key)
                                },
                                label = { Text("Товар ${entry.key}") }
                            )
                        }
                    }
                }
            }

            if (selectedRecords.isNotEmpty()) {
                item {
                    PriceStats(records = selectedRecords)
                }
                item {
                    PriceChart(records = selectedRecords)
                }
            }

            item {
                SectionTitle("Покупки")
            }
            if (history.isEmpty()) {
                item {
                    EmptyState("Покупок пока нет. Отметьте товар как купленный в его карточке.")
                }
            }
            items(history, key = { it.id }) { record ->
                HistoryRow(
                    record = record,
                    onOpen = { record.itemId?.let(onOpenItem) },
                    onDelete = { viewModel.delete(record.id) }
                )
            }
        }
    }
}

/** Первая, последняя, минимальная и максимальная цена и изменение. */
@Composable
private fun PriceStats(records: List<PurchasePriceRecord>) {
    val amounts = records.mapNotNull { it.amount }
    val currency = records.firstOrNull()?.currency ?: "RUB"
    val first = amounts.firstOrNull()
    val last = amounts.lastOrNull()
    val min = amounts.minOrNull()
    val max = amounts.maxOrNull()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Записей: ${records.size}",
                style = MaterialTheme.typography.titleSmall
            )
            if (first != null) {
                Text(
                    text = "Первая цена: ${first.formatMoney(currency)} (${records.first().recordedAt.toDateText()})",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (last != null) {
                Text(
                    text = "Последняя цена: ${last.formatMoney(currency)} (${records.last().recordedAt.toDateText()})",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (min != null) {
                Text(
                    text = "Минимальная: ${min.formatMoney(currency)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (max != null) {
                Text(
                    text = "Максимальная: ${max.formatMoney(currency)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (first != null && last != null && first.signum() != 0) {
                val change = last.subtract(first)
                val percent = change
                    .divide(first, 4, java.math.RoundingMode.HALF_UP)
                    .multiply(BigDecimal(100))
                    .setScale(1, java.math.RoundingMode.HALF_UP)
                val sign = if (change.signum() > 0) "+" else ""
                Text(
                    text = "Изменение: $sign${change.formatMoney(currency)} ($sign$percent %)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (change.signum() > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/** График истории цены. */
@Composable
private fun PriceChart(records: List<PurchasePriceRecord>) {
    val amounts = records.map { it.amount?.toFloat() ?: 0f }
    val color = MaterialTheme.colorScheme.primary

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = "Изменение цены", style = MaterialTheme.typography.titleSmall)
            if (amounts.size < 2) {
                Text(
                    text = "Для графика нужно минимум две записи цены.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                ) {
                    val minValue = amounts.min()
                    val maxValue = amounts.max()
                    val span = (maxValue - minValue).takeIf { it > 0f } ?: 1f
                    val stepX = size.width / (amounts.size - 1).toFloat()

                    val path = Path()
                    amounts.forEachIndexed { index, value ->
                        val x = index * stepX
                        val y = size.height - ((value - minValue) / span) * size.height
                        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }

                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(width = 3f, cap = StrokeCap.Round)
                    )

                    amounts.forEachIndexed { index, value ->
                        val x = index * stepX
                        val y = size.height - ((value - minValue) / span) * size.height
                        drawCircle(color = color, radius = 5f, center = Offset(x, y))
                    }
                }
                Text(
                    text = "${records.first().recordedAt.toDateText()} — ${records.last().recordedAt.toDateText()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Строка записи истории покупок. */
@Composable
private fun HistoryRow(
    record: PurchaseHistoryRecord,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .clickable(onClick = onOpen),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = record.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(record.purchasedAt.toDateText())
                        val price = record.actualPrice?.formatMoney(record.currency)
                        if (price != null) append(" · $price")
                        if (record.shopName.isNotBlank()) append(" · ${record.shopName}")
                        if (record.quantity > 1) append(" · ×${record.quantity}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (record.comment.isNotBlank()) {
                    Text(
                        text = record.comment,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Удалить запись")
            }
        }
    }
}
