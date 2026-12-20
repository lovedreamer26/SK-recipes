package com.sk.app.ui.personal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.personal.*
import com.sk.app.ui.common.skViewModel
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun personalDate(time: Long): String = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
internal fun localDate(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalScreen(section: PersonalSection, onBack: () -> Unit, onStorage: () -> Unit) {
    val vm = skViewModel(key = "personal-${section.name}") { PersonalViewModel(it.personal, section) }
    val repo = vm.repository
    val fileActions = rememberPersonalFileActions(vm)
    val entries by vm.entries.collectAsStateWithLifecycle()
    val attachments by vm.attachments.collectAsStateWithLifecycle()
    val busy by vm.pending.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    var protected by remember { mutableStateOf(repo.locked(section)) }
    var unlocked by remember(PersonalActivityClock.generation) { mutableStateOf(!protected) }
    var error by remember { mutableStateOf<String?>(null) }
    var authError by remember { mutableStateOf<String?>(null) }
    val authenticate = rememberPersonalAuthentication { authError = it }
    PersonalPrivacyEffect(protected) { unlocked = false }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, section) {
        val observer = LifecycleEventObserver { _, event ->
            if(event == Lifecycle.Event.ON_RESUME) {
                val current = repo.locked(section)
                if(current != protected) { protected = current; unlocked = !current }
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    var area by rememberSaveable { mutableStateOf(if(section == PersonalSection.NOTES) "" else if(section == PersonalSection.GAMES) "games" else "work") }
    var parentId by rememberSaveable { mutableStateOf<String?>(null) }
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("Все") }
    var sort by rememberSaveable { mutableStateOf("Недавние") }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var dateFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showStats by rememberSaveable { mutableStateOf(false) }
    var addFolder by remember { mutableStateOf(false) }
    var folderTitle by remember { mutableStateOf("") }
    var newCardKind by remember { mutableStateOf<PersonalKind?>(null) }
    var newCardTitle by remember { mutableStateOf("") }
    var options by remember { mutableStateOf(false) }
    var actionEntry by remember { mutableStateOf<PersonalEntry?>(null) }
    var deleteEntry by remember { mutableStateOf<PersonalEntry?>(null) }
    var moveEntry by remember { mutableStateOf<PersonalEntry?>(null) }
    var galleryImage by remember { mutableStateOf<PersonalAttachment?>(null) }
    val parent = entries.firstOrNull { it.id == parentId }
    val changedArea = parent?.area ?: area
    val notebookHome = section == PersonalSection.NOTES && area.isEmpty() && parentId == null
    val root = parentId == null
    fun resetFilter() { query = ""; filter = "Все"; dateFilter = null; calendar = false }
    fun back() {
        if(busy > 0) return
        when {
            !unlocked -> onBack()
            editorId != null -> if(busy == 0) editorId = null
            showStats -> showStats = false
            query.isNotBlank() -> query = ""
            parentId != null -> { parentId = parent?.parentId; resetFilter() }
            section == PersonalSection.NOTES && area.isNotEmpty() -> { area = ""; resetFilter() }
            else -> onBack()
        }
    }
    BackHandler(enabled = busy > 0 || editorId != null || parentId != null || (section == PersonalSection.NOTES && area.isNotEmpty()) || query.isNotBlank() || showStats) { back() }
    LaunchedEffect(message) { if(message != null) { error = message; vm.dismissMessage() } }
    if(!unlocked) {
        Scaffold(topBar = { TopAppBar(title = { Text(section.label) }, navigationIcon = { IconButton(enabled = busy == 0, onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack,"Назад") } }) }) { pad ->
            Column(Modifier.fillMaxSize().padding(pad).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Default.Lock, null, Modifier.size(48.dp))
                Spacer(Modifier.height(16.dp)); Text("Раздел защищён", style=MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp)); Button(enabled = busy == 0, onClick = { authenticate { authError = null; unlocked = true } }) { Text("Разблокировать") }
                authError?.let { Text(it, color=MaterialTheme.colorScheme.error) }
            }
        }; return
    }
    val edited = entries.firstOrNull { it.id == editorId }
    if(editorId != null) {
        if(edited == null) {
            Scaffold(topBar={ TopAppBar(title={Text("Запись")},navigationIcon={IconButton(onClick={editorId=null}){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Назад")}}) }) { p -> Box(Modifier.fillMaxSize().padding(p),contentAlignment=Alignment.Center){ CircularProgressIndicator() } }
        } else {
            PersonalEditor(edited, vm, attachments.filter { it.entryId == edited.id }, fileActions, onBack = { if(busy == 0) editorId = null }, onOpenChildren = { parentId = edited.id; editorId = null; resetFilter() })
        }
        error?.let { msg -> AlertDialog(onDismissRequest={error=null}, title={Text("Сообщение")},text={Text(msg)},confirmButton={TextButton(onClick={error=null}){Text("ОК")}}) }
        return
    }
    val isCard = parent?.entryKind in setOf(PersonalKind.GAME, PersonalKind.WORKPLACE, PersonalKind.BOOK, PersonalKind.GOAL)
    val insideBookOrGoal = generateSequence(parent) { node -> entries.firstOrNull { it.id == node.parentId } }.any { it.entryKind in setOf(PersonalKind.BOOK, PersonalKind.GOAL) }
    val targetKind = when {
        root && section == PersonalSection.GAMES -> PersonalKind.GAME
        root && section == PersonalSection.WORK -> PersonalKind.WORKPLACE
        insideBookOrGoal -> PersonalKind.NOTE
        else -> PersonalRules.kindFor(changedArea)
    }
    fun open(item: PersonalEntry) {
        if(item.entryKind in setOf(PersonalKind.FOLDER, PersonalKind.SECTION, PersonalKind.GAME, PersonalKind.WORKPLACE, PersonalKind.BOOK, PersonalKind.GOAL)) {
            if(section == PersonalSection.NOTES) area = item.area
            parentId = item.id; resetFilter()
        } else editorId = item.id
    }
    val archivedIds = remember(entries) { PersonalRules.archivedIds(entries) }
    val searchScope = remember(section, entries, parentId) {
        if (section == PersonalSection.NOTES || parent == null) null
        else {
            val byId = entries.associateBy { it.id }
            val top = generateSequence(parent) { it.parentId?.let(byId::get) }.last()
            repo.descendants(top.id, entries)
        }
    }
    val candidates = when {
        query.isNotBlank() -> entries.filter { e ->
            (searchScope == null || e.id in searchScope) && (
                e.title.contains(query,true) || e.body.contains(query,true) ||
                with(e.details) { listOf(resume,author,genre,platform,position,motivation,mood).any { it.contains(query,true) } ||
                    (checks + resumeChecks).any { it.text.contains(query,true) } } ||
                attachments.any { it.entryId==e.id && (it.name.contains(query,true) || it.caption.contains(query,true)) }
            )
        }
        notebookHome -> if(filter == "Избранное") entries.filter { it.favorite && it.id !in archivedIds } else if(filter == "Архив") entries.filter { it.archived || it.details.status == "Архив" } else entries.filter { it.entryKind !in setOf(PersonalKind.FOLDER,PersonalKind.SECTION) && it.id !in archivedIds }.sortedByDescending { it.updatedAt }.take(12)
        else -> entries.filter { it.parentId == parentId && (!root || it.area == area) }
    }
    val displayed = candidates.filter { e ->
        val archived = if (query.isNotBlank() || notebookHome) e.id in archivedIds else e.archived || e.details.status == "Архив"
        (if(filter == "Архив") archived else !archived) &&
            when(filter) {
                "Все", "Архив" -> true
                "Избранное" -> e.favorite
                "Сегодня" -> e.details.due == LocalDate.now().toString()
                "Предстоящие" -> e.details.due > LocalDate.now().toString() && !PersonalRules.isComplete(e.entryKind,e.details.status)
                "Просроченные" -> e.details.due.isNotBlank() && e.details.due < LocalDate.now().toString() && !PersonalRules.isComplete(e.entryKind,e.details.status)
                "Без срока" -> e.details.due.isBlank()
                else -> e.details.status == filter || e.entryKind == PersonalKind.FOLDER
            } && (dateFilter == null || localDate(e.eventAt).toString() == dateFilter || e.entryKind in setOf(PersonalKind.FOLDER,PersonalKind.SECTION))
    }.sortedWith(compareByDescending<PersonalEntry> { it.pinned }.thenBy {
        when(sort) { "Название" -> it.title.lowercase(Locale.ROOT); else -> "" }
    }.thenBy { if(sort == "Вручную") it.sortOrder else if(sort == "Создание") -it.createdAt else if (it.entryKind == PersonalKind.DIARY && query.isBlank()) -it.eventAt else -it.updatedAt })
    val gallery = if (changedArea == "photos" && parent != null && query.isBlank()) {
        val visibleIds = displayed.flatMap { repo.descendants(it.id, entries) }.toSet()
        attachments.filter { it.entryId in visibleIds && it.mime.startsWith("image/") }.sortedByDescending { it.createdAt }
    } else emptyList()
    val title = when { showStats -> "Статистика игр"; parent != null -> parent.title.ifBlank { "Без названия" }; notebookHome -> section.label; section==PersonalSection.NOTES -> PersonalRules.noteAreas[area].orEmpty(); else -> section.label }
    val listState = rememberLazyListState()
    LaunchedEffect(parentId, area, showStats, query.isBlank()) { listState.scrollToItem(0) }
    Scaffold(topBar = {
        TopAppBar(title = { Text(title, maxLines=1, overflow=TextOverflow.Ellipsis) }, navigationIcon = { IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack,"Назад") } }, actions = {
            Box {
                IconButton(onClick = { options = true }) { Icon(Icons.Default.MoreVert,"Действия") }
                DropdownMenu(expanded=options,onDismissRequest={options=false}) {
                    if(!notebookHome && !showStats && (section==PersonalSection.NOTES || parent!=null)) DropdownMenuItem(text={Text("Создать папку")},onClick={options=false;folderTitle="";addFolder=true})
                    if(parent != null) DropdownMenuItem(text={Text("Редактировать")},onClick={options=false;editorId=parent.id})
                    if(section==PersonalSection.GAMES) DropdownMenuItem(text={Text("Статистика игр")},onClick={options=false;showStats=true})
                    DropdownMenuItem(text={Text(if(protected) "Отключить защиту" else "Защитить раздел")},onClick={ options=false; authenticate { protected=!protected; repo.setLocked(section,protected); unlocked=true } })
                    DropdownMenuItem(text={Text("Хранилище и копии")},onClick={options=false; if(protected) unlocked=false;onStorage()})
                }
            }
        })
    }, floatingActionButton = {
        if(!showStats && query.isBlank()) FloatingActionButton(onClick = {
            if(notebookHome) { area="notes"; vm.create("notes",PersonalKind.NOTE,null,open={editorId=it}) }
            else if(isCard && parent?.entryKind in setOf(PersonalKind.GAME,PersonalKind.WORKPLACE)) { folderTitle="";addFolder=true }
            else if (PersonalRules.requiresTitle(targetKind)) { newCardTitle = ""; newCardKind = targetKind }
            else vm.create(changedArea,targetKind,parentId,open={editorId=it})
        }) { Icon(Icons.Default.Add,"Создать") }
    }) { pad ->
        LazyColumn(state=listState,modifier=Modifier.fillMaxSize().padding(pad),contentPadding=PaddingValues(start=16.dp,end=16.dp,top=12.dp,bottom=100.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
            if(showStats) { item { GameStatistics(entries) }; return@LazyColumn }
            item { OutlinedTextField(value=query,onValueChange={query=it},label={Text("Поиск в разделе")},singleLine=true,leadingIcon={Icon(Icons.Default.Search,null)},modifier=Modifier.fillMaxWidth()) }
            if(notebookHome && query.isBlank()) {
                items(PersonalRules.noteAreas.entries.toList(), key={it.key}) { (key,label) ->
                    ElevatedCard(onClick={area=key;resetFilter()},modifier=Modifier.fillMaxWidth()) { Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                        Icon(when(key){"diary"->Icons.Default.CalendarToday;"tasks"->Icons.Default.CheckCircle;"goals"->Icons.Default.Flag;"books"->Icons.Default.Book;else->Icons.Default.EditNote},null)
                        Column(Modifier.weight(1f).padding(start=12.dp)) { Text(label,style=MaterialTheme.typography.titleMedium);Text("Записей · ${entries.count { it.area==key && it.entryKind != PersonalKind.FOLDER && it.id !in archivedIds }}",style=MaterialTheme.typography.bodySmall) };Icon(Icons.Default.ChevronRight,null)
                    } }
                }
            }
            if(gallery.isNotEmpty()) {
                item { Text("Фотогалерея", style = MaterialTheme.typography.titleMedium) }
                items(gallery.chunked(3)) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { photo -> PersonalThumbnail(repo.file(photo.id), Modifier.weight(1f).aspectRatio(1f).clickable { galleryImage = photo }) }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            if(isCard && query.isBlank() && parent != null) item { ParentSummary(parent, attachments.filter{it.entryId==parent.id},repo, onEdit={editorId=parent.id}) }
            item {
                val available = (listOf("Все","Избранное","Архив") + (if(!notebookHome) PersonalRules.statuses(targetKind) else emptyList()) + (if(targetKind==PersonalKind.TASK) listOf("Сегодня","Предстоящие","Просроченные","Без срока") else emptyList())).distinct()
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) { available.forEach { name -> FilterChip(selected=filter==name,onClick={filter=name},label={Text(name)}) } }
            }
            if((targetKind==PersonalKind.DIARY || parent?.entryKind==PersonalKind.SECTION && parent.area in setOf("sessions","work_diary")) && query.isBlank()) item {
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { FilterChip(!calendar,{calendar=false;dateFilter=null},{Text("Лента")});FilterChip(calendar,{calendar=true},{Text("Календарь")}) }
                if(calendar) DiaryCalendar(candidates.filter{it.entryKind==PersonalKind.DIARY},dateFilter){dateFilter=it}
            }
            if(query.isBlank()) item {
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) { listOf("Недавние","Название","Создание","Вручную").forEach { mode -> FilterChip(sort==mode,{sort=mode},{Text(mode)}) } }
            }
            if(notebookHome && filter=="Все" && query.isBlank()) item { Text("Недавние записи",style=MaterialTheme.typography.titleMedium) }
            if(displayed.isEmpty()) item { Text(if(query.isNotBlank()) "Ничего не найдено" else "Пока нет записей. Нажмите +, чтобы добавить.",color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(vertical=24.dp)) }
            items(displayed,key={it.id}) { entry ->
                ElevatedCard(onClick={open(entry)},modifier=Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                        val cover = attachments.find{it.id==entry.details.coverId} ?: attachments.firstOrNull{it.entryId==entry.id && it.mime.startsWith("image/")}
                        if(cover!=null) PersonalThumbnail(repo.file(cover.id),Modifier.size(56.dp)) else if (entry.details.icon.isNotBlank()) Text(entry.details.icon,style=MaterialTheme.typography.headlineSmall) else Icon(if(entry.entryKind in setOf(PersonalKind.FOLDER,PersonalKind.SECTION)) Icons.Default.Folder else Icons.Default.Description,null,Modifier.size(32.dp))
                        Column(Modifier.weight(1f).padding(start=12.dp)) {
                            Text(entry.title.ifBlank{"Без названия"},style=MaterialTheme.typography.titleMedium)
                            val subtitle=listOf(entry.details.status,entry.details.platform,entry.details.position,entry.details.author).filter{it.isNotBlank()}.joinToString(" · ")
                            if(subtitle.isNotBlank())Text(subtitle,style=MaterialTheme.typography.bodySmall)
                            if(query.isNotBlank()) { Text(PersonalRules.path(entry,entries),style=MaterialTheme.typography.labelSmall); Text("Изменено: "+personalDate(entry.updatedAt),style=MaterialTheme.typography.labelSmall) }
                            if(entry.entryKind==PersonalKind.DIARY) Text(personalDate(entry.eventAt),style=MaterialTheme.typography.labelSmall)
                            if(entry.body.isNotBlank())Text(if(query.isNotBlank())PersonalRules.searchExcerpt(entry.body,query) else entry.body,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
                            if(entry.entryKind==PersonalKind.TASK && entry.details.due.isNotBlank())Text("Срок: ${entry.details.due}",style=MaterialTheme.typography.labelSmall)
                            entry.details.effectiveProgress()?.let { LinearProgressIndicator(progress={it/100f},modifier=Modifier.fillMaxWidth().padding(top=6.dp)) }
                            if(entry.favorite || entry.pinned)Text(listOfNotNull("Закреплено".takeIf{entry.pinned},"Избранное".takeIf{entry.favorite}).joinToString(" · "),style=MaterialTheme.typography.labelSmall)
                        }
                        if(entry.entryKind==PersonalKind.TASK) Checkbox(checked=entry.details.status=="Выполнена",onCheckedChange={checked->vm.save(entry.withDetails(PersonalRules.changeStatus(entry.entryKind,entry.details,if(checked)"Выполнена" else "Новая",System.currentTimeMillis())))})
                        IconButton(onClick={actionEntry=entry}){Icon(Icons.Default.MoreVert,"Меню записи")}
                    }
                }
            }
        }
    }
    galleryImage?.let { photo -> AlertDialog(onDismissRequest={galleryImage=null}, title={Text(photo.name)},
        text={Column { PersonalThumbnail(repo.file(photo.id), Modifier.fillMaxWidth().height(360.dp), fit=true); if(photo.caption.isNotBlank()) Text(photo.caption) }},
        confirmButton={TextButton(onClick={galleryImage=null}){Text("Закрыть")}}) }
    newCardKind?.let { kind -> AlertDialog(onDismissRequest={newCardKind=null},title={Text("Новая запись")},
        text={OutlinedTextField(newCardTitle,{newCardTitle=it},label={Text("Название")},singleLine=true)},
        confirmButton={TextButton(enabled=newCardTitle.isNotBlank(),onClick={vm.create(changedArea,kind,parentId,newCardTitle.trim(),open={editorId=it});newCardKind=null}){Text("Создать")}},
        dismissButton={TextButton(onClick={newCardKind=null}){Text("Отмена")}}) }
    if(addFolder) AlertDialog(onDismissRequest={addFolder=false},title={Text("Новая папка")},text={OutlinedTextField(folderTitle,{folderTitle=it},label={Text("Название")},singleLine=true)},confirmButton={TextButton(enabled=folderTitle.isNotBlank(),onClick={
        val childKind=if(parent?.entryKind in setOf(PersonalKind.GAME,PersonalKind.WORKPLACE)) PersonalKind.SECTION else PersonalKind.FOLDER
        val childArea=if(childKind==PersonalKind.SECTION) "custom-${java.util.UUID.randomUUID()}" else changedArea
        vm.create(childArea,childKind,parentId,folderTitle.trim());addFolder=false
    }){Text("Создать")}},dismissButton={TextButton(onClick={addFolder=false}){Text("Отмена")}})
    actionEntry?.let { e -> AlertDialog(onDismissRequest={actionEntry=null},title={Text(e.title.ifBlank{"Без названия"})},text={Column(Modifier.verticalScroll(rememberScrollState())) {
        fun close() { actionEntry=null }
        TextButton(onClick={editorId=e.id;close()}){Text("Редактировать")}
        TextButton(onClick={vm.save(e.copy(pinned=!e.pinned));close()}){Text(if(e.pinned)"Открепить" else "Закрепить")}
        TextButton(onClick={vm.save(e.copy(favorite=!e.favorite));close()}){Text(if(e.favorite)"Убрать из избранного" else "В избранное")}
        val archived = e.archived || e.details.status == "Архив"
        TextButton(onClick={
            val changed = if(archived && e.details.status=="Архив") e.withDetails(PersonalRules.changeStatus(e.entryKind,e.details,"Завершено",System.currentTimeMillis())) else e
            vm.save(changed.copy(archived=!archived));close()
        }){Text(if(archived)"Вернуть из архива" else "В архив")}
        TextButton(onClick={vm.run{repo.duplicate(e.id)};close()}){Text("Дублировать")}
        TextButton(onClick={moveEntry=e;close()}){Text("Переместить")}
        Row { TextButton(onClick={vm.run{repo.reorder(e.id,-1)};close()}){Text("Выше")};TextButton(onClick={vm.run{repo.reorder(e.id,1)};close()}){Text("Ниже")} }
        TextButton(onClick={deleteEntry=e;close()}){Text("Удалить",color=MaterialTheme.colorScheme.error)}
    }},confirmButton={TextButton(onClick={actionEntry=null}){Text("Закрыть")}}) }
    deleteEntry?.let { e -> AlertDialog(onDismissRequest={deleteEntry=null},title={Text("Удалить запись?")},text={Text("Вложенные записи и их файлы также будут удалены.")},confirmButton={TextButton(onClick={vm.run{repo.remove(e.id)};deleteEntry=null}){Text("Удалить")}},dismissButton={TextButton(onClick={deleteEntry=null}){Text("Отмена")}}) }
    moveEntry?.let { e -> AlertDialog(onDismissRequest={moveEntry=null},title={Text("Переместить в")},text={LazyColumn(Modifier.heightIn(max=300.dp)) {
        if(PersonalRules.canBeRoot(e)) item { TextButton(onClick={vm.run{repo.move(e.id,null)};moveEntry=null}){Text("Корень категории")} }
        items(entries.filter{it.id!=e.parentId && PersonalRules.canMove(e,it,entries)}){destination->TextButton(onClick={vm.run{repo.move(e.id,destination.id)};moveEntry=null}){Text(PersonalRules.path(destination,entries))}}
    }},confirmButton={TextButton(onClick={moveEntry=null}){Text("Отмена")}}) }
    error?.let { msg -> AlertDialog(onDismissRequest={error=null},title={Text("Сообщение")},text={Text(msg)},confirmButton={TextButton(onClick={error=null}){Text("ОК")}}) }
}

@Composable
private fun ParentSummary(node: PersonalEntry, files: List<PersonalAttachment>, repo:PersonalRepository,onEdit:()->Unit) {
    val d=node.details
    ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        val cover=files.firstOrNull{it.id==d.coverId} ?: files.firstOrNull{it.mime.startsWith("image/")}
        if(cover!=null) PersonalThumbnail(repo.file(cover.id),Modifier.fillMaxWidth().height(150.dp))
        Text(listOf(d.status,d.position,d.platform,d.genre,d.author).filter{it.isNotBlank()}.joinToString(" · "),style=MaterialTheme.typography.titleMedium)
        d.rating?.let{Text("Оценка: $it / 10")}; d.effectiveProgress()?.let {Text("Прогресс: $it%");LinearProgressIndicator(progress={it/100f},modifier=Modifier.fillMaxWidth())}
        if(node.body.isNotBlank())Text(node.body,maxLines=4,overflow=TextOverflow.Ellipsis)
        if(node.entryKind==PersonalKind.GAME) { Text("На чём я остановился",style=MaterialTheme.typography.titleMedium); Text(d.resume.ifBlank{"Пока нет записи"});d.resumeChecks.forEach{Text((if(it.checked)"✓ " else "○ ")+it.text)};d.resumeUpdatedAt?.let{Text(personalDate(it),style=MaterialTheme.typography.labelSmall)} }
        if(files.isNotEmpty())Text("Вложения: ${files.size}")
        OutlinedButton(onClick=onEdit,modifier=Modifier.fillMaxWidth()){Text("Редактировать карточку")}
    } }
}

