package com.sk.app.ui.purchases

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.PurchaseComparison
import com.sk.app.domain.PurchaseGoal
import com.sk.app.domain.PurchaseItem
import com.sk.app.domain.isUsedCondition
import com.sk.app.ui.common.skViewModel
import java.math.BigDecimal

/**
 * Сравнение товаров.
 *
 * Сравнение — это несколько альтернатив под одну задачу: у каждой строки
 * таблицы своё значение, а набор строк собирается из характеристик самих
 * товаров. Минимальная цена подсвечивается только внутри одной валюты:
 * сравнивать рубли с долларами бессмысленно.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseCompareScreen(
    onBack: () -> Unit,
    onOpenItem: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: PurchaseCompareViewModel = skViewModel { PurchaseCompareViewModel(it.purchases) }
    val goals by viewModel.goals.collectAsStateWithLifecycle()
    val comparisons by viewModel.comparisons.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()

    var selectedId by remember { mutableStateOf<Long?>(null) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var showComparisonDialog by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var goalWinnerId by remember { mutableStateOf<Long?>(null) }

    val selected: PurchaseComparison? = comparisons.firstOrNull { it.id == selectedId }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Сравнение товаров") },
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
                SectionTitle("Цели покупки")
            }
            if (goals.isEmpty()) {
                item { EmptyState("Целей пока нет. Цель — это задача с несколькими вариантами покупки.") }
            }
            items(goals, key = { it.id }) { goal ->
                GoalCard(
                    goal = goal,
                    winnerTitle = items.firstOrNull { it.id == goal.winnerItemId }?.title,
                    onChooseWinner = { goalWinnerId = goal.id },
                    onOpenWinner = { id -> onOpenItem(id) }
                )
            }
            item {
                Button(
                    onClick = { showGoalDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Создать цель") }
            }

            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                SectionTitle("Сравнения")
            }
            if (comparisons.isEmpty()) {
                item { EmptyState("Сравнений пока нет. Выберите товары и сравните их характеристики.") }
            }
            items(comparisons, key = { it.id }) { comparison ->
                ComparisonCard(
                    comparison = comparison,
                    items = items,
                    selected = comparison.id == selectedId,
                    onSelect = { selectedId = if (selectedId == comparison.id) null else comparison.id },
                    onAddItem = { showPicker = true }
                )
            }
            item {
                Button(
                    onClick = { showComparisonDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Создать сравнение") }
            }

            if (selected != null) {
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SectionTitle("Сравнительная таблица")
                }
                item {
                    ComparisonTable(
                        comparison = selected,
                        items = items,
                        onOpenItem = onOpenItem,
                        onChooseWinner = { viewModel.chooseWinner(selected.id, it) }
                    )
                }
            }
        }
    }

    if (showGoalDialog) {
        GoalDialog(
            onDismiss = { showGoalDialog = false },
            onCreate = { title, budget, currency ->
                viewModel.createGoal(title, budget, currency)
                showGoalDialog = false
            }
        )
    }

    if (showComparisonDialog) {
        ComparisonDialog(
            items = items,
            onDismiss = { showComparisonDialog = false },
            onCreate = { title, ids ->
                viewModel.createComparison(title, null, ids)
                showComparisonDialog = false
            }
        )
    }

    if (showPicker) {
        val comparisonId = selectedId
        ItemPickerDialog(
            items = items,
            onDismiss = { showPicker = false },
            onConfirm = { ids ->
                comparisonId?.let { id -> ids.forEach { viewModel.addToComparison(id, it) } }
                showPicker = false
            }
        )
    }

    if (goalWinnerId != null) {
        val goal = goals.firstOrNull { it.id == goalWinnerId }
        WinnerDialog(
            goal = goal,
            items = items,
            onDismiss = { goalWinnerId = null },
            onChoose = { itemId ->
                goal?.let { viewModel.closeGoal(it.id, itemId) }
                goalWinnerId = null
            }
        )
    }
}

/** Карточка цели покупки. */
@Composable
private fun GoalCard(
    goal: PurchaseGoal,
    winnerTitle: String?,
    onChooseWinner: () -> Unit,
    onOpenWinner: (Long) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = goal.title, style = MaterialTheme.typography.titleSmall)
            if (goal.budget != null) {
                Text(
                    text = "Бюджет: ${goal.budget.formatMoney(goal.currency)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (goal.note.isNotBlank()) {
                Text(
                    text = goal.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (winnerTitle != null) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Победитель: $winnerTitle",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "Победитель не выбран",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
                TextButton(onClick = onChooseWinner) { Text("Выбрать") }
            }
            if (goal.winnerItemId != null) {
                TextButton(onClick = { onOpenWinner(goal.winnerItemId) }) { Text("Открыть карточку") }
            }
        }
    }
}

