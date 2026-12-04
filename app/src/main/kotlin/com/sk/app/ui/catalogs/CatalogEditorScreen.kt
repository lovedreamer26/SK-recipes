package com.sk.app.ui.catalogs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.ui.common.RecipePhoto
import com.sk.app.ui.common.skViewModel

/**
 * Создание и изменение каталога.
 *
 * Название обязательно, описание и обложка — по желанию. Если обложки нет,
 * показывается фотография одного из рецептов каталога.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogEditorScreen(
    catalogId: String?,
    onBack: () -> Unit,
    onSaved: (String) -> Unit
) {
    val viewModel = skViewModel(key = "catalog_editor_${catalogId ?: "new"}") {
        CatalogEditorViewModel(it)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var coverPath by remember { mutableStateOf<String?>(null) }
    var coverChanged by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.pickCover(uri) { path ->
                coverPath = path
                coverChanged = true
            }
        }
    }

    LaunchedEffect(catalogId, state.loaded) {
        if (catalogId != null && state.loaded && !coverChanged) {
            name = state.name
            description = state.description
            coverPath = state.coverPath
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
                title = { Text(if (catalogId == null) "Новый каталог" else "Каталог") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    error = null
                },
                label = { Text("Название") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Описание") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RecipePhoto(
                    path = coverPath ?: state.fallbackPhoto,
                    modifier = Modifier.size(88.dp),
                    cornerRadius = 14.dp,
                    contentDescription = "Обложка каталога"
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Обложка", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "Не выбрана — будет фото одного из рецептов",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = {
                            coverPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }) {
                            Icon(Icons.Filled.Image, contentDescription = "Выбрать обложку")
                        }
                        if (coverPath != null) {
                            TextButton(onClick = {
                                coverPath = null
                                coverChanged = true
                            }) { Text("Убрать") }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    viewModel.save(
                        id = catalogId,
                        name = name,
                        description = description,
                        coverPath = if (coverChanged) coverPath else null,
                        onResult = { id -> onSaved(id) },
                        onError = { error = it }
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (catalogId == null) "Создать каталог" else "Сохранить")
            }

            Text(
                text = "Рецепты не хранятся в каталоге напрямую: один рецепт может " +
                    "входить в несколько каталогов сразу.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
