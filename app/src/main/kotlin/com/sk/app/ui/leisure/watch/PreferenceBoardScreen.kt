package com.sk.app.ui.leisure.watch

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.*
import com.sk.app.ui.common.appContainer
import com.sk.app.ui.leisure.watchlist.MediaPoster
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PreferenceBoardScreen(onBack: () -> Unit, onOpenTitle: (Long) -> Unit, onRecommend: () -> Unit) {
    val container = appContainer()
    val repo = container.libraryImport
    val scope = rememberCoroutineScope()
    val titles by container.media.observeTitles().collectAsStateWithLifecycle(emptyList())
    val settings by repo.settings.collectAsStateWithLifecycle(null)
    val progress = remember(settings?.assignment) { TierAssignmentProgress.decode(settings?.assignment.orEmpty()) }
    var mode by rememberSaveable { mutableStateOf("board") }
    var filter by rememberSaveable { mutableStateOf<MediaCategory?>(null) }
    var untiered by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var collapsed by rememberSaveable { mutableStateOf(listOf("")) }
    var menu by remember { mutableStateOf<MediaTitle?>(null) }
    var bulk by remember { mutableStateOf(false) }
    var assignmentBusy by remember { mutableStateOf(false) }
    var dragged by remember { mutableStateOf<Long?>(null) }
    val targets = remember { mutableMapOf<String, Rect>() }
    val filtered by produceState(emptyList<MediaTitle>(), titles, filter, untiered, query) {
        value = withContext(Dispatchers.Default) {
            val term = MediaNormalizer.normalize(query)
            titles.filter {
                (filter == null || it.category == filter) && (!untiered || it.preferenceTier == null) &&
                    (term.isEmpty() || MediaNormalizer.normalize(it.title).contains(term) ||
                        MediaNormalizer.normalize(it.originalTitle.orEmpty()).contains(term))
            }
        }
    }
    val grouped = remember(filtered) { filtered.groupBy { it.preferenceTier?.name.orEmpty() } }
    val assigned = remember(titles) { titles.count { it.preferenceTier != null } }
    val byId = remember(titles) { titles.associateBy { it.id } }
    val next = progress.pending.firstNotNullOfOrNull(byId::get)

    fun saveProgress(value: TierAssignmentProgress) = scope.launch {
        repo.saveAssignment(Json.encodeToString(TierAssignmentProgress.serializer(), value))
    }

    fun startAssignment(category: MediaCategory? = filter) {
        val pending = titles.filter { it.status == MediaStatus.WATCHED && it.preferenceTier == null &&
            (category == null || it.category == category) }.map { it.id }
        saveProgress(TierAssignmentProgress(pending = pending, category = category))
        mode = "assignment"
    }

    fun advance(tier: PreferenceTier?, assign: Boolean) {
        val id = next?.id ?: return
        if (assignmentBusy) return
        assignmentBusy = true
        val updated = progress.copy(pending = progress.pending.dropWhile { it != id }.drop(1),
            previous = progress.previous + id)
        val serialized = Json.encodeToString(TierAssignmentProgress.serializer(), updated)
        scope.launch {
            try {
                if (assign) repo.assignAndAdvance(id, tier, serialized) else repo.saveAssignment(serialized)
            } finally { assignmentBusy = false }
        }
    }

    fun back() {
        if (mode == "board") onBack() else { mode = "board"; selected = emptySet() }
    }

    BackHandler(mode != "board") { back() }
    Column(Modifier.fillMaxSize()) {
        DiaryHeading(when (mode) {
            "assignment" -> "Распределение по тирам"
            "select" -> "Выбор произведений"
            "stats" -> "Статистика предпочтений"
            else -> "Мои предпочтения"
        }, ::back)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (mode in setOf("board", "select")) {
                item {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Поиск по названию") })
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(filter == null && !untiered, { filter = null; untiered = false }, { Text("Все") })
                        MediaCategory.entries.forEach { category ->
                            FilterChip(filter == category, { filter = category; untiered = false }, { Text(category.label) })
                        }
                        FilterChip(untiered, { untiered = !untiered; filter = null }, { Text("Без тира") })
                    }
                }
            }
            when (mode) {
                "board" -> {
                    item {
                        Text("$assigned из ${titles.size} с тиром · ${if (titles.isEmpty()) 0 else assigned * 100 / titles.size}%")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton({ if (progress.pending.isEmpty()) startAssignment() else mode = "assignment" }) {
                                Text(if (progress.pending.isEmpty()) "Распределить по одному" else "Продолжить распределение")
                            }
                            OutlinedButton({ mode = "select" }) { Text("Выбрать несколько") }
                            OutlinedButton({ mode = "stats" }) { Text("Статистика") }
                            Button(onRecommend) { Text("Рекомендации по предпочтениям") }
                        }
                    }
                    val tiers = if (untiered) listOf("") else PreferenceTier.entries.map { it.name } + ""
                    items(tiers, key = { "tier-$it" }) { key ->
                        val rows = grouped[key].orEmpty()
                        DisposableEffect(key) { onDispose { targets.remove(key) } }
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            TextButton(onClick = { collapsed = if (key in collapsed) collapsed - key else collapsed + key },
                                modifier = Modifier.fillMaxWidth().onGloballyPositioned { targets[key] = it.boundsInRoot() }) {
                                Text("${key.ifBlank { "Без тира" }} · ${rows.size} ${if (key in collapsed) "▸" else "▾"}")
                            }
                            if (key !in collapsed && rows.isNotEmpty()) LazyRow(
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(rows, key = { it.id }) { title ->
                                    var location by remember { mutableStateOf<LayoutCoordinates?>(null) }
                                    Column(Modifier.width(100.dp)) {
                                        BoardPoster(title, Modifier.fillMaxWidth().height(135.dp)
                                            .onGloballyPositioned { location = it }
                                            .pointerInput(title.id, key) {
                                                var point = Offset.Zero
                                                detectDragGesturesAfterLongPress(
                                                    onDragStart = { position ->
                                                        point = location?.localToRoot(position) ?: position
                                                        dragged = title.id
                                                    },
                                                    onDrag = { change, delta -> change.consume(); point += delta },
                                                    onDragCancel = { dragged = null },
                                                    onDragEnd = {
                                                        val target = targets.entries.firstOrNull { it.value.contains(point) }?.key
                                                        dragged = null
                                                        if (target != null && target != key) scope.launch {
                                                            repo.assign(listOf(title.id), PreferenceTier.parse(target))
                                                        }
                                                    }
                                                )
                                            }.clickable { onOpenTitle(title.id) })
                                        Text(title.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        TextButton({ menu = title }) { Text("Тир") }
                                    }
                                }
                            }
                        }
                    }
                    if (dragged != null) item { Text("Перетащите на заголовок тира.") }
                }
                "select" -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({ bulk = true }, enabled = selected.isNotEmpty()) { Text("Назначить тир (${selected.size})") }
                            TextButton({ selected = filtered.mapTo(mutableSetOf()) { it.id } }) { Text("Выбрать видимые") }
                        }
                    }
                    items(filtered, key = { it.id }) { title ->
                        Row(Modifier.fillMaxWidth().clickable {
                            selected = if (title.id in selected) selected - title.id else selected + title.id
                        }) {
                            Checkbox(title.id in selected, {
                                selected = if (it) selected + title.id else selected - title.id
                            })
                            Text(title.title + title.preferenceTier?.let { " · ${it.name}" }.orEmpty(), Modifier.padding(top = 12.dp))
                        }
                    }
                }
                "assignment" -> item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(progress.category == null, { startAssignment(null) }, { Text("Все") })
                        MediaCategory.entries.forEach { category ->
                            FilterChip(progress.category == category, { startAssignment(category) }, { Text(category.label) })
                        }
                    }
                    if (next != null) {
                        Text("Осталось: ${progress.pending.size} · Пройдено: ${progress.previous.size}")
                        BoardPoster(next, Modifier.width(144.dp).height(216.dp).clickable { onOpenTitle(next.id) })
                        Text(next.title, style = MaterialTheme.typography.titleLarge)
                        next.preferenceTier?.let { Text("Текущий тир: ${it.name}") }
                        TierChoices(!assignmentBusy, { advance(it, true) })
                        TextButton({ advance(null, false) }, enabled = !assignmentBusy) { Text("Пропустить") }
                    } else Text("Произведения для распределения закончились.")
                    TextButton({
                        val previous = progress.previous.lastOrNull() ?: return@TextButton
                        saveProgress(progress.copy(pending = listOf(previous) + progress.pending, previous = progress.previous.dropLast(1)))
                    }, enabled = progress.previous.isNotEmpty() && !assignmentBusy) { Text("Предыдущее произведение") }
                }
                "stats" -> item { PreferenceStatisticsSection(titles) }
            }
        }
    }
    menu?.let { title ->
        TierDialog(title.title, { menu = null }) { value ->
            menu = null
            scope.launch { repo.assign(listOf(title.id), value) }
        }
    }
    if (bulk) TierDialog("Назначить тир · ${selected.size}", { bulk = false }) { value ->
        bulk = false
        val ids = selected
        scope.launch { repo.assign(ids, value); selected = emptySet(); mode = "board" }
    }
}

