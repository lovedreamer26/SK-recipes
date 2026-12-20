package com.sk.app.ui.personal

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.sk.app.personal.*
import com.sk.app.ui.common.appContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalStorageScreen(onBack:()->Unit){
    val ctx=LocalContext.current;val repo=appContainer().personal;val backup=remember(repo){PersonalBackup(ctx,repo)};val scope=rememberCoroutineScope()
    var lockStates by remember{mutableStateOf(PersonalSection.entries.associateWith(repo::locked))};val protected=lockStates.values.any{it};var unlocked by remember(PersonalActivityClock.generation){mutableStateOf(!protected)};var message by remember{mutableStateOf<String?>(null)}
    var authError by remember { mutableStateOf<String?>(null) };val authenticate=rememberPersonalAuthentication{authError=it};PersonalPrivacyEffect(protected){unlocked=false}
    var sizes by remember{mutableStateOf<Map<String,Long>>(emptyMap())};var busy by remember{mutableStateOf(false)};var password by remember{mutableStateOf("")};var exportPassword by remember{mutableStateOf<CharArray?>(null)};var importPassword by remember{mutableStateOf<CharArray?>(null)};var dialog by remember{mutableStateOf("")}
    var recoveryPoints by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedRecovery by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = busy) {}
    DisposableEffect(Unit) { onDispose { exportPassword?.fill('\u0000'); importPassword?.fill('\u0000') } }
    fun run(action:suspend()->Unit){busy=true;scope.launch{try{action();sizes=repo.sizeByType();recoveryPoints=backup.recoveryPoints()}catch(e:CancellationException){throw e}catch(e:Exception){message=e.localizedMessage?:"Ошибка операции"}finally{busy=false}}}
    LaunchedEffect(unlocked){if(unlocked){sizes=repo.sizeByType();recoveryPoints=backup.recoveryPoints()} else { password=""; dialog=""; message=null }}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->val key=exportPassword;exportPassword=null;if(uri!=null&&key!=null)run{backup.export(uri,key);message="Резервная копия личного пространства сохранена"}else key?.fill('\u0000')}
    val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->val key=importPassword;importPassword=null;if(uri!=null&&key!=null)run{message=backup.restore(uri,key)}else key?.fill('\u0000')}
    val saveRecovery=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val name=selectedRecovery;selectedRecovery=null
        if(uri!=null && name!=null)run{backup.exportRecoveryPoint(name,uri);message="Страховочная копия сохранена"}
    }
    Scaffold(topBar={TopAppBar(title={Text("Хранилище Personal Space")},navigationIcon={IconButton(enabled=!busy,onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Назад")}})}){pad->Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        if(!unlocked){Text("Подтвердите личность для доступа к личным данным и резервным копиям.");Button(enabled=!busy,onClick={authenticate{authError=null;unlocked=true}}){Text("Разблокировать")};authError?.let{Text(it,color=MaterialTheme.colorScheme.error)}}
        else{
            Text("Объём личных данных",style=MaterialTheme.typography.titleLarge);Text(String.format(java.util.Locale("ru"),"%.2f МБ",sizes.values.sum()/1048576.0),style=MaterialTheme.typography.headlineMedium)
            sizes.forEach{(kind,size)->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(kind);Text(String.format(java.util.Locale("ru"),"%.2f МБ",size/1048576.0))}}
            HorizontalDivider();Text("Резервное копирование",style=MaterialTheme.typography.titleLarge)
            Text("Личные записи и файлы не отправляются в общие финансы. Этот архив содержит только Personal Space. Общую копию со всеми разделами можно создать из настроек SK.")
            Button(enabled=!busy,onClick={password="";dialog="export"},modifier=Modifier.fillMaxWidth()){Text("Создать резервную копию")}
            OutlinedButton(enabled=!busy,onClick={password="";dialog="restore"},modifier=Modifier.fillMaxWidth()){Text("Восстановить личное пространство")}
            if(recoveryPoints.isNotEmpty()){
                Text("Страховочные копии",style=MaterialTheme.typography.titleMedium)
                Text("Экспортируйте копию, затем выберите её при восстановлении. Если она зашифрована, понадобится пароль, использованный при предыдущем восстановлении.")
                recoveryPoints.forEach { name ->
                    OutlinedButton(enabled=!busy,onClick={selectedRecovery=name;saveRecovery.launch(name)},modifier=Modifier.fillMaxWidth()) {
                        val time=name.removePrefix("before-").removeSuffix(".skpersonal").toLongOrNull()
                        Text("Сохранить копию: "+(time?.let(::personalDate)?:name))
                    }
                }
            }
            OutlinedButton(enabled=!busy,onClick={run{backup.clearCache();message="Временные файлы очищены"}},modifier=Modifier.fillMaxWidth()){Text("Очистить временные файлы")}
            HorizontalDivider()
            Text("Защита разделов",style=MaterialTheme.typography.titleMedium)
            PersonalSection.entries.forEach { section ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    Text(section.label,modifier=Modifier.weight(1f))
                    Switch(checked=lockStates[section]==true,enabled=!busy,onCheckedChange={ value ->
                        authenticate {
                            repo.setLocked(section,value)
                            lockStates=PersonalSection.entries.associateWith(repo::locked)
                            unlocked=true
                        }
                    })
                }
            }
            Text("Защита блокирует интерфейс, но не шифрует локальную базу.",style=MaterialTheme.typography.bodySmall)
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }}
    if(unlocked && dialog.isNotBlank())AlertDialog(onDismissRequest={dialog="";password=""},title={Text(if(dialog=="export")"Создать копию" else "Восстановить копию")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(if(dialog=="export")"Задайте пароль для шифрования архива. Без пароля записи и вложения будут доступны любому, кто получит файл." else "Восстановление заменит текущие личные данные. Перед заменой создаётся страховочная копия. Введите пароль, если архив зашифрован.")
        OutlinedTextField(password,{password=it},label={Text("Пароль архива")},visualTransformation=PasswordVisualTransformation(),singleLine=true)
    }},confirmButton={TextButton(onClick={val key=password.toCharArray();val mode=dialog;dialog="";password="";if(mode=="export"){exportPassword=key;export.launch("SK-personal-${System.currentTimeMillis()}.skpersonal")}else{importPassword=key;import.launch(arrayOf("*/*"))}}){Text(if(dialog=="export"&&password.isEmpty())"Без шифрования" else "Продолжить")}},dismissButton={TextButton(onClick={dialog="";password=""}){Text("Отмена")}})
    if(unlocked)message?.let{AlertDialog(onDismissRequest={message=null},title={Text("Личное пространство")},text={Text(it)},confirmButton={TextButton(onClick={message=null}){Text("ОК")}})}
}
