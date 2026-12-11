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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import com.sk.app.ui.common.skViewModel
import java.time.LocalDate

/**
 * Доходы: календарь поступлений и список за выбранный день.
 *
 * Два способа внесения — общий доход за месяц и доходы по календарю —
 * работают одновременно, но не создают одну и ту же операцию дважды.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceIncomeScreen(
    onBack: () -> Unit,
    onOpenTransaction: (Long) -> Unit
) {
    val viewModel = skViewModel { FinanceIncomeViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var showAdd by remember { mutableStateOf(false) }
    var showMonthTotal by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Доходы") },
                navigationIcon = { FinanceBackButton(onBack) }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Добавить доход")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                FinanceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FinancePeriodSelector(
                            month = state.selection.month,
                            onMonthChange = viewModel::setMonth
                        )
                        Text(
                            text = "Общий доход за месяц",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = FinanceMoney.format(state.monthTotalMinor, state.currency),
                            style = MaterialTheme.typography.headlineMedium,
                            color = FinanceIncome
                        )
                        OutlinedButton(
                            onClick = { showMonthTotal = true },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Внести общий доход за месяц") }
                    }
                }
            }

            item {
                FinanceCard(title = "Календарь доходов") {
                    FinanceCalendar(
                        month = state.selection.month,
                        dailyIncome = state.dailyIncome,
                        dailyExpense = state.dailyExpense,
                        selectedDay = state.selectedDay,
                        onSelectDay = { day ->
                            viewModel.selectDay(if (state.selectedDay == day) null else day)
                        }
                    )
                    if (state.selectedDay != null) {
                        FinanceDivider()
                        Text(
                            text = "${state.selectedDay} ${monthName(state.selection.month.monthValue)}: " +
                                FinanceMoney.format(state.dayTotalMinor, state.currency),
                            style = MaterialTheme.typography.titleSmall,
                            color = FinanceIncome
                        )
                    }
                }
            }

            if (state.selectedDay != null) {
                item {
                    Text(
                        text = "Поступления за день",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (state.dayItems.isEmpty()) {
                    item {
                        FinanceEmptyState(
                            title = "В этот день поступлений нет",
                            message = "Нажмите «+», чтобы записать доход."
                        )
                    }
                } else {
                    items(state.dayItems, key = { it.id }) { item ->
                        FinanceTransactionRow(
                            transaction = item,
                            currency = state.currency,
                            onClick = { onOpenTransaction(item.id) },
                            onDelete = { viewModel.deleteTransaction(item.id) }
                        )
                    }
                }
            } else {
                item {
                    FinanceEmptyState(
                        title = "Выберите день",
                        message = "Нажмите на день в календаре, чтобы увидеть поступления за него."
                    )
                }
            }
        }
    }

    if (showAdd) {
        FinanceIncomeEditorDialog(
            sources = state.sources.map { it.id to it.name },
            initialDate = state.selectedDay?.let { day ->
                state.selection.month.atDay(day)
            } ?: FinancePeriod.today(),
            title = "Добавить доход",
            onDismiss = { showAdd = false },
            onAddSource = { name -> viewModel.addSource(name) },
            onSave = { amount, date, sourceId, comment ->
                viewModel.addIncome(amount, date, sourceId, comment) { }
                showAdd = false
            }
        )
    }

    if (showMonthTotal) {
        FinanceMonthIncomeDialog(
            month = state.selection.month,
            currency = state.currency,
            sources = state.sources.map { it.id to it.name },
            onDismiss = { showMonthTotal = false },
            onAddSource = { name -> viewModel.addSource(name) },
            onSave = { amount, date, sourceId, comment ->
                viewModel.addIncome(amount, date, sourceId, comment) { }
                showMonthTotal = false
            }
        )
    }
}

/**
 * Карточка дохода: сумма, дата, источник и комментарий.
 */
