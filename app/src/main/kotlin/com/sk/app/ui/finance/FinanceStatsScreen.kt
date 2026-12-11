package com.sk.app.ui.finance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.FinanceMoney
import com.sk.app.domain.FinancePeriod
import com.sk.app.domain.FinanceStatisticsPeriod
import com.sk.app.ui.common.skViewModel
import java.time.LocalDate

/**
 * Статистика: итоги за период, графики и распределение по категориям.
 *
 * В статистику попадают только фактические операции: ожидаемые доходы,
 * неоплаченные платежи и запланированные расходы здесь не учитываются.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceStatsScreen(
    onBack: () -> Unit,
    onOpenExpenses: () -> Unit
) {
    val viewModel = skViewModel { FinanceStatsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    var showPeriods by remember { mutableStateOf(false) }
    var showCustom by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Статистика") },
                navigationIcon = { FinanceBackButton(onBack) }
            )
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
                        OutlinedButton(
                            onClick = { showPeriods = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                state.period.title + " · " +
                                    FinancePeriod.dayTitleShort(state.from) + " — " +
                                    FinancePeriod.dayTitleShort(state.to)
                            )
                        }
                        FinanceDivider()
                        FinanceLabeledValue(
                            label = "Общий доход",
                            value = FinanceMoney.format(state.incomeMinor, state.currency),
                            valueColor = FinanceIncome
                        )
                        FinanceLabeledValue(
                            label = "Общий расход",
                            value = FinanceMoney.format(state.expenseMinor, state.currency),
                            valueColor = FinanceExpense
                        )
                        FinanceLabeledValue(
                            label = "Разница",
                            value = FinanceMoney.format(state.differenceMinor, state.currency),
                            valueColor = if (state.differenceMinor < 0) FinanceExpense else FinanceAccent
                        )
                        FinanceDivider()
                        FinanceLabeledValue(
                            label = "Изменение дохода к прошлому периоду",
                            value = changeText(state.incomeMinor, state.previousIncomeMinor),
                            valueColor = changeColor(state.incomeMinor, state.previousIncomeMinor)
                        )
                        FinanceLabeledValue(
                            label = "Изменение расхода к прошлому периоду",
                            value = changeText(state.expenseMinor, state.previousExpenseMinor),
                            valueColor = changeColor(state.expenseMinor, state.previousExpenseMinor)
                        )
                        FinanceDivider()
                        FinanceLabeledValue(
                            label = "Средний доход за месяц",
                            value = FinanceMoney.format(state.avgMonthIncomeMinor, state.currency)
                        )
                        FinanceLabeledValue(
                            label = "Средний расход за месяц",
                            value = FinanceMoney.format(state.avgMonthExpenseMinor, state.currency)
                        )
                        FinanceLabeledValue(
                            label = "Средний ежедневный расход",
                            value = FinanceMoney.format(state.avgDailyExpenseMinor, state.currency)
                        )
                    }
                }
            }

            item {
                FinanceCard(title = "Доходы по месяцам") {
                    FinanceBarChart(
                        values = state.monthlyIncome,
                        color = FinanceIncome
                    )
                }
            }

            item {
                FinanceCard(title = "Расходы по месяцам") {
                    FinanceBarChart(
                        values = state.monthlyExpense,
                        color = FinanceExpense
                    )
                }
            }

            item {
                FinanceCard(title = "Распределение расходов по категориям") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.categoryShares.isEmpty()) {
                            Text(
                                text = "В выбранном периоде расходов нет",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        state.categoryShares.forEach { share ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenExpenses),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = share.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${(share.share * 100).toInt()}%",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FinanceProgressBar(
                                    spentMinor = share.amountMinor,
                                    totalMinor = state.expenseMinor
                                )
                            }
                        }
                    }
                }
            }

            item {
                FinanceCard(title = "Динамика остатка доходов") {
                    FinanceLineChart(
                        values = state.balanceSeries,
                        color = FinanceAccent
                    )
                }
            }
        }
    }

    if (showPeriods) {
        FinanceChoiceDialog(
            title = "Период статистики",
            items = FinanceStatisticsPeriod.entries.toList(),
            selected = state.period,
            label = { it.title },
            onDismiss = { showPeriods = false },
            onPick = {
                viewModel.setPeriod(it)
                showPeriods = false
                if (it == FinanceStatisticsPeriod.CUSTOM) showCustom = true
            }
        )
    }

    if (showCustom) {
        FinanceCustomRangeDialog(
            from = state.from,
            to = state.to,
            onDismiss = { showCustom = false },
            onApply = { from, to ->
                viewModel.setCustomRange(from, to)
                showCustom = false
            }
        )
    }
}

@Composable
private fun FinanceCustomRangeDialog(
    from: LocalDate,
    to: LocalDate,
    onDismiss: () -> Unit,
    onApply: (LocalDate, LocalDate) -> Unit
) {
    var start by remember { mutableStateOf(from) }
    var end by remember { mutableStateOf(to) }
    var showStart by remember { mutableStateOf(false) }
    var showEnd by remember { mutableStateOf(false) }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Произвольный период") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { showStart = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("С: " + FinancePeriod.dayTitle(start)) }
                OutlinedButton(
                    onClick = { showEnd = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("По: " + FinancePeriod.dayTitle(end)) }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onApply(start, end) }) { Text("Применить") }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
    if (showStart) {
        FinanceDatePickerDialog(
            initial = start,
            onDismiss = { showStart = false },
            onPick = { start = it }
        )
    }
    if (showEnd) {
        FinanceDatePickerDialog(
            initial = end,
            onDismiss = { showEnd = false },
            onPick = { end = it }
        )
    }
}

/** Текст изменения показателя: «+12%» или «−4%». */
private fun changeText(current: Long, previous: Long): String {
    if (previous == 0L) return if (current == 0L) "—" else "впервые"
    val percent = ((current - previous).toDouble() / previous.toDouble() * 100).toInt()
    return if (percent >= 0) "+$percent%" else "$percent%"
}

@Composable
private fun changeColor(current: Long, previous: Long): androidx.compose.ui.graphics.Color {
    if (previous == 0L) return MaterialTheme.colorScheme.onSurface
    return if (current >= previous) FinanceAccent else FinanceExpense
}
