package com.sk.app.personal

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Ignore
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.util.UUID

/** Local only: never included in the finance sync document model. */
enum class PersonalSection(val label: String) { NOTES("Заметник"), GAMES("Игры"), WORK("Работа") }
enum class PersonalKind { FOLDER, NOTE, DIARY, TASK, GOAL, BOOK, GAME, WORKPLACE, SECTION }

@Serializable
@Entity(tableName = "personal_entries", foreignKeys = [ForeignKey(entity = PersonalEntry::class,
    parentColumns = ["id"], childColumns = ["parentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("parentId"), Index(value = ["section", "area", "parentId"]), Index("title")])
data class PersonalEntry(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val section: String,
    val area: String,
    val kind: String,
    val parentId: String? = null,
    val title: String = "",
    val body: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val eventAt: Long = createdAt,
    val sortOrder: Long = createdAt,
    val pinned: Boolean = false,
    val favorite: Boolean = false,
    val archived: Boolean = false,
    val detailsJson: String = "{}"
) {
    @get:Ignore
    val entryKind: PersonalKind get() = PersonalKind.valueOf(kind)
    @get:Ignore
    val details: PersonalDetails get() = personalJson.decodeFromString<PersonalDetails>(detailsJson)
    fun withDetails(value: PersonalDetails) = copy(detailsJson = personalJson.encodeToString(value))
}

@Serializable
data class PersonalCheck(val id: String = UUID.randomUUID().toString(), val text: String = "", val checked: Boolean = false)

@Serializable
data class PersonalDetails(
    val status: String = "", val priority: String = "", val due: String = "", val completedAt: Long? = null,
    val mood: String = "", val author: String = "", val genre: String = "", val platform: String = "",
    val position: String = "", val motivation: String = "", val rating: Int? = null, val tier: String = "",
    val started: String = "", val ended: String = "", val hours: Double? = null, val link: String = "",
    val progress: Int? = null, val progressFromChecks: Boolean = false,
    val resume: String = "", val resumeUpdatedAt: Long? = null, val resumeChecks: List<PersonalCheck> = emptyList(),
    val checks: List<PersonalCheck> = emptyList(), val coverId: String? = null, val icon: String = ""
) {
    fun effectiveProgress(): Int? = if (progressFromChecks) checks.takeIf { it.isNotEmpty() }?.let {
        it.count(PersonalCheck::checked) * 100 / it.size
    } else progress
}

@Serializable
@Entity(tableName = "personal_attachments", foreignKeys = [ForeignKey(entity = PersonalEntry::class,
    parentColumns = ["id"], childColumns = ["entryId"], onDelete = ForeignKey.CASCADE)], indices = [Index("entryId")])
data class PersonalAttachment(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val entryId: String,
    val name: String,
    val mime: String,
    val size: Long,
    val sha256: String,
    val caption: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

internal val personalJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

object PersonalRules {
    val categoryIcons = listOf("", "📁", "📝", "📌", "⭐", "📚", "🎮", "💼", "📷", "🛠")
    fun requiresTitle(kind: PersonalKind): Boolean = kind in setOf(PersonalKind.TASK, PersonalKind.GOAL,
        PersonalKind.BOOK, PersonalKind.GAME, PersonalKind.WORKPLACE, PersonalKind.FOLDER, PersonalKind.SECTION)
    fun archivedIds(nodes: List<PersonalEntry>): Set<String> {
        val children = nodes.groupBy { it.parentId }
        val queue = ArrayDeque(nodes.filter { it.archived || it.details.status == "Архив" }.map { it.id })
        val result = mutableSetOf<String>()
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            if (result.add(id)) children[id].orEmpty().forEach { queue.add(it.id) }
        }
        return result
    }
    fun searchExcerpt(body: String, query: String): String {
        val index = body.indexOf(query, ignoreCase = true)
        if (index < 0 || query.isBlank()) return body.take(180)
        val start = (index - 55).coerceAtLeast(0)
        val end = (index + query.length + 100).coerceAtMost(body.length)
        return (if (start > 0) "…" else "") + body.substring(start, end) + (if (end < body.length) "…" else "")
    }

    val noteAreas = linkedMapOf("diary" to "Личный дневник", "notes" to "Заметки", "tasks" to "Задачи", "goals" to "Цели", "books" to "Книги")
    val gameAreas = linkedMapOf("opinion" to "Мнение об игре", "builds" to "Билды и стратегии", "tips" to "Важные уточнения", "mods" to "Модификации", "sessions" to "Дневник прохождения")
    val workAreas = linkedMapOf("work_notes" to "Рабочие заметки", "photos" to "Фотографии", "documents" to "Документы", "instructions" to "Инструкции", "work_diary" to "Рабочий дневник", "work_tasks" to "Задачи", "achievements" to "Достижения")
    fun kindFor(area: String) = when (area) {
        "diary", "sessions", "work_diary" -> PersonalKind.DIARY
        "tasks", "work_tasks" -> PersonalKind.TASK
        "goals" -> PersonalKind.GOAL
        "books" -> PersonalKind.BOOK
        else -> PersonalKind.NOTE
    }
    fun statuses(kind: PersonalKind): List<String> = when (kind) {
        PersonalKind.TASK -> listOf("Новая", "В процессе", "Выполнена", "Отложена")
        PersonalKind.GOAL -> listOf("Мечта", "Запланирована", "В процессе", "Достигнута", "Отложена", "Потеряла актуальность")
        PersonalKind.BOOK -> listOf("Хочу прочитать", "Читаю", "Прочитано", "Отложено", "Не дочитал")
        PersonalKind.GAME -> listOf("Хочу поиграть", "В процессе", "Пройдено", "На 100%", "Отложено", "Заброшено")
        PersonalKind.WORKPLACE -> listOf("Работаю сейчас", "Завершено", "Архив")
        else -> emptyList()
    }
    fun isComplete(kind: PersonalKind, status: String) = when(kind) {
        PersonalKind.TASK -> status == "Выполнена"
        PersonalKind.GOAL -> status == "Достигнута"
        PersonalKind.BOOK -> status == "Прочитано"
        PersonalKind.GAME -> status in listOf("Пройдено", "На 100%")
        PersonalKind.WORKPLACE -> status != "Работаю сейчас"
        else -> false
    }
    fun changeStatus(kind: PersonalKind, details: PersonalDetails, status: String, now: Long) = details.copy(
        status = status, completedAt = if (isComplete(kind, status)) details.completedAt ?: now else null
    )
    fun canContain(parent: PersonalEntry, child: PersonalEntry): Boolean {
        if (parent.id == child.id || parent.section != child.section) return false
        return when(parent.entryKind) {
            PersonalKind.GAME, PersonalKind.WORKPLACE -> child.entryKind in setOf(PersonalKind.FOLDER, PersonalKind.SECTION)
            PersonalKind.FOLDER, PersonalKind.SECTION -> parent.area == child.area && child.entryKind !in setOf(PersonalKind.GAME, PersonalKind.WORKPLACE, PersonalKind.SECTION)
            PersonalKind.BOOK, PersonalKind.GOAL -> parent.area == child.area && child.entryKind in setOf(PersonalKind.NOTE, PersonalKind.FOLDER)
            else -> false
        }
    }
    fun canMove(node: PersonalEntry, destination: PersonalEntry, nodes: List<PersonalEntry>): Boolean {
        if (!canContain(destination, node)) return false
        val byId = nodes.associateBy { it.id }
        fun root(entry: PersonalEntry): PersonalEntry {
            var current = entry
            while (current.parentId != null) current = byId.getValue(requireNotNull(current.parentId))
            return current
        }
        if (node.section != PersonalSection.NOTES.name && root(node).id != root(destination).id) return false
        return generateSequence(destination) { it.parentId?.let(byId::get) }.none { it.id == node.id }
    }
    fun canBeRoot(node: PersonalEntry) = when(node.section) {
        PersonalSection.NOTES.name -> node.area in noteAreas && (node.entryKind == PersonalKind.FOLDER || node.entryKind == kindFor(node.area))
        PersonalSection.GAMES.name -> node.entryKind == PersonalKind.GAME && node.area == "games"
        PersonalSection.WORK.name -> node.entryKind == PersonalKind.WORKPLACE && node.area == "work"
        else -> false
    }
    fun validId(id: String) = runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false)
    fun validateTree(nodes: List<PersonalEntry>) {
        val map = nodes.associateBy { it.id }; require(map.size == nodes.size)
        nodes.forEach { node ->
            require(validId(node.id)); require(node.entryKind.name == node.kind)
            PersonalSection.valueOf(node.section); val details = node.details
            require(details.rating == null || details.rating in 1..10)
            require(details.progress == null || details.progress in 0..100)
            require(details.hours == null || (details.hours.isFinite() && details.hours >= 0))
            val parent = node.parentId?.let { requireNotNull(map[it]) }
            require(if (parent == null) canBeRoot(node) else canContain(parent, node))
            val visited = hashSetOf(node.id); var current = parent
            while (current != null) { require(visited.add(current.id)); current = current.parentId?.let(map::get) }
        }
    }
    fun path(entry: PersonalEntry, nodes: List<PersonalEntry>): String {
        val byId = nodes.associateBy { it.id }; val segments = mutableListOf(entry.title); var parent = entry.parentId
        val visited = hashSetOf(entry.id)
        while (parent != null && visited.add(parent)) { val item = byId[parent] ?: break; segments += item.title; parent = item.parentId }
        return segments.asReversed().joinToString(" / ")
    }
}
