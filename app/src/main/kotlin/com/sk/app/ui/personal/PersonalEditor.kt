package com.sk.app.ui.personal

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.*
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.personal.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PersonalEditor(entry: PersonalEntry, vm: PersonalViewModel, attachments: List<PersonalAttachment>, fileActions: PersonalFileActions, onBack: ()->Unit,onOpenChildren:()->Unit) {
    val context=LocalContext.current
    var draft by remember(entry.id){mutableStateOf(entry)}
    var body by remember(entry.id){mutableStateOf(TextFieldValue(entry.body))}
    var preview by remember{mutableStateOf(false)}
    var attachmentMenu by remember{mutableStateOf<PersonalAttachment?>(null)}
    var delete by remember{mutableStateOf<PersonalAttachment?>(null)}
    var rename by remember{mutableStateOf<PersonalAttachment?>(null)}
    var renamed by remember{mutableStateOf("")};var caption by remember{mutableStateOf("")}
    var fullImage by remember{mutableStateOf<PersonalAttachment?>(null)}
    val busy by vm.pending.collectAsStateWithLifecycle()
    val kind=draft.entryKind
    val details=draft.details
    fun save(value:PersonalEntry){draft=value;vm.save(value)}
    fun saveDetails(value:PersonalDetails){save(draft.withDetails(value))}
    fun openFile(a:PersonalAttachment){
        if(a.mime.startsWith("image/")){fullImage=a;return}
        runCatching { val uri=FileProvider.getUriForFile(context,"${context.packageName}.fileprovider",vm.repository.file(a.id));context.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(uri,a.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Открыть файл")) }.onFailure{Toast.makeText(context,"Нет подходящего приложения",Toast.LENGTH_SHORT).show()}
    }
    fun format(prefix:String,suffix:String=""){
        val a=minOf(body.selection.start,body.selection.end);val b=maxOf(body.selection.start,body.selection.end)
        val selected=body.text.substring(a,b);val replacement=prefix+selected+suffix
        val next=body.text.replaceRange(a,b,replacement);body=TextFieldValue(next,TextRange(a+prefix.length,a+prefix.length+selected.length));save(draft.copy(body=next))
    }
    Scaffold(topBar={TopAppBar(title={Column{Text(when(kind){PersonalKind.GAME->"Игра";PersonalKind.WORKPLACE->"Рабочее место";PersonalKind.BOOK->"Книга";PersonalKind.GOAL->"Цель";PersonalKind.TASK->"Задача";PersonalKind.DIARY->"Дневник";PersonalKind.FOLDER,PersonalKind.SECTION->"Папка";else->"Запись"});Text(if(busy>0)"Сохранение…" else "Автосохранение",style=MaterialTheme.typography.labelSmall)}},navigationIcon={IconButton(enabled=busy==0,onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Назад")}})}){pad->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(draft.title,{save(draft.copy(title=it))},label={Text("Название")},isError=PersonalRules.requiresTitle(kind)&&draft.title.isBlank(),modifier=Modifier.fillMaxWidth(),singleLine=true)
            if(kind in setOf(PersonalKind.FOLDER,PersonalKind.SECTION)) SelectField("Иконка",details.icon,PersonalRules.categoryIcons){saveDetails(details.copy(icon=it))}
            if(draft.area=="achievements" && kind==PersonalKind.NOTE) DateField("Дата достижения",localDate(draft.eventAt).toString(),clearable=false){date->if(date.isNotBlank())save(draft.copy(eventAt=LocalDate.parse(date).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()))}
            if(PersonalRules.statuses(kind).isNotEmpty()) SelectField("Статус",details.status,PersonalRules.statuses(kind)){saveDetails(PersonalRules.changeStatus(kind,details,it,System.currentTimeMillis()))}
            if(kind==PersonalKind.DIARY){ DateField("Дата записи",localDate(draft.eventAt).toString(),clearable=false){date->if(date.isNotBlank()){val time=Instant.ofEpochMilli(draft.eventAt).atZone(ZoneId.systemDefault()).toLocalTime();save(draft.copy(eventAt=LocalDate.parse(date).atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()))}};OutlinedButton(onClick={
                    val time=Instant.ofEpochMilli(draft.eventAt).atZone(ZoneId.systemDefault())
                    TimePickerDialog(context,{_,hour,minute->save(draft.copy(eventAt=time.toLocalDate().atTime(hour,minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()))},time.hour,time.minute,true).show()
                }){Text("Время: "+personalDate(draft.eventAt).substringAfter(' '))}; Field("Настроение",details.mood){saveDetails(details.copy(mood=it))} }
            if(kind==PersonalKind.TASK){ SelectField("Приоритет",details.priority,listOf("","Низкий","Обычный","Высокий","Срочный")){saveDetails(details.copy(priority=it))};DateField("Срок выполнения",details.due){saveDetails(details.copy(due=it))} }
            if(kind==PersonalKind.GOAL){ Field("Почему это важно",details.motivation){saveDetails(details.copy(motivation=it))};DateField("Желаемый срок",details.due){saveDetails(details.copy(due=it))};Row(verticalAlignment=Alignment.CenterVertically){Checkbox(details.progressFromChecks,{saveDetails(details.copy(progressFromChecks=it))});Text("Считать прогресс по этапам")};if(details.progressFromChecks)Text("Прогресс: ${details.effectiveProgress()?.toString() ?: "—"}%")else NumericField("Прогресс, %",details.progress?.toString().orEmpty(),integer=true,max=100){saveDetails(details.copy(progress=it?.toInt()))} }
            if(kind==PersonalKind.BOOK){Field("Автор",details.author){saveDetails(details.copy(author=it))};Field("Жанр",details.genre){saveDetails(details.copy(genre=it))};NumericField("Прогресс чтения, %",details.progress?.toString().orEmpty(),true,100){saveDetails(details.copy(progress=it?.toInt()))}}
            if(kind==PersonalKind.GAME){Field("Жанр",details.genre){saveDetails(details.copy(genre=it))};Field("Платформа",details.platform){saveDetails(details.copy(platform=it))};Field("Причина добавления",details.motivation){saveDetails(details.copy(motivation=it))};SelectField("Тир",details.tier,listOf("","S","A","B","C","D","E","F")){saveDetails(details.copy(tier=it))};NumericField("Игровые часы",details.hours?.toString().orEmpty(),false,Int.MAX_VALUE){saveDetails(details.copy(hours=it?.toDouble()))};Field("Ссылка на игру",details.link){saveDetails(details.copy(link=it))}}
            if(kind==PersonalKind.WORKPLACE)Field("Должность",details.position){saveDetails(details.copy(position=it))}
            if(kind in setOf(PersonalKind.GAME,PersonalKind.BOOK,PersonalKind.WORKPLACE)){DateField("Дата начала",details.started){saveDetails(details.copy(started=it))};DateField("Дата завершения",details.ended){saveDetails(details.copy(ended=it))}}
            if(kind in setOf(PersonalKind.GAME,PersonalKind.BOOK)) SelectField("Личная оценка",details.rating?.toString().orEmpty(),listOf("")+(1..10).map{it.toString()}){saveDetails(details.copy(rating=it.toIntOrNull()))}
            if(kind==PersonalKind.GAME){
                Text("На чём я остановился",style=MaterialTheme.typography.titleMedium)
                OutlinedTextField(details.resume,{saveDetails(details.copy(resume=it,resumeUpdatedAt=System.currentTimeMillis()))},modifier=Modifier.fillMaxWidth(),minLines=3,label={Text("Продолжить с…")})
                details.resumeUpdatedAt?.let{Text("Обновлено: ${personalDate(it)}",style=MaterialTheme.typography.labelSmall)}
                Checklist("Следующие действия",details.resumeChecks){saveDetails(details.copy(resumeChecks=it,resumeUpdatedAt=System.currentTimeMillis()))}
            }
            Text(if(kind in setOf(PersonalKind.FOLDER,PersonalKind.SECTION,PersonalKind.GAME,PersonalKind.BOOK,PersonalKind.WORKPLACE,PersonalKind.GOAL))"Описание и заметки" else "Содержание",style=MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                listOf("Заголовок" to Pair("\n## ","\n"),"Жирный" to Pair("**","**"),"Курсив" to Pair("*","*"),"Подчеркнуть" to Pair("<u>","</u>"),"Список" to Pair("\n- ",""),"Нумерация" to Pair("\n1. ",""),"Ссылка" to Pair("[","](https://)")).forEach{(label,parts)->TextButton(onClick={format(parts.first,parts.second)}){Text(label)}}
            }
            OutlinedTextField(body,{body=it;if(it.text!=draft.body)save(draft.copy(body=it.text))},modifier=Modifier.fillMaxWidth(),minLines=7,placeholder={Text("Начните писать…")})
            TextButton(onClick={preview=!preview}){Text(if(preview)"Скрыть предпросмотр" else "Предпросмотр форматирования")}
            if(preview){Text(formatPreview(body.text),modifier=Modifier.fillMaxWidth().padding(8.dp));Regex("https?://[^\\s)<>]+").findAll(body.text).map{it.value}.distinct().forEach{url->TextButton(onClick={runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)))}}){Text(url,maxLines=1)}}}
            Checklist(if(kind==PersonalKind.GOAL)"Этапы достижения" else if(kind==PersonalKind.TASK)"Подзадачи" else "Чек-лист",details.checks){saveDetails(details.copy(checks=it))}
            if(kind in setOf(PersonalKind.BOOK,PersonalKind.GOAL,PersonalKind.GAME,PersonalKind.WORKPLACE,PersonalKind.FOLDER,PersonalKind.SECTION)) OutlinedButton(onClick=onOpenChildren,enabled=busy==0,modifier=Modifier.fillMaxWidth()){Text(if(kind==PersonalKind.BOOK)"Заметки и цитаты" else if(kind==PersonalKind.GOAL)"Журнал цели" else "Открыть содержимое")}
            Text("Вложения",style=MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedButton(onClick={fileActions.files(entry.id)}){Text("Файлы")}
                OutlinedButton(onClick={fileActions.image(entry.id)}){Text("Галерея")}
                OutlinedButton(onClick={fileActions.camera(entry.id)}){Text("Камера")}
            }
            attachments.sortedByDescending{it.createdAt}.forEach{a->ElevatedCard(Modifier.fillMaxWidth()){Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){if(a.mime.startsWith("image/"))PersonalThumbnail(vm.repository.file(a.id),Modifier.size(64.dp).clickable{openFile(a)})else Icon(Icons.Default.AttachFile,null,Modifier.size(32.dp));Column(Modifier.weight(1f).padding(start=12.dp).clickable{openFile(a)}){Text(a.name);Text("${a.size/1024} КБ",style=MaterialTheme.typography.labelSmall);if(a.caption.isNotBlank())Text(a.caption,style=MaterialTheme.typography.bodySmall);if(details.coverId==a.id)Text("Обложка",style=MaterialTheme.typography.labelSmall)};IconButton(onClick={attachmentMenu=a}){Icon(Icons.Default.MoreVert,"Вложение")}}}}
            Text("Создано: ${personalDate(draft.createdAt)}",style=MaterialTheme.typography.labelSmall);Text("Изменено: ${personalDate(entry.updatedAt)}",style=MaterialTheme.typography.labelSmall)
            Button(enabled=busy==0,onClick=onBack,modifier=Modifier.fillMaxWidth()){Text("Готово")}
            Spacer(Modifier.height(20.dp))
        }
    }
    attachmentMenu?.let{a->AlertDialog(onDismissRequest={attachmentMenu=null},title={Text(a.name)},text={Column{
        TextButton(onClick={openFile(a);attachmentMenu=null}){Text("Открыть")}
        TextButton(onClick={fileActions.export(a);attachmentMenu=null}){Text("Экспортировать")}
        if(a.mime.startsWith("image/"))TextButton(onClick={saveDetails(details.copy(coverId=a.id));attachmentMenu=null}){Text("Сделать обложкой")}
        TextButton(onClick={rename=a;renamed=a.name;caption=a.caption;attachmentMenu=null}){Text("Название и подпись")}
        TextButton(onClick={delete=a;attachmentMenu=null}){Text("Удалить",color=MaterialTheme.colorScheme.error)}
    }},confirmButton={TextButton(onClick={attachmentMenu=null}){Text("Закрыть")}})}
    rename?.let{a->AlertDialog(onDismissRequest={rename=null},title={Text("Вложение")},text={Column{Field("Название",renamed){renamed=it};Field("Подпись",caption){caption=it}}},confirmButton={TextButton(enabled=renamed.isNotBlank(),onClick={vm.run{vm.repository.renameAttachment(a.id,renamed,caption)};rename=null}){Text("Сохранить")}},dismissButton={TextButton(onClick={rename=null}){Text("Отмена")}})}
    delete?.let{a->AlertDialog(onDismissRequest={delete=null},title={Text("Удалить вложение?")},text={Text(a.name)},confirmButton={TextButton(onClick={if(details.coverId==a.id)saveDetails(details.copy(coverId=null));vm.run{vm.repository.removeAttachment(a.id)};delete=null}){Text("Удалить")}},dismissButton={TextButton(onClick={delete=null}){Text("Отмена")}})}
    fullImage?.let{a->AlertDialog(onDismissRequest={fullImage=null},title={Text(a.name)},text={PersonalThumbnail(vm.repository.file(a.id),Modifier.fillMaxWidth().height(400.dp),fit=true)},confirmButton={TextButton(onClick={fullImage=null}){Text("Закрыть")}})}
}

@Composable internal fun Field(label:String,value:String,onChange:(String)->Unit){OutlinedTextField(value,onChange,label={Text(label)},modifier=Modifier.fillMaxWidth())}
@Composable private fun NumericField(label:String,value:String,integer:Boolean,max:Int,onChange:(String?)->Unit){
    var raw by remember{mutableStateOf(value)};OutlinedTextField(raw,{candidate->if(candidate.isBlank()){raw="";onChange(null)}else{val normalized=candidate.replace(',','.');val n=normalized.toDoubleOrNull();if(n!=null && n.isFinite() && n>=0 && n<=max && (!integer || normalized.all{it.isDigit()})){raw=candidate;onChange(normalized)}}},label={Text(label)},keyboardOptions=KeyboardOptions(keyboardType=if(integer)KeyboardType.Number else KeyboardType.Decimal),modifier=Modifier.fillMaxWidth(),singleLine=true)
}
@Composable internal fun SelectField(label:String,value:String,options:List<String>,onChange:(String)->Unit){var open by remember{mutableStateOf(false)};Box{OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()){Text("$label: ${value.ifBlank{"Не указано"}}");Spacer(Modifier.weight(1f));Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(open,{open=false}){options.forEach{option->DropdownMenuItem(text={Text(option.ifBlank{"Не указано"})},onClick={onChange(option);open=false})}}}}
@Composable private fun DateField(label:String,value:String,clearable:Boolean=true,onChange:(String)->Unit){val ctx=LocalContext.current;Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){OutlinedButton(onClick={val date=runCatching{LocalDate.parse(value)}.getOrDefault(LocalDate.now());DatePickerDialog(ctx,{_,year,month,day->onChange(LocalDate.of(year,month+1,day).toString())},date.year,date.monthValue-1,date.dayOfMonth).show()},modifier=Modifier.weight(1f)){Text("$label: ${value.ifBlank{"—"}}")}; if(clearable && value.isNotBlank())IconButton(onClick={onChange("")}){Icon(Icons.Default.Clear,"Очистить дату")}}}
@Composable private fun Checklist(title:String,checks:List<PersonalCheck>,onChange:(List<PersonalCheck>)->Unit){Text(title,style=MaterialTheme.typography.titleMedium);checks.forEach{check->key(check.id){Row(verticalAlignment=Alignment.CenterVertically){Checkbox(check.checked,{v->onChange(checks.map{if(it.id==check.id)it.copy(checked=v) else it})});OutlinedTextField(check.text,{v->onChange(checks.map{if(it.id==check.id)it.copy(text=v)else it})},modifier=Modifier.weight(1f),placeholder={Text("Пункт")});IconButton(onClick={onChange(checks.filterNot{it.id==check.id})}){Icon(Icons.Default.Delete,"Удалить пункт")}}}};TextButton(onClick={onChange(checks+PersonalCheck())}){Icon(Icons.Default.Add,null);Text("Добавить пункт")}}
@Composable internal fun PersonalThumbnail(file:File,modifier:Modifier=Modifier,fit:Boolean=false){val bitmap by produceState<Bitmap?>(null,file.path,fit){value=withContext(Dispatchers.IO){runCatching{val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(file.path,bounds);var scale=1;val target=if(fit)1600 else 400;while(bounds.outWidth/scale>target || bounds.outHeight/scale>target)scale*=2;BitmapFactory.decodeFile(file.path,BitmapFactory.Options().apply{inSampleSize=scale})}.getOrNull()}};Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant),contentAlignment=Alignment.Center){bitmap?.let{Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=if(fit)ContentScale.Fit else ContentScale.Crop)}?:Icon(Icons.Default.Image,null)}}
internal fun formatPreview(text:String):AnnotatedString=buildAnnotatedString {
    text.lines().forEachIndexed{index,line->if(index>0)append("\n");val heading=line.startsWith("## ");val value=if(heading)line.removePrefix("## ") else line.removePrefix("- ").let{if(line.startsWith("- "))"• $it" else it};if(heading)pushStyle(SpanStyle(fontWeight=FontWeight.Bold,fontSize=20.sp));val pattern=Regex("\\*\\*(.+?)\\*\\*|\\*([^*]+?)\\*|<u>(.+?)</u>|\\[([^]]+)]\\((https?://[^)]+)\\)");var last=0;for(m in pattern.findAll(value)){append(value.substring(last,m.range.first));val group=m.groups;when{group[1]!=null->withStyle(SpanStyle(fontWeight=FontWeight.Bold)){append(group[1]!!.value)};group[2]!=null->withStyle(SpanStyle(fontStyle=FontStyle.Italic)){append(group[2]!!.value)};group[3]!=null->withStyle(SpanStyle(textDecoration=TextDecoration.Underline)){append(group[3]!!.value)};else->withStyle(SpanStyle(textDecoration=TextDecoration.Underline)){append(group[4]!!.value)}};last=m.range.last+1};append(value.substring(last));if(heading)pop()}
}
