package com.sk.app.ui.finance

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sk.app.domain.FinanceMoney
import com.sk.app.domain.FinancePeriod
import com.sk.app.domain.FinanceWalletSourceKind
import java.time.LocalDate
import java.time.YearMonth

/** Акцент раздела «Финансы». */
val FinanceAccent = Color(0xFF2E9E6B)

/** Цвет дохода. */
val FinanceIncome = Color(0xFF2E9E6B)

/** Цвет расхода. */
val FinanceExpense = Color(0xFFC4562A)

/** Иконка категории расхода по её ключу. */
fun financeIcon(key: String): ImageVector = when (key) {
    "grocery" -> Icons.Filled.ShoppingCart
    "transport" -> Icons.Filled.DirectionsBus
    "entertainment" -> Icons.Filled.Movie
    "health" -> Icons.Filled.Favorite
    "shopping" -> Icons.Filled.ShoppingBag
    "housing" -> Icons.Filled.Home
    "cafe" -> Icons.Filled.LocalCafe
    "utilities" -> Icons.Filled.Bolt
    "subscriptions" -> Icons.Filled.Subscriptions
    "credit" -> Icons.Filled.CreditCard
    "gifts" -> Icons.Filled.CardGiftcard
    "other" -> Icons.Filled.MoreHoriz
    "wallet" -> Icons.Filled.AccountBalanceWallet
    else -> Icons.Filled.Receipt
}

/** Иконка источника кошелька по его виду. */
fun financeWalletSourceIcon(kind: FinanceWalletSourceKind): ImageVector = when (kind) {
    FinanceWalletSourceKind.CASH -> Icons.Filled.Payments
    FinanceWalletSourceKind.CARD -> Icons.Filled.CreditCard
    FinanceWalletSourceKind.ELECTRONIC -> Icons.Filled.AccountBalanceWallet
    FinanceWalletSourceKind.BANK -> Icons.Filled.AccountBalance
    FinanceWalletSourceKind.OTHER -> Icons.Filled.Savings
}

/** Ключи иконок, которые пользователь может выбрать для своей категории. */
val FinanceCategoryIcons = listOf(
    "receipt", "grocery", "transport", "entertainment", "health", "shopping",
    "housing", "cafe", "utilities", "subscriptions", "credit", "gifts",
    "other", "wallet"
)

/** Палитра для своей категории. */
val FinanceCategoryColors = listOf(
    0xFF2E9E6B, 0xFF3F7FD1, 0xFF7A5AF8, 0xFFE05263, 0xFFE07B39,
    0xFF859477, 0xFFBCA578, 0xFF2F8F83, 0xFF9C6ADE, 0xFFC4562A,
    0xFFD2547E, 0xFF6C6F72, 0xFF00897B, 0xFF546E7A
)

/**
 * Карточка с заголовком — общая для всех экранов раздела.
 */
@Composable
fun FinanceCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (title != null || trailing != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (title != null) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    trailing?.invoke()
                }
            }
            content()
        }
    }
}

/**
 * Сумма крупным шрифтом — так показан баланс и итоги месяца.
 */
@Composable
fun FinanceAmount(
    amountMinor: Long,
    currency: String,
    modifier: Modifier = Modifier,
    negative: Boolean = false,
    withSign: Boolean = false
) {
    val sign = when {
        negative -> "−"
        withSign -> "+"
        else -> ""
    }
    Text(
        text = sign + FinanceMoney.format(amountMinor, currency),
        style = MaterialTheme.typography.headlineMedium,
        color = if (negative) FinanceExpense else MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    )
}

/** Подпись с числом: «48 500 ₽». */
@Composable
fun FinanceAmountLabel(
    amountMinor: Long,
    currency: String,
    modifier: Modifier = Modifier,
    negative: Boolean = false
) {
    Text(
        text = FinanceMoney.format(amountMinor, currency),
        style = MaterialTheme.typography.titleMedium,
        color = if (negative) FinanceExpense else MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    )
}

