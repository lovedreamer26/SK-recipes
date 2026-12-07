package com.sk.app.ui.leisure.watchlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.sk.app.domain.MediaExport
import com.sk.app.domain.MediaTitle
import com.sk.app.ui.common.SectionCard
import com.sk.app.ui.common.appContainer

/**
 * Экспорт коллекции.
 *
 * Пользователь выбирает, какие сведения копировать, и что именно копировать:
 * читаемый список или готовый промт для ChatGPT.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaExportScreen(onBack: () -> Unit) {
    val container = appContainer()
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    var titles by remember { mutableStateOf<List<MediaTitle>>(emptyList()) }
    var options by remember { mutableStateOf(MediaExport.Options()) }
    var copied by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        titles = container.media.allTitles()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Копировать список") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(title = "Что копировать") {
                ExportSwitch("Посмотренные тайтлы", options.includeWatched) {
                    options = options.copy(includeWatched = it)
                }
                ExportSwitch("Запланированные тайтлы", options.includePlanned) {
                    options = options.copy(includePlanned = it)
                }
                ExportSwitch("Тайтлы в процессе", options.includeWatching) {
                    options = options.copy(includeWatching = it)
                }
                ExportSwitch("Личные оценки", options.includeRatings) {
                    options = options.copy(includeRatings = it)
                }
                ExportSwitch("Личные комментарии", options.includeComments) {
                    options = options.copy(includeComments = it)
                }
                ExportSwitch("Жанры", options.includeGenres) {
                    options = options.copy(includeGenres = it)
                }
                ExportSwitch("Годы выпуска", options.includeYears) {
                    options = options.copy(includeYears = it)
                }
            }

            Text(
                text = "В коллекции: ${titles.size}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = {
                    val text = MediaExport.renderList(titles, options)
                    if (text.isBlank()) {
                        copied = "В выбранных разделах пока ничего нет"
                    } else {
                        clipboard.setText(AnnotatedString(text))
                        copied = "Список скопирован"
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null)
                Text("  Скопировать список")
            }

            OutlinedButton(
                onClick = {
                    clipboard.setText(AnnotatedString(MediaExport.buildPrompt(titles, options)))
                    copied = "Промт скопирован"
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.IosShare, contentDescription = null)
                Text("  Скопировать промт для ChatGPT")
            }

            copied?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ExportSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
