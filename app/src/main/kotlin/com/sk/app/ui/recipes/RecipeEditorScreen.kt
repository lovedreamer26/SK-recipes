package com.sk.app.ui.recipes

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.MatchResult
import com.sk.app.domain.ProductCandidate
import com.sk.app.domain.Units
import com.sk.app.ui.common.RecipePhoto
import com.sk.app.ui.common.appContainer
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.skViewModel
import com.sk.app.ui.catalogs.CatalogPickerSheet
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeEditorScreen(
    recipeId: Long?,
    draft: com.sk.app.domain.RecipeDraft? = null,
    initialCatalogId: String? = null,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit
) {
    val viewModel = skViewModel(
        key = "editor_${recipeId ?: "new"}_${draft?.hashCode() ?: 0}_${initialCatalogId.orEmpty()}"
    ) {
        RecipeEditorViewModel(it, recipeId, draft, initialCatalogId)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val photoStorage = remember { com.sk.app.data.PhotoStorage(context) }

    // Импорт из ChatGPT: если формат ответа пришлось восстанавливать,
    // сообщаем об этом на экране предпросмотра.
    val chatGptSession = appContainer().chatGptSession
    LaunchedEffect(Unit) {
        val notice = chatGptSession.state.value.previewNotice
        if (!notice.isNullOrBlank()) {
            chatGptSession.setPreviewNotice(null)
            snackbar.showSnackbar(notice)
        }
    }

    var productTarget by remember { mutableStateOf<IngredientDraft?>(null) }
    var newTip by remember { mutableStateOf("") }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showCatalogPicker by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val path = photoStorage.saveImage(uri, recipeId ?: 0L)
                if (path != null) viewModel.setPhotoPath(path)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (recipeId == null) "Новый рецепт" else "Редактирование") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    TextButton(onClick = { viewModel.save(onSaved) }) {
                        Text(if (state.isSaving) "…" else "Сохранить")
                    }
                }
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
            item {
                SectionCard(title = "Фотография") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RecipePhoto(
                            path = state.photoPath,
                            modifier = Modifier.size(84.dp),
                            cornerRadius = 14.dp
                        )
                        Column {
                            OutlinedButton(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            ) {
                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Выбрать фото")
                            }
                            if (state.photoPath != null) {
                                TextButton(onClick = { viewModel.setPhotoPath(null) }) { Text("Убрать фото") }
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(title = "Основное") {
                    OutlinedTextField(
                        value = state.name,
                        onValueChange = viewModel::setName,
                        label = { Text("Название") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.description,
                        onValueChange = viewModel::setDescription,
                        label = { Text("Описание") },
                        minLines = 2,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.tagsText,
                        onValueChange = viewModel::setTags,
                        label = { Text("Теги через запятую") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = { showCategoryPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Категория: " + (state.categories.firstOrNull { it.id == state.categoryId }?.name ?: "не выбрана")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("easy" to "Легко", "medium" to "Средне", "hard" to "Сложно").forEach { (value, title) ->
                            FilterChip(
                                selected = state.difficulty == value,
                                onClick = { viewModel.setDifficulty(value) },
                                label = { Text(title) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.prepTime,
                            onValueChange = viewModel::setPrepTime,
                            label = { Text("Подготовка, мин") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = state.cookTime,
                            onValueChange = viewModel::setCookTime,
                            label = { Text("Приготовление, мин") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = state.servings,
                            onValueChange = viewModel::setServings,
                            label = { Text("Порции") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item {
                SectionCard(title = "Каталоги") {
                    Text(
                        text = if (state.catalogNames.isEmpty()) {
                            "Рецепт должен принадлежать хотя бы одному каталогу."
                        } else {
                            state.catalogNames.joinToString(", ")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.catalogNames.isEmpty()) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    OutlinedButton(
                        onClick = { showCatalogPicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Выбрать каталоги")
                    }
                }
            }

            item {
                SectionCard(
                    title = "Ингредиенты",
                    trailing = {
                        TextButton(onClick = { viewModel.addIngredient() }) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Добавить")
                        }
                    }
                ) {
                    if (state.ingredients.isEmpty()) {
                        Text(
                            "Добавьте ингредиенты с количеством и единицей измерения.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            items(state.ingredients, key = { it.id }) { ingredient ->
                IngredientEditor(
                    ingredient = ingredient,
                    onName = { value -> viewModel.updateIngredient(ingredient.id) { it.copy(name = value) } },
                    onQuantity = { value -> viewModel.updateIngredient(ingredient.id) { it.copy(quantity = value) } },
                    onUnit = { value -> viewModel.updateIngredient(ingredient.id) { it.copy(unit = value) } },
                    onNote = { value -> viewModel.updateIngredient(ingredient.id) { it.copy(note = value) } },
                    onOptional = { value -> viewModel.updateIngredient(ingredient.id) { it.copy(isOptional = value) } },
                    onToTaste = { value -> viewModel.updateIngredient(ingredient.id) { it.copy(isToTaste = value) } },
                    onBindProduct = { productTarget = ingredient },
                    onRemove = { viewModel.removeIngredient(ingredient.id) }
                )
            }

            item {
                SectionCard(
                    title = "Шаги приготовления",
                    trailing = {
                        TextButton(onClick = { viewModel.addStep() }) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Шаг")
                        }
                    }
                ) {
                    Text(
                        "Каждый шаг может ссылаться на ингредиенты и содержать таймеры.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            itemsIndexed(state.steps, key = { _, step -> step.id }) { index, step ->
                StepEditor(
                    step = step,
                    index = index,
                    ingredients = state.ingredients,
                    onTitle = { value -> viewModel.updateStep(step.id) { it.copy(title = value) } },
                    onDescription = { value -> viewModel.updateStep(step.id) { it.copy(description = value) } },
                    onToggleIngredient = { ingredientId -> viewModel.toggleStepIngredient(step.id, ingredientId) },
                    onAddTimer = { viewModel.addTimer(step.id) },
                    onTimerName = { timerId, value -> viewModel.updateTimer(step.id, timerId) { it.copy(name = value) } },
                    onTimerMinutes = { timerId, value -> viewModel.updateTimer(step.id, timerId) { it.copy(minutes = value.filter { c -> c.isDigit() }) } },
                    onRemoveTimer = { timerId -> viewModel.removeTimer(step.id, timerId) },
                    onMoveUp = { if (index > 0) viewModel.moveStep(index, index - 1) },
                    onMoveDown = { if (index < state.steps.lastIndex) viewModel.moveStep(index, index + 1) },
                    onRemove = { viewModel.removeStep(step.id) }
                )
            }

            item {
                SectionCard(title = "Советы") {
                    state.tips.forEachIndexed { index, tip ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("• $tip", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = {
                                viewModel.setTips(state.tips.filterIndexed { i, _ -> i != index })
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Удалить совет")
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newTip,
                            onValueChange = { newTip = it },
                            label = { Text("Новый совет") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                if (newTip.isNotBlank()) {
                                    viewModel.setTips(state.tips + newTip.trim())
                                    newTip = ""
                                }
                            }
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Добавить совет")
                        }
                    }
                }
            }

            item {
                SectionCard(title = "Личные заметки") {
                    OutlinedTextField(
                        value = state.notes,
                        onValueChange = viewModel::setNotes,
                        label = { Text("Заметки") },
                        minLines = 2,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    productTarget?.let { ingredient ->
        ProductBindingDialog(
            ingredient = ingredient,
            candidates = state.products,
            onPick = { candidate ->
                viewModel.bindProduct(ingredient.id, candidate)
                productTarget = null
            },
            onDismiss = { productTarget = null }
        )
    }

    if (showCategoryPicker) {
        AlertDialog(
            onDismissRequest = { showCategoryPicker = false },
            title = { Text("Категория") },
            text = {
                Column {
                    state.categories.forEach { category ->
                        TextButton(
                            onClick = {
                                viewModel.setCategory(category.id)
                                showCategoryPicker = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(category.name, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCategoryPicker = false }) { Text("Закрыть") }
            }
        )
    }

    if (showCatalogPicker) {
        CatalogPickerSheet(
            selected = state.catalogIds.toSet(),
            onDismiss = { showCatalogPicker = false },
            onConfirm = { ids ->
                viewModel.setCatalogIds(ids.toList())
                showCatalogPicker = false
            }
        )
    }

    state.error?.let { message ->
        AlertDialog(
            onDismissRequest = { viewModel.clearError() },
            title = { Text("Не удалось сохранить") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { viewModel.clearError() }) { Text("Понятно") } }
        )
    }
}

@Composable
private fun IngredientEditor(
    ingredient: IngredientDraft,
    onName: (String) -> Unit,
    onQuantity: (String) -> Unit,
    onUnit: (String) -> Unit,
    onNote: (String) -> Unit,
    onOptional: (Boolean) -> Unit,
    onToTaste: (Boolean) -> Unit,
    onBindProduct: () -> Unit,
    onRemove: () -> Unit
) {
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Ингредиент", style = MaterialTheme.typography.labelLarge)
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Delete, contentDescription = "Удалить ингредиент")
                }
            }
            OutlinedTextField(
                value = ingredient.name,
                onValueChange = onName,
                label = { Text("Название") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ingredient.quantity,
                    onValueChange = onQuantity,
                    label = { Text("Количество") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = ingredient.unit,
                    onValueChange = { value ->
                        val code = Units.byCode(value)?.code ?: value.trim()
                        if (Units.isValid(code)) onUnit(code)
                    },
                    label = { Text("Ед. изм.") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = ingredient.note,
                onValueChange = onNote,
                label = { Text("Примечание") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = ingredient.isOptional,
                    onClick = { onOptional(!ingredient.isOptional) },
                    label = { Text("По желанию") }
                )
                FilterChip(
                    selected = ingredient.isToTaste,
                    onClick = { onToTaste(!ingredient.isToTaste) },
                    label = { Text("По вкусу") }
                )
                AssistChip(
                    onClick = onBindProduct,
                    label = { Text(ingredient.productName ?: "Привязать продукт") }
                )
            }
        }
    }
}

@Composable
private fun StepEditor(
    step: StepDraft,
    index: Int,
    ingredients: List<IngredientDraft>,
    onTitle: (String) -> Unit,
    onDescription: (String) -> Unit,
    onToggleIngredient: (Long) -> Unit,
    onAddTimer: () -> Unit,
    onTimerName: (Long, String) -> Unit,
    onTimerMinutes: (Long, String) -> Unit,
    onRemoveTimer: (Long) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    SectionCard(title = "Шаг ${index + 1}") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onMoveUp) { Icon(Icons.Filled.ArrowUpward, contentDescription = "Выше") }
                IconButton(onClick = onMoveDown) { Icon(Icons.Filled.ArrowDownward, contentDescription = "Ниже") }
                IconButton(onClick = onRemove) { Icon(Icons.Filled.Delete, contentDescription = "Удалить шаг") }
            }
            OutlinedTextField(
                value = step.title,
                onValueChange = onTitle,
                label = { Text("Заголовок шага") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = step.description,
                onValueChange = onDescription,
                label = { Text("Описание действия") },
                minLines = 2,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
            if (ingredients.isNotEmpty()) {
                Text("Ингредиенты шага", style = MaterialTheme.typography.labelMedium)
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(ingredients, key = { it.id }) { ingredient ->
                        FilterChip(
                            selected = step.ingredientIds.contains(ingredient.id),
                            onClick = { onToggleIngredient(ingredient.id) },
                            label = { Text(ingredient.name.ifBlank { "Без названия" }) }
                        )
                    }
                }
            }
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Таймеры", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = onAddTimer) {
                    Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Добавить")
                }
            }
            step.timers.forEach { timer ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = timer.name,
                        onValueChange = { onTimerName(timer.id, it) },
                        label = { Text("Название") },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = timer.minutes,
                        onValueChange = { onTimerMinutes(timer.id, it) },
                        label = { Text("Мин") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onRemoveTimer(timer.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Удалить таймер")
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductBindingDialog(
    ingredient: IngredientDraft,
    candidates: List<ProductCandidate>,
    onPick: (ProductCandidate?) -> Unit,
    onDismiss: () -> Unit
) {
    val match = remember(ingredient.name, candidates) {
        com.sk.app.domain.ProductMatcher.match(ingredient.name, candidates)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Продукт для «${ingredient.name}»") },
        text = {
            Column {
                when (match) {
                    is MatchResult.None -> {
                        Text("Совпадений нет. Можно создать продукт в разделе «Продукты».")
                    }

                    is MatchResult.Single -> {
                        Text("Найдено одно совпадение:")
                        TextButton(onClick = { onPick(match.product) }, modifier = Modifier.fillMaxWidth()) {
                            Text(match.product.name, modifier = Modifier.fillMaxWidth())
                        }
                    }

                    is MatchResult.Multiple -> {
                        Text("Найдено несколько совпадений — выберите нужное:")
                        match.products.forEach { candidate ->
                            TextButton(onClick = { onPick(candidate) }, modifier = Modifier.fillMaxWidth()) {
                                Text(candidate.name, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
                if (ingredient.productId != null) {
                    HorizontalDivider()
                    TextButton(onClick = { onPick(null) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Отвязать продукт")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
}
