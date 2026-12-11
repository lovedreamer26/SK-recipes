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
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.FinanceMoney
import com.sk.app.domain.FinancePeriod
import com.sk.app.ui.common.skViewModel
import java.time.LocalDate

/**
 * Планы бюджета: список и создание нового плана.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceBudgetScreen(
    onBack: () -> Unit,
    onOpenPlan: (Long) -> Unit
) {
    val viewModel = skViewModel { FinanceBudgetViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var showCreate by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Планирование бюджета") },
                navigationIcon = { FinanceBackButton(onBack) }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreate = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Новый план")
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
                Text(
                    text = "Планирование не трогает реальные средства: это отдельный расчёт " +
                        "распределения денег. Фактические расходы берутся из журнала операций.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (state.plans.isEmpty()) {
                item {
                    FinanceEmptyState(
                        title = "Планов пока нет",
                        message = "Создайте план: бюджет на месяц, до зарплаты, отпуск или крупная покупка."
                    )
                }
            } else {
                items(state.plans, key = { it.id }) { plan ->
                    FinancePlanRow(
                        name = plan.name,
                        description = plan.description,
                        period = FinancePeriod.dayTitleShort(FinancePeriod.toLocalDate(plan.startDate)) +
                            " — " + FinancePeriod.dayTitleShort(FinancePeriod.toLocalDate(plan.endDate)),
                        amountMinor = plan.initialAmountMinor + plan.expectedIncomeMinor,
                        isArchived = plan.isArchived,
                        onOpen = { onOpenPlan(plan.id) },
                        onDuplicate = { viewModel.duplicate(plan.id) },
                        onArchive = { viewModel.archive(plan.id, !plan.isArchived) },
                        onDelete = { deleteTarget = plan.id }
                    )
                }
            }
        }
    }

    if (showCreate) {
        FinancePlanEditorDialog(
            onDismiss = { showCreate = false },
            onSave = { name, description, start, end, initial, expected ->
                viewModel.create(name, description, start, end, initial, expected) { id ->
                    showCreate = false
                    onOpenPlan(id)
                }
            }
        )
    }

    deleteTarget?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Удалить план?") },
            text = { Text("План и его статьи будут удалены. Операции в кошельке не изменятся.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(id)
                    deleteTarget = null
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun FinancePlanRow(
    name: String,
    description: String,
    period: String,
    amountMinor: Long,
    isArchived: Boolean,
    onOpen: () -> Unit,
    onDuplicate: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    androidx.compose.material3.Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        onClick = onOpen
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = period + if (isArchived) " · в архиве" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (description.isNotBlank()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = FinanceMoney.format(amountMinor, "RUB"),
                style = MaterialTheme.typography.titleSmall,
                color = FinanceAccent
            )
            IconButton(onClick = onDuplicate) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Скопировать план")
            }
            IconButton(onClick = onArchive) {
                Icon(Icons.Filled.Archive, contentDescription = "В архив")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Удалить план")
            }
        }
    }
}

/** Создание плана: название, описание, период и суммы. */
@Composable
private fun FinancePlanEditorDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, LocalDate, LocalDate, Long, Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var start by remember { mutableStateOf(FinancePeriod.today().withDayOfMonth(1)) }
    var end by remember { mutableStateOf(FinancePeriod.today().withDayOfMonth(FinancePeriod.today().lengthOfMonth())) }
    var initial by remember { mutableStateOf("") }
    var expected by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showStart by remember { mutableStateOf(false) }
    var showEnd by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый план") },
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
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Описание") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = { showStart = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Начало: " + FinancePeriod.dayTitle(start))
                }
                OutlinedButton(onClick = { showEnd = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Окончание: " + FinancePeriod.dayTitle(end))
                }
                OutlinedTextField(
                    value = initial,
                    onValueChange = { initial = it },
                    label = { Text("Начальные средства") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = expected,
                    onValueChange = { expected = it },
                    label = { Text("Ожидаемые доходы") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isBlank()) {
                    error = "Введите название плана"
                } else {
                    onSave(
                        name.trim(),
                        description.trim(),
                        start,
                        end,
                        FinanceMoney.parse(initial) ?: 0L,
                        FinanceMoney.parse(expected) ?: 0L
                    )
                }
            }) { Text("Создать") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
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
