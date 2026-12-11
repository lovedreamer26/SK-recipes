package com.sk.app.ui.finance

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sk.app.domain.FinanceMoney
import com.sk.app.domain.FinancePeriod
import com.sk.app.domain.FinanceWalletSourceKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Выбор даты.
 *
 * Дата операции — часть финансового журнала, поэтому выбирается явно, а не
 * берётся «сегодняшняя».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceDatePickerDialog(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
    title: String = "Дата"
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = FinancePeriod.toMillis(initial)
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        onPick(
                            Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
                        )
                    }
                    onDismiss()
                }
            ) { Text("Готово") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    ) {
        DatePicker(state = state, title = {
            Text(title, modifier = Modifier.fillMaxWidth())
        })
    }
}

/**
 * Ввод суммы.
 *
 * Отрицательное значение разрешено только там, где это осмысленно: в
 * корректировке баланса.
 */
@Composable
fun FinanceAmountDialog(
    title: String,
    initialAmount: String = "",
    allowNegative: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
    error: String? = null
) {
    var text by remember { mutableStateOf(initialAmount) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Сумма") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (allowNegative) {
                            KeyboardType.Text
                        } else {
                            KeyboardType.Decimal
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsed = com.sk.app.domain.FinanceMoney.parse(text)
                    if (parsed != null && (allowNegative || parsed > 0)) onConfirm(parsed)
                }
            ) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

/** Ввод названия. */
@Composable
fun FinanceTextDialog(
    title: String,
    initial: String = "",
    label: String = "Название",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (text.isNotBlank()) onConfirm(text.trim()) }
            ) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

/**
 * Выбор из списка: категория, источник дохода, период повторения.
 */
@Composable
fun <T> FinanceChoiceDialog(
    title: String,
    items: List<T>,
    selected: T?,
    label: (T) -> String,
    onDismiss: () -> Unit,
    onPick: (T) -> Unit,
    extra: (@Composable () -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                items.forEach { item ->
                    TextButton(
                        onClick = {
                            onPick(item)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = label(item),
                            modifier = Modifier.fillMaxWidth(),
                            color = if (item == selected) {
                                FinanceAccent
                            } else {
                                androidx.compose.material3.MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
                extra?.invoke()
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

/**
 * Выбор источника кошелька.
 *
 * Обычный кошелёк — тоже источник, поэтому в списке он стоит первым.
 */
@Composable
fun FinanceWalletSourcePicker(
    sources: List<FinanceWalletSourceUi>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = sources.firstOrNull { it.id == selectedId }
        ?: sources.firstOrNull { it.isDefault }

    Box {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selected?.name ?: "Обычный кошелёк",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            sources.forEach { source ->
                DropdownMenuItem(
                    text = { Text(source.name) },
                    onClick = {
                        onSelect(source.id)
                        expanded = false
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = financeWalletSourceIcon(source.kindType),
                            contentDescription = null
                        )
                    }
                )
            }
        }
    }
}

/**
 * Ввод суммы с выбором источника кошелька.
 *
 * Источник можно поменять прямо в диалоге: по умолчанию взят тот, из
 * которого действие было вызвано.
 */
@Composable
fun FinanceWalletAmountDialog(
    title: String,
    sources: List<FinanceWalletSourceUi>,
    initialSourceId: Long?,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long?) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var sourceId by remember { mutableStateOf(initialSourceId) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FinanceWalletSourcePicker(
                    sources = sources,
                    selectedId = sourceId,
                    onSelect = { sourceId = it }
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    label = { Text("Сумма") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsed = FinanceMoney.parse(text)
                    if (parsed == null) {
                        error = "Введите сумму"
                    } else {
                        onConfirm(parsed, sourceId)
                    }
                }
            ) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

/**
 * Создание и правка источника кошелька.
 *
 * Название уникально: два источника с одинаковым названием только путают.
 */
@Composable
fun FinanceWalletSourceDialog(
    source: FinanceWalletSourceUi?,
    onDismiss: () -> Unit,
    onSave: (String, FinanceWalletSourceKind) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by remember { mutableStateOf(source?.name ?: "") }
    var kind by remember { mutableStateOf(source?.kindType ?: FinanceWalletSourceKind.CASH) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (source == null) "Новый источник" else "Источник кошелька") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text("Название") },
                    placeholder = { Text("Наличные, Сбербанк…") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Вид источника",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FinanceWalletSourceKind.entries.forEach { option ->
                        FilterChip(
                            selected = kind == option,
                            onClick = { kind = option },
                            label = { Text(option.title) },
                            leadingIcon = {
                                Icon(
                                    imageVector = financeWalletSourceIcon(option),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isBlank()) {
                        error = "Введите название источника"
                    } else {
                        onSave(name.trim(), kind)
                    }
                }
            ) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Удалить", color = FinanceExpense)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        }
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить источник?") },
            text = {
                Text(
                    "Деньги источника не исчезнут: они перейдут в обычный кошелёк. " +
                        "Сумма всех источников останется прежней."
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
