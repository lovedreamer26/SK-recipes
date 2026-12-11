package com.sk.app.ui.leisure.watch

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.data.db.entity.LibraryImportItem
import com.sk.app.data.repo.LibraryImportJob
import com.sk.app.data.repo.LibraryMatch
import com.sk.app.domain.*
import com.sk.app.ui.common.appContainer
import com.sk.app.ui.create.openChatGpt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private const val IMPORT_PROMPT = """Преобразуй присланный список, файл или историю просмотра в JSON для SK. Верни {"schemaVersion":1,"importName":"…","items":[{"title":"…","originalTitle":"…","year":null,"imdbId":null,"type":"movie","category":"film","status":"watched","personalRating":null,"tier":null,"watchedAt":null,"comment":null,"watchedSeasons":null,"rewatchCount":null}]}. Указывай только достоверные данные о произведении и сведения, которые я сообщил. IMDb ID не выдумывай. Тип movie или series, категория film, series, anime или animation. Различай версии одноимённых произведений, уточняй неопределённые франшизы и не объединяй разные фильмы в одну карточку. Тир S–F, оценка и дата ISO YYYY-MM-DD только если я их дал. Не считай незавершённый сериал просмотренным. Не дублируй позиции."""

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryImportScreen(onBack: () -> Unit, initialSession: String = "") {
    val context = LocalContext.current
    val repo = appContainer().libraryImport
    val scope = rememberCoroutineScope()
    val sessions by repo.history.collectAsStateWithLifecycle(emptyList())
    var screen by rememberSaveable { mutableStateOf(if (initialSession.isBlank()) "menu" else "results") }
    var selected by rememberSaveable { mutableStateOf(initialSession.ifBlank { null }) }
    var text by remember { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("planned") }
    var csv by remember { mutableStateOf(false) }
    var header by rememberSaveable { mutableStateOf(true) }
    var columns by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var columnNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var review by remember { mutableStateOf<LibraryImportItem?>(null) }
    var undo by remember { mutableStateOf<Int?>(null) }
    val session = sessions.firstOrNull { it.id == selected }
    val flow = remember(selected) { selected?.let(repo::items) ?: flowOf(emptyList()) }
    val rows by flow.collectAsStateWithLifecycle(emptyList())
    val counts = remember(rows) { rows.groupingBy { it.state }.eachCount() }

    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try { action() } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (e: Exception) { message = e.message ?: "Не удалось выполнить операцию." }
            finally { busy = false }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run {
            val result = withContext(Dispatchers.IO) {
                val resolver = context.contentResolver
                val fileName = resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                    null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }.orEmpty()
                val contents = resolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                    val buffer = CharArray(8192)
                    buildString {
                        while (true) {
                            val size = reader.read(buffer)
                            if (size < 0) break
                            require(length + size <= 4_000_000) { "Размер файла превышает 4 млн символов." }
                            append(buffer, 0, size)
                        }
                    }
                } ?: error("Не удалось открыть выбранный файл.")
                Triple(fileName, contents, if (fileName.endsWith(".csv", true))
                    LibraryInput.csvRows(contents).firstOrNull().orEmpty() else emptyList())
            }
            name = result.first
            text = result.second
            csv = name.endsWith(".csv", true)
            columnNames = result.third
            columns = LibraryInput.keys.mapNotNull { key ->
                columnNames.indexOfFirst { it.trim().equals(key, true) }.takeIf { it >= 0 }?.let { key to it }
            }.toMap().ifEmpty { mapOf("title" to 0) }
            screen = "file"
        }
    }
    fun schedule() {
        if (!LibraryImportJob.schedule(context)) message = "Android отложил запуск. Нажмите «Возобновить»."
    }
    fun navigateBack() {
        when (screen) {
            "menu" -> onBack()
            "results" -> { selected = null; filter = null; screen = "history" }
            else -> screen = "menu"
        }
        message = null
    }
    androidx.activity.compose.BackHandler(screen != "menu") { navigateBack() }
    Column(Modifier.fillMaxSize()) {
        DiaryHeading(when (screen) {
            "list" -> "Импорт списка"
            "chat" -> "Импорт через ChatGPT"
            "file" -> "Импорт из файла"
            "history" -> "История импортов"
            "results" -> "Результаты импорта"
            else -> "Массовый импорт"
        }, ::navigateBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (message != null) item { Text(message.orEmpty(), color = MaterialTheme.colorScheme.primary) }
            if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            when (screen) {
                "menu" -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ screen = "list"; name = ""; text = "" }, Modifier.fillMaxWidth()) { Text("Импорт списка") }
                        OutlinedButton({ screen = "chat"; name = ""; text = "" }, Modifier.fillMaxWidth()) { Text("Импорт через ChatGPT") }
                        OutlinedButton({ picker.launch(arrayOf("text/*", "application/json", "application/octet-stream")) },
                            Modifier.fillMaxWidth(), enabled = !busy) { Text("Импорт из файла (TXT, CSV, JSON)") }
                        OutlinedButton({ screen = "history" }, Modifier.fillMaxWidth()) { Text("История импортов") }
                    }
                }
                "history" -> {
                    if (sessions.isEmpty()) item { Text("Импортов пока нет.") }
                    items(sessions, key = { it.id }) { row ->
                        OutlinedCard(onClick = { selected = row.id; screen = "results" }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp)) {
                                Text(row.name, style = MaterialTheme.typography.titleMedium)
                                Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                                    .format(Date(row.createdAt)) + " · " + stateLabel(row.state))
                            }
                        }
                    }
                }
                "results" -> {
                    if (session != null) item {
                        Text(session.name, style = MaterialTheme.typography.titleLarge)
                        Text(stateLabel(session.state))
                        val total = rows.size
                        val processed = total - (counts["queued"] ?: 0)
                        if (total > 0) {
                            LinearProgressIndicator(progress = { processed.toFloat() / total }, modifier = Modifier.fillMaxWidth())
                            Text("$processed / $total проверено")
                        }
                        if (session.rejected > 0) Text("Строк с ошибками: ${session.rejected}")
                        session.message?.let { Text(it) }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (session.state == "queued") {
                                OutlinedButton({ run { repo.changeState(session.id, "paused") } }, enabled = !busy) { Text("Пауза") }
                                TextButton({ schedule() }, enabled = !busy) { Text("Запустить проверку") }
                            }
                            if (session.state == "paused") Button({ run { repo.changeState(session.id, "queued"); schedule() } },
                                enabled = !busy && (session.resumeAt ?: 0) <= System.currentTimeMillis()) { Text("Возобновить") }
                            if (session.state in setOf("paused", "review") && counts.getOrDefault("failed", 0) > 0) {
                                OutlinedButton({ run { repo.retry(session.id); schedule() } }, enabled = !busy) { Text("Повторить ошибки") }
                            }
                            if (session.state in setOf("queued", "paused", "review")) {
                                TextButton({ run { repo.changeState(session.id, "cancelled") } }, enabled = !busy) { Text("Отменить очередь") }
                            }
                            if (session.state in setOf("review", "paused") && counts.getOrDefault("ready", 0) > 0) {
                                Button({ run { message = "Карточек сохранено: ${withContext(Dispatchers.IO) { repo.applyReady(session.id) }}" } },
                                    enabled = !busy) { Text("Сохранить подтверждённые (${counts.getOrDefault("ready", 0)})") }
                            }
                            if (session.state !in setOf("queued", "undone") && rows.any { it.state in setOf("added", "changed") }) {
                                OutlinedButton({ run { undo = repo.conflicts(session.id) } }, enabled = !busy) { Text("Отменить изменения импорта") }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(filter == null, { filter = null }, { Text("Все ($total)") })
                            counts.forEach { (state, count) ->
                                FilterChip(filter == state, { filter = if (filter == state) null else state },
                                    { Text("${stateLabel(state)} ($count)") })
                            }
                        }
                    }
                    val visible = if (filter == null) rows else rows.filter { it.state == filter }
                    items(visible, key = { it.position }) { row ->
                        val entry = remember(row.input) { repo.input(row) }
                        val active = session?.state in setOf("review", "paused") &&
                            (row.state in setOf("missing", "ambiguous", "existing", "failed", "ready") ||
                                (row.state == "queued" && session?.state == "paused"))
                        OutlinedCard(onClick = { if (active) review = row }, modifier = Modifier.fillMaxWidth(), enabled = active) {
                            Column(Modifier.padding(14.dp)) {
                                Text(listOfNotNull(entry.title, entry.year?.toString(), entry.tier).joinToString(" · "),
                                    style = MaterialTheme.typography.titleMedium)
                                Text(stateLabel(row.state))
                                entry.reason?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                row.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
                else -> {
                    if (screen == "chat") item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton({
                                context.getSystemService(ClipboardManager::class.java)
                                    .setPrimaryClip(ClipData.newPlainText("Импорт медиатеки SK", IMPORT_PROMPT))
                                message = "Промпт скопирован."
                            }) { Text("Скопировать промпт") }
                            OutlinedButton({ openChatGpt(context) }) { Text("Открыть ChatGPT") }
                        }
                    }
                    item {
                        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text("Название импорта") })
                    }
                    if (screen != "file") item {
                        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 6, maxLines = 10,
                            label = { Text(if (screen == "chat") "Ответ ChatGPT" else "Список произведений") })
                        TextButton({ text = context.getSystemService(ClipboardManager::class.java).primaryClip
                            ?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty() }) { Text("Вставить из буфера") }
                    }
                    if (screen == "file" && csv) {
                        item {
                            Row { Checkbox(header, { header = it }); Text("Первая строка — заголовок", Modifier.padding(top = 12.dp)) }
                        }
                        items(LibraryInput.keys) { key ->
                            var menu by remember { mutableStateOf(false) }
                            val label = columns[key]?.let(columnNames::getOrNull)
                            Box {
                                OutlinedButton({ menu = true }) { Text("${columnLabel(key)} · ${label ?: "Пропустить"}") }
                                DropdownMenu(menu, { menu = false }) {
                                    DropdownMenuItem({ Text("Пропустить") }, { columns = columns - key; menu = false })
                                    columnNames.forEachIndexed { index, column ->
                                        DropdownMenuItem({ Text("${index + 1}. $column") },
                                            { columns = columns + (key to index); menu = false })
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Text("Статус для строк без статуса и даты")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(MediaStatus.PLANNED, MediaStatus.WATCHED, MediaStatus.WATCHING).forEach {
                                FilterChip(status == it.code, { status = it.code }, { Text(it.title) })
                            }
                        }
                        Button({
                            run {
                                val doc = withContext(Dispatchers.Default) {
                                    val parsed = if (screen == "file" && csv) LibraryInput.csv(text, columns, header)
                                    else LibraryInput.parse(text)
                                    require(parsed.entries.isNotEmpty()) { "В списке нет произведений." }
                                    parsed.copy(entries = parsed.entries.map {
                                        if (it.status == null && it.watchedAt == null) it.copy(status = status) else it
                                    })
                                }
                                selected = repo.create(name, doc)
                                filter = null
                                screen = "results"
                                schedule()
                            }
                        }, enabled = text.isNotBlank() && !busy) { Text("Начать проверку") }
                    }
                }
            }
        }
    }

    review?.let { row ->
        val entry = remember(row.input) { repo.input(row) }
        val candidates = remember(row.matches) { repo.choices(row) }
        var match by remember(row.position) { mutableStateOf(repo.selected(row)) }
        var replaceTier by remember(row.position) { mutableStateOf(false) }
        var editedTitle by remember(row.position) { mutableStateOf("") }
        var changeStatus by remember(row.position) { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { review = null }, title = { Text(entry.title) }, text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (candidates.isNotEmpty()) item { Text("Уточните произведение") }
                items(candidates) { candidate ->
                    TextButton({ match = candidate }) {
                        Text((if (match == candidate) "✓ " else "") + matchLabel(candidate))
                    }
                }
                if (match?.localId != null) {
                    if (entry.tier != null && match?.localTier != null && entry.tier != match?.localTier) item {
                        Row { Checkbox(replaceTier, { replaceTier = it }); Text("Заменить тир ${match?.localTier} на ${entry.tier}") }
                    }
                    item {
                        Row { Checkbox(changeStatus, { changeStatus = it }); Text("Применить статус «${entry.effectiveStatus.title}»") }
                    }
                    item { Text("Существующие оценка и комментарий сохраняются.") }
                } else item {
                    TextButton({ run { repo.choose(row, null); review = null } }) { Text("Создать локальную карточку") }
                }
                item {
                    entry.source?.takeIf { it != entry.title }?.let {
                        Text("Исходная строка: $it", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(editedTitle, { editedTitle = it }, singleLine = true,
                        label = { Text("Уточнить название или IMDb ID") })
                    TextButton({
                        run {
                            require(repo.editQuery(row, editedTitle)) { "Введите одно название или IMDb ID." }
                            review = null
                            schedule()
                        }
                    }, enabled = editedTitle.isNotBlank() && !busy) { Text("Искать снова") }
                    TextButton({ run { repo.skip(row); review = null } }) { Text("Пропустить позицию") }
                }
            }
        }, confirmButton = {
            TextButton(onClick = {
                run {
                    repo.choose(row, match)
                    if (match?.localId != null) repo.applyExisting(row, replaceTier, changeStatus)
                    review = null
                }
            }, enabled = match != null && !busy) { Text("Подтвердить выбор") }
        }, dismissButton = { TextButton({ review = null }) { Text("Закрыть") } })
    }

    undo?.let { conflicts ->
        AlertDialog(onDismissRequest = { undo = null }, title = { Text("Отменить изменения импорта?") },
            text = { Text("Карточки, изменённые после импорта, будут сохранены. Обнаружено конфликтов: $conflicts.") },
            confirmButton = { TextButton({
                val id = selected ?: return@TextButton
                undo = null
                run { message = "Отмена завершена. Сохранено конфликтующих карточек: ${repo.undo(id)}." }
            }) { Text("Отменить импорт") } },
            dismissButton = { TextButton({ undo = null }) { Text("Назад") } })
    }
}

