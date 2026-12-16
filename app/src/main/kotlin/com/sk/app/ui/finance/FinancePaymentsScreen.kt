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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.FinanceMoney
import com.sk.app.domain.FinancePaymentDisplayStatus
import com.sk.app.domain.FinancePaymentStatus
import com.sk.app.domain.FinancePeriod
import com.sk.app.ui.common.skViewModel

/**
 * Обязательные платежи: регулярные списания за выбранный месяц.
 *
 * Отметка платежа оплаченным создаёт расход в журнале и уменьшает баланс
 * кошелька. Отмена оплаты возвращает сумму обратно.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinancePaymentsScreen(
    onBack: () -> Unit,
    onOpenTemplate: (Long?) -> Unit
) {
    val viewModel = skViewModel { FinancePaymentsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Обязательные платежи") },
                navigationIcon = { FinanceBackButton(onBack) },
                actions = {
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Обновить платежи")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = { onOpenTemplate(null) }) {
                Icon(Icons.Filled.Add, contentDescription = "Новый платёж")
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
                        FinancePeriodSelector(
                            month = state.selection.month,
                            onMonthChange = viewModel::setMonth
                        )
                        FinanceDivider()
                        FinanceLabeledValue(
                            label = "Всего за месяц",
                            value = FinanceMoney.format(state.totalMinor, state.currency)
                        )
                        FinanceLabeledValue(
                            label = "Осталось оплатить",
                            value = FinanceMoney.format(state.remainingMinor, state.currency),
                            valueColor = if (state.remainingMinor > 0) FinanceExpense else FinanceAccent
                        )
                    }
                }
            }

            item {
                Text(
                    text = "Регулярные платежи",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (state.templates.isEmpty()) {
                item {
                    FinanceEmptyState(
                        title = "Регулярных платежей нет",
                        message = "Создайте шаблон: аренда, интернет, подписки — и платежи будут появляться сами."
                    )
                }
            } else {
                items(state.templates, key = { "template-${it.id}" }) { template ->
                    FinanceTemplateRow(
                        name = template.name,
                        amountMinor = template.amountMinor,
                        currency = state.currency,
                        periodTitle = com.sk.app.domain.FinancePaymentPeriod
                            .fromKey(template.period).title,
                        dayTitle = when (com.sk.app.domain.FinancePaymentPeriod.fromKey(template.period)) {
                            com.sk.app.domain.FinancePaymentPeriod.MONTHLY -> "${template.dayOfMonth} число"
                            com.sk.app.domain.FinancePaymentPeriod.WEEKLY -> "день недели ${template.dayOfWeek}"
                            com.sk.app.domain.FinancePaymentPeriod.YEARLY -> "раз в год"
                            com.sk.app.domain.FinancePaymentPeriod.ONCE -> "разовый"
                        },
                        isActive = template.isActive,
                        onClick = { onOpenTemplate(template.id) }
                    )
                }
            }

            item {
                Text(
                    text = "Платежи месяца",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (state.instances.isEmpty()) {
                item {
                    FinanceEmptyState(
                        title = "Платежей нет",
                        message = "Для этого месяца платежей не создано."
                    )
                }
            } else {
                items(state.instances, key = { "bill-${it.id}" }) { payment ->
                    FinancePaymentInstanceCard(
                        payment = payment,
                        currency = state.currency,
                        onMarkPaid = { viewModel.markPaid(payment.id) },
                        onUnmarkPaid = { viewModel.unmarkPaid(payment.id) },
                        onSkip = { viewModel.skip(payment.id) },
                        onAmount = { viewModel.updateAmount(payment.id, it) },
                        onDate = { viewModel.updateDueDate(payment.id, it) }
                    )
                }
            }
        }
    }
}

/** Карточка платежа со статусом и действиями. */
@Composable
private fun FinancePaymentInstanceCard(
    payment: FinancePaymentUi,
    currency: String,
    onMarkPaid: () -> Unit,
    onUnmarkPaid: () -> Unit,
    onSkip: () -> Unit,
    onAmount: (Long) -> Unit,
    onDate: (java.time.LocalDate) -> Unit
) {
    var editAmount by remember { mutableStateOf(false) }
    var editDate by remember { mutableStateOf(false) }
    if (editAmount) FinanceAmountDialog(
        title = "Изменить сумму платежа",
        initialAmount = java.math.BigDecimal.valueOf(payment.amountMinor, 2).toPlainString(),
        onDismiss = { editAmount = false },
        onConfirm = { if (it > 0) { editAmount = false; onAmount(it) } }
    )
    if (editDate) FinanceDatePickerDialog(
        initial = FinancePeriod.toLocalDate(payment.dueDate),
        onDismiss = { editDate = false },
        onPick = { editDate = false; onDate(it) }
    )
    val provisional = payment.id in syncState().pendingBills
    val status = payment.displayStatus()
    val statusColor = when (status) {
        FinancePaymentDisplayStatus.PAID -> FinanceIncome
        FinancePaymentDisplayStatus.OVERDUE -> FinanceExpense
        FinancePaymentDisplayStatus.TODAY -> com.sk.app.ui.finance.FinanceAccent
        FinancePaymentDisplayStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
        FinancePaymentDisplayStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    FinanceCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = payment.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = FinancePeriod.dayTitle(FinancePeriod.toLocalDate(payment.dueDate)) +
                            " · ${status.title}" + if (provisional) " · ожидает отправки" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColor
                    )
                    payment.categoryName?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = FinanceMoney.format(payment.amountMinor, currency),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.TextButton(onClick = { editAmount = true }) { Text("Изменить сумму") }
                androidx.compose.material3.TextButton(onClick = { editDate = true }) { Text("Перенести") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (payment.status == FinancePaymentStatus.PAID.key) {
                    OutlinedButton(onClick = onUnmarkPaid, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Undo, contentDescription = null)
                        Text("  Отменить оплату")
                    }
                } else {
                    OutlinedButton(onClick = onMarkPaid, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Check, contentDescription = null)
                        Text("  Оплачено")
                    }
                    if (payment.status == FinancePaymentStatus.PENDING.key) {
                        OutlinedButton(onClick = onSkip, modifier = Modifier.weight(1f)) {
                            Text("Пропустить")
                        }
                    }
                }
            }
        }
    }
}

/** Строка шаблона регулярного платежа. */
@Composable
private fun FinanceTemplateRow(
    name: String,
    amountMinor: Long,
    currency: String,
    periodTitle: String,
    dayTitle: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    androidx.compose.material3.Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = null,
                tint = if (isActive) FinanceAccent else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$periodTitle · $dayTitle" + if (isActive) "" else " · на паузе",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = FinanceMoney.format(amountMinor, currency),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
