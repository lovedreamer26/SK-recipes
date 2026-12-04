package com.sk.app.ui.catalogs

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.catalog.ArchiveIngredient
import com.sk.app.data.catalog.ArchiveRecipe
import com.sk.app.data.catalog.ArchiveStep
import com.sk.app.data.catalog.BuiltInCatalogEntry
import com.sk.app.data.catalog.BuiltInCatalogs
import com.sk.app.data.catalog.CatalogArchiveCodec
import com.sk.app.data.catalog.CatalogArchiveContent
import com.sk.app.domain.CatalogIds
import com.sk.app.domain.Units
import com.sk.app.ui.common.CostBadge
import com.sk.app.ui.common.EmptyState
import com.sk.app.ui.common.skViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Состояние просмотра готового сборника.
 */
data class BuiltInPreviewUiState(
    val entry: BuiltInCatalogEntry? = null,
    val content: CatalogArchiveContent? = null,
    val isLoading: Boolean = true,
    val isImporting: Boolean = false,
    /** Сборник уже импортирован — кнопка предлагает обновить состав. */
    val isImported: Boolean = false,
    val error: String? = null,
    val notice: String? = null
)

/**
 * Просмотр готового сборника до импорта.
 *
 * Пользователь видит, что внутри: обложку, список рецептов с фотографиями,
 * состав и шаги каждого рецепта — и только после этого решает, импортировать
 * ли сборник. Само содержимое читается из ресурсов приложения, интернет не нужен.
 */
class BuiltInCatalogPreviewViewModel(
    private val container: AppContainer,
    private val catalogId: String
) : ViewModel() {

    private val _state = MutableStateFlow(BuiltInPreviewUiState())
    val state: StateFlow<BuiltInPreviewUiState> = _state.asStateFlow()

    init {
        load()
    }

    /** Читает сборник из ресурсов приложения. */
    fun load() {
        viewModelScope.launch {
            _state.value = BuiltInPreviewUiState(isLoading = true)
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val builtIn = BuiltInCatalogs(container.appContext)
                    val entry = builtIn.list().firstOrNull { it.id == catalogId }
                    entry to builtIn.read(catalogId)
                }
            }
            parsed.onSuccess { (entry, content) ->
                val imported = container.catalogs.allCatalogs()
                    .any { it.sourceCatalogId == catalogId && it.id != CatalogIds.FAVORITES }
                _state.value = BuiltInPreviewUiState(
                    entry = entry,
                    content = content,
                    isLoading = false,
                    isImported = imported
                )
            }.onFailure { error ->
                _state.value = BuiltInPreviewUiState(
                    isLoading = false,
                    error = error.message ?: "Не удалось прочитать сборник"
                )
            }
        }
    }

    /** Импортирует сборник — или обновляет его состав, если он уже импортирован. */
    fun import(onDone: (String) -> Unit) {
        val content = _state.value.content ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(isImporting = true)
            val result = container.catalogTransfer.importCatalog(content)
            if (result.isSuccess) {
                _state.value = _state.value.copy(
                    isImporting = false,
                    isImported = true,
                    notice = if (result.isRepeatImport) {
                        if (result.photosAttached > 0) {
                            "Состав каталога обновлён, добавлено фотографий: ${result.photosAttached}"
                        } else {
                            "Состав каталога обновлён"
                        }
                    } else {
                        "Импортировано рецептов: ${result.recipesAdded}"
                    }
                )
                onDone(result.catalogId)
            } else {
                _state.value = _state.value.copy(
                    isImporting = false,
                    error = result.error ?: "Не удалось импортировать сборник"
                )
            }
        }
    }
}

/**
 * Экран «Сборник» — содержимое готового сборника до импорта.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuiltInCatalogPreviewScreen(
    catalogId: String,
    onBack: () -> Unit,
    onOpenCatalog: (String) -> Unit
) {
    val viewModel = skViewModel(key = "built_in_preview_$catalogId") {
        BuiltInCatalogPreviewViewModel(it, catalogId)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var openedRecipe by remember { mutableStateOf<ArchiveRecipe?>(null) }

    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbar.showSnackbar(it)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                title = {
                    Text(
                        text = state.entry?.name ?: "Сборник",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val content = state.content
        val error = state.error
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Загружаем сборник…", style = MaterialTheme.typography.bodyMedium)
                }
            }
            error != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    EmptyState(
                        title = "Сборник не читается",
                        message = error,
                        icon = Icons.Filled.Kitchen
                    )
                    OutlinedButton(
                        onClick = { viewModel.load() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Text("Попробовать снова")
                    }
                }
            }
            content == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        title = "Сборник не найден",
                        message = "Такого сборника в приложении нет.",
                        icon = Icons.Filled.Kitchen
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        BuiltInPreviewHeader(
                            content = content,
                            isImported = state.isImported,
                            isImporting = state.isImporting,
                            onImport = { viewModel.import(onOpenCatalog) }
                        )
                    }
                    item {
                        Text(
                            text = "Рецепты сборника — ${content.recipes.size}. " +
                                "Нажмите на рецепт, чтобы посмотреть состав и шаги.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(content.recipes, key = { it.id }) { recipe ->
                        BuiltInPreviewRecipeCard(
                            recipe = recipe,
                            photo = content.photoOf(recipe),
                            onClick = { openedRecipe = recipe }
                        )
                    }
                }
            }
        }
    }

    openedRecipe?.let { recipe ->
        val content = state.content
        ModalBottomSheet(onDismissRequest = { openedRecipe = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                RecipePreviewBody(
                    recipe = recipe,
                    photo = content?.photoOf(recipe)
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

/** Шапка сборника: обложка, описание и кнопка импорта. */
@Composable
private fun BuiltInPreviewHeader(
    content: CatalogArchiveContent,
    isImported: Boolean,
    isImporting: Boolean,
    onImport: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ArchivePhoto(
            bytes = content.catalog.cover?.let { content.photos[it] },
            contentDescription = content.catalog.name,
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(18.dp))
        )
        Text(content.catalog.name, style = MaterialTheme.typography.titleLarge)
        if (content.catalog.description.isNotBlank()) {
            Text(
                text = content.catalog.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = pluralRecipes(content.recipes.size),
            style = MaterialTheme.typography.titleSmall
        )
        if (isImported) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Сборник уже в вашей библиотеке — обновление обновит его состав.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (isImporting) {
            Button(
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Импортируем…")
            }
        } else {
            Button(
                onClick = onImport,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isImported) "Обновить сборник" else "Импортировать сборник")
            }
        }
    }
}

