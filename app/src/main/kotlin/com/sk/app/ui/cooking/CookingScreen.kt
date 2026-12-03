package com.sk.app.ui.cooking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.data.db.entity.ActiveTimerEntity
import com.sk.app.data.repo.SnapshotStep
import com.sk.app.domain.Money
import com.sk.app.domain.Units
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.skViewModel
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookingScreen(
    recipeId: Long,
    currency: String,
    onBack: () -> Unit
) {
    val viewModel = skViewModel(key = "cooking_$recipeId") { CookingViewModel(it, recipeId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var started by remember { mutableStateOf(false) }
    var showTimers by remember { mutableStateOf(false) }
    var showFinish by remember { mutableStateOf(false) }
    var showCustomTimer by remember { mutableStateOf(false) }
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            tick = System.currentTimeMillis()
            delay(1000)
        }
    }

    // Экран не гаснет во время приготовления — по настройке пользователя.
    val keepOn = state.keepScreenOn
    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    androidx.compose.runtime.DisposableEffect(keepOn) {
        val window = activity?.window
        if (keepOn) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    if (!started && !state.isActive) {
        CookingStartScreen(
            recipeId = recipeId,
            currency = currency,
            onBack = onBack,
            onStart = { servings -> viewModel.startSession(recipeId, servings) { started = true } }
        )
        return
    }

    val steps = state.snapshot?.steps.orEmpty()
    val currentIndex = state.currentStep.coerceIn(0, (steps.lastIndex).coerceAtLeast(0))
    val step = steps.getOrNull(currentIndex)

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        state.snapshot?.recipeName ?: "Приготовление",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "Шаг ${currentIndex + 1} из ${steps.size}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { showTimers = true }) {
                    Icon(Icons.Filled.Timer, contentDescription = "Таймеры")
                }
            }

            if (steps.isNotEmpty()) {
                LinearProgressIndicator(
                    progress = { (currentIndex + 1f) / steps.size },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                )
            }

            if (step != null) {
                Text(
                    step.title.ifBlank { "Шаг ${currentIndex + 1}" },
                    style = MaterialTheme.typography.headlineMedium,
                    fontSize = 28.sp
                )
                Text(
                    step.description,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp),
                    lineHeight = 28.sp
                )

                if (step.ingredients.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Нужно на этом шаге", style = MaterialTheme.typography.labelLarge)
                            step.ingredients.forEach { ingredient ->
                                Text(
                                    "• ${ingredient.name} — ${ingredient.quantity} ${Units.title(ingredient.unit)}",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                }

                if (step.timers.isNotEmpty()) {
                    Text("Таймеры шага", style = MaterialTheme.typography.labelLarge)
                    step.timers.forEach { timer ->
                        FilledTonalButton(
                            onClick = { viewModel.startTimer(timer, state.sessionId) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Filled.Timer, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("${timer.name} — ${formatSeconds(timer.durationSeconds)}")
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.previousStep() },
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
                ) { Text("Назад") }

                FilledTonalButton(
                    onClick = {
                        viewModel.toggleStepDone(currentIndex)
                        viewModel.nextStep()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
                ) { Text("Готово") }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.markAllDone() },
                    modifier = Modifier.weight(1f),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
                ) { Text("Все шаги") }
                Button(
                    onClick = { showFinish = true },
                    modifier = Modifier.weight(1f),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
                ) { Text("Завершить") }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showTimers) {
        ModalBottomSheet(onDismissRequest = { showTimers = false }) {
            TimerPanel(
                timers = state.timers,
                now = tick,
                currency = currency,
                onPause = { viewModel.pauseTimer(it) },
                onResume = { viewModel.resumeTimer(it) },
                onStop = { viewModel.stopTimer(it) },
                onAdd30 = { viewModel.addTime(it, 30) },
                onAdd60 = { viewModel.addTime(it, 60) },
                onAdd300 = { viewModel.addTime(it, 300) },
                onDelete = { viewModel.deleteTimer(it) },
                onCustom = { showCustomTimer = true },
                onDismiss = { showTimers = false }
            )
        }
    }

    if (showCustomTimer) {
        CustomTimerDialog(
            onConfirm = { name, minutes ->
                viewModel.createCustomTimer(name, minutes, state.sessionId)
                showCustomTimer = false
            },
            onDismiss = { showCustomTimer = false }
        )
    }

    if (showFinish) {
        AlertDialog(
            onDismissRequest = { showFinish = false },
            title = { Text("Завершить приготовление?") },
            text = { Text("Прогресс сеанса будет закрыт, активные таймеры остановлены.") },
            confirmButton = {
                TextButton(onClick = {
                    showFinish = false
                    state.timers.forEach { viewModel.stopTimer(it.id) }
                    viewModel.finishSession()
                    onBack()
                }) { Text("Завершить") }
            },
            dismissButton = { TextButton(onClick = { showFinish = false }) { Text("Продолжить") } }
        )
    }
}

@Composable
private fun TimerPanel(
    timers: List<ActiveTimerEntity>,
    now: Long,
    currency: String,
    onPause: (Long) -> Unit,
    onResume: (Long) -> Unit,
    onStop: (Long) -> Unit,
    onAdd30: (Long) -> Unit,
    onAdd60: (Long) -> Unit,
    onAdd300: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onCustom: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Активные таймеры", style = MaterialTheme.typography.titleMedium)
        if (timers.isEmpty()) {
            Text(
                "Таймеров пока нет. Запустите таймер шага или создайте свой.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        timers.forEach { timer ->
            val remaining = if (timer.state == "running") {
                (((timer.endsAt ?: now) - now).coerceAtLeast(0L) + 999) / 1000L
            } else {
                timer.remainingSeconds.toLong()
            }
            Card(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(timer.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            formatSeconds(remaining.toInt()),
                            style = MaterialTheme.typography.headlineSmall,
                            color = if (timer.state == "running") MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalIconButton(onClick = {
                            if (timer.state == "running") onPause(timer.id) else onResume(timer.id)
                        }) {
                            Icon(
                                if (timer.state == "running") Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (timer.state == "running") "Пауза" else "Продолжить"
                            )
                        }
                        TextButton(onClick = { onAdd30(timer.id) }) { Text("+30с") }
                        TextButton(onClick = { onAdd60(timer.id) }) { Text("+1м") }
                        TextButton(onClick = { onAdd300(timer.id) }) { Text("+5м") }
                        IconButton(onClick = { onStop(timer.id) }) {
                            Icon(Icons.Filled.Stop, contentDescription = "Остановить")
                        }
                        IconButton(onClick = { onDelete(timer.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Удалить")
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = onCustom, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Создать таймер")
        }
        TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Закрыть") }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun CustomTimerDialog(
    onConfirm: (String, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("Таймер") }
    var minutes by remember { mutableIntStateOf(5) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый таймер") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = minutes.toString(),
                    onValueChange = { minutes = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 },
                    label = { Text("Минут") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, minutes.coerceAtLeast(1)) }) { Text("Запустить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

/** Экран проверки перед стартом приготовления. */
@Composable
private fun CookingStartScreen(
    recipeId: Long,
    currency: String,
    onBack: () -> Unit,
    onStart: (Int) -> Unit
) {
    val detail = skViewModel(key = "cooking_check_$recipeId") { com.sk.app.ui.recipes.RecipeDetailViewModel(it, recipeId) }
    val state by detail.state.collectAsStateWithLifecycle()
    var servings by remember { mutableIntStateOf(state.baseServings.coerceAtLeast(1)) }

    LaunchedEffect(state.baseServings) {
        if (servings <= 0) servings = state.baseServings.coerceAtLeast(1)
    }

    Scaffold { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                    Text("Проверка перед началом", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(48.dp))
                }
            }
            item {
                SectionCard(title = "Количество порций") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(onClick = { if (servings > 1) servings-- }) { Text("−") }
                        Text("$servings", style = MaterialTheme.typography.headlineSmall)
                        OutlinedButton(onClick = { servings++ }) { Text("+") }
                    }
                    Text(
                        "Ингредиенты и себестоимость пересчитаются под выбранное количество порций.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item {
                SectionCard(title = "Ингредиенты (${state.ingredients.size})") {
                    state.ingredients.forEach { ingredient ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "• ${ingredient.name} — ${ingredient.quantity.toPlainString()} ${ingredient.unitTitle}",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                if (ingredient.hasPrice) Money.format(ingredient.cost, currency) else "нет цены",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ingredient.hasPrice) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    if (!state.isCostComplete) {
                        Text(
                            "Часть ингредиентов без цены — расчёт будет неполным, но приготовить можно.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
            item {
                SectionCard(title = "Продукты") {
                    val withoutProduct = state.ingredients.filter { it.productId == null }
                    if (withoutProduct.isEmpty()) {
                        Text(
                            "Все ингредиенты привязаны к базе продуктов.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        Text(
                            "Без привязки к продукту: " +
                                withoutProduct.joinToString(", ") { it.name },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item {
                Button(
                    onClick = { onStart(servings) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
                ) { Text("Начать приготовление") }
            }
        }
    }
}

/** Формат времени: 125 → «2:05». */
internal fun formatSeconds(seconds: Int): String {
    val minutes = seconds / 60
    val rest = seconds % 60
    return String.format(Locale.getDefault(), "%d:%02d", minutes, rest)
}