@Composable
internal fun PreferenceStatisticsSection(titles: List<MediaTitle>) {
    val watched = remember(titles) { titles.filter { it.status == MediaStatus.WATCHED } }
    val complete = remember(watched) { watched.count { it.preferenceTier != null } }
    val tierCounts = remember(titles) { titles.groupingBy { it.preferenceTier }.eachCount() }
    val byCategory = remember(titles) { titles.filter { it.preferenceTier != null }.groupingBy { it.category }.eachCount() }
    val allTieredGenres = remember(titles) {
        PreferencePrompt.genres(titles, PreferenceTier.entries.toSet()).toMap()
    }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Предпочтения", style = MaterialTheme.typography.titleMedium)
            val percent = if (watched.isEmpty()) 0 else complete * 100 / watched.size
            Text("Просмотрено: ${watched.size} · с тиром: $complete ($percent%)")
            Text(PreferenceTier.entries.joinToString(" · ") { "${it.name} ${tierCounts[it] ?: 0}" })
            Text("Без тира: ${tierCounts[null] ?: 0}")
            Text(MediaCategory.entries.joinToString(" · ") { "${it.label} ${byCategory[it] ?: 0}" })
            listOf("Жанры в S и A" to setOf(PreferenceTier.S, PreferenceTier.A),
                "Жанры в D, E и F" to setOf(PreferenceTier.D, PreferenceTier.E, PreferenceTier.F)).forEach { (label, tiers) ->
                val genres = remember(titles, tiers) { PreferencePrompt.genres(titles, tiers).take(12) }
                if (genres.isNotEmpty()) {
                    Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    genres.forEach { (genre, count) ->
                        val total = allTieredGenres.entries.firstOrNull { it.key.equals(genre, true) }?.value ?: count
                        Text("$genre · $count из $total с тиром")
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardPoster(title: MediaTitle, modifier: Modifier) {
    val container = appContainer()
    val path by produceState(title.posterPath, title.posterPath, title.omdbPosterUrl) {
        value = title.posterPath ?: container.omdbImages.image(title.omdbPosterUrl)?.absolutePath
    }
    MediaPoster(path, title.title, modifier)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TierChoices(enabled: Boolean = true, onSelect: (PreferenceTier?) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PreferenceTier.entries.forEach { tier ->
            OutlinedButton({ onSelect(tier) }, enabled = enabled, contentPadding = PaddingValues(horizontal = 12.dp)) { Text(tier.name) }
        }
        TextButton({ onSelect(null) }, enabled = enabled) { Text("Без тира") }
    }
}

@Composable
internal fun TierDialog(title: String, onClose: () -> Unit, onSelect: (PreferenceTier?) -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text(title) }, text = { TierChoices(onSelect = onSelect) },
        confirmButton = { TextButton(onClose) { Text("Закрыть") } })
}

@Composable
internal fun MediaTierButton(title: MediaTitle) {
    val repository = appContainer().libraryImport
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    OutlinedButton({ open = true }) { Text(title.preferenceTier?.let { "Тир ${it.name}" } ?: "Назначить тир") }
    if (open) TierDialog(title.title, { open = false }) { tier ->
        open = false
        scope.launch { repository.assign(listOf(title.id), tier) }
    }
}
