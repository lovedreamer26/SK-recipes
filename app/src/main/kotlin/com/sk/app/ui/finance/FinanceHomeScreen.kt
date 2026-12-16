package com.sk.app.ui.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.FinanceMoney
import com.sk.app.domain.FinancePaymentDisplayStatus
import com.sk.app.domain.FinancePeriod
import com.sk.app.domain.FinancePeriodMode
import com.sk.app.ui.common.skViewModel
import java.time.YearMonth

/**
 * Главная страница раздела «Финансы».
 *
 * Показывает кошелёк, итоги выбранного периода, неоплаченные платежи и
 * ближайшие сроки. Баланс от выбранного периода не зависит: переключение
 * месяца меняет только доходы и расходы.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceHomeScreen(
    onBack: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenIncome: () -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenPayments: () -> Unit,
    onOpenBudget: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val viewModel = skViewModel { FinanceHomeViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Финансы") },
                navigationIcon = { FinanceBackButton(onBack) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Настройки раздела")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { SyncEntry(compact = true) }
            item {
                FinanceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Кошелёк",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Текущие средства",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = FinanceMoney.format(state.balanceMinor, state.currency),
                            style = MaterialTheme.typography.displaySmall,
                            color = if (state.balanceMinor < 0) FinanceExpense else FinanceAccent
                        )
                        if (state.balanceMinor < 0) {
                            Text(
                                text = "Баланс отрицательный — средства превысили расходы",
                                style = MaterialTheme.typography.bodySmall,
                                color = FinanceExpense
                            )
                        }
                        Text(
                            text = "Открыть кошелёк",
                            style = MaterialTheme.typography.labelMedium,
                            color = FinanceAccent,
                            modifier = Modifier
                                .clickable(onClick = onOpenWallet)
                                .padding(vertical = 4.dp)
                        )
                    }
                }
            }

            item {
                FinanceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            FinancePeriodMode.entries.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = state.selection.mode == mode,
                                    onClick = { viewModel.setMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = FinancePeriodMode.entries.size
                                    )
                                ) {
                                    Text(mode.title)
                                }
                            }
                        }
                        FinancePeriodSelector(
                            month = state.selection.month,
                            onMonthChange = viewModel::setMonth,
                            onYearChange = { year -> viewModel.setMonth(YearMonth.of(year, state.selection.month.monthValue)) }
                        )
                        FinanceDivider()
                        FinanceLabeledValue(
                            label = "Доходы за ${periodWord(state.selection.mode)}",
                            value = FinanceMoney.format(state.incomeMinor, state.currency),
                            valueColor = FinanceIncome
                        )
                        FinanceLabeledValue(
                            label = "Расходы за ${periodWord(state.selection.mode)}",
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
                            label = "К оплате (${state.unpaidCount})",
                            value = FinanceMoney.format(state.unpaidTotalMinor, state.currency),
                            valueColor = if (state.unpaidTotalMinor > 0) FinanceExpense else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Одинаковая высота плиток в ряду: заголовки разной длины.
                    Row(
                        modifier = Modifier.height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FinanceTile(
                            title = "Доходы",
                            subtitle = "Календарь поступлений",
                            icon = Icons.Filled.TrendingUp,
                            onClick = onOpenIncome,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        FinanceTile(
                            title = "Расходы",
                            subtitle = "Список и категории",
                            icon = Icons.Filled.TrendingDown,
                            onClick = onOpenExpenses,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                    Row(
                        modifier = Modifier.height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FinanceTile(
                            title = "Обязательные платежи",
                            subtitle = "Регулярные списания",
                            icon = Icons.Filled.CalendarMonth,
                            onClick = onOpenPayments,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            accent = FinanceExpense
                        )
                        FinanceTile(
                            title = "Статистика",
                            subtitle = "Графики и итоги",
                            icon = Icons.Filled.PieChart,
                            onClick = onOpenStats,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            accent = Color(0xFF7A5AF8)
                        )
                    }
                }
            }

            item {
                FinanceTile(
                    title = "Планирование бюджета",
                    subtitle = "Распределение средств и сравнение с фактом",
                    icon = Icons.Filled.AccountBalanceWallet,
                    onClick = onOpenBudget
                )
            }

            item {
                Text(
                    text = "Ближайшие платежи",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (state.upcoming.isEmpty()) {
                item {
                    FinanceCard {
                        Text(
                            text = "Неоплаченных платежей нет",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(state.upcoming, key = { it.id }) { payment ->
                    FinancePaymentRow(
                        payment = payment,
                        currency = state.currency,
                        onClick = onOpenPayments
                    )
                }
            }
        }
    }
}

/** Строка ближайшего платежа. */
@Composable
fun FinancePaymentRow(
    payment: FinancePaymentUi,
    currency: String,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    val status = payment.displayStatus()
    val statusColor = when (status) {
        FinancePaymentDisplayStatus.PAID -> FinanceIncome
        FinancePaymentDisplayStatus.OVERDUE -> FinanceExpense
        FinancePaymentDisplayStatus.TODAY -> Color(0xFFBCA578)
        FinancePaymentDisplayStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
        FinancePaymentDisplayStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(statusColor.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Receipt,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = payment.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${FinancePeriod.dayTitleShort(FinancePeriod.toLocalDate(payment.dueDate))} · ${status.title}",
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor
                )
            }
            Text(
                text = FinanceMoney.format(payment.amountMinor, currency),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            trailing?.invoke()
        }
    }
}

private fun periodWord(mode: FinancePeriodMode): String = when (mode) {
    FinancePeriodMode.MONTH -> "месяц"
    FinancePeriodMode.YEAR -> "год"
}
