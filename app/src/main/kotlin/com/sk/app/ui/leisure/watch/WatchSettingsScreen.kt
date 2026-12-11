package com.sk.app.ui.leisure.watch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.ui.common.openExternalUrl
import com.sk.app.ui.common.skViewModel

private const val PROJECT_DESCRIPTION = "Personal non-commercial Android application for searching movies and TV shows, viewing IMDb ratings, and managing a personal watchlist."

/** Инструкция доступна при первом подключении и из настроек раздела. */
@Composable
fun WatchSettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel = skViewModel(key = "watch-omdb-settings") { WatchOmdbSettingsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    // Ключ не сохраняется в savedInstanceState или в истории навигации.
    var key by remember { mutableStateOf("") }
    var step by rememberSaveable { mutableStateOf(1) }
    var copied by remember { mutableStateOf(false) }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Подключение OMDb", style = MaterialTheme.typography.titleLarge)
        Text("Шаг $step из 5", style = MaterialTheme.typography.labelLarge)
        when (step) {
            1 -> {
                Text("Знакомство с сервисом", style = MaterialTheme.typography.titleMedium)
                Text("OMDb помогает искать фильмы и сериалы, включая анимацию и аниме, получать описания, постеры и рейтинги IMDb. Бесплатный тариф FREE — 1000 запросов в сутки. Контент предоставляется по лицензии CC BY-NC 4.0 для некоммерческого использования с указанием источника.")
                Text("Поиск по русским названиям использует Wikidata. Если нужного фильма нет, уточните название, добавьте год или укажите IMDb ID.")
                OutlinedButton(onClick = { openExternalUrl(context, "https://www.omdbapi.com/") }) { Text("Официальный сайт OMDb") }
            }
            2 -> {
                Text("Получение API-ключа", style = MaterialTheme.typography.titleMedium)
                Text("Откройте форму по кнопке ниже. В Account Type выберите FREE! (1,000 daily limit). Укажите Email, First Name (имя), Last Name (фамилию). В поле Use опишите назначение приложения и нажмите Submit. Отдельный аккаунт или подписка Patreon для бесплатного ключа не нужны.")
                OutlinedButton(onClick = { openExternalUrl(context, "https://www.omdbapi.com/apikey.aspx") }) { Text("Открыть форму получения ключа") }
                Text("Готовое описание для поля Use:", style = MaterialTheme.typography.labelLarge)
                Text(PROJECT_DESCRIPTION)
                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(PROJECT_DESCRIPTION)); copied = true }) {
                    Text(if (copied) "Описание скопировано" else "Скопировать описание")
                }
                Text("После заполнения формы вернитесь в SK через список открытых приложений. Этот шаг останется открытым.")
            }
            3 -> {
                Text("Письмо и активация", style = MaterialTheme.typography.titleMedium)
                Text("Откройте письмо OMDb на указанной почте. Перейдите по ссылке активации из письма, затем скопируйте API-ключ. До активации сервис может отклонять запросы.")
                Text("Если письма нет, проверьте папку «Спам». На сайте предупреждают о задержках для Yahoo и Microsoft (Outlook, Hotmail, Live). Если прошло больше часа, воспользуйтесь ссылкой Contact на сайте OMDb.")
                Text("Вернитесь в SK и перейдите к вводу ключа. Пароль от почты приложению не нужен.")
            }
            4 -> {
                Text("Ввод ключа", style = MaterialTheme.typography.titleMedium)
                Text("Ключ хранится только на устройстве и не входит в экспорт или резервную копию. Списки «Хочу посмотреть» и «Посмотрел» доступны без ключа и без интернета.")
                OutlinedTextField(
                    value = key, onValueChange = { key = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("API-ключ OMDb") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), enabled = !state.isChecking
                )
                OutlinedButton(onClick = { key = clipboard.getText()?.text?.trim().orEmpty() }, enabled = !state.isChecking) { Text("Вставить из буфера") }
                Button(onClick = { viewModel.saveAndCheck(key); key = ""; step = 5 }, enabled = key.isNotBlank() && !state.isChecking) { Text("Сохранить и проверить") }
                if (state.hasKey) {
                    OutlinedButton(onClick = { viewModel.check(); step = 5 }, enabled = !state.isChecking) { Text("Проверить сохранённый ключ") }
                }
            }
            5 -> {
                Text("Проверка подключения", style = MaterialTheme.typography.titleMedium)
                Text(when {
                    state.isChecking -> "Выполняется запрос к OMDb…"
                    state.isConnected -> "Подключение подтверждено"
                    state.hasKey -> "Ключ сохранён. Успешное подключение пока не подтверждено."
                    else -> "Ключ ещё не задан. Вернитесь к шагу 4."
                })
                Text("Проверка обращается к OMDb по IMDb ID tt0111161 и проверяет полученную карточку. Сохранённый кэш для проверки не используется.")
                state.message?.let { Text(it, color = if (state.isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
                if (state.hasKey) {
                    Button(onClick = viewModel::check, enabled = !state.isChecking) { Text("Повторить проверку") }
                    OutlinedButton(onClick = viewModel::deleteKey, enabled = !state.isChecking) { Text("Удалить ключ") }
                }
                if (state.isConnected) Button(onClick = onBack) { Text("Готово") }
            }
        }
        if (step < 4) Button(onClick = { step++ }) { Text("Далее") }
        if (step > 1) OutlinedButton(onClick = { step-- }, enabled = !state.isChecking) { Text("Предыдущий шаг") }
        OutlinedButton(onClick = onBack) { Text("Вернуться в раздел") }
        Text("Источник: OMDb API • omdbapi.com • CC BY-NC 4.0", style = MaterialTheme.typography.bodySmall)
    }
}
