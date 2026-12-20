package com.sk.app.personal

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

class PersonalRepository(context: Context, internal val database: PersonalDatabase) {
    private val context = context.applicationContext
    internal val dao = database.personalDao()
    internal val mutex = Mutex()
    internal val directory = File(context.filesDir, "personal-space/files").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("personal_protection", Context.MODE_PRIVATE)
    fun observe(section: PersonalSection) = dao.observe(section.name)
    fun attachments(section: PersonalSection) = dao.observeAttachments(section.name)
    fun locked(section: PersonalSection) = prefs.getBoolean(section.name, false)
    fun setLocked(section: PersonalSection, value: Boolean) { prefs.edit().putBoolean(section.name, value).commit() }
    fun file(id: String): File { require(PersonalRules.validId(id)); return File(directory, id) }
    fun anyProtected() = PersonalSection.entries.any(::locked)

    suspend fun create(section: PersonalSection, area: String, kind: PersonalKind, parentId: String?, title: String = ""): PersonalEntry = mutex.withLock {
        database.withTransaction {
            require(!PersonalRules.requiresTitle(kind) || title.isNotBlank()) { "Укажите название" }
            val status = PersonalRules.statuses(kind).firstOrNull().orEmpty()
            val node = PersonalEntry(section = section.name, area = area, kind = kind.name, parentId = parentId, title = title)
                .withDetails(PersonalDetails(status = status))
            val parent = parentId?.let { requireNotNull(dao.entry(it)) }
            require(if (parent == null) PersonalRules.canBeRoot(node) else PersonalRules.canContain(parent, node))
            dao.upsert(node)
            val sections = when(kind) { PersonalKind.GAME -> PersonalRules.gameAreas; PersonalKind.WORKPLACE -> PersonalRules.workAreas; else -> emptyMap() }
            sections.entries.forEachIndexed { index, (key, name) ->
                dao.upsert(PersonalEntry(section = section.name, area = key, kind = PersonalKind.SECTION.name,
                    parentId = node.id, title = name, sortOrder = index.toLong()))
            }
            val folders = when (kind) {
                PersonalKind.BOOK -> listOf("Заметки", "Цитаты")
                PersonalKind.GOAL -> listOf("Журнал цели")
                else -> emptyList()
            }
            folders.forEachIndexed { index, name ->
                dao.upsert(PersonalEntry(section = section.name, area = area, kind = PersonalKind.FOLDER.name,
                    parentId = node.id, title = name, sortOrder = index.toLong()))
            }
            node
        }
    }

