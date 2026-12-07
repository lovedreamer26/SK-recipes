package com.sk.app.ui.purchases

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import com.sk.app.domain.PurchasePriority
import com.sk.app.domain.PurchaseStatus
import com.sk.app.ui.common.skViewModel

/**
 * Создание и правка карточки вручную.
 *
 * Ручное создание — дополнительный способ: импорт по ссылке остаётся
 * основным.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseEditorScreen(
    itemId: Long?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: PurchaseEditorViewModel = skViewModel { PurchaseEditorViewModel(it.purchases) }
    val catalogs by viewModel.catalogs.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()

    var title by remember { mutableStateOf("") }
    var shop by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("RUB") }
    var status by remember { mutableStateOf(PurchaseStatus.PLANNING) }
    var priority by remember { mutableStateOf(PurchasePriority.MEDIUM) }
    var budget by remember { mutableStateOf("") }
    var desired by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }
    var comment by remember { mutableStateOf("") }
    var favorite by remember { mutableStateOf(false) }
    var catalogId by remember { mutableStateOf<Long?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(itemId) {
        if (itemId != null && itemId > 0) {
            viewModel.load(itemId)
            loaded = true
        }
    }
    LaunchedEffect(saved) {
        if (saved) onSaved()
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(if (itemId != null && itemId > 0) "Правка карточки" else "Новая покупка") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedTextField(
                    value = shop,
                    onValueChange = { shop = it },
                    label = { Text("Магазин") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Ссылка") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = price,
                        onValueChange = { price = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text("Цена") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = currency,
                        onValueChange = { currency = it.take(8) },
                        label = { Text("Валюта") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                Text(text = "Каталог", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = catalogId == null,
                            onClick = { catalogId = null },
                            label = { Text("Нераспределённые") }
                        )
                    }
                    items(catalogs, key = { it.id }) { catalog ->
                        FilterChip(
                            selected = catalogId == catalog.id,
                            onClick = { catalogId = catalog.id },
                            label = { Text(catalog.title) }
                        )
                    }
                }
            }
            item {
                Text(text = "Статус", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PurchaseStatus.entries.toList(), key = { it.code }) { option ->
                        FilterChip(
                            selected = status == option,
                            onClick = { status = option },
                            label = { Text(option.title) }
                        )
                    }
                }
            }
            item {
                Text(text = "Приоритет", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PurchasePriority.entries.toList(), key = { it.code }) { option ->
                        FilterChip(
                            selected = priority == option,
                            onClick = { priority = option },
                            label = { Text(option.title) }
                        )
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = budget,
                        onValueChange = { budget = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text("Бюджет") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = desired,
                        onValueChange = { desired = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text("Желаемая цена") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it.filter(Char::isDigit).take(4) },
                    label = { Text("Количество") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Личный комментарий") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Избранное", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = favorite, onCheckedChange = { favorite = it })
                }
            }
            item {
                androidx.compose.material3.Button(
                    onClick = {
                        viewModel.save(
                            title = title.trim().ifBlank { "Без названия" },
                            shopName = shop.trim(),
                            url = url.trim(),
                            price = price.trim().replace(',', '.').toBigDecimalOrNull(),
                            currency = currency.trim().ifBlank { "RUB" },
                            catalogId = catalogId,
                            status = status,
                            priority = priority,
                            plannedDate = null,
                            plannedBudget = budget.trim().replace(',', '.').toBigDecimalOrNull(),
                            desiredPrice = desired.trim().replace(',', '.').toBigDecimalOrNull(),
                            quantity = quantity.toIntOrNull() ?: 1,
                            comment = comment.trim(),
                            isFavorite = favorite
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Сохранить") }
            }
        }
    }
}