/** Карточка сравнения. */
@Composable
private fun ComparisonCard(
    comparison: PurchaseComparison,
    items: List<PurchaseItem>,
    selected: Boolean,
    onSelect: () -> Unit,
    onAddItem: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = comparison.title, style = MaterialTheme.typography.titleSmall)
            val titles = comparison.itemIds.mapNotNull { id -> items.firstOrNull { it.id == id }?.title }
            if (titles.isEmpty()) {
                Text(
                    text = "Товары не добавлены",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                titles.forEach { title ->
                    Text(
                        text = "• $title",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onSelect) {
                    Text(if (selected) "Скрыть таблицу" else "Показать таблицу")
                }
                TextButton(onClick = onAddItem) { Text("Добавить товар") }
            }
        }
    }
}

/**
 * Сравнительная таблица.
 *
 * Строки собираются из характеристик товаров: у разных товаров разный
 * набор, поэтому таблица динамическая. Отсутствующее значение помечается
 * прочерком — выдумывать его нельзя.
 */
@Composable
private fun ComparisonTable(
    comparison: PurchaseComparison,
    items: List<PurchaseItem>,
    onOpenItem: (Long) -> Unit,
    onChooseWinner: (Long) -> Unit
) {
    val columns = comparison.itemIds.mapNotNull { id -> items.firstOrNull { it.id == id } }
    if (columns.isEmpty()) {
        EmptyState("В сравнении нет товаров. Добавьте хотя бы один.")
        return
    }

    val characteristicKeys = columns
        .flatMap { it.characteristics.keys }
        .distinct()
        .sorted()

    // Минимальная цена считается отдельно для каждой валюты.
    val minima = columns.mapNotNull { item ->
        item.price.amount?.let { item.price.currency to it }
    }.groupBy({ it.first }, { it.second }).mapValues { (_, values) ->
        values.minOrNull()
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Товар",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(112.dp)
                )
                columns.forEach { item ->
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(132.dp).padding(start = 6.dp)
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            TableRow(
                label = "Цена",
                cells = columns.map { item ->
                    val amount = item.price.amount
                    val used = item.isUsedCondition
                    val isMin = amount != null &&
                        minima[item.price.currency]?.let { min -> min.compareTo(amount) == 0 } == true
                    TableCellData(
                        text = item.price.formatPrice() + if (used) " · б/у" else "",
                        // Подержанный товар не подсвечивается как лучший:
                        // дешёвая цена не делает его лучше нового.
                        highlight = isMin && !used,
                        onClick = { onOpenItem(item.id) }
                    )
                }
            )
            TableRow(
                label = "Площадка",
                cells = columns.map { item ->
                    TableCellData(
                        text = com.sk.app.domain.Marketplace.fromId(item.marketplace)?.title
                            ?: item.marketplace.ifBlank { "—" }
                    )
                }
            )
            TableRow(
                label = "Магазин",
                cells = columns.map { TableCellData(text = it.shopName.ifBlank { "—" }) }
            )
            TableRow(
                label = "Состояние",
                cells = columns.map { item ->
                    TableCellData(text = item.condition?.takeIf { it.isNotBlank() } ?: "—")
                }
            )
            TableRow(
                label = "Гарантия",
                cells = columns.map { item ->
                    TableCellData(text = item.warranty?.takeIf { it.isNotBlank() } ?: "—")
                }
            )
            TableRow(
                label = "Рейтинг",
                cells = columns.map { item ->
                    val rating = item.rating
                    TableCellData(
                        text = if (rating == null) "—" else "$rating" +
                            (item.reviewCount?.let { " ($it)" } ?: "")
                    )
                }
            )
            TableRow(
                label = "Артикул",
                cells = columns.map { TableCellData(text = it.sku ?: "—") }
            )
            TableRow(
                label = "Комментарий",
                cells = columns.map { item ->
                    TableCellData(text = item.comment.takeIf { it.isNotBlank() } ?: "—")
                }
            )
            characteristicKeys.forEach { key ->
                TableRow(
                    label = key,
                    cells = columns.map { item ->
                        TableCellData(text = item.characteristics[key] ?: "—")
                    }
                )
            }

            if (columns.any { it.isUsedCondition }) {
                Text(
                    text = "Минимальная цена подсвечивается только у новых товаров: " +
                        "подержанный вариант не становится лучше только из-за цены.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Text(
                text = "Победитель",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            columns.forEach { item ->
                val isWinner = comparison.winnerItemId == item.id
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isWinner) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    TextButton(onClick = { onChooseWinner(item.id) }) {
                        Text(if (isWinner) "Снять выбор" else "Выбрать")
                    }
                }
            }
        }
    }
}