@Composable
private fun FinanceIncomeEditorDialog(
    sources: List<Pair<Long, String>>,
    initialDate: LocalDate,
    title: String,
    onDismiss: () -> Unit,
    onAddSource: (String) -> Unit,
    onSave: (Long, LocalDate, Long?, String) -> Unit
) {
    var amount by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(initialDate) }
    var sourceId by remember { mutableStateOf<Long?>(null) }
    var comment by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showDate by remember { mutableStateOf(false) }
    var showSources by remember { mutableStateOf(false) }
    var showNewSource by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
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
                OutlinedButton(onClick = { showDate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Дата получения: " + FinancePeriod.dayTitle(date))
                }
                OutlinedButton(onClick = { showSources = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Источник: " + (sources.firstOrNull { it.first == sourceId }?.second ?: "не выбран")
                    )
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
                    onSave(parsed, date, sourceId, comment)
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

    if (showSources) {
        FinanceChoiceDialog(
            title = "Источник дохода",
            items = sources,
            selected = sources.firstOrNull { it.first == sourceId },
            label = { it.second },
            onDismiss = { showSources = false },
            onPick = { sourceId = it.first },
            extra = {
                TextButton(onClick = {
                    showSources = false
                    showNewSource = true
                }) { Text("Новый источник") }
            }
        )
    }

    if (showNewSource) {
        FinanceTextDialog(
            title = "Новый источник дохода",
            label = "Название",
            onDismiss = { showNewSource = false },
            onConfirm = { name ->
                onAddSource(name)
                showNewSource = false
            }
        )
    }
}

/**
 * Общий доход за месяц: сумма, месяц, год и фактическая дата получения.
 */
@Composable
private fun FinanceMonthIncomeDialog(
    month: java.time.YearMonth,
    currency: String,
    sources: List<Pair<Long, String>>,
    onDismiss: () -> Unit,
    onAddSource: (String) -> Unit,
    onSave: (Long, LocalDate, Long?, String) -> Unit
) {
    var amount by remember { mutableStateOf("") }
    var year by remember { mutableStateOf(month.year) }
    var monthNumber by remember { mutableStateOf(month.monthValue) }
    var date by remember { mutableStateOf(month.atDay(1)) }
    var sourceId by remember { mutableStateOf<Long?>(null) }
    var comment by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showDate by remember { mutableStateOf(false) }
    var showSources by remember { mutableStateOf(false) }
    var showNewSource by remember { mutableStateOf(false) }
    var showMonth by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Общий доход за месяц") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = {
                        amount = it
                        error = null
                    },
                    label = { Text("Сумма поступления") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = { showMonth = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Месяц и год: ${monthName(monthNumber)} $year")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { year-- },
                        modifier = Modifier.weight(1f)
                    ) { Text("−1 год") }
                    OutlinedButton(
                        onClick = { year++ },
                        modifier = Modifier.weight(1f)
                    ) { Text("+1 год") }
                }
                OutlinedButton(onClick = { showDate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Фактическая дата получения: " + FinancePeriod.dayTitle(date))
                }
                OutlinedButton(onClick = { showSources = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Источник: " + (sources.firstOrNull { it.first == sourceId }?.second ?: "не выбран")
                    )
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
                    onSave(parsed, date, sourceId, comment)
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

    if (showMonth) {
        FinanceChoiceDialog(
            title = "Месяц",
            items = (1..12).toList(),
            selected = monthNumber,
            label = { monthName(it) },
            onDismiss = { showMonth = false },
            onPick = {
                monthNumber = it
            }
        )
    }

    if (showSources) {
        FinanceChoiceDialog(
            title = "Источник дохода",
            items = sources,
            selected = sources.firstOrNull { it.first == sourceId },
            label = { it.second },
            onDismiss = { showSources = false },
            onPick = { sourceId = it.first },
            extra = {
                TextButton(onClick = {
                    showSources = false
                    showNewSource = true
                }) { Text("Новый источник") }
            }
        )
    }

    if (showNewSource) {
        FinanceTextDialog(
            title = "Новый источник дохода",
            label = "Название",
            onDismiss = { showNewSource = false },
            onConfirm = { name ->
                onAddSource(name)
                showNewSource = false
            }
        )
    }
}

/** Название месяца в родительном падеже: «декабря». */
internal fun monthName(month: Int): String {
    val names = listOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря"
    )
    return names.getOrElse(month - 1) { "" }
}
