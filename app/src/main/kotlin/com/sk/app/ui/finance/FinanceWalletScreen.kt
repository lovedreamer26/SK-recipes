package com.sk.app.ui.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.FinanceMoney
import com.sk.app.domain.FinancePeriod
import com.sk.app.ui.common.skViewModel
import java.time.LocalDate

/**
 * Кошелёк: текущие средства, источники и история операций.
 *
 * Баланс считается из журнала, поэтому любое действие здесь сразу отражается
 * и в статистике. Текущие средства — это сумма всех источников кошелька.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceWalletScreen(
    onBack: () -> Unit,
    onOpenTransaction: (Long) -> Unit
) {
    val viewModel = skViewModel { FinanceWalletViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var dialog by remember { mutableStateOf<WalletDialogState>(WalletDialogState.None) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Кошелёк") },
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                FinanceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Текущие средства",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = FinanceMoney.format(state.balanceMinor, state.currency),
                            style = MaterialTheme.typography.displaySmall,
                            color = if (state.balanceMinor < 0) FinanceExpense else FinanceAccent
                        )
                        if (state.balanceMinor < 0) {
                            Text(
                                text = "Баланс отрицательный: расходы превысили поступления",
                                style = MaterialTheme.typography.bodySmall,
                                color = FinanceExpense
                            )
                        }
                        Text(
                            text = "Сумма всех источников кошелька",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Начальный баланс: " + FinanceMoney.format(
                                state.initialBalanceMinor,
                                state.currency
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.hasWallet) {
                            Text(
                                text = "Установлен на " + FinancePeriod.dayTitle(
                                    FinancePeriod.toLocalDate(state.initialBalanceDate)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                dialog = WalletDialogState.Amount(WalletAmountMode.TOP_UP, null)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Пополнить") }
                        OutlinedButton(
                            onClick = {
                                dialog = WalletDialogState.Amount(WalletAmountMode.WITHDRAW, null)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Списать") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { dialog = WalletDialogState.SourceEditor(null) },
                            modifier = Modifier.weight(1f)
                        ) { Text("+ Источник") }
                        OutlinedButton(
                            onClick = { dialog = WalletDialogState.Adjust },
                            modifier = Modifier.weight(1f)
                        ) { Text("Корректировка") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { dialog = WalletDialogState.Initial },
                            modifier = Modifier.weight(1f)
                        ) { Text("Начальный баланс") }
                    }
                }
            }

            item {
                FinanceCard(title = "Источники кошелька") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Деньги можно держать в разных источниках: наличные, карта, " +
                                "счёт в банке. Текущие средства — это их общая сумма.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        state.sources.forEach { source ->
                            FinanceWalletSourceRow(
                                source = source,
                                currency = state.currency,
                                onTopUp = {
                                    dialog = WalletDialogState.Amount(WalletAmountMode.TOP_UP, source.id)
                                },
                                onWithdraw = {
                                    dialog = WalletDialogState.Amount(WalletAmountMode.WITHDRAW, source.id)
                                },
                                onEdit = {
                                    dialog = WalletDialogState.SourceEditor(source)
                                }
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "История операций",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (state.transactions.isEmpty()) {
                item {
                    FinanceEmptyState(
                        title = "Операций пока нет",
                        message = "Пополните кошелёк или внесите доход — операция появится здесь."
                    )
                }
            } else {
                items(state.transactions, key = { it.id }) { transaction ->
                    FinanceTransactionRow(
                        transaction = transaction,
                        currency = state.currency,
                        onClick = { onOpenTransaction(transaction.id) },
                        onDelete = { viewModel.deleteTransaction(transaction.id) }
                    )
                }
            }
        }
    }

    when (val current = dialog) {
        WalletDialogState.None -> Unit

        is WalletDialogState.Amount -> FinanceWalletAmountDialog(
            title = if (current.mode == WalletAmountMode.TOP_UP) {
                "Пополнение кошелька"
            } else {
                "Списание из кошелька"
            },
            sources = state.sources,
            initialSourceId = current.sourceId,
            onDismiss = { dialog = WalletDialogState.None },
            onConfirm = { amount, sourceId ->
                if (current.mode == WalletAmountMode.TOP_UP) {
                    viewModel.topUp(amount, FinancePeriod.today(), "Пополнение кошелька", sourceId)
                } else {
                    viewModel.withdraw(amount, FinancePeriod.today(), "Списание из кошелька", sourceId)
                }
                dialog = WalletDialogState.None
            }
        )

        is WalletDialogState.SourceEditor -> FinanceWalletSourceDialog(
            source = current.source,
            onDismiss = { dialog = WalletDialogState.None },
            onSave = { name, kind ->
                val id = current.source?.id
                if (id == null) {
                    viewModel.addSource(name, kind)
                } else {
                    viewModel.updateSource(id, name, kind)
                }
                dialog = WalletDialogState.None
            },
            onDelete = current.source?.id?.let { id ->
                {
                    viewModel.deleteSource(id, current.source.name)
                    dialog = WalletDialogState.None
                }
            }
        )

        WalletDialogState.Adjust -> FinanceAmountDialog(
            title = "Корректировка баланса",
            allowNegative = true,
            onDismiss = { dialog = WalletDialogState.None },
            onConfirm = { amount ->
                viewModel.adjust(amount, FinancePeriod.today(), "Корректировка баланса")
                dialog = WalletDialogState.None
            }
        )

        WalletDialogState.Initial -> FinanceInitialBalanceDialog(
            currentMinor = state.initialBalanceMinor,
            currentDate = if (state.hasWallet) {
                FinancePeriod.toLocalDate(state.initialBalanceDate)
            } else {
                FinancePeriod.today()
            },
            currency = state.currency,
            onDismiss = { dialog = WalletDialogState.None },
            onConfirm = { amount, date ->
                viewModel.setInitialBalance(amount, date)
                dialog = WalletDialogState.None
            }
        )
    }
}

/**
 * Строка источника кошелька.
 *
 * Источник обычного кошелька создать нельзя: он есть всегда, поэтому в меню
 * у него нет пункта «Изменить».
 */