/** Карточка рецепта в списке сборника. */
@Composable
private fun BuiltInPreviewRecipeCard(
    recipe: ArchiveRecipe,
    photo: ByteArray?,
    onClick: () -> Unit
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
            ArchivePhoto(
                bytes = photo,
                contentDescription = recipe.name,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = recipe.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (recipe.description.isNotBlank()) {
                    Text(
                        text = recipe.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    recipe.category?.let { CostBadge(text = it, incomplete = false) }
                    CostBadge(text = "${recipe.prepMinutes + recipe.cookMinutes} мин", incomplete = false)
                    CostBadge(text = "${recipe.servings} порц.", incomplete = false)
                }
            }
        }
    }
}

/** Полное содержимое рецепта — в нижнем листе просмотра. */
@Composable
private fun RecipePreviewBody(
    recipe: ArchiveRecipe,
    photo: ByteArray?
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ArchivePhoto(
            bytes = photo,
            contentDescription = recipe.name,
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(16.dp))
        )
        Text(recipe.name, style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            recipe.category?.let { CostBadge(text = it, incomplete = false) }
            CostBadge(text = "${recipe.prepMinutes + recipe.cookMinutes} мин", incomplete = false)
            CostBadge(text = "${recipe.servings} порц.", incomplete = false)
            CostBadge(text = difficultyTitle(recipe.difficulty), incomplete = false)
        }
        if (recipe.description.isNotBlank()) {
            Text(
                text = recipe.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (recipe.ingredients.isNotEmpty()) {
            HorizontalDivider()
            Text("Ингредиенты", style = MaterialTheme.typography.titleSmall)
            recipe.ingredients.forEach { ingredient ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "• ${ingredient.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = ingredientLine(ingredient),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (recipe.steps.isNotEmpty()) {
            HorizontalDivider()
            Text("Приготовление", style = MaterialTheme.typography.titleSmall)
            recipe.steps.forEachIndexed { index, step ->
                StepPreview(index + 1, step)
            }
        }

        if (recipe.tips.isNotEmpty()) {
            HorizontalDivider()
            Text("Советы", style = MaterialTheme.typography.titleSmall)
            recipe.tips.forEach { tip ->
                Text(
                    text = "• $tip",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        if (recipe.notes.isNotBlank()) {
            HorizontalDivider()
            Text("Заметки", style = MaterialTheme.typography.titleSmall)
            Text(
                text = recipe.notes,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Шаг приготовления с таймерами. */
@Composable
private fun StepPreview(number: Int, step: ArchiveStep) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "$number. ${step.title.ifBlank { "Шаг" }}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
        if (step.description.isNotBlank()) {
            Text(
                text = step.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (step.timers.isNotEmpty()) {
            Text(
                text = step.timers.joinToString(", ") { timer ->
                    "${timer.name}: ${timer.seconds / 60} мин"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

/**
 * Фотография из архива сборника.
 *
 * Фото лежат в ресурсах приложения байтами, поэтому до показа их нужно
 * разобрать в картинку.
 */
@Composable
fun ArchivePhoto(
    bytes: ByteArray?,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, bytes) {
        value = bytes?.let {
            runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull()
        }
    }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Kitchen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

/** Строка ингредиента: «200 г», «по вкусу», «1 шт · по желанию». */
private fun ingredientLine(ingredient: ArchiveIngredient): String {
    if (ingredient.toTaste) return "по вкусу"
    val quantity = CatalogArchiveCodec.parseQuantity(ingredient.quantity)
        ?.stripTrailingZeros()
        ?.toPlainString()
        ?: ingredient.quantity
    val unit = Units.title(ingredient.unit)
    var line = "$quantity $unit"
    if (ingredient.optional) line += " · по желанию"
    return line
}

/** Сложность рецепта по-русски. */
private fun difficultyTitle(code: String): String = when (code) {
    "easy" -> "Легко"
    "medium" -> "Средне"
    else -> "Сложно"
}
