package com.sk.app.ui.finance

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.SkApplication
import com.sk.app.finance.sync.SyncEngine
import com.sk.app.finance.sync.SyncState
import java.text.DateFormat
import java.util.Date

@Composable
private fun syncEngine() = (LocalContext.current.applicationContext as SkApplication).container.sync

@Composable
internal fun syncState() = syncEngine().state.collectAsStateWithLifecycle().value

@Composable
fun SyncEntry(compact: Boolean) {
    val state = syncState()
    var open by remember { mutableStateOf(false) }
    Surface(onClick = { open = true }, shape = MaterialTheme.shapes.large,
        color = if (state.conflicts.isEmpty()) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.errorContainer) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.CloudSync,null)
            Column(Modifier.weight(1f)) {
                Text(if (compact && state.active) state.info["title"]?.toString() ?: "Общие финансы" else "Синхронизация финансов",
                    style = MaterialTheme.typography.titleSmall)
                Text(when {
                    state.applicant.isNotEmpty() -> "Запрос · ${state.applicant}"
                    state.pending > 0 -> "${state.status} · ${state.pending} в очереди"
                    else -> state.status
                },
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (open) SyncPanel(syncEngine(),state) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SyncPanel(engine: SyncEngine, state: SyncState, close: () -> Unit) {
    val activity = generateSequence(LocalContext.current) {
        (it as? android.content.ContextWrapper)?.baseContext
    }.filterIsInstance<Activity>().firstOrNull()
    val clipboard = LocalClipboardManager.current
    var name by remember { mutableStateOf("") }
    var title by remember(state.info["title"]) { mutableStateOf(state.info["title"]?.toString() ?: "Семейный бюджет") }
    var code by remember { mutableStateOf("") }
    var showGuide by rememberSaveable { mutableStateOf(false) }
    var question by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<() -> Unit>({}) }
    fun ask(text: String, action: () -> Unit) { question = text; confirm = action }
    val warning = "Финансы будут храниться в Google Firebase. Сквозного шифрования нет. Не указывайте банковские реквизиты."
    val disconnect = "Сохранить отдельную копию и отключить обмен? Неотправленных изменений — ${state.pending}. Чтобы сначала отправить их, нажмите «Отмена» и «Синхронизировать сейчас». Данные на устройстве и в облаке сохранятся."
    fun date(ms: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(Date(ms))
    LaunchedEffect(state.uid,state.active) {
        if (state.uid.isNotEmpty() && !state.active) engine.loadSpaces()
    }
    Dialog(onDismissRequest=close, properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Scaffold(topBar={ TopAppBar(title={ Text("Общие финансы") },navigationIcon={ FinanceBackButton(close) }) }) { pad ->
            Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(state.status,style=MaterialTheme.typography.headlineSmall)
                if (state.active && state.applicant.isNotEmpty()) Text("Запрос на подключение · ${state.applicant}")
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (state.error.isNotEmpty()) Text(state.error,color=MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = { showGuide = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Firebase · инструкция и консоль")
                }
                if (!state.active) {
                    Text("Финансы хранятся на устройстве. Для общего кошелька нужны два разных аккаунта Google.")
                    Text(warning,style=MaterialTheme.typography.bodyMedium)
                    if (!state.configured) {
                        Text("В этой сборке Firebase не настроен. Доступны локальные финансы и резервные копии.")
                    } else if (state.uid.isEmpty()) {
                        Button(enabled=activity != null && !state.busy,onClick={ activity?.let { engine.login(it) } }) { Text("Войти через Google") }
                    } else {
                        if (state.request.isNotEmpty()) {
                            Text(state.request)
                            Text("Код вашего аккаунта · ${state.uid.takeLast(8)}")
                        }
                        state.available.forEach { space ->
                            val id = space["id"].toString()
                            Button(enabled=!state.busy && space["ready"] == true,onClick={
                                ask("Текущие финансы сохранятся в отдельной копии и будут заменены общими данными без объединения. Кухня и досуг останутся без изменений. $warning") { engine.download(id) }
                            }) { Text("Подключиться · ${space["title"]}") }
                        }
                        OutlinedButton(onClick={ engine.loadSpaces() }) { Text("Проверить доступ") }
                        if (state.available.isEmpty()) {
                            OutlinedTextField(name,{name=it.take(60)},label={Text("Ваше имя")},singleLine=true)
                            Text("Создать пространство",style=MaterialTheme.typography.titleMedium)
                            OutlinedTextField(title,{title=it.take(80)},label={Text("Название")},singleLine=true)
                            Button(enabled=name.isNotBlank() && title.isNotBlank() && !state.busy,onClick={
                                ask("Создать копию и загрузить кошелёк, справочники, историю, платежи и планы? $warning") { engine.create(title.trim(),name.trim()) }
                            }) { Text("Создать общее пространство") }
                            HorizontalDivider()
                            Text("Подключиться по приглашению",style=MaterialTheme.typography.titleMedium)
                            OutlinedTextField(code,{code=it.take(40)},label={Text("Код SK-…")},singleLine=true)
                            Button(enabled=name.isNotBlank() && code.isNotBlank() && !state.busy,onClick={engine.join(code,name.trim())}) { Text("Отправить запрос") }
                        }
                    }
                } else {
                    Text(state.info["title"]?.toString() ?: "Общие финансы",style=MaterialTheme.typography.titleLarge)
                    Text("Последняя синхронизация · " + if (state.last > 0) date(state.last) else "ещё не завершена")
                    Text("Ожидают отправки · ${state.pending}")
                    Button(onClick={engine.sync()}) { Text("Синхронизировать сейчас") }
                    if (state.uid.isEmpty() && activity != null) OutlinedButton(onClick={engine.login(activity)}) { Text("Войти через Google") }
                    state.conflicts.forEach { conflict ->
                        FinanceCard(title="Конфликт данных") {
                            Column {
                                Text("На этом устройстве · ${conflict.local}")
                                Text("В облаке · ${conflict.remote}")
                                TextButton(onClick={ask("Передать вашу версию в облако?"){engine.resolve(conflict.doc,true)}}) { Text("Оставить мою версию") }
                                TextButton(onClick={ask("Принять версию из облака?"){engine.resolve(conflict.doc,false)}}) { Text("Принять общую версию") }
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("Участники · " + if (state.info["member"] == null) "1 из 2" else "2 из 2",style=MaterialTheme.typography.titleMedium)
                    state.info["ownerName"]?.let { Text("$it · Владелец") }
                    state.info["memberName"]?.let { Text("$it · Участник") }
                    if (state.owner) {
                        if (state.info["member"] != null) {
                            TextButton(onClick={ask("Отключить участника? Его локальную копию удалить дистанционно невозможно. История сохранится.") {engine.exclude()}}) { Text("Исключить участника") }
                        } else if (state.info["invite"] == null) {
                            OutlinedButton(enabled=state.info["ready"] == true && !state.busy,onClick={engine.invite()}) { Text("Пригласить участника") }
                        } else {
                            if (state.code.isNotEmpty()) {
                                Text(state.code,style=MaterialTheme.typography.titleMedium)
                                TextButton(onClick={clipboard.setText(AnnotatedString(state.code))}) { Text("Копировать код · 24 часа") }
                            }
                            if (state.applicant.isNotEmpty()) {
                                Text("Запрос · ${state.applicant}")
                                Text("Сверьте с участником код аккаунта · ${state.applicantUid.takeLast(8)}")
                                Button(onClick={ask("Открыть доступ к финансам для ${state.applicant}?"){engine.approve(true)}}) { Text("Подтвердить участника") }
                            }
                            TextButton(onClick={engine.approve(false)}) { Text("Отменить приглашение") }
                        }
                        OutlinedTextField(title,{title=it.take(80)},label={Text("Название пространства")},singleLine=true)
                        TextButton(enabled=title.isNotBlank() && title != state.info["title"],onClick={engine.rename(title.trim())}) { Text("Переименовать") }
                    }
                    OutlinedButton(onClick={ask(disconnect){engine.disconnect(false)}}) { Text("Отключить синхронизацию") }
                }
                HorizontalDivider()
                OutlinedButton(onClick={engine.backup()},enabled=!state.busy) { Text("Создать резервную копию") }
                Text("Копии хранятся на этом устройстве до удаления SK. Для переноса используйте экспорт финансов.",style=MaterialTheme.typography.bodySmall)
                state.copies.forEach { (id,label) ->
                    TextButton(enabled=!state.active,onClick={ask("Восстановить финансы из копии? Текущие данные сохранятся отдельно.") {engine.restore(id)}}) { Text("$label · ${date(id)}") }
                }
                if (state.uid.isNotBlank()) TextButton(onClick={ask(if (state.active) disconnect else "Выйти из аккаунта Google в SK?"){engine.disconnect(true)}}) { Text("Выйти из аккаунта") }
            }
        }
    }
    if (showGuide) FirebaseGuide { showGuide = false }
    if (question.isNotEmpty()) AlertDialog(onDismissRequest={question=""},title={Text("Подтверждение")},
        text={Text(question)},confirmButton={TextButton(onClick={question="";confirm()}){Text("Продолжить")}},
        dismissButton={TextButton(onClick={question=""}){Text("Отмена")}})
}
