package com.sk.app.ui.leisure.watch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.ui.common.openExternalUrl
import com.sk.app.ui.common.skViewModel
import kotlinx.coroutines.launch

/** Адрес страницы, где выдают ключ TMDB. */
private const val TMDB_API_URL = "https://www.themoviedb.org/settings/api"

/** Адрес регистрации в TMDB. */
private const val TMDB_SIGNUP_URL = "https://www.themoviedb.org/signup"

/**
 * Настройки раздела «Что посмотреть?».
 *
 * Здесь задаётся собственный ключ TMDB и язык данных. Ключ хранится
 * отдельно от коллекции и не попадает ни в резервную копию, ни в экспорт.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun WatchSettingsScreen(onBack: () -> Unit) {
    val viewModel = skViewModel(key = "watch-settings") { WatchViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var key by remember { mutableStateOf("") }
    var checkResult by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }

    val linkColor = MaterialTheme.colorScheme.primary
    val signupLink: AnnotatedString = remember(linkColor) {
        buildAnnotatedString {
            append("Нет аккаунта? ")
            withLink(
                link = LinkAnnotation.Url(
                    url = TMDB_SIGNUP_URL,
                    styles = TextLinkStyles(
                        style = SpanStyle(
                            color = linkColor,
                            textDecoration = TextDecoration.Underline
                        )
                    )
                )
            ) {
                append("Зарегистрируйтесь на themoviedb.org/signup")
            }
            append(" — это бесплатно и занимает минуту.")
        }
    }

    LaunchedEffect(state.tmdb.apiKey) {
        if (key.isBlank() && state.tmdb.apiKey.isNotBlank()) key = state.tmdb.apiKey
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Настройки «Что посмотреть?»") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Ключ TMDB",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Ключ берётся на сайте themoviedb.org и остаётся в вашем устройстве: " +
                    "он не отправляется на наш сервер и не попадает в резервную копию. " +
                    "Без ключа приложение работает офлайн — с вашей локальной коллекцией.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Как получить ключ",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "1. Зарегистрируйтесь на themoviedb.org — аккаунт бесплатный.\n" +
                    "2. Откройте настройки аккаунта → «API» → запросите ключ; " +
                    "одобрение обычно приходит сразу.\n" +
                    "3. Скопируйте «API Key (v3 auth)» — 32 символа — и вставьте в поле ниже.\n" +
                    "«API Read Access Token» не подходит: приложению нужен именно ключ v3.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { openExternalUrl(context, TMDB_API_URL) }) {
                    Text("Открыть сайт TMDB")
                }
            }
            Text(
                text = signupLink,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = key,
                onValueChange = { key = it; checkResult = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("API-ключ") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.setApiKey(key) },
                    enabled = key.isNotBlank()
                ) { Text("Сохранить") }
                OutlinedButton(
                    onClick = {
                        checking = true
                        checkResult = null
                        scope.launch {
                            checkResult = viewModel.checkTmdb()
                            checking = false
                        }
                    },
                    enabled = state.tmdb.hasKey && !checking
                ) { Text(if (checking) "Проверка…" else "Проверить связь") }
            }
            if (checkResult != null) {
                Text(
                    text = checkResult.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "Язык данных",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ru-RU" to "Русский", "en-US" to "Английский").forEach { (code, title) ->
                    FilterChip(
                        selected = state.tmdb.language == code,
                        onClick = { viewModel.setLanguage(code) },
                        label = { Text(title) }
                    )
                }
            }

            Text(
                text = "Кэш базы",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Ответы TMDB и картинки сохраняются на устройстве: витрины и " +
                    "карточки открываются без сети.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "Данные предоставлены TMDB. Этот продукт использует API TMDB, " +
                    "но не сертифицирован TMDB.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
