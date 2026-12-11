package com.sk.app.ui.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.FinanceMoney
import com.sk.app.domain.FinancePeriod
import com.sk.app.domain.FinanceSortOrder
import com.sk.app.ui.common.skViewModel
import java.time.LocalDate

/**
 * Расходы: список, фильтры и итог за выбранный период.
 *
 * Все расходы из этого экрана сразу попадают в кошелёк и в статистику.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceExpensesScreen(
    onBack: () -> Unit,
    onOpenTransaction: (Long) -> Unit,
    onOpenCategories: () -> Unit
) {
    val viewModel = skViewModel { FinanceExpensesViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var showAdd by remember { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    var showDates by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Расходы") },
                navigationIcon = { FinanceBackButton(onBack) },
                actions = {
                    IconButton(onClick = onOpenCategories) {
                        Icon(Icons.Filled.Category, contentDescription = "Категории расходов")
                    }
                    IconButton(onClick = { showSort = true }) {
                        Icon(Icons.Filled.Sort, contentDescription = "Сортировка")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Добавить расход")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FinanceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Всего за период",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = FinanceMoney.format(state.totalMinor, state.currency),
                            style = MaterialTheme.typography.headlineMedium,
                            color = FinanceExpense
                        )
                        OutlinedTextField(
                            value = state.query,
                            onValueChange = viewModel::setQuery,
                            label = { Text("Поиск по комментарию") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            FilterChip(
                                selected = state.selectedCategoryId == null,
                                onClick = { viewModel.setCategory(null) },
                                label = { Text("Все") }
                            )
                            state.categories.forEach { category ->
                                FilterChip(
                                    selected = state.selectedCategoryId == category.id,
                                    onClick = { viewModel.setCategory(category.id) },
                                    label = { Text(category.name) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showDates = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    when {
                                        state.fromDate != null && state.toDate != null ->
                                            "${FinancePeriod.dateShort(
                                                FinancePeriod.toMillis(state.fromDate!!)
                                            )} — ${
                                                FinancePeriod.dateShort(
                                                    FinancePeriod.toMillis(state.toDate!!)
                                                )
                                            }"
                                        else -> "Период"
                                    }
                                )
                            }
                            OutlinedButton(
                                onClick = { viewModel.resetFilters() },
                                modifier = Modifier.weight(1f)
                            ) { Text("Сбросить") }
                        }
                        Text(
                            text = "Сортировка: ${state.sort.title}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (state.items.isEmpty()) {
                item {
                    FinanceEmptyState(
                        title = "Расходов нет",
                        message = "В выбранном периоде расходов не записано."
                    )
                }
            } else {
                items(state.items, key = { it.id }) { item ->
                    FinanceTransactionRow(
                        transaction = item,
                        currency = state.currency,
                        onClick = { onOpenTransaction(item.id) },
                        onDelete = { viewModel.deleteTransaction(item.id) }
                    )
                }
            }
        }
    }

    if (showSort) {
        FinanceChoiceDialog(
            title = "Сортировка",
            items = FinanceSortOrder.entries.toList(),
            selected = state.sort,
            label = { it.title },
            onDismiss = { showSort = false },
            onPick = { viewModel.setSort(it) }
        )
    }

    if (showDates) {
        FinanceDateRangeDialog(
            from = state.fromDate,
            to = state.toDate,
            onDismiss = { showDates = false },
            onApply = { from, to ->
                viewModel.setFromDate(from)
                viewModel.setToDate(to)
                showDates = false
            }
        )
    }

    if (showAdd) {
        FinanceExpenseEditorDialog(
            categories = state.categories.map { it.id to it.name },
            onDismiss = { showAdd = false },
            onSave = { amount, date, categoryId, comment ->
                viewModel.addExpense(amount, date, categoryId, comment) { }
                showAdd = false
            }
        )
    }
}

/** Карточка расхода: сумма, категория, дата и комментарий. */
@Composable
fun FinanceExpenseEditorDialog(
    categories: List<Pair<Long, String>>,
    initialDate: LocalDate = FinancePeriod.today(),
    onDismiss: () -> Unit,
    onSave: (Long, LocalDate, Long?, String) -> Unit
) {
    var amount by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(initialDate) }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    var comment by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showDate by remember { mutableStateOf(false) }
    var showCategories by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый расход") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = {
                        amount = it
                        error = null
                    },
                    label = { Text("Сумма") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = { showCategories = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Категория: " + (categories.firstOrNull { it.first == categoryId }?.second ?: "не выбрана")
                    )
                }
                OutlinedButton(onClick = { showDate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Дата: " + FinancePeriod.dayTitle(date))
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Комментарий") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = FinanceMoney.parse(amount)
                if (parsed == null || parsed <= 0) {
                    error = "Введите сумму больше нуля"
                } else {
                    onSave(parsed, date, categoryId, comment)
                }
            }) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )

    if (showDate) {
        FinanceDatePickerDialog(
            initial = date,
            onDismiss = { showDate = false },
            onPick = { date = it }
        )
    }

    if (showCategories) {
        FinanceChoiceDialog(
            title = "Категория расхода",
            items = categories,
            selected = categories.firstOrNull { it.first == categoryId },
            label = { it.second },
            onDismiss = { showCategories = false },
            onPick = { categoryId = it.first }
        )
    }
}

/** Выбор периода: с и по. */
@Composable
private fun FinanceDateRangeDialog(
    from: LocalDate?,
    to: LocalDate?,
    onDismiss: () -> Unit,
    onApply: (LocalDate?, LocalDate?) -> Unit
) {
    var start by remember { mutableStateOf(from) }
    var end by remember { mutableStateOf(to) }
    var showStart by remember { mutableStateOf(false) }
    var showEnd by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Период") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { showStart = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("С: " + (start?.let { FinancePeriod.dayTitle(it) } ?: "не задано"))
                }
                OutlinedButton(
                    onClick = { showEnd = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("По: " + (end?.let { FinancePeriod.dayTitle(it) } ?: "не задано"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            start = null
                            end = null
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Сбросить") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(start, end) }) { Text("Применить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
    if (showStart) {
        FinanceDatePickerDialog(
            initial = start ?: FinancePeriod.today(),
            onDismiss = { showStart = false },
            onPick = { start = it }
        )
    }
    if (showEnd) {
        FinanceDatePickerDialog(
            initial = end ?: FinancePeriod.today(),
            onDismiss = { showEnd = false },
            onPick = { end = it }
        )
    }
}
