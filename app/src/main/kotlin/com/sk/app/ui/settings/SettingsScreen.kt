package com.sk.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.sk.app.ui.personal.rememberPersonalAuthentication
import com.sk.app.BuildConfig
import com.sk.app.data.db.entity.RecipeCategoryEntity
import com.sk.app.data.settings.RecipeSort
import com.sk.app.data.settings.RecipeViewMode
import com.sk.app.data.settings.ThemeMode
import com.sk.app.data.update.UpdateState
import com.sk.app.domain.Money
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.appContainer
import com.sk.app.ui.common.skViewModel
import com.sk.app.ui.update.PulsingUpdateButton
import com.sk.app.ui.update.rememberReleaseOpener
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onPersonalStorage: () -> Unit = {}) {
    val viewModel = skViewModel { SettingsViewModel(it) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val recoveryFiles by viewModel.recoveryFiles.collectAsStateWithLifecycle()
    val container = appContainer()
    val updateState by container.updates.state.collectAsStateWithLifecycle()
    val openRelease = rememberReleaseOpener()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showCurrencyDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var newCategory by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<RecipeCategoryEntity?>(null) }
    var showSortDialog by remember { mutableStateOf(false) }

    var backupDialog by remember { mutableStateOf<String?>(null) }
    var backupPassword by remember { mutableStateOf("") }
    var keyForTransfer by remember { mutableStateOf<CharArray?>(null) }
    var awaitingSelection by remember { mutableStateOf(false) }
    var selectedRecovery by remember { mutableStateOf<String?>(null) }
    var confirmRecovery by remember { mutableStateOf<String?>(null) }
    val authenticate = rememberPersonalAuthentication { error ->
        keyForTransfer?.fill('\u0000'); keyForTransfer = null; awaitingSelection = false; selectedRecovery = null
        scope.launch { snackbar.showSnackbar(error) }
    }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        awaitingSelection = false
        val password = keyForTransfer
        keyForTransfer = null
        if (uri != null && password != null) viewModel.exportBackup(uri, password)
        else password?.fill('\u0000')
    }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        awaitingSelection = false
        val password = keyForTransfer
        keyForTransfer = null
        if (uri != null && password != null) viewModel.importBackup(uri, password)
        else password?.fill('\u0000')
    }
    val recoveryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val name = selectedRecovery; selectedRecovery = null; awaitingSelection = false
        if (name != null && uri != null) viewModel.exportRecovery(name, uri)
    }
    confirmRecovery?.let { name ->
        AlertDialog(onDismissRequest = { confirmRecovery = null }, title = { Text("Сохранить страховочную копию") },
            text = { Text("Страховочная копия хранится локально и не зашифрована. Экспортируйте её только в безопасное место.") },
            confirmButton = { TextButton(onClick = {
                confirmRecovery = null; selectedRecovery = name; awaitingSelection = true
                val launch: () -> Unit = { recoveryLauncher.launch(name) }
                if (container.personal.anyProtected()) authenticate(launch) else launch()
            }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { confirmRecovery = null }) { Text("Отмена") } })
    }
    DisposableEffect(Unit) { onDispose { keyForTransfer?.fill('\u0000') } }
    BackHandler(enabled = state.isBusy || awaitingSelection) {}
    if (backupDialog != null) {
        val exporting = backupDialog == "export"
        AlertDialog(
            onDismissRequest = { backupDialog = null; backupPassword = "" },
            title = { Text(if (exporting) "Общая резервная копия SK" else "Восстановление SK") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (exporting)
                        "Архив включает личные заметки, игры, работу и вложения. Пароль шифрует только блок личного пространства; остальные данные SK остаются незашифрованными. Без пароля весь архив читается свободно."
                    else "Импорт заменит данные SK. Старый архив без личного пространства оставит ваши личные записи без изменений. Если личный блок защищён паролем, укажите его.")
                    OutlinedTextField(
                        value = backupPassword, onValueChange = { backupPassword = it },
                        label = { Text("Пароль личного пространства (необязательно)") },
                        visualTransformation = PasswordVisualTransformation(), singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    keyForTransfer?.fill('\u0000')
                    keyForTransfer = backupPassword.toCharArray()
                    backupPassword = ""; backupDialog = null; awaitingSelection = true
                    val launch: () -> Unit = {
                        if (exporting) exportLauncher.launch("sk_backup_${System.currentTimeMillis()}.zip")
                        else importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    }
                    if (container.personal.anyProtected()) authenticate(launch) else launch()
                }) { Text(if (exporting && backupPassword.isEmpty()) "Без шифрования" else "Продолжить") }
            },
            dismissButton = { TextButton(onClick = { backupDialog = null; backupPassword = "" }) { Text("Отмена") } }
        )
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Настройки") }) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(title = "Личное пространство") {
                    Text("Личные записи входят в общую резервную копию SK. Здесь можно сохранить их отдельно.")
                    OutlinedButton(onClick = onPersonalStorage, modifier = Modifier.fillMaxWidth()) { Text("Хранилище и резервное копирование") }
                }
            }
            item {
                SectionCard(title = "Оформление") {
                    Text("Тема", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.settings.themeMode == ThemeMode.LIGHT,
                            onClick = { viewModel.setTheme(ThemeMode.LIGHT) },
                            label = { Text("Светлая") }
                        )
                        FilterChip(
                            selected = state.settings.themeMode == ThemeMode.DARK,
                            onClick = { viewModel.setTheme(ThemeMode.DARK) },
                            label = { Text("Тёмная") }
                        )
                        FilterChip(
                            selected = state.settings.themeMode == ThemeMode.SYSTEM,
                            onClick = { viewModel.setTheme(ThemeMode.SYSTEM) },
                            label = { Text("Системная") }
                        )
                    }
                    Text("Вид списка рецептов", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.settings.recipeViewMode == RecipeViewMode.CARDS,
                            onClick = { viewModel.setViewMode(RecipeViewMode.CARDS) },
                            label = { Text("Карточки") }
                        )
                        FilterChip(
                            selected = state.settings.recipeViewMode == RecipeViewMode.COMPACT,
                            onClick = { viewModel.setViewMode(RecipeViewMode.COMPACT) },
                            label = { Text("Компактный список") }
                        )
                    }
                    OutlinedButton(onClick = { showSortDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Сортировка по умолчанию: ${state.settings.sortField.title}")
                    }
                }
            }

            item {
                SectionCard(title = "Валюта") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                "Активная валюта: ${state.settings.activeCurrency}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (state.settings.customCurrency.isNotBlank()) {
                                Text(
                                    "Пользовательская: ${state.settings.customCurrency}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(onClick = { showCurrencyDialog = true }) { Text("Изменить") }
                    }
                    Text(
                        "Смена валюты не переводит уже введённые цены.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                SectionCard(title = "Приготовление") {
                    SwitchRow(
                        title = "Не выключать экран",
                        subtitle = "Только в активном режиме приготовления",
                        checked = state.settings.keepScreenOn,
                        onChange = viewModel::setKeepScreenOn
                    )
                    SwitchRow(
                        title = "Звук таймеров",
                        checked = state.settings.timerSound,
                        onChange = viewModel::setTimerSound
                    )
                    SwitchRow(
                        title = "Вибрация таймеров",
                        checked = state.settings.timerVibration,
                        onChange = viewModel::setTimerVibration
                    )
                    SwitchRow(
                        title = "Уведомления о таймерах",
                        checked = state.settings.timerNotifications,
                        onChange = viewModel::setTimerNotifications
                    )
                }
            }

            item {
                SectionCard(title = "Категории рецептов") {
                    state.recipeCategories.forEach { category ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(category.name, style = MaterialTheme.typography.bodyMedium)
                                if (!category.isCustom) {
                                    Text(
                                        "Предустановленная",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(onClick = { renameTarget = category }) { Text("Имя") }
                            IconButton(onClick = { viewModel.deleteRecipeCategory(category.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Удалить категорию")
                            }
                        }
                    }
                    Text(
                        "Удаление категории не удаляет связанные рецепты.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newCategory,
                            onValueChange = { newCategory = it },
                            label = { Text("Новая категория") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            if (newCategory.isNotBlank()) {
                                viewModel.addRecipeCategory(newCategory.trim())
                                newCategory = ""
                            }
                        }) {
                            Icon(Icons.Filled.Add, contentDescription = "Добавить категорию")
                        }
                    }
                }
            }

            item {
                SectionCard(title = "Категории продуктов") {
                    state.productCategories.forEach { category ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(category.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { viewModel.deleteProductCategory(category.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Удалить категорию")
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(title = "Данные") {
                    KeyValue("Рецептов", state.recipeCount.toString())
                    KeyValue("Продуктов", state.productCount.toString())
                    KeyValue("Списков покупок", state.listCount.toString())
                    KeyValue("Размер базы", formatSize(state.dbSizeBytes))
                    HorizontalDivider()
                    if (state.isBusy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !state.isBusy && !awaitingSelection,
                            onClick = { backupPassword = ""; backupDialog = "export" },
                            modifier = Modifier.weight(1f)
                        ) { Text("Экспорт") }
                        OutlinedButton(
                            enabled = !state.isBusy && !awaitingSelection,
                            onClick = { backupPassword = ""; backupDialog = "import" },
                            modifier = Modifier.weight(1f)
                        ) { Text("Импорт") }
                    }
                    Text(
                        "Общая копия включает данные SK, заметник, игры, рабочие пространства и вложения. Пароль защищает только личный блок.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (recoveryFiles.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Страховочные копии", style = MaterialTheme.typography.titleMedium)
                        Text("Сохраните нужную копию и выберите её при импорте.", style = MaterialTheme.typography.bodySmall)
                        recoveryFiles.take(10).forEach { name ->
                            val time = name.removePrefix("auto_before_restore_").substringBefore('_').substringBefore('.').toLongOrNull()
                            OutlinedButton(enabled = !state.isBusy && !awaitingSelection, onClick = { confirmRecovery = name }, modifier = Modifier.fillMaxWidth()) {
                                Text(time?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) } ?: name)
                            }
                        }
                    }
                    OutlinedButton(
                        enabled = !state.isBusy && !awaitingSelection,
                        onClick = { showClearDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Очистить данные") }
                }
            }

            item {
                SectionCard(title = "О приложении") {
                    KeyValue("Название", "SK")
                    KeyValue("Версия", BuildConfig.VERSION_NAME)
                    KeyValue("Сборка", BuildConfig.VERSION_CODE.toString())
                    KeyValue("Данные", "только на устройстве")
                    KeyValue("Сеть", "только проверка обновлений")
                    HorizontalDivider()

                    // Кнопка появляется и мерцает, только когда вышла новая версия.
                    when (val current = updateState) {
                        is UpdateState.Available -> {
                            Text(
                                "Доступна версия ${current.release.version}: ${current.release.title}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            PulsingUpdateButton(
                                onClick = { openRelease(current.release) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        is UpdateState.UpToDate -> Text(
                            "Установлена актуальная версия.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        is UpdateState.Failed -> Text(
                            current.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        UpdateState.Checking -> Text(
                            "Проверка обновлений…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        UpdateState.Idle -> Text(
                            "Проверка обновлений выполняется при запуске приложения.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val result = container.updates.checkManually()
                                snackbar.showSnackbar(
                                    when (result) {
                                        is UpdateState.Available ->
                                            "Доступно обновление ${result.release.version}"
                                        is UpdateState.UpToDate -> "Установлена актуальная версия"
                                        is UpdateState.Failed -> result.message
                                        else -> "Проверка выполнена"
                                    }
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Проверить обновления") }
                }
            }
        }
    }

    if (showCurrencyDialog) {
        AlertDialog(
            onDismissRequest = { showCurrencyDialog = false },
            title = { Text("Валюта") },
            text = {
                Column {
                    Money.BUILT_IN_CURRENCIES.forEach { code ->
                        TextButton(
                            onClick = {
                                viewModel.setCurrency(code)
                                showCurrencyDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("$code (${Money.symbol(code)})", modifier = Modifier.fillMaxWidth()) }
                    }
                    HorizontalDivider()
                    var custom by remember { mutableStateOf(state.settings.customCurrency) }
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { custom = it.take(6) },
                        label = { Text("Своя валюта (код)") },
                        singleLine = true
                    )
                    TextButton(
                        onClick = {
                            if (Money.isValidCurrency(custom)) {
                                viewModel.setCustomCurrency(custom.trim().uppercase(Locale.ROOT))
                                showCurrencyDialog = false
                            }
                        }
                    ) { Text("Применить") }
                }
            },
            confirmButton = { TextButton(onClick = { showCurrencyDialog = false }) { Text("Закрыть") } }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Очистить основные данные SK?") },
            text = { Text("Рецепты, продукты, списки покупок и настройки будут удалены. Личное пространство сохраняется. Действие необратимо.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearData()
                    showClearDialog = false
                }) { Text("Очистить") }
            },
            dismissButton = { TextButton(onClick = { showClearDialog = false }) { Text("Отмена") } }
        )
    }

    renameTarget?.let { category ->
        var name by remember { mutableStateOf(category.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Переименовать категорию") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameRecipeCategory(category, name)
                    renameTarget = null
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Отмена") } }
        )
    }

    if (showSortDialog) {
        AlertDialog(
            onDismissRequest = { showSortDialog = false },
            title = { Text("Сортировка по умолчанию") },
            text = {
                Column {
                    RecipeSort.entries.forEach { option ->
                        TextButton(
                            onClick = {
                                viewModel.setSort(option, state.settings.sortAscending)
                                showSortDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(option.title, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSortDialog = false }) { Text("Закрыть") } }
        )
    }

    state.message?.let { text ->
        AlertDialog(
            onDismissRequest = { viewModel.clearMessage() },
            title = { Text("Готово") },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearMessage()
                    scope.launch { snackbar.showSnackbar(text) }
                }) { Text("Понятно") }
            }
        )
    }

    state.error?.let { text ->
        AlertDialog(
            onDismissRequest = { viewModel.clearMessage() },
            title = { Text("Ошибка") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { viewModel.clearMessage() }) { Text("Понятно") } }
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    subtitle: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun KeyValue(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes <= 0 -> "—"
    bytes < 1024 -> "$bytes Б"
    bytes < 1024 * 1024 -> "${bytes / 1024} КБ"
    else -> String.format(Locale.getDefault(), "%.1f МБ", bytes.toDouble() / (1024 * 1024))
}