/**
 * Переключатель месяца и года.
 *
 * Заголовок открывает список: сначала год, потом месяцы выбранного года.
 */
@Composable
fun FinancePeriodSelector(
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    onYearChange: ((Int) -> Unit)? = null
) {
    var showPicker by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { onMonthChange(month.minusMonths(1)) }) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "Предыдущий месяц",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = FinancePeriod.monthTitle(month),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable { showPicker = true }
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )
        IconButton(onClick = { onMonthChange(month.plusMonths(1)) }) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Следующий месяц",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (showPicker) {
        FinanceMonthPickerDialog(
            month = month,
            onDismiss = { showPicker = false },
            onPick = {
                onMonthChange(it)
                showPicker = false
            },
            onYearChange = { year ->
                onYearChange?.invoke(year)
            }
        )
    }
}

/** Выбор года и месяца. */
@Composable
private fun FinanceMonthPickerDialog(
    month: YearMonth,
    onDismiss: () -> Unit,
    onPick: (YearMonth) -> Unit,
    onYearChange: ((Int) -> Unit)? = null
) {
    var year by remember { mutableStateOf(month.year) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выбор месяца") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { year-- }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Предыдущий год")
                    }
                    Text(
                        text = year.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.clickable { onYearChange?.invoke(year) }
                    )
                    IconButton(onClick = { year++ }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Следующий год")
                    }
                }
                val names = listOf(
                    "Янв", "Фев", "Мар", "Апр", "Май", "Июн",
                    "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек"
                )
                names.chunked(3).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { name ->
                            val index = names.indexOf(name)
                            val value = YearMonth.of(year, index + 1)
                            OutlinedButton(
                                onClick = { onPick(value) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(name, maxLines = 1)
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

/**
 * Календарь месяца.
 *
 * В каждой ячейке — день и сумма операций за него: доходы сверху, расходы
 * снизу.
 */
@Composable
fun FinanceCalendar(
    month: YearMonth,
    dailyIncome: Map<Int, Long>,
    dailyExpense: Map<Int, Long>,
    selectedDay: Int?,
    onSelectDay: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val firstDay = month.atDay(1)
    val leading = firstDay.dayOfWeek.value - 1
    val days = month.lengthOfMonth()
    val cells = leading + days
    val rows = (cells + 6) / 7

    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { title ->
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        for (row in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (column in 0 until 7) {
                    val cellIndex = row * 7 + column
                    val dayNumber = cellIndex - leading + 1
                    if (dayNumber in 1..days) {
                        val isSelected = dayNumber == selectedDay
                        val isToday = month == YearMonth.from(LocalDate.now()) &&
                            dayNumber == LocalDate.now().dayOfMonth
                        CalendarCell(
                            day = dayNumber,
                            incomeMinor = dailyIncome[dayNumber] ?: 0L,
                            expenseMinor = dailyExpense[dayNumber] ?: 0L,
                            isSelected = isSelected,
                            isToday = isToday,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectDay(dayNumber) }
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarCell(
    day: Int,
    incomeMinor: Long,
    expenseMinor: Long,
    isSelected: Boolean,
    isToday: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val background = when {
        isSelected -> FinanceAccent.copy(alpha = 0.18f)
        isToday -> MaterialTheme.colorScheme.surfaceVariant
        else -> Color.Transparent
    }
    Column(
        modifier = modifier
            .padding(2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = day.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
            color = if (isSelected) FinanceAccent else MaterialTheme.colorScheme.onSurface
        )
        if (incomeMinor > 0) {
            Text(
                text = FinanceMoney.formatCompact(incomeMinor),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                color = FinanceIncome,
                maxLines = 1
            )
        }
        if (expenseMinor > 0) {
            Text(
                text = FinanceMoney.formatCompact(expenseMinor),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                color = FinanceExpense,
                maxLines = 1
            )
        }
    }
}

/**
 * Столбиковая диаграмма.
 *
 * Графики рисуются на Canvas: отдельная библиотека ради двух картинок
 * приложению не нужна.
 */
@Composable
fun FinanceBarChart(
    values: List<Pair<String, Long>>,
    color: Color,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 140.dp
) {
    val maxValue = values.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            values.forEach { (label, value) ->
                val fraction = value.toFloat() / maxValue.toFloat()
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = if (value == 0L) "" else FinanceMoney.formatCompact(value, withSign = false),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((height - 26.dp) * fraction.coerceIn(0.02f, 1f))
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(color.copy(alpha = 0.85f))
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            values.forEach { (label, _) ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * Линейный график динамики остатка.
 */
@Composable
fun FinanceLineChart(
    values: List<Pair<String, Long>>,
    color: Color,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 140.dp
) {
    val maxValue = values.maxOfOrNull { it.second } ?: 0L
    val minValue = values.minOfOrNull { it.second } ?: 0L
    val span = (maxValue - minValue).coerceAtLeast(1L)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        if (values.isEmpty()) return@Canvas
        val step = if (values.size > 1) size.width / (values.size - 1) else size.width
        val points = values.mapIndexed { index, (_, value) ->
            val x = index * step
            val y = size.height * (1f - (value - minValue).toFloat() / span.toFloat())
            Offset(x, y)
        }
        val path = Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 4f, cap = StrokeCap.Round)
        )
        points.forEach { point ->
            drawCircle(color = color, radius = 6f, center = point)
        }
    }
}

/**
 * Горизонтальная доля: полоса «потрачено / осталось».
 */
@Composable
fun FinanceProgressBar(
    spentMinor: Long,
    totalMinor: Long,
    modifier: Modifier = Modifier,
    color: Color = FinanceExpense
) {
    val fraction = if (totalMinor <= 0) 0f else (spentMinor.toFloat() / totalMinor.toFloat()).coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(10.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(color)
        )
    }
}

/**
 * Кнопка-раздел: открывает подраздел раздела «Финансы».
 *
 * Плитки стоят по две в ряд, поэтому текст нельзя класть рядом с иконкой:
 * на такой ширине слова рвались посередине. Иконка с переходом стоят сверху,
 * а заголовок и подпись занимают всю ширину плитки.
 */
@Composable
fun FinanceTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = FinanceAccent
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.10f)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(accent.copy(alpha = 0.18f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = accent
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                minLines = 1,
                maxLines = 2
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                minLines = 1,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Значок «плюс» для дохода и «минус» для расхода. */
@Composable
fun FinanceDirectionIcon(isIncome: Boolean, modifier: Modifier = Modifier) {
    Icon(
        imageVector = if (isIncome) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
        contentDescription = null,
        tint = if (isIncome) FinanceIncome else FinanceExpense,
        modifier = modifier.size(18.dp)
    )
}

/** Кнопка «Назад» в верхней панели экрана раздела. */
@Composable
fun FinanceBackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
    }
}

/** Пустое состояние раздела. */
@Composable
fun FinanceEmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Category,
            contentDescription = null,
            tint = FinanceAccent.copy(alpha = 0.6f),
            modifier = Modifier.size(46.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        action?.invoke()
    }
}

/** Кнопка добавления в правом верхнем углу экрана. */
@Composable
fun FinanceAddButton(onClick: () -> Unit, description: String = "Добавить") {
    IconButton(onClick = onClick) {
        Icon(Icons.Filled.Add, contentDescription = description)
    }
}

/** Разделительная линия внутри карточки. */
@Composable
fun FinanceDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    )
}

/**
 * Подпись значения в паре «название — сумма».
 *
 * Подпись занимает свободное место и переносится по словам: иначе длинная
 * подпись налезала бы на значение.
 */
@Composable
fun FinanceLabeledValue(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = valueColor,
            modifier = Modifier.padding(start = 12.dp),
            textAlign = TextAlign.End,
            maxLines = 2
        )
    }
}

/** Кнопка-действие в конце списка. */
@Composable
fun FinanceWideButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Text(text)
    }
}
