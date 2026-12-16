package com.sk.app.ui.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import com.sk.app.domain.FinancePaymentPeriod
import com.sk.app.domain.FinancePeriod
import com.sk.app.ui.common.skViewModel
import java.time.LocalDate

/**
 * Карточка обязательного платежа.
 *
 * Здесь задаётся правило повторения: ежемесячно, еженедельно, ежегодно или
 * разово. Платёж на отсутствующий день месяца приходится на последний день
 * этого месяца.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinancePaymentEditorScreen(
    templateId: Long?,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val viewModel = skViewModel(key = "finance-payment-editor-$templateId") {
        FinancePaymentEditorViewModel(it, templateId)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var confirmDelete by remember { mutableStateOf(false) }
    var showDate by remember { mutableStateOf(false) }
    var showCategories by remember { mutableStateOf(false) }
    var showPeriod by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.id == null) "Новый платёж" else "Платёж") },
                navigationIcon = { FinanceBackButton(onBack) }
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
            OutlinedTextField(
                value = state.name,
                onValueChange = viewModel::setName,
                label = { Text("Название") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = state.amount,
                onValueChange = viewModel::setAmount,
                label = { Text("Сумма") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = { showCategories = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Категория: " + (state.categories.firstOrNull { it.id == state.categoryId }?.name ?: "не выбрана")
                )
            }
            OutlinedButton(
                onClick = { showPeriod = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Периодичность: ${state.period.title}")
            }
            OutlinedButton(
                onClick = { showDate = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Дата начала: " + FinancePeriod.dayTitle(state.startDate))
            }
            if (state.period == FinancePaymentPeriod.MONTHLY) {
                OutlinedButton(
                    onClick = {
                        viewModel.setDayOfMonth(state.dayOfMonth % 31 + 1)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("День оплаты: ${state.dayOfMonth}")
                }
                Text(
                    text = "Если в месяце нет ${state.dayOfMonth} числа, платёж придётся " +
                        "на последний день месяца.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (state.period == FinancePaymentPeriod.WEEKLY) {
                OutlinedButton(
                    onClick = {
                        viewModel.setDayOfWeek(state.dayOfWeek % 7 + 1)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("День недели: ${state.dayOfWeek}")
                }
            }
            OutlinedTextField(
                value = state.comment,
                onValueChange = viewModel::setComment,
                label = { Text("Комментарий") },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Напоминание",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "За ${state.remindDaysBefore} дн. до срока",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.remindEnabled,
                    onCheckedChange = viewModel::setRemindEnabled
                )
            }
            if (state.remindEnabled) {
                OutlinedButton(
                    onClick = { viewModel.setRemindDays(state.remindDaysBefore % 7 + 1) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Напоминать за ${state.remindDaysBefore} дн.")
                }
            }

            FinanceWideButton(
                text = "Сохранить",
                onClick = { viewModel.save(onSaved) }
            )

            if (state.id != null) {
                OutlinedButton(
                    onClick = { viewModel.pause() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Приостановить повторение") }
                OutlinedButton(
                    onClick = { viewModel.resume() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Возобновить повторение") }
                OutlinedButton(
                    onClick = { viewModel.stop() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Прекратить повторение") }
                OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Удалить шаблон")
                }
            }
        }
    }

    if (confirmDelete) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить шаблон?") },
            text = { Text("Неоплаченные экземпляры будут удалены. Оплаченные останутся в истории.") },
            confirmButton = { OutlinedButton(onClick = { confirmDelete = false; viewModel.deleteTemplate(onSaved) }) { Text("Удалить") } },
            dismissButton = { OutlinedButton(onClick = { confirmDelete = false }) { Text("Отмена") } }
        )
    }

    if (showDate) {
        FinanceDatePickerDialog(
            initial = state.startDate,
            onDismiss = { showDate = false },
            onPick = viewModel::setStartDate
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

    if (showPeriod) {
        FinanceChoiceDialog(
            title = "Периодичность",
            items = FinancePaymentPeriod.entries.toList(),
            selected = state.period,
            label = { it.title },
            onDismiss = { showPeriod = false },
            onPick = viewModel::setPeriod
        )
    }
}
