package com.sk.app.ui.leisure.watch

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.data.repo.LibraryImportJob
import com.sk.app.domain.*
import com.sk.app.ui.common.appContainer
import com.sk.app.ui.create.openChatGpt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PreferenceRecommendScreen(onBack: () -> Unit, onImport: (String) -> Unit) {
    val context = LocalContext.current
    val app = appContainer()
    val repo = app.libraryImport
    val scope = rememberCoroutineScope()
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    val titles by app.media.observeTitles().collectAsStateWithLifecycle(emptyList())
    val events by app.database.mediaDiaryDao().observeHistory().collectAsStateWithLifecycle(emptyList())
    val settings by repo.settings.collectAsStateWithLifecycle(null)
    var options by remember { mutableStateOf(PreferenceExportOptions()) }
    var initialized by remember { mutableStateOf(false) }
    var modeMenu by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("") }
    val prompt by produceState<PreferencePrompt.Result?>(null, titles, options, events) {
        value = null
        value = withContext(Dispatchers.Default) { PreferencePrompt.build(titles, events, options) }
    }
    LaunchedEffect(settings?.exportOptions) {
        if (!initialized && settings != null) {
            options = PreferenceExportOptions.decode(settings?.exportOptions.orEmpty())
            initialized = true
        }
    }

    fun change(value: PreferenceExportOptions) {
        options = value
        initialized = true
        scope.launch { repo.saveExportOptions(Json.encodeToString(PreferenceExportOptions.serializer(), value)) }
    }

    Column(Modifier.fillMaxSize()) {
        DiaryHeading("Рекомендации по предпочтениям", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Box {
                    OutlinedButton({ modeMenu = true }) { Text(options.mode.label) }
                    DropdownMenu(modeMenu, { modeMenu = false }) {
                        PreferenceMode.entries.forEach { mode ->
                            DropdownMenuItem({ Text(mode.label) }, { change(options.copy(mode = mode)); modeMenu = false })
                        }
                    }
                }
                if (options.mode == PreferenceMode.SIMILAR) {
                    var choosing by remember { mutableStateOf(false) }
                    OutlinedTextField(options.similar, { change(options.copy(similar = it)) },
                        label = { Text("Произведения для сравнения") }, modifier = Modifier.fillMaxWidth())
                    OutlinedButton({ choosing = true }) { Text("Выбрать из медиатеки") }
                    if (choosing) {
                        var search by remember { mutableStateOf("") }
                        AlertDialog(onDismissRequest = { choosing = false }, title = { Text("Выбрать произведение") },
                            text = {
                                Column {
                                    OutlinedTextField(search, { search = it }, label = { Text("Название") }, singleLine = true)
                                    titles.filter { it.title.contains(search, ignoreCase = true) }.take(8).forEach { title ->
                                        TextButton({
                                            change(options.copy(similar = listOf(options.similar, title.title)
                                                .filter(String::isNotBlank).joinToString(", ")))
                                            choosing = false
                                        }) { Text(title.title) }
                                    }
                                }
                            }, confirmButton = { TextButton({ choosing = false }) { Text("Готово") } })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(options.category == null, { change(options.copy(category = null)) }, { Text("Все") })
                    MediaCategory.entries.forEach { category ->
                        FilterChip(options.category == category, { change(options.copy(category = category)) }, { Text(category.label) })
                    }
                }
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!options.full, { change(options.copy(full = false)) }, { Text("Компактный") })
                    FilterChip(options.full, { change(options.copy(full = true)) }, { Text("Полный") })
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreferenceTier.entries.forEach { tier ->
                        FilterChip(tier in options.tiers, {
                            change(options.copy(tiers = if (tier in options.tiers) options.tiers - tier else options.tiers + tier))
                        }, { Text(tier.name) })
                    }
                }
                Option("Личные оценки", options.ratings) { change(options.copy(ratings = it)) }
                Option("Комментарии", options.comments) { change(options.copy(comments = it)) }
                Option("Теги впечатлений", options.impressions) { change(options.copy(impressions = it)) }
                Option("Желание пересмотреть", options.rewatch) { change(options.copy(rewatch = it)) }
                Option("Включить названия просмотренных", options.includeWatched) { change(options.copy(includeWatched = it)) }
            }
            item {
                val current = prompt
                if (current != null) {
                    Text("Произведений в промпте: ${current.included} · ${current.text.length} символов")
                    if (current.text.length > 50_000) Text("Для длинного промпта можно выбрать компактный режим.")
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({
                        val value = prompt ?: return@Button
                        clipboard.setPrimaryClip(ClipData.newPlainText("Предпочтения SK", value.text))
                        feedback = "Промпт скопирован."
                    }, enabled = current != null) { Text("Скопировать промпт") }
                    OutlinedButton({ openChatGpt(context) }) { Text("Открыть ChatGPT") }
                }
            }
            item {
                OutlinedTextField(draft, { draft = it }, label = { Text("Ответ ChatGPT") }, minLines = 4,
                    maxLines = 8, modifier = Modifier.fillMaxWidth())
                TextButton({ draft = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty() }) {
                    Text("Вставить из буфера")
                }
                Button({
                    busy = true
                    scope.launch {
                        try {
                            val doc = withContext(Dispatchers.Default) {
                                LibraryInput.parse(draft).let { parsed ->
                                    parsed.copy(entries = parsed.entries.map {
                                        it.copy(status = MediaStatus.PLANNED.code, tier = null, personalRating = null,
                                            comment = null, watchedAt = null, watchedSeasons = null, rewatchCount = null,
                                            recommendation = true)
                                    })
                                }
                            }
                            require(doc.entries.isNotEmpty()) { "В ответе нет произведений." }
                            val session = repo.create("Рекомендации по предпочтениям", doc)
                            LibraryImportJob.schedule(context)
                            onImport(session)
                        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                        catch (e: Exception) { feedback = e.message ?: "Не удалось разобрать рекомендации." }
                        finally { busy = false }
                    }
                }, enabled = draft.isNotBlank() && !busy) { Text("Проверить рекомендации") }
                if (feedback.isNotBlank()) Text(feedback)
            }
        }
    }
}

@Composable
private fun Option(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Checkbox(checked, change)
        Text(label)
    }
}