private fun matchLabel(match: LibraryMatch) = listOfNotNull(match.title,
    match.original?.takeIf { it != match.title }, match.year?.toString(), match.type?.let { MediaType.byCode(it).title },
    match.imdb, match.localStatus?.let { MediaStatus.byCode(it).title }, match.localTier?.let { "Тир $it" },
    if (match.localId != null) "Медиатека" else null).joinToString(" · ")

private fun stateLabel(state: String) = when (state) {
    "queued" -> "В очереди"
    "paused" -> "Приостановлен"
    "review" -> "На проверке"
    "ready" -> "Готово к сохранению"
    "existing" -> "Совпадение в медиатеке"
    "missing" -> "Не найдено"
    "ambiguous" -> "Нужно уточнить"
    "failed" -> "Ошибка"
    "skipped" -> "Пропущено"
    "added" -> "Добавлено"
    "changed" -> "Обновлено"
    "cancelled" -> "Очередь отменена"
    "undone" -> "Отменено"
    "conflict" -> "Изменения сохранены"
    else -> state
}

private fun columnLabel(key: String) = when (key) {
    "title" -> "Название"
    "originalTitle" -> "Оригинальное название"
    "year" -> "Год"
    "imdbId" -> "IMDb ID"
    "type" -> "Тип"
    "category" -> "Категория"
    "status" -> "Статус"
    "personalRating" -> "Оценка"
    "tier" -> "Тир"
    "watchedAt" -> "Дата просмотра"
    "comment" -> "Комментарий"
    "watchedSeasons" -> "Просмотрено сезонов"
    "rewatchCount" -> "Повторные просмотры"
    else -> key
}
