package com.sk.app.ui.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.FinanceMoney
import com.sk.app.domain.FinancePeriod
import com.sk.app.domain.FinanceTransactionType
import com.sk.app.ui.common.skViewModel

/**
 * Карточка финансовой операции.
 *
 * Здесь же видно, откуда операция взялась: из обязательного платежа или из
 * списка покупок кухни. Исходную запись можно открыть прямо из этого экрана.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceTransactionScreen(
    transactionId: Long,
    onBack: () -> Unit,
    onOpenOrigin: (String, String?) -> Unit
) {
    val viewModel = skViewModel(key = "finance-transaction-$transactionId") {
        FinanceTransactionEditorViewModel(it, transactionId)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var showDate by remember { mutableStateOf(false) }
    var showCategories by remember { mutableStateOf(false) }
    var showSources by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (state.type) {
                            FinanceTransactionType.INCOME.key -> "Доход"
                            FinanceTransactionType.ADJUSTMENT.key -> "Корректировка"
                            else -> "Расход"
                        }
                    )
                },
                navigationIcon = { FinanceBackButton(onBack) },
                actions = {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Удалить операцию")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FinanceCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = FinanceMoney.format(FinanceMoney.parse(state.amount) ?: 0L, state.currency),
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (state.type == FinanceTransactionType.INCOME.key) FinanceIncome else FinanceExpense
                    )
                    Text(
                        text = if (state.id == null) "Дата и время фиксируются при сохранении"
                            else FinancePeriod.transactionTitle(FinancePeriod.startOfDay(state.date), state.createdAt),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (state.originTitle.isNotBlank() && state.originTitle != "Вручную") {
                        Text(
                            text = "Происхождение: ${state.originTitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    state.walletSourceName?.let { sourceName ->
                        Text(
                            text = "Источник кошелька: $sourceName",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.amount,
                onValueChange = viewModel::setAmount,
                label = { Text("Сумма") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (state.type == FinanceTransactionType.INCOME.key) {
                OutlinedButton(
                    onClick = { showSources = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Источник: " + (state.sources.firstOrNull { it.id == state.incomeSourceId }?.name ?: "не выбран")
                    )
                }
            } else {
                OutlinedButton(
                    onClick = { showCategories = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Категория: " + (state.categories.firstOrNull { it.id == state.categoryId }?.name ?: "не выбрана")
                    )
                }
            }

            if (state.id != null) OutlinedButton(onClick = { showDate = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Дата: " + FinancePeriod.dayTitle(state.date))
            }

            OutlinedTextField(
                value = state.comment,
                onValueChange = viewModel::setComment,
                label = { Text("Комментарий") },
                modifier = Modifier.fillMaxWidth()
            )

            FinanceWideButton(text = "Сохранить", onClick = { viewModel.save(onBack) })

            OutlinedButton(
                onClick = { onOpenOrigin(state.origin, null) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Перейти к исходной записи") }
        }
    }

    if (showDate) {
        FinanceDatePickerDialog(
            initial = state.date,
            onDismiss = { showDate = false },
            onPick = viewModel::setDate
        )
    }
    if (showCategories) {
        FinanceChoiceDialog(
            title = "Категория расхода",
            items = state.categories,
            selected = state.categories.firstOrNull { it.id == state.categoryId },
            label = { it.name },
            onDismiss = { showCategories = false },
            onPick = { viewModel.setCategory(it.id) }
        )
    }
    if (showSources) {
        FinanceChoiceDialog(
            title = "Источник дохода",
            items = state.sources,
            selected = state.sources.firstOrNull { it.id == state.incomeSourceId },
            label = { it.name },
            onDismiss = { showSources = false },
            onPick = { viewModel.setSource(it.id) }
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить операцию?") },
            text = {
                Text(
                    "Баланс кошелька пересчитается: доход отменяется, расход возвращает сумму."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete(onBack)
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Отмена") }
            }
        )
    }
}
