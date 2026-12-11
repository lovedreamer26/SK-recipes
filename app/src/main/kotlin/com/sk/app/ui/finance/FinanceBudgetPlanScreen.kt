package com.sk.app.ui.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.FinanceMoney
import com.sk.app.domain.FinancePeriod
import com.sk.app.ui.common.skViewModel

/**
 * Калькулятор бюджета.
 *
 * План ничего не меняет в кошельке: он показывает, как распределить
 * средства, и сравнивает задуманное с фактическими расходами.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceBudgetPlanScreen(
    planId: Long,
    onBack: () -> Unit
) {
    val viewModel = skViewModel(key = "finance-plan-$planId") {
        FinanceBudgetPlanViewModel(it, planId)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var showAddItem by remember { mutableStateOf(false) }
    var showExpected by remember { mutableStateOf(false) }
    var showInitial by remember { mutableStateOf(false) }
    var editItem by remember { mutableStateOf<com.sk.app.data.db.entity.FinanceBudgetItemEntity?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.plan?.name ?: "План") },
                navigationIcon = { FinanceBackButton(onBack) }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FinanceCard(title = "Распределение бюджета") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Средства из кошелька",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FinanceLabeledValue(
                            label = "В кошельке сейчас",
                            value = FinanceMoney.format(state.walletBalanceMinor, state.currency)
                        )
                        FinanceLabeledValue(
                            label = "Взято в план",
                            value = FinanceMoney.format(state.totals.initialMinor, state.currency)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { viewModel.importWalletBalance() },
                                modifier = Modifier.weight(1f)
                            ) { Text("Импортировать") }
                            OutlinedButton(
                                onClick = { showInitial = true },
                                modifier = Modifier.weight(1f)
                            ) { Text("Указать вручную") }
                        }
                        FinanceDivider()
                        FinanceLabeledValue(
                            label = "Ожидаемые доходы",
                            value = FinanceMoney.format(state.totals.expectedIncomeMinor, state.currency)
                        )
                        OutlinedButton(
                            onClick = { showExpected = true },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Изменить ожидаемые доходы") }
                        FinanceDivider()
                        FinanceLabeledValue(
                            label = "Всего доступно",
                            value = FinanceMoney.format(state.totals.availableMinor, state.currency),
                            valueColor = FinanceAccent
                        )
                    }
                }
            }

            item {
                FinanceCard(
                    title = "Статьи расходов",
                    trailing = {
                        IconButton(onClick = { showAddItem = true }) {
                            Icon(Icons.Filled.Add, contentDescription = "Добавить статью")
                        }
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.items.isEmpty()) {
                            Text(
                                text = "Статей пока нет",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        state.items.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = state.categories.firstOrNull { it.id == item.categoryId }?.name
                                            ?: "Без категории",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = FinanceMoney.format(item.plannedMinor, state.currency),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                IconButton(onClick = { editItem = item }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Изменить статью")
                                }
                                IconButton(onClick = { viewModel.deleteItem(item.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Удалить статью")
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { viewModel.importPayments() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Импортировать обязательные платежи") }
                    }
                }
            }

            item {
                FinanceCard(title = "Итог") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FinanceLabeledValue(
                            label = "Запланировано",
                            value = FinanceMoney.format(state.totals.plannedMinor, state.currency)
                        )
                        FinanceProgressBar(
                            spentMinor = state.totals.plannedMinor,
                            totalMinor = state.totals.availableMinor
                        )
                        if (state.totals.deficitMinor > 0) {
                            FinanceLabeledValue(
                                label = "Дефицит бюджета",
                                value = FinanceMoney.format(state.totals.deficitMinor, state.currency),
                                valueColor = FinanceExpense
                            )
                        } else {
                            FinanceLabeledValue(
                                label = "Нераспределённые средства",
                                value = FinanceMoney.format(state.totals.remainingMinor, state.currency),
                                valueColor = FinanceAccent
                            )
                        }
                        FinanceDivider()
                        FinanceLabeledValue(
                            label = "Фактические расходы за период",
                            value = FinanceMoney.format(state.totals.actualMinor, state.currency)
                        )
                    }
                }
            }

            item {
                Text(
                    text = "Сравнение плана и факта",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (state.comparison.isEmpty()) {
                item {
                    FinanceEmptyState(
                        title = "Нечего сравнивать",
                        message = "Добавьте статьи плана или дождитесь расходов за период."
                    )
                }
            } else {
                item {
                    FinanceCard {
                        Column {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Категория",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1.4f)
                                )
                                Text(
                                    text = "План",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Факт",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Остаток",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            HorizontalDivider()
                            state.comparison.forEach { row ->
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = row.categoryName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1.4f)
                                    )
                                    Text(
                                        text = FinanceMoney.format(row.plannedMinor, state.currency),
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = FinanceMoney.format(row.actualMinor, state.currency),
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = FinanceMoney.format(row.remainingMinor, state.currency),
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.End,
                                        color = if (row.remainingMinor < 0) FinanceExpense else FinanceAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            HorizontalDivider()
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Итого",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1.4f)
                                )
                                Text(
                                    text = FinanceMoney.format(
                                        state.comparison.sumOf { it.plannedMinor },
                                        state.currency
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = FinanceMoney.format(
                                        state.comparison.sumOf { it.actualMinor },
                                        state.currency
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = FinanceMoney.format(
                                        state.comparison.sumOf { it.remainingMinor },
                                        state.currency
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddItem) {
        FinanceBudgetItemDialog(
            categories = state.categories.map { it.id to it.name },
            onDismiss = { showAddItem = false },
            onSave = { name, categoryId, amount, deferred ->
                viewModel.addItem(name, categoryId, amount, deferred)
                showAddItem = false
            }
        )
    }

    editItem?.let { item ->
        FinanceBudgetItemDialog(
            title = "Статья",
            initialName = item.name,
            initialCategoryId = item.categoryId,
            initialAmount = item.plannedMinor,
            initialDeferred = item.isDeferred,
            categories = state.categories.map { it.id to it.name },
            onDismiss = { editItem = null },
            onSave = { name, categoryId, amount, deferred ->
                viewModel.updateItem(item.copy(name = name, categoryId = categoryId, plannedMinor = amount, isDeferred = deferred))
                editItem = null
            }
        )
    }

    if (showExpected) {
        FinanceAmountDialog(
            title = "Ожидаемые доходы",
            initialAmount = (state.totals.expectedIncomeMinor / 100.0).toString().replace('.', ','),
            onDismiss = { showExpected = false },
            onConfirm = {
                viewModel.setExpectedIncome(it)
                showExpected = false
            }
        )
    }

    if (showInitial) {
        FinanceAmountDialog(
            title = "Начальные средства",
            initialAmount = (state.totals.initialMinor / 100.0).toString().replace('.', ','),
            onDismiss = { showInitial = false },
            onConfirm = {
                viewModel.setInitialAmount(it)
                showInitial = false
            }
        )
    }
}

/** Диалог статьи бюджета. */
@Composable
private fun FinanceBudgetItemDialog(
    categories: List<Pair<Long, String>>,
    onDismiss: () -> Unit,
    onSave: (String, Long?, Long, Boolean) -> Unit,
    title: String = "Новая статья",
    initialName: String = "",
    initialCategoryId: Long? = null,
    initialAmount: Long = 0,
    initialDeferred: Boolean = false
) {
    var name by remember { mutableStateOf(initialName) }
    var amount by remember { mutableStateOf(if (initialAmount > 0) (initialAmount / 100.0).toString().replace('.', ',') else "") }
    var categoryId by remember { mutableStateOf(initialCategoryId) }
    var deferred by remember { mutableStateOf(initialDeferred) }
    var error by remember { mutableStateOf<String?>(null) }
    var showCategories by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text("Название") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = {
                        amount = it
                        error = null
                    },
                    label = { Text("Запланировано") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = { showCategories = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Категория: " + (categories.firstOrNull { it.first == categoryId }?.second ?: "без категории")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Отложить", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = deferred, onCheckedChange = { deferred = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = FinanceMoney.parse(amount)
                if (name.isBlank()) {
                    error = "Введите название"
                } else if (parsed == null || parsed < 0) {
                    error = "Введите сумму"
                } else {
                    onSave(name.trim(), categoryId, parsed, deferred)
                }
            }) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
    if (showCategories) {
        FinanceChoiceDialog(
            title = "Категория",
            items = categories,
            selected = categories.firstOrNull { it.first == categoryId },
            label = { it.second },
            onDismiss = { showCategories = false },
            onPick = { categoryId = it.first }
        )
    }
}
