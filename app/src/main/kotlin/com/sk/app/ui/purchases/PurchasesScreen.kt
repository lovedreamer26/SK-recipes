package com.sk.app.ui.purchases

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.ui.common.skViewModel

/**
 * Главный экран раздела «Покупки».
 *
 * Показывает сводку планируемых покупок, каталоги и четыре инструмента
 * раздела: запланированные покупки, сравнение, помощник ChatGPT и историю
 * покупок.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchasesScreen(
    onBack: () -> Unit,
    onOpenItems: (Long?) -> Unit,
    onOpenImport: () -> Unit,
    onOpenCreate: () -> Unit,
    onOpenCompare: () -> Unit,
    onOpenChatGpt: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenCatalogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: PurchasesViewModel = skViewModel { PurchasesViewModel(it.purchases) }
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val catalogs by viewModel.catalogs.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Покупки") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onOpenImport) {
                Icon(Icons.Filled.Add, contentDescription = "Добавить товар")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SummaryCard(
                    totals = summary.totalsByCurrency.mapValues { it.value.formatMoney() },
                    planned = summary.plannedCount,
                    priority = summary.priorityCount,
                    withoutPrice = summary.itemsWithoutPrice
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionTitle(text = "Каталоги")
                        Text(
                            text = "Управление",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(onClick = onOpenCatalogs)
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            CatalogChip(
                                title = "Все товары",
                                selected = false,
                                onClick = { onOpenItems(null) }
                            )
                        }
                        item {
                            CatalogChip(
                                title = "Нераспределённые",
                                selected = false,
                                onClick = { onOpenItems(UNASSIGNED_CATALOG) }
                            )
                        }
                        items(catalogs, key = { it.id }) { catalog ->
                            CatalogChip(
                                title = catalog.title,
                                selected = false,
                                onClick = { onOpenItems(catalog.id) }
                            )
                        }
                    }
                }
            }

            item { SectionTitle(text = "Инструменты") }

            item {
                ToolCard(
                    icon = Icons.Filled.ShoppingCart,
                    title = "Запланированные покупки",
                    description = "Карточки товаров, статусы, приоритеты и бюджет",
                    onClick = { onOpenItems(null) }
                )
            }

            item {
                ToolCard(
                    icon = Icons.Filled.CompareArrows,
                    title = "Сравнение товаров",
                    description = "Цели покупки и сравнительная таблица вариантов",
                    onClick = onOpenCompare
                )
            }

            item {
                ToolCard(
                    icon = Icons.Filled.AutoAwesome,
                    title = "Помощник ChatGPT",
                    description = "Подбор товара, сравнение и разбор характеристик",
                    onClick = onOpenChatGpt
                )
            }

            item {
                ToolCard(
                    icon = Icons.Filled.History,
                    title = "История покупок",
                    description = "Состоявшиеся покупки и история цен",
                    onClick = onOpenHistory
                )
            }

            item {
                ToolCard(
                    icon = Icons.Filled.Link,
                    title = "Добавить по ссылке",
                    description = "Карточка товара создаётся автоматически",
                    onClick = onOpenImport
                )
            }

            item {
                ToolCard(
                    icon = Icons.Filled.ShoppingBag,
                    title = "Создать вручную",
                    description = "Карточка без ссылки — на заметку или из головы",
                    onClick = onOpenCreate
                )
            }
        }
    }
}

/** Идентификатор псевдокаталога «Нераспределённые». */
const val UNASSIGNED_CATALOG = -1L

/** Сводка планируемых покупок. */
@Composable
private fun SummaryCard(
    totals: Map<String, String>,
    planned: Int,
    priority: Int,
    withoutPrice: Int
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Запланировано",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            if (totals.isEmpty()) {
                Text(
                    text = "Товаров пока нет",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            } else {
                totals.forEach { (currency, value) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = currency,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = value,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            Text(
                text = buildString {
                    append("Товаров: $planned")
                    append(" · приоритетных: $priority")
                    if (withoutPrice > 0) append(" · без цены: $withoutPrice")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

/** Каталог в виде «чипа». */
@Composable
private fun CatalogChip(
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

/** Карточка инструмента раздела. */
@Composable
private fun ToolCard(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