@Composable
private fun DiaryCalendar(entries:List<PersonalEntry>,selected:String?,onSelect:(String?)->Unit){
    var month by remember{mutableStateOf(YearMonth.now())};val dates=entries.groupingBy{localDate(it.eventAt)}.eachCount()
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){TextButton(onClick={month=month.minusMonths(1)}){Text("‹")};Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy",Locale("ru"))));TextButton(onClick={month=month.plusMonths(1)}){Text("›")}}
        Row(Modifier.fillMaxWidth()){listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEach{Text(it,Modifier.weight(1f),style=MaterialTheme.typography.labelSmall)}}
        val offset=month.atDay(1).dayOfWeek.value-1
        repeat((offset+month.lengthOfMonth()+6)/7){week->Row(Modifier.fillMaxWidth()){repeat(7){day->val number=week*7+day-offset+1; if(number in 1..month.lengthOfMonth()){val date=month.atDay(number);Surface(onClick={onSelect(date.toString())},color=if(selected==date.toString())MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,modifier=Modifier.weight(1f)){Column(Modifier.padding(5.dp),horizontalAlignment=Alignment.CenterHorizontally){Text("$number");if(dates.containsKey(date))Text("•",color=MaterialTheme.colorScheme.primary)}}}else Spacer(Modifier.weight(1f))}}}
        TextButton(onClick={onSelect(null)}){Text("Все даты")}
    }
}

