package com.sk.app.ui.catalogs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.data.settings.CatalogViewMode
import com.sk.app.data.update.UpdateState
import com.sk.app.domain.Catalog
import com.sk.app.domain.DeletionPlan
import com.sk.app.ui.common.EmptyState
import com.sk.app.ui.common.RecipePhoto
import com.sk.app.ui.common.appContainer
import com.sk.app.ui.common.skViewModel
import com.sk.app.ui.update.UpdateBanner
import com.sk.app.ui.update.rememberReleaseOpener
import kotlinx.coroutines.launch

/**
 * Раздел «Рецепты» — экран каталогов.
 *
 * Общей ленты рецептов нет: сначала выбирается каталог, внутри него — рецепты.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogsScreen(
    onOpenCatalog: (String) -> Unit,
    onCreateCatalog: () -> Unit,
    onImportFromFile: () -> Unit,
    onOpenBuiltIn: () -> Unit
) {
    val viewModel = skViewModel { CatalogsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val container = appContainer()
    val updateState by container.updates.state.collectAsStateWithLifecycle()
    val openRelease = rememberReleaseOpener()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var renameTarget by remember { mutableStateOf<Catalog?>(null) }
    var deleteTarget by remember { mutableStateOf<Catalog?>(null) }
    var deletePlan by remember { mutableStateOf<DeletionPlan?>(null) }
    var exportTarget by remember { mutableStateOf<Catalog?>(null) }
    var coverTarget by remember { mutableStateOf<Catalog?>(null) }
    var transferTarget by remember { mutableStateOf<Catalog?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val target = exportTarget
        if (uri != null && target != null) viewModel.exportCatalog(target.id, uri)
        exportTarget = null
    }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = coverTarget
        if (uri != null && target != null) viewModel.setCover(target.id, uri)
        coverTarget = null
    }

    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbar.showSnackbar(it)
            viewModel.showNotice(null)
        }
    }

    // ---- действия меню каталога
    fun handleCatalogAction(action: String, catalog: Catalog) {
        when (action) {
            "rename" -> renameTarget = catalog
            "cover" -> {
                coverTarget = catalog
                coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            "removeCover" -> viewModel.removeCover(catalog.id)
            "export" -> {
                exportTarget = catalog
                exportLauncher.launch("catalog_${catalog.name}.zip")
            }
            "up" -> viewModel.moveCatalog(catalog.id, up = true)
            "down" -> viewModel.moveCatalog(catalog.id, up = false)
            "delete" -> {
                deleteTarget = catalog
                scope.launch {
                    deletePlan = viewModel.deletionPlan(catalog.id)
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Каталоги") },
                actions = {
                    IconButton(onClick = {
                        viewModel.setViewMode(
                            if (state.viewMode == CatalogViewMode.GRID) CatalogViewMode.LIST
                            else CatalogViewMode.GRID
                        )
                    }) {
                        Icon(
                            imageVector = if (state.viewMode == CatalogViewMode.GRID) Icons.Filled.List
                            else Icons.Filled.GridView,
                            contentDescription = "Режим показа"
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Предложение обновиться появляется только когда вышла новая версия.
            val availableRelease = (updateState as? UpdateState.Available)?.release
            if (availableRelease != null) {
                UpdateBanner(
                    release = availableRelease,
                    onUpdate = { openRelease(availableRelease) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Действия — в столбец: в ряд на узком экране подписи обрезаются,
            // а при увеличенном шрифте тем более.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onCreateCatalog,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    SpacerGap()
                    Text("Создать каталог", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = onOpenBuiltIn,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Filled.FileUpload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    SpacerGap()
                    Text("Импортировать", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (state.catalogs.isEmpty() && !state.isLoading) {
                EmptyState(
                    title = "Каталогов пока нет",
                    message = "Создайте свой каталог или импортируйте готовый сборник.",
                    icon = Icons.Filled.GridView
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = onCreateCatalog) { Text("Создать каталог") }
                        TextButton(onClick = onImportFromFile) { Text("Импортировать из файла") }
                    }
                }
                return@Column
            }

            if (state.viewMode == CatalogViewMode.GRID) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.catalogs, key = { it.id }) { catalog ->
                        CatalogGridCard(
                            catalog = catalog,
                            onClick = { onOpenCatalog(catalog.id) },
                            onMenu = { action -> handleCatalogAction(action, catalog) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.catalogs, key = { it.id }) { catalog ->
                        CatalogListCard(
                            catalog = catalog,
                            onClick = { onOpenCatalog(catalog.id) },
                            onMenu = { action -> handleCatalogAction(action, catalog) }
                        )
                    }
                }
            }
        }
    }

    // ---- переименование
    renameTarget?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        var description by remember(target.id) { mutableStateOf(target.description) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Переименовать каталог") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Название") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Описание") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameCatalog(target.id, name, description)
                    renameTarget = null
                }) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Отмена") }
            }
        )
    }

    // ---- удаление каталога
    deleteTarget?.let { target ->
        val plan = deletePlan
        val orphans = plan?.orphans?.size ?: 0
        AlertDialog(
            onDismissRequest = { deleteTarget = null; deletePlan = null },
            title = { Text("Удалить каталог?") },
            text = {
                Text(
                    when {
                        orphans == 0 ->
                            "«${target.name}» будет удалён. Рецепты, которые есть и в других " +
                                "каталогах, останутся на месте."
                        else ->
                            "В «${target.name}» осталось ${pluralRecipes(orphans)}, которые больше " +
                                "не числятся ни в одном каталоге. Их нужно перенести или удалить — " +
                                "рецептов без каталога в приложении не бывает."
                    }
                )
            },
            confirmButton = {
                if (orphans == 0) {
                    TextButton(onClick = {
                        viewModel.deleteCatalog(target.id)
                        deleteTarget = null
                        deletePlan = null
                    }) { Text("Удалить") }
                } else {
                    TextButton(onClick = {
                        transferTarget = target
                        deleteTarget = null
                    }) { Text("Перенести рецепты") }
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null; deletePlan = null }) { Text("Отмена") }
            }
        )
    }

    // ---- перенос «осиротевших» рецептов
    transferTarget?.let { target ->
        var targets by remember(target.id) { mutableStateOf<Set<String>>(emptySet()) }
        var others by remember(target.id) { mutableStateOf<List<Catalog>>(emptyList()) }
        LaunchedEffect(target.id) { others = viewModel.otherCatalogs(target.id) }
        AlertDialog(
            onDismissRequest = { transferTarget = null },
            title = { Text("Куда перенести рецепты?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (others.isEmpty()) {
                        Text("Нет других каталогов — рецепты придётся удалить.")
                    }
                    others.forEach { catalog ->
                        val checked = catalog.id in targets
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    targets = if (checked) targets - catalog.id else targets + catalog.id
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            androidx.compose.material3.Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    targets = if (checked) targets - catalog.id else targets + catalog.id
                                }
                            )
                            Text(catalog.name, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (targets.isEmpty()) {
                        viewModel.deleteCatalog(target.id, deleteOrphans = true)
                    } else {
                        viewModel.deleteCatalog(target.id, targetCatalogIds = targets.toList())
                    }
                    transferTarget = null
                }) {
                    Text(if (targets.isEmpty()) "Удалить рецепты" else "Перенести")
                }
            },
            dismissButton = {
                TextButton(onClick = { transferTarget = null }) { Text("Отмена") }
            }
        )
    }
}

/** Плитка каталога в сетке. */
@Composable
private fun CatalogGridCard(
    catalog: Catalog,
    onClick: () -> Unit,
    onMenu: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box {
            RecipePhoto(
                path = catalog.effectiveCover,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp),
                cornerRadius = 0.dp,
                contentDescription = catalog.name
            )
            if (catalog.isFavorites) {
                // Значок лежит на фотографии: без подложки в тёмной теме его не видно.
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = "Системный каталог",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(16.dp)
                    )
                }
            }
            Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                CatalogMenu(catalog, onMenu)
            }
        }
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = catalog.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = pluralRecipes(catalog.recipeCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Строка каталога в списке. */
@Composable
private fun CatalogListCard(
    catalog: Catalog,
    onClick: () -> Unit,
    onMenu: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RecipePhoto(
                path = catalog.effectiveCover,
                modifier = Modifier.size(72.dp),
                cornerRadius = 14.dp,
                contentDescription = catalog.name
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (catalog.isFavorites) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = catalog.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = pluralRecipes(catalog.recipeCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (catalog.description.isNotBlank()) {
                    Text(
                        text = catalog.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            CatalogMenu(catalog, onMenu)
        }
    }
}

/** Контекстное меню каталога. */
@Composable
private fun CatalogMenu(catalog: Catalog, onAction: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Ещё")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (!catalog.isFavorites) {
                DropdownMenuItem(
                    text = { Text("Переименовать") },
                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                    onClick = { open = false; onAction("rename") }
                )
            }
            DropdownMenuItem(
                text = { Text("Выбрать обложку") },
                leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null) },
                onClick = { open = false; onAction("cover") }
            )
            if (catalog.coverPath != null) {
                DropdownMenuItem(
                    text = { Text("Убрать обложку") },
                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                    onClick = { open = false; onAction("removeCover") }
                )
            }
            DropdownMenuItem(
                text = { Text("Экспортировать в файл") },
                leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                onClick = { open = false; onAction("export") }
            )
            if (!catalog.isFavorites) {
                DropdownMenuItem(
                    text = { Text("Выше") },
                    leadingIcon = { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null) },
                    onClick = { open = false; onAction("up") }
                )
                DropdownMenuItem(
                    text = { Text("Ниже") },
                    leadingIcon = { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null) },
                    onClick = { open = false; onAction("down") }
                )
                DropdownMenuItem(
                    text = { Text("Удалить") },
                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                    onClick = { open = false; onAction("delete") }
                )
            }
        }
    }
}

/** Склонение слова «рецепт». */
fun pluralRecipes(count: Int): String = when {
    count % 10 == 1 && count % 100 != 11 -> "$count рецепт"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "$count рецепта"
    else -> "$count рецептов"
}

/** Небольшой отступ между иконкой и подписью кнопки. */
@Composable
internal fun SpacerGap() {
    androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
}