/** Строка таблицы: подпись и значения. */
@Composable
private fun TableRow(label: String, cells: List<TableCellData>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(112.dp)
        )
        cells.forEach { cell ->
            Box(modifier = Modifier.width(132.dp).padding(start = 6.dp)) {
                TableCell(cell)
            }
        }
    }
}

/** Данные ячейки таблицы. */
private data class TableCellData(
    val text: String,
    val highlight: Boolean = false,
    val onClick: (() -> Unit)? = null
)

/** Ячейка таблицы. */
@Composable
private fun TableCell(cell: TableCellData) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (cell.highlight) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        } else {
            Color.Transparent
        },
        modifier = if (cell.onClick != null) {
            Modifier.clickable(onClick = cell.onClick)
        } else {
            Modifier
        }
    ) {
        Text(
            text = cell.text,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (cell.highlight) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(vertical = 2.dp)
        )
    }
}

/** Диалог создания цели. */
@Composable
private fun GoalDialog(
    onDismiss: () -> Unit,
    onCreate: (String, BigDecimal?, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var budget by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("RUB") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая цель покупки") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Что покупаем") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = budget,
                    onValueChange = { budget = it },
                    label = { Text("Бюджет") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = currency,
                    onValueChange = { currency = it },
                    label = { Text("Валюта") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(title.trim(), budget.trim().toBigDecimalOrNull(), currency.trim()) },
                enabled = title.isNotBlank()
            ) { Text("Создать") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

/** Диалог создания сравнения: выбираются товары. */
@Composable
private fun ComparisonDialog(
    items: List<PurchaseItem>,
    onDismiss: () -> Unit,
    onCreate: (String, List<Long>) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<Long>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новое сравнение") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название") },
                    singleLine = true
                )
                if (items.isEmpty()) {
                    Text(
                        text = "В разделе нет товаров.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                items.take(30).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = item.id in selected,
                            onCheckedChange = { checked ->
                                selected = if (checked) selected + item.id else selected - item.id
                            }
                        )
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(title.trim().ifBlank { "Сравнение" }, selected.toList()) },
                enabled = selected.isNotEmpty()
            ) { Text("Создать") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

/** Диалог добавления товаров в сравнение. */
@Composable
private fun ItemPickerDialog(
    items: List<PurchaseItem>,
    onDismiss: () -> Unit,
    onConfirm: (List<Long>) -> Unit
) {
    var selected by remember { mutableStateOf(setOf<Long>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить товары") },
        text = {
            Column(
                modifier = Modifier.height(320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (items.isEmpty()) {
                    Text(text = "В разделе нет товаров.", style = MaterialTheme.typography.bodySmall)
                }
                items.take(30).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = item.id in selected,
                            onCheckedChange = { checked ->
                                selected = if (checked) selected + item.id else selected - item.id
                            }
                        )
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected.toList()) }) { Text("Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

/** Диалог выбора победителя цели. */
@Composable
private fun WinnerDialog(
    goal: PurchaseGoal?,
    items: List<PurchaseItem>,
    onDismiss: () -> Unit,
    onChoose: (Long?) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Победитель: ${goal?.title ?: ""}") },
        text = {
            Column(
                modifier = Modifier.height(320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items.take(30).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { onChoose(item.id) }) { Text("Выбрать") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onChoose(null) }) { Text("Закрыть") } }
    )
}