@Composable
private fun FinanceWalletSourceRow(
    source: FinanceWalletSourceUi,
    currency: String,
    onTopUp: () -> Unit,
    onWithdraw: () -> Unit,
    onEdit: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = financeWalletSourceIcon(source.kindType),
            contentDescription = null,
            tint = FinanceAccent,
            modifier = Modifier.size(28.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = source.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = FinanceMoney.format(source.balanceMinor, currency),
                style = MaterialTheme.typography.bodyMedium,
                color = if (source.balanceMinor < 0) {
                    FinanceExpense
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    Icons.Filled.MoreVert,
                    contentDescription = "Действия с источником",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Пополнить") },
                    onClick = {
                        menuOpen = false
                        onTopUp()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Списать") },
                    onClick = {
                        menuOpen = false
                        onWithdraw()
                    }
                )
                if (!source.isDefault) {
                    DropdownMenuItem(
                        text = { Text("Изменить") },
                        onClick = {
                            menuOpen = false
                            onEdit()
                        }
                    )
                }
            }
        }
    }
}

/** Строка операции журнала. */
@Composable
fun FinanceTransactionRow(
    transaction: FinanceTransactionUi,
    currency: String,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val author = syncState().authors[transaction.id]
    var confirmDelete by remember { mutableStateOf(false) }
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
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = transaction.comment.ifBlank {
                        when {
                            transaction.isIncome -> "Доход"
                            transaction.isAdjustment -> "Корректировка"
                            else -> "Расход"
                        }
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = buildString {
                        append(FinancePeriod.transactionTitle(transaction.date, transaction.createdAt))
                        author?.let { append(" · $it") }
                        transaction.walletSourceName?.let { append(" · $it") }
                        transaction.categoryName?.let { append(" · $it") }
                        transaction.incomeSourceName?.let { append(" · $it") }
                        if (transaction.origin != "manual") append(" · ${transaction.originTitle}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = (if (transaction.isIncome) "+" else if (transaction.isAdjustment) "" else "−") +
                    FinanceMoney.format(kotlin.math.abs(transaction.amountMinor), currency),
                style = MaterialTheme.typography.titleSmall,
                color = when {
                    transaction.isIncome -> FinanceIncome
                    transaction.amountMinor < 0 -> FinanceExpense
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
            if (onDelete != null) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Удалить операцию",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить операцию?") },
            text = {
                Text(
                    "Баланс кошелька будет пересчитан: доход отменяется, расход возвращает сумму."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete?.invoke()
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Отмена") }
            }
        )
    }
}

/** Что открыто в диалогах кошелька. */
private sealed interface WalletDialogState {
    data object None : WalletDialogState
    data class Amount(val mode: WalletAmountMode, val sourceId: Long?) : WalletDialogState
    data object Adjust : WalletDialogState
    data object Initial : WalletDialogState
    data class SourceEditor(val source: FinanceWalletSourceUi?) : WalletDialogState
}

/** Что делает диалог суммы: пополнение или списание. */
private enum class WalletAmountMode { TOP_UP, WITHDRAW }

/**
 * Диалог начального баланса.
 *
 * Дата нужна, чтобы операции, случившиеся раньше, не попали в кошелёк
 * повторно.
 */
@Composable
private fun FinanceInitialBalanceDialog(
    currentMinor: Long,
    currentDate: LocalDate,
    currency: String,
    onDismiss: () -> Unit,
    onConfirm: (Long, LocalDate) -> Unit
) {
    var amount by remember { mutableStateOf(FinanceMoney.format(currentMinor, currency).substringBefore(' ')) }
    var date by remember { mutableStateOf(currentDate) }
    var showDate by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Начальный баланс") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedTextField(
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
                    Text("Дата: " + FinancePeriod.dayTitle(date))
                }
                Text(
                    text = "Это сумма обычного кошелька. Операции раньше этой даты уже учтены " +
                        "в балансе и повторно не прибавляются — ни в кошельке, ни в источниках.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = FinanceMoney.parse(amount)
                if (parsed == null) {
                    error = "Введите сумму"
                } else {
                    onConfirm(parsed, date)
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
}