@Composable private fun GameStatistics(entries: List<PersonalEntry>) {
    val games=entries.filter{it.entryKind==PersonalKind.GAME}; val completed=games.filter{PersonalRules.isComplete(it.entryKind,it.details.status)}; val ratings=games.mapNotNull{it.details.rating}; val now=LocalDate.now()
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text("Всего игр: ${games.size}",style=MaterialTheme.typography.titleLarge)
        Text("Пройдено: ${completed.size} (на 100%: ${games.count{it.details.status=="На 100%"}})")
        Text("За месяц: ${completed.count{it.details.completedAt?.let{t->YearMonth.from(localDate(t))==YearMonth.from(now)}==true}} · За год: ${completed.count{it.details.completedAt?.let{t->localDate(t).year==now.year}==true}}")
        Text("Средняя оценка: ${if(ratings.isEmpty())"—" else String.format(Locale("ru"),"%.1f", ratings.average())}")
        Text("Игровое время: ${games.mapNotNull{it.details.hours}.sum()} ч")
        listOf("Статусы" to games.groupingBy{it.details.status}.eachCount(), "Жанры" to games.filter{it.details.genre.isNotBlank()}.groupingBy{it.details.genre}.eachCount(), "Платформы" to games.filter{it.details.platform.isNotBlank()}.groupingBy{it.details.platform}.eachCount(), "Тиры" to games.filter{it.details.tier.isNotBlank()}.groupingBy{it.details.tier}.eachCount()).forEach { (label,counts)->Text(label,style=MaterialTheme.typography.titleMedium);counts.entries.sortedByDescending{it.value}.forEach{(key,value)->Text("$key · $value")} }
    }
}
