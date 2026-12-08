package com.sk.app.ui.leisure.watch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sk.app.data.tmdb.TmdbCollectionRef
import com.sk.app.domain.MediaFranchise
import com.sk.app.domain.MediaList
import com.sk.app.domain.MediaListProgressCalculator
import com.sk.app.domain.MediaTitle
import com.sk.app.domain.MediaWork
import com.sk.app.ui.common.EmptyState
import com.sk.app.ui.home.SectionAccents
import com.sk.app.ui.leisure.watchlist.MediaListRow
import kotlinx.coroutines.launch

/**
 * Подборки и кинофраншизы.
 *
 * Подборка — личный набор: обложка, описание, прогресс и порядок карточек,
 * заданный вручную. Франшиза — коллекция TMDB: её части собираются вместе.
 */
@Composable
fun WatchListsScreen(
    state: WatchUiState,
    viewModel: WatchViewModel,
    onOpenTitle: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var tab by remember { mutableStateOf(0) }
    var selectedList by remember { mutableStateOf<MediaList?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }

    if (selectedList != null) {
        val list = selectedList!!
        ListDetailScreen(
            list = list,
            members = state.listMembers[list.id].orEmpty(),
            onBack = { selectedList = null },
            onOpenTitle = onOpenTitle,
            onRemove = { viewModel.removeFromList(list.id, it) },
            onMove = { titleId, index -> viewModel.moveInList(list.id, titleId, index) },
            onAdd = { showPicker = true }
        )
        if (showPicker) {
            TitlePickerDialog(
                titles = state.titles.filter { title -> title.id !in (state.listMembers[list.id].orEmpty().map { it.id }) },
                onPick = { titleId ->
                    viewModel.addToList(list.id, titleId)
                    showPicker = false
                },
                onDismiss = { showPicker = false }
            )
        }
        return
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            if (tab == 0) {
                ExtendedFloatingActionButton(
                    onClick = { showCreate = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Новая подборка") }
                )
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Подборки") })
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Кинофраншизы") })
            }

            if (tab == 0) {
                ListsTab(
                    state = state,
                    onOpen = { selectedList = it },
                    onDelete = { viewModel.deleteList(it.id) }
                )
            } else {
                FranchisesTab(state = state, viewModel = viewModel, onOpenTitle = onOpenTitle)
            }
        }
    }

    if (showCreate) {
        CreateListDialog(
            onCreate = { name, description ->
                viewModel.createList(name, description)
                showCreate = false
            },
            onDismiss = { showCreate = false }
        )
    }
}

