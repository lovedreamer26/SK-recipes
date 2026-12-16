package com.sk.app.ui.finance

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.ui.common.skViewModel
import kotlinx.coroutines.launch

/**
 * Настройки раздела «Финансы»: валюта, напоминания, справочники и
 * экспорт с импортом данных раздела.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceSettingsScreen(
    onBack: () -> Unit,
    onOpenCategories: () -> Unit
) {
    val viewModel = skViewModel { FinanceSettingsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var showCurrency by remember { mutableStateOf(false) }
    var showNewSource by remember { mutableStateOf(false) }
    var showNewCategory by remember { mutableStateOf(false) }
    var confirmCurrency by remember { mutableStateOf<String?>(null) }
    var confirmImport by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = viewModel.exportTo(context, uri)
            snackbar.showSnackbar(result)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = viewModel.importFrom(context, uri)
            snackbar.showSnackbar(result)
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Настройки: финансы") },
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SyncEntry(compact = false) }
            item {
                FinanceCard(title = "Валюта") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Основная валюта раздела: ${state.currency}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedButton(
                            onClick = { showCurrency = true },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Изменить валюту") }
                        Text(
                            text = "Суммы не конвертируются: смена валюты лишь переобозначает " +
                                "уже сохранённые суммы.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                FinanceCard(title = "Напоминания") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Напоминать о платежах",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Уведомления приходят в день срока и раньше",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.notificationsEnabled,
                                onCheckedChange = viewModel::setNotifications
                            )
                        }
                        if (state.notificationsEnabled) {
                            OutlinedButton(
                                onClick = { viewModel.setRemindDays(state.remindDaysBefore % 7 + 1) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Напоминать за ${state.remindDaysBefore} дн. до срока") }
                        }
                    }
                }
            }

            item {
                FinanceCard(title = "Категории расходов") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Категорий: ${state.categories.size}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedButton(
                            onClick = onOpenCategories,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Управление категориями") }
                        OutlinedButton(
                            onClick = { showNewCategory = true },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Добавить категорию") }
                    }
                }
            }

            item {
                FinanceCard(title = "Источники дохода") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.sources.isEmpty()) {
                            Text(
                                text = "Источников пока нет",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        state.sources.forEach { source ->
                            Text(
                                text = source.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        OutlinedButton(
                            onClick = { showNewSource = true },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Добавить источник") }
                    }
                }
            }

            item {
                FinanceCard(title = "Данные раздела") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Операций в журнале: ${state.transactionsCount}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedButton(
                            onClick = { exportLauncher.launch("sk-finance.json") },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Экспорт данных раздела") }
                        OutlinedButton(
                            onClick = { confirmImport = true },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Импорт данных раздела") }
                        Text(
                            text = "Финансовые данные входят и в общую резервную копию приложения.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showCurrency) {
        FinanceChoiceDialog(
            title = "Основная валюта",
            items = listOf("RUB", "EUR", "USD", "SEK"),
            selected = state.currency,
            label = { it },
            onDismiss = { showCurrency = false },
            onPick = { code ->
                showCurrency = false
                viewModel.setCurrency(code, confirmed = false) {
                    confirmCurrency = code
                }
            }
        )
    }

    confirmCurrency?.let { code ->
        AlertDialog(
            onDismissRequest = { confirmCurrency = null },
            title = { Text("Сменить валюту на $code?") },
            text = {
                Text(
                    "Суммы не конвертируются: ${state.transactionsCount} записей получат " +
                        "новую подпись валюты. Отменить это нельзя."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setCurrency(code, confirmed = true) { }
                    confirmCurrency = null
                }) { Text("Сменить") }
            },
            dismissButton = {
                TextButton(onClick = { confirmCurrency = null }) { Text("Отмена") }
            }
        )
    }

    if (showNewSource) {
        FinanceTextDialog(
            title = "Новый источник дохода",
            label = "Название",
            onDismiss = { showNewSource = false },
            onConfirm = {
                viewModel.addSource(it)
                showNewSource = false
            }
        )
    }

    if (showNewCategory) {
        FinanceTextDialog(
            title = "Новая категория",
            label = "Название",
            onDismiss = { showNewCategory = false },
            onConfirm = {
                viewModel.addCategory(it)
                showNewCategory = false
            }
        )
    }

    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text("Импортировать данные раздела?") },
            text = {
                Text(
                    "Текущие финансовые данные будут заменены данными из файла. " +
                        "Резервная копия приложения при этом не затрагивается."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmImport = false
                    importLauncher.launch(arrayOf("application/json", "text/plain"))
                }) { Text("Выбрать файл") }
            },
            dismissButton = {
                TextButton(onClick = { confirmImport = false }) { Text("Отмена") }
            }
        )
    }
}
