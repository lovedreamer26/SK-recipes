package com.sk.app.ui.leisure.watch

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sk.app.data.omdb.OmdbResult
import com.sk.app.data.omdb.OmdbSearchItem
import com.sk.app.data.repo.MediaTitleInput
import com.sk.app.domain.*
import com.sk.app.ui.common.appContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun openMoviePage(context: Context, url: String) {
    if (!MoviePlatforms.approvedUrl(url)) return
    val manager = context.packageManager
    val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
        .addCategory(Intent.CATEGORY_BROWSABLE)
    val browsers = manager.queryIntentActivities(probe, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        .map { it.activityInfo.packageName }.distinct()
    val preferred = manager.resolveActivity(probe, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo?.packageName
    val options = browsers.map { Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(it) }
    val intent = options.find { it.`package` == preferred } ?: when (options.size) {
        0 -> {
            android.widget.Toast.makeText(context, "Браузер не найден", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        1 -> options.first()
        else -> Intent.createChooser(options.first(), "Открыть в браузере")
            .putExtra(Intent.EXTRA_INITIAL_INTENTS, options.drop(1).toTypedArray())
    }
    try {
        context.startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, "Браузер недоступен", android.widget.Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        android.widget.Toast.makeText(context, "Не удалось открыть браузер", android.widget.Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun ManualMovieSearchScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { DiaryHeading("Внешние ресурсы", onBack) }
        items(MoviePlatforms.all) { platform ->
            ElevatedCard(onClick = { openMoviePage(context, platform.url) }) {
                ListItem(
                    headlineContent = { Text(platform.name) },
                    supportingContent = { Text(platform.description) },
                    leadingContent = { Icon(Icons.Filled.Public, contentDescription = null) }
                )
            }
        }
    }
}

@Composable
fun SharedMovieScreen(text: String, onBack: () -> Unit, onManualSearch: () -> Unit, onSaved: (Long) -> Unit) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    val url = remember(text) { MoviePlatforms.url(text) }
    val imdb = remember(url) { url?.let(MoviePlatforms::imdbId) }
    var name by remember(text) { mutableStateOf(MoviePlatforms.sharedTitle(text)) }
    var work by remember(text) { mutableStateOf<OmdbWork?>(null) }
    var candidates by remember(text) { mutableStateOf<List<OmdbSearchItem>>(emptyList()) }
    var error by remember(text) { mutableStateOf<String?>(null) }
    var busy by remember(text) { mutableStateOf(false) }
    var manual by remember(text) { mutableStateOf(false) }
    var manualType by remember(text) { mutableStateOf(MediaType.OTHER) }

    suspend fun load(id: String? = null) {
        busy = true
        error = null
        work = null
        candidates = emptyList()
        try {
            if (id != null) {
                when (val result = container.movieSearch.details(id)) {
                    is OmdbResult.Ok -> work = result.value
                    is OmdbResult.Err -> error = result.message
                }
            } else if (name.isNotBlank()) {
                when (val result = container.movieSearch.search(name, 1, null, null)) {
                    is OmdbResult.Ok -> {
                        candidates = result.value.items.distinctBy { it.imdbID }
                        if (candidates.isEmpty()) error = "Не удалось определить произведение."
                    }
                    is OmdbResult.Err -> error = result.message
                }
            } else error = "Введите название произведения."
        } finally { busy = false }
    }

    LaunchedEffect(text) { load(imdb) }
    BackHandler(onBack = onBack)

    suspend fun save(found: OmdbWork?) {
        busy = true
        error = null
        try {
            val existing = container.media.allTitles()
            val manualName = name.trim()
            val names = listOfNotNull(found?.title, found?.titleRu, manualName.takeIf { found == null })
                .map(MediaNormalizer::normalize).filter(String::isNotBlank).toSet()
            val duplicate = found?.let { container.media.findByImdb(it.imdbId) } ?: existing.firstOrNull { title ->
                val matchingName = listOfNotNull(title.title, title.originalTitle).any { MediaNormalizer.normalize(it) in names }
                matchingName && (found == null || title.imdbId == null && title.year == found.year && found.year != null &&
                    (title.type == MediaType.OTHER || title.type.code == found.type.code))
            }
            val id = duplicate?.id ?: if (found != null) container.media.createFromOmdb(found)
                else container.media.save(MediaTitleInput(title = manualName, type = manualType))
            if (duplicate != null && found != null && duplicate.imdbId == null) container.media.linkToOmdb(id, found)
            if (url != null) container.media.updateDiary(id) { it.copy(links = (it.links + url).distinct()) }
            onSaved(id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = "Не удалось сохранить карточку. Попробуйте ещё раз."
        } finally { busy = false }
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { DiaryHeading("Добавить из ссылки", onBack) }
        item {
            url?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            OutlinedTextField(name, { name = it }, label = { Text("Название произведения") },
                enabled = !busy, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(onClick = { scope.launch { load() } }, enabled = !busy && name.isNotBlank()) { Text("Найти") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        items(candidates, key = { it.imdbID }) { item ->
            TextButton(onClick = { scope.launch { load(item.imdbID) } }, enabled = !busy) {
                Text("${item.titleRu ?: item.Title} · ${item.Year}")
            }
        }
        item {
            work?.let { film ->
                Text("${film.titleRu ?: film.title} · ${film.year ?: "год неизвестен"}", style = MaterialTheme.typography.titleMedium)
                film.imdbRating?.let { Text("IMDb $it") }
                Button(onClick = { scope.launch { save(film) } }, enabled = !busy) {
                    Text("Сохранить в медиатеку")
                }
            }
            if (manual) {
                Text("Тип произведения")
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(MediaType.MOVIE to "Фильм", MediaType.SERIES to "Сериал",
                        MediaType.OTHER to "Не указан").forEach { (type, label) ->
                        FilterChip(manualType == type, { manualType = type }, { Text(label) }, enabled = !busy)
                    }
                }
                Button(onClick = { scope.launch { save(null) } }, enabled = name.isNotBlank() && !busy) {
                    Text("Подтвердить создание карточки")
                }
            } else if (work == null && !busy) {
                OutlinedButton(onClick = { manual = true }) { Text("Создать карточку вручную") }
            }
            TextButton(onClick = onManualSearch) { Text("Открыть ручной поиск") }
        }
    }
}
