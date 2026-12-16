package com.sk.app.ui.finance

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sk.app.BuildConfig
import com.sk.app.ui.common.openExternalUrl

private const val CONSOLE = "https://console.firebase.google.com/"
private const val QUOTAS = "https://firebase.google.com/docs/firestore/quotas?hl=ru"

internal fun firebaseConsoleUrl(project: String): String =
    if (project.isBlank()) CONSOLE else "${CONSOLE}project/$project/overview"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FirebaseGuide(close: () -> Unit) {
    val context = LocalContext.current
    val project = BuildConfig.FIREBASE_PROJECT
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(topBar = {
            TopAppBar(title = { Text("Firebase в SK") }, navigationIcon = { FinanceBackButton(close) })
        }) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Firebase хранит общую копию бюджета и передаёт изменения между телефонами. Для повседневной работы достаточно SK.")
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Для владельца проекта", style = MaterialTheme.typography.titleMedium)
                        if (project.isNotBlank()) Text(project, style = MaterialTheme.typography.bodyMedium)
                        Text("В браузере войдите в Google под аккаунтом владельца. Откройте Firestore → Usage (Использование). Там видны чтения, записи и удаления по дням.")
                        Button(
                            onClick = { openExternalUrl(context, firebaseConsoleUrl(project)) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Открыть консоль Firebase") }
                        Text("Второму участнику нужен только код приглашения из SK. Давать ему доступ к консоли не требуется.",
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
                GuideSection("Как проверить обмен",
                    "На обоих телефонах откройте «Синхронизация финансов». Проверьте время последнего обмена и число ожидающих отправки записей. Если очередь пуста, сравните последнюю операцию на обоих устройствах.",
                    "Если изменения задержались, проверьте интернет и нажмите «Синхронизировать сейчас» на каждом телефоне. При конфликте сравните обе версии записи перед выбором.")
                GuideSection("Бесплатный тариф Spark",
                    "На весь проект доступно 50 000 чтений, 20 000 записей и 20 000 удалений в сутки. Объём хранения — 1 ГиБ. Одна операция в SK может затрагивать несколько документов.",
                    "Проверьте расход через неделю после подключения, затем примерно раз в месяц. Если исчерпан суточный лимит, дождитесь его обновления и повторите обмен. Очередь останется на телефоне. Не удаляйте SK и не очищайте данные.")
                OutlinedButton(onClick = { openExternalUrl(context, QUOTAS) }) {
                    Text("Актуальные лимиты Firestore")
                }
                HorizontalDivider()
                GuideSection("Как подключить два телефона",
                    "1. На телефоне с основным бюджетом войдите через Google, укажите имя и название бюджета. Нажмите «Создать общее пространство» и подтвердите загрузку данных.",
                    "2. Дождитесь статуса «Синхронизировано». Нажмите «Пригласить участника» и передайте код лично. Он действует 24 часа.",
                    "3. На втором телефоне войдите с другим аккаунтом Google, укажите имя, введите код и нажмите «Отправить запрос».",
                    "4. Сверьте последние восемь символов идентификатора запроса на обоих телефонах. Подтвердите участника на первом. На втором нажмите «Проверить доступ» и выберите общее пространство.")
                GuideSection("Как сохранить данные",
                    "Исправляйте операции в SK. Изменения в консоли могут затронуть весь бюджет. Не меняйте правила доступа и не удаляйте документы в Firestore вручную.",
                    "Перед переносом на новый телефон дождитесь отправки всех изменений и сохраните экспорт за пределами приложения. Локальные копии удаляются вместе с SK.")
            }
        }
    }
}

@Composable
private fun GuideSection(title: String, vararg paragraphs: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        paragraphs.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
    }
}
