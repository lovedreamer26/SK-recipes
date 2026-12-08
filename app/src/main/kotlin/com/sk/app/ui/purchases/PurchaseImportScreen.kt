package com.sk.app.ui.purchases

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.data.import.DuplicateResolution
import com.sk.app.data.import.ImportStatus
import com.sk.app.ui.common.skViewModel

/**
 * Импорт товара по ссылке.
 *
 * Экран показывает состояние загрузки, черновик с доступными данными при
 * неудаче и кнопку повторной попытки. Ссылка не теряется: пользователю не
 * нужно копировать её заново.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseImportScreen(
    initialLink: String? = null,
    onBack: () -> Unit,
    onImported: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: PurchaseImportViewModel = skViewModel {
        PurchaseImportViewModel(it.importEngine, it.purchases, it.imageDownloader)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val catalogs by viewModel.catalogs.collectAsStateWithLifecycle()
    val savedItemId by viewModel.savedItemId.collectAsStateWithLifecycle()

    var link by remember { mutableStateOf(initialLink.orEmpty()) }
    var catalogId by remember { mutableStateOf<Long?>(null) }
    var duplicateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialLink) {
        if (!initialLink.isNullOrBlank()) {
            link = initialLink
            viewModel.import(initialLink)
        }
    }

    // Карточка сохранена — открываем её. Идентификатор забирается один раз:
    // повторное открытие экрана не должно открывать карточку заново.
    LaunchedEffect(savedItemId) {
        val id = savedItemId ?: return@LaunchedEffect
        viewModel.consumeSavedItemId()
        onImported(id)
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Импорт товара") },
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "Вставьте ссылку на товар в магазине. Приложение само найдёт " +
                        "название, цену, фотографии и характеристики.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                Text(
                    text = "Поддерживаются Ozon, DNS и Авито. Ссылку можно прислать " +
                        "из меню «Поделиться» любого приложения.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    label = { Text("Ссылка на товар") },
                    placeholder = { Text("https://www.dns-shop.ru/product/…") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Button(
                    onClick = { viewModel.import(link) },
                    enabled = link.isNotBlank() && state !is ImportUiState.Loading && state !is ImportUiState.Saving,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Загрузить товар") }
            }

            when (val current = state) {
                is ImportUiState.Loading -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = "Загружаем карточку товара…",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                is ImportUiState.Saving -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator()
                            Text(text = "Сохраняем карточку и фотографии…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                is ImportUiState.Ready -> {
                    when (val status = current.result.status) {
                        is ImportStatus.Success -> {
                            item { Preview(current.result.draft?.title.orEmpty(), current.result.draft) }
                            item { CatalogPicker(catalogs, catalogId) { catalogId = it } }
                            item {
                                Button(
                                    onClick = {
                                        if (current.result.duplicate != null) duplicateDialog = true
                                        else {
                                            viewModel.save(catalogId)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Сохранить карточку") }
                            }
                        }

                        is ImportStatus.Partial -> {
                            item {
                                Surface(
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "Данные получены частично",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "Не удалось получить: ${status.missing.joinToString(", ")}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                            item { Preview(current.result.draft?.title.orEmpty(), current.result.draft) }
                            item { CatalogPicker(catalogs, catalogId) { catalogId = it } }
                            item {
                                Button(
                                    onClick = {
                                        if (current.result.duplicate != null) duplicateDialog = true
                                        else {
                                            viewModel.save(catalogId)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Сохранить черновик") }
                            }
                        }

                        is ImportStatus.Unavailable -> {
                            item { ErrorCard("Товар недоступен", status.message, link) }
                            item { RetryButton { viewModel.retry() } }
                        }

                        is ImportStatus.Unsupported -> {
                            item { ErrorCard("Магазин не поддерживается", status.shop, link) }
                            item { RetryButton { viewModel.retry() } }
                        }

                        is ImportStatus.RateLimited -> {
                            item {
                                ErrorCard(
                                    "Площадка ограничила запросы",
                                    status.message,
                                    link
                                )
                            }
                            item { RetryButton { viewModel.retry() } }
                        }

                        is ImportStatus.NetworkError -> {
                            item { ErrorCard("Ошибка интернет-соединения", status.message, link) }
                            item { RetryButton { viewModel.retry() } }
                        }

                        is ImportStatus.DataError -> {
                            item { ErrorCard("Ошибка получения данных", status.message, link) }
                            item { RetryButton { viewModel.retry() } }
                        }

                        // Загрузка сюда не доходит: состояние «готово» означает,
                        // что запрос уже завершён.
                        is ImportStatus.Loading -> Unit
                    }
                }

                is ImportUiState.Idle -> Unit
            }
        }
    }

    if (duplicateDialog) {
        val duplicate = (state as? ImportUiState.Ready)?.result?.duplicate
        AlertDialog(
            onDismissRequest = { duplicateDialog = false },
            title = { Text("Такой товар уже есть") },
            text = {
                Text(
                    text = "В разделе уже есть карточка «${duplicate?.title.orEmpty()}» " +
                        "(${duplicate?.reason?.title.orEmpty()})."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    duplicateDialog = false
                    viewModel.save(catalogId, DuplicateResolution.UPDATE_EXISTING)
                }) { Text("Обновить") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        duplicateDialog = false
                        viewModel.save(catalogId, DuplicateResolution.ADD_SEPARATE)
                    }) { Text("Добавить отдельно") }
                    TextButton(onClick = { duplicateDialog = false }) { Text("Отмена") }
                }
            }
        )
    }
}

/** Предпросмотр найденного товара. */
@Composable
private fun Preview(title: String, draft: com.sk.app.data.import.ImportedProduct?) {
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PurchaseRemotePhoto(url = draft?.mainImageUrl, modifier = Modifier.size(72.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title.ifBlank { "Без названия" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = draft?.price?.formatPrice().orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = draft?.shopName.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val condition = draft?.condition?.takeIf { it.isNotBlank() }
                val warranty = draft?.warranty?.takeIf { it.isNotBlank() }
                if (condition != null || warranty != null) {
                    Text(
                        text = listOfNotNull(condition?.let { "Состояние: $it" }, warranty?.let { "Гарантия: $it" })
                            .joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (draft != null && draft.characteristics.isNotEmpty()) {
                    Text(
                        text = "Характеристик: ${draft.characteristics.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** Выбор каталога для сохранения. */
@Composable
private fun CatalogPicker(
    catalogs: List<com.sk.app.domain.PurchaseCatalog>,
    selected: Long?,
    onSelect: (Long?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = "Каталог", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilterChip(
                    selected = selected == null,
                    onClick = { onSelect(null) },
                    label = { Text("Нераспределённые") }
                )
            }
            items(catalogs, key = { it.id }) { catalog ->
                FilterChip(
                    selected = selected == catalog.id,
                    onClick = { onSelect(catalog.id) },
                    label = { Text(catalog.title) }
                )
            }
        }
    }
}

/** Сообщение об ошибке с сохранённой ссылкой. */
@Composable
private fun ErrorCard(title: String, message: String, link: String) {
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            if (message.isNotBlank()) {
                Text(text = message, style = MaterialTheme.typography.bodyMedium)
            }
            if (link.isNotBlank()) {
                Text(
                    text = "Ссылка сохранена: $link",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Кнопка повторной попытки. */
@Composable
private fun RetryButton(onRetry: () -> Unit) {
    Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
        Text("Повторить попытку")
    }
}