    /** Keep attachment changes and moves made while the editor is open. */
    suspend fun save(entry: PersonalEntry) = mutex.withLock {
        database.withTransaction {
            val previous = dao.entry(entry.id) ?: return@withTransaction
            val rawDetails = entry.details
            val cover = rawDetails.coverId?.let { dao.attachment(it) }?.takeIf { it.entryId == entry.id }?.id
            val details = rawDetails.copy(coverId = cover)
            require(details.rating == null || details.rating in 1..10)
            require(details.progress == null || details.progress in 0..100)
            require(details.hours == null || (details.hours.isFinite() && details.hours >= 0))
            dao.upsert(entry.withDetails(details).copy(title = if (PersonalRules.requiresTitle(previous.entryKind) && entry.title.isBlank()) previous.title else entry.title, parentId = previous.parentId, section = previous.section, area = previous.area, kind = previous.kind,
                createdAt = previous.createdAt, sortOrder = previous.sortOrder, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun move(id: String, newParent: String?) = mutex.withLock {
        database.withTransaction {
            val node = requireNotNull(dao.entry(id)); val parent = newParent?.let { requireNotNull(dao.entry(it)) }
            val all = dao.entries()
            require(if (parent == null) PersonalRules.canBeRoot(node) else PersonalRules.canMove(node, parent, all))
            val modified = node.copy(parentId = newParent, updatedAt = System.currentTimeMillis())
            PersonalRules.validateTree(all.map { if(it.id == id) modified else it }); dao.upsert(modified)
        }
    }
    suspend fun reorder(id: String, delta: Int) = mutex.withLock {
        database.withTransaction {
            val node = requireNotNull(dao.entry(id)); val peers = dao.entries().filter {
                it.section == node.section && it.parentId == node.parentId && (node.parentId != null || it.area == node.area)
            }.sortedWith(compareBy<PersonalEntry> { it.sortOrder }.thenBy { it.id }).toMutableList()
            val index = peers.indexOfFirst { it.id == id }; val next = index + delta
            if(index >= 0 && next in peers.indices) { java.util.Collections.swap(peers, index, next); peers.forEachIndexed { n, item -> dao.upsert(item.copy(sortOrder = n.toLong())) } }
        }
    }
    suspend fun remove(id: String) = withContext(Dispatchers.IO) { mutex.withLock {
        val nodes = dao.entries(); val removed = descendants(id, nodes)
        val files = dao.attachments().filter { it.entryId in removed }
        database.withTransaction { dao.delete(id) }
        files.forEach { file(it.id).delete() }
    } }
    suspend fun duplicate(id: String): String = withContext(Dispatchers.IO) { mutex.withLock {
        val nodes = dao.entries(); val original = requireNotNull(nodes.find { it.id == id }); val ids = descendants(id, nodes)
        val idMap = ids.associateWith { UUID.randomUUID().toString() }; val fileMap = dao.attachments().filter { it.entryId in ids }
        val copyIds = fileMap.associate { it.id to UUID.randomUUID().toString() }; val created = mutableListOf<File>()
        try {
            for (attachment in fileMap) { val target = file(copyIds.getValue(attachment.id)); created += target; file(attachment.id).copyTo(target) }
            database.withTransaction {
                fun depth(node: PersonalEntry): Int { var p = node.parentId; var n = 0; while(p in ids) { n++; p = nodes.first { it.id == p }.parentId }; return n }
                nodes.filter { it.id in ids }.sortedBy(::depth).forEach { old ->
                    val d = old.details; dao.upsert(old.copy(id = idMap.getValue(old.id), parentId = old.parentId?.let { idMap[it] ?: it },
                        title = if(old.id == original.id) "${old.title} (копия)" else old.title, createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis())
                        .withDetails(d.copy(coverId = d.coverId?.let(copyIds::get))))
                }
                fileMap.forEach { a -> dao.upsertAttachment(a.copy(id = copyIds.getValue(a.id), entryId = idMap.getValue(a.entryId))) }
            }
            idMap.getValue(id)
        } catch(e: Exception) { created.forEach { it.delete() }; throw e }
    } }
    suspend fun importUri(entryId: String, uri: Uri): PersonalAttachment = withContext(Dispatchers.IO) {
        var name = "Вложение"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if(c.moveToFirst()) name = c.getString(0) ?: name }
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        context.contentResolver.openInputStream(uri)?.use { importStream(entryId, name, mime, it) } ?: error("Не удалось открыть файл")
    }
    suspend fun importStream(entryId: String, name: String, mime: String, input: InputStream): PersonalAttachment = withContext(Dispatchers.IO) { mutex.withLock {
        requireNotNull(dao.entry(entryId)); val id = UUID.randomUUID().toString(); val target = file(id)
        try {
            val digest = MessageDigest.getInstance("SHA-256"); var length = 0L
            target.outputStream().use { out -> val buffer = ByteArray(64 * 1024); while(true) { val n = input.read(buffer); if(n < 0) break; if(n == 0) continue; out.write(buffer,0,n); digest.update(buffer,0,n); length += n } }
            val attachment = PersonalAttachment(id, entryId, name.take(255), mime, length, digest.digest().hex())
            dao.upsertAttachment(attachment); attachment
        } catch(e: Exception) { target.delete(); throw e }
    } }
    suspend fun renameAttachment(id: String, name: String, caption: String) = mutex.withLock {
        val old = requireNotNull(dao.attachment(id)); require(name.isNotBlank()); dao.upsertAttachment(old.copy(name=name.take(255), caption=caption))
    }
    suspend fun removeAttachment(id: String) = withContext(Dispatchers.IO) { mutex.withLock {
        database.withTransaction {
            val a = dao.attachment(id) ?: return@withTransaction
            dao.entry(a.entryId)?.let { e -> if(e.details.coverId == id) dao.upsert(e.withDetails(e.details.copy(coverId=null))) }
            dao.deleteAttachment(id)
        }; file(id).delete(); Unit
    } }
    suspend fun sizeByType(): Map<String, Long> = withContext(Dispatchers.IO) { dao.attachments().groupBy { a -> when {
        a.mime.startsWith("image/") -> "Фотографии"
        a.name.substringAfterLast('.').lowercase() in listOf("epub","fb2") -> "Книги"
        a.name.substringAfterLast('.').lowercase() in listOf("pdf","docx","txt","md","xlsx","csv") -> "Документы"
        else -> "Прочее"
    } }.mapValues { (_, files) -> files.sumOf { it.size } }.toMutableMap().apply {
        val dbFile = context.getDatabasePath("personal-space.db")
        val databaseBytes = dbFile.length() + File(dbFile.path + "-wal").length() + File(dbFile.path + "-shm").length()
        if (databaseBytes > 0) put("База и метаданные", databaseBytes)
        val backups = File(context.filesDir, "personal-space/restore-points").listFiles().orEmpty().filter { it.isFile }.sumOf { it.length() }
        if (backups > 0) put("Личные страховочные копии", backups)
    } }
    internal fun descendants(id: String, nodes: List<PersonalEntry>): Set<String> {
        val children = nodes.groupBy { it.parentId }; val ids = linkedSetOf<String>(); val queue = ArrayDeque<String>(); queue.add(id)
        while(queue.isNotEmpty()) { val next = queue.removeFirst(); if(ids.add(next)) children[next].orEmpty().forEach { queue.add(it.id) } }
        return ids
    }
}
internal fun ByteArray.hex() = joinToString("") { "%02x".format(it.toInt() and 255) }