/** Список подборок. */
@Composable
private fun ListsTab(
    state: WatchUiState,
    onOpen: (MediaList) -> Unit,
    onDelete: (MediaList) -> Unit
) {
    if (state.lists.isEmpty()) {
        EmptyState(
            title = "Подборок пока нет",
            message = "Соберите свои наборы: «Лучшие sci-fi», «Посмотреть с друзьями» — " +
                "с обложкой, описанием и своим порядком карточек."
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(state.lists, key = { it.id }) { list ->
            ListRowCard(
                list = list,
                progress = MediaListProgressCalculator.compute(state.listMembers[list.id].orEmpty()),
                onClick = { onOpen(list) },
                onDelete = { onDelete(list) }
            )
        }
    }
}

/** Карточка подборки в списке. */
@Composable
private fun ListRowCard(
    list: MediaList,
    progress: com.sk.app.domain.MediaListProgress,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TmdbPoster(
                path = list.coverPath,
                title = list.name,
                modifier = Modifier.size(width = 58.dp, height = 87.dp),
                cornerRadius = 12.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = list.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (list.description.isNotBlank()) {
                    Text(
                        text = list.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = progress.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = SectionAccents.Leisure
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Удалить подборку")
            }
        }
    }
}

/** Содержимое подборки: карточки, порядок вручную, удаление. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ListDetailScreen(
    list: MediaList,
    members: List<MediaTitle>,
    onBack: () -> Unit,
    onOpenTitle: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onMove: (Long, Int) -> Unit,
    onAdd: () -> Unit
) {
    val progress = MediaListProgressCalculator.compute(members)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            androidx.compose.material3.TopAppBar(
                title = { Text(list.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onAdd) {
                        Icon(Icons.Filled.Add, contentDescription = "Добавить")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (list.description.isNotBlank()) {
                Text(
                    text = list.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            Text(
                text = progress.label,
                style = MaterialTheme.typography.labelMedium,
                color = SectionAccents.Leisure,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            if (members.isEmpty()) {
                EmptyState(
                    title = "Подборка пуста",
                    message = "Добавьте произведения из коллекции — порядок можно менять вручную."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(members, key = { it.id }) { title ->
                        val index = members.indexOf(title)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MediaListRow(
                                    title = title,
                                    onClick = { onOpenTitle(title.id) },
                                    modifier = Modifier.weight(1f)
                                )
                                Column {
                                    IconButton(
                                        onClick = { onMove(title.id, index - 1) },
                                        enabled = index > 0
                                    ) {
                                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Выше")
                                    }
                                    IconButton(
                                        onClick = { onMove(title.id, index + 1) },
                                        enabled = index < members.lastIndex
                                    ) {
                                        Icon(Icons.Filled.ArrowDownward, contentDescription = "Ниже")
                                    }
                                    IconButton(onClick = { onRemove(title.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Убрать из подборки")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Диалог создания подборки. */
@Composable
private fun CreateListDialog(onCreate: (String, String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая подборка") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Описание") },
                    minLines = 2
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name, description) },
                enabled = name.isNotBlank()
            ) { Text("Создать") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

/** Диалог выбора произведения из коллекции. */
@Composable
private fun TitlePickerDialog(
    titles: List<MediaTitle>,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить в подборку") },
        text = {
            if (titles.isEmpty()) {
                Text("В коллекции пока нет произведений.")
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    items(titles, key = { it.id }) { title ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(title.id) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = title.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
}

/** Кинофраншизы: поиск по TMDB и сохранённые франшизы. */
@Composable
private fun FranchisesTab(
    state: WatchUiState,
    viewModel: WatchViewModel,
    onOpenTitle: (Long) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<TmdbCollectionRef>>(emptyList()) }
    var parts by remember { mutableStateOf<List<MediaWork>>(emptyList()) }
    var active by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            singleLine = true,
            label = { Text("Найти кинофраншизу") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) }
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    scope.launch {
                        found = viewModel.searchFranchises(query)
                    }
                },
                enabled = query.isNotBlank() && state.tmdb.hasKey
            ) { Text("Найти") }
        }
        if (!state.tmdb.hasKey) {
            Text(
                text = "Для поиска франшиз нужен ключ TMDB.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        if (found.isNotEmpty()) {
            Text(
                text = "Найдено в TMDB",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(found, key = { it.id }) { collection ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch {
                                    active = collection.id
                                    parts = viewModel.franchiseParts(collection.id)
                                }
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TmdbPoster(
                            path = collection.posterPath,
                            title = collection.name,
                            modifier = Modifier.size(width = 46.dp, height = 69.dp),
                            cornerRadius = 8.dp
                        )
                        Text(
                            text = collection.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (state.franchises.isNotEmpty()) {
            Text(
                text = "Мои франшизы",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.franchises, key = { it.id }) { franchise ->
                    Column(
                        modifier = Modifier.width(120.dp).clickable {
                            scope.launch {
                                active = franchise.id
                                parts = viewModel.franchiseParts(franchise.id)
                            }
                        }
                    ) {
                        TmdbPoster(
                            path = franchise.posterPath,
                            title = franchise.name,
                            modifier = Modifier.fillMaxWidth().padding(2.dp)
                        )
                        Text(
                            text = franchise.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (active != null && parts.isNotEmpty()) {
            Text(
                text = "Части франшизы",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(parts, key = { "${it.tmdbType.code}-${it.tmdbId}" }) { work ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TmdbPoster(
                            path = work.posterPath,
                            title = work.title,
                            modifier = Modifier.size(width = 40.dp, height = 60.dp),
                            cornerRadius = 6.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = work.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = listOfNotNull(
                                    work.year?.toString(),
                                    work.tmdbStatus
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
