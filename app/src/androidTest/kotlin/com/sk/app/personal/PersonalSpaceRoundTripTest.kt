package com.sk.app.personal

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.encodeToString

@RunWith(AndroidJUnit4::class)
class PersonalSpaceRoundTripTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val root = File(app.cacheDir, "personal-test-${UUID.randomUUID()}").apply { mkdirs() }
    private val context = object : ContextWrapper(app) {
        override fun getApplicationContext(): Context = this
        override fun getFilesDir(): File = File(root, "files").apply { mkdirs() }
        override fun getCacheDir(): File = File(root, "cache").apply { mkdirs() }
    }
    private val db = Room.inMemoryDatabaseBuilder(app, PersonalDatabase::class.java).build()
    private val repo = PersonalRepository(context, db)
    private val dao = db.personalDao()

    @After fun cleanup() { db.close(); root.deleteRecursively() }

    @Test fun workplacesAreIsolatedIncludingNestedMovesAndArchive() = runBlocking {
        suspend fun job(title:String) = repo.create(PersonalSection.WORK,"work",PersonalKind.WORKPLACE,null,title)
        val first=job("A"); val second=job("B")
        suspend fun section(id:String,area:String) = dao.entries().single { it.area==area && it.parentId==id }
        val photos=section(first.id,"photos")
        val nested=repo.create(PersonalSection.WORK,"photos",PersonalKind.FOLDER,photos.id,"Folder")
        val photo=repo.create(PersonalSection.WORK,"photos",PersonalKind.NOTE,nested.id,"Picture")
        repo.importStream(photo.id,"image.jpg","image/jpeg",byteArrayOf(1,2).inputStream())
        val other=section(second.id,"photos")
        assertTrue(runCatching { repo.move(nested.id,other.id) }.isFailure)
        for (area in listOf("work_tasks","documents","achievements","work_diary")) {
            val parent=section(first.id,area)
            val item=repo.create(PersonalSection.WORK,area,PersonalRules.kindFor(area),parent.id,"Test")
            if(area=="documents") repo.importStream(item.id,"work.pdf","application/pdf","pdf".byteInputStream())
        }
        repo.save(first.copy(archived=true))
        val hidden=PersonalRules.archivedIds(dao.entries())
        assertTrue(photo.id in hidden)
        assertFalse(other.id in hidden)
        assertTrue(repo.descendants(second.id,dao.entries()).none { it in hidden })
        repo.save(first.copy(archived=false))
        assertTrue(PersonalRules.archivedIds(dao.entries()).isEmpty())
        assertEquals(2,dao.attachments().size)
    }

    @Test fun diaryTasksGoalsBooksAndGameDetailsRoundTrip() = runBlocking {
        val note=PersonalSection.NOTES
        val checks=listOf(PersonalCheck(text="first", checked=true), PersonalCheck(text="second"))
        for(area in listOf("diary","tasks","goals","books")) {
            val item=repo.create(note,area,PersonalRules.kindFor(area),null,area)
            repo.save(item.copy(body="text",favorite=true).withDetails(item.details.copy(
                checks=checks,progressFromChecks=area=="goals",author="Author",mood="good")))
            if(area=="books") repo.importStream(item.id,"book.pdf","application/pdf","pdf".byteInputStream())
            val saved=dao.entry(item.id)!!
            assertTrue(saved.favorite)
            assertEquals("text",saved.body)
            assertEquals(2,saved.details.checks.size)
            if(area=="goals") assertEquals(50,saved.details.effectiveProgress())
        }
        val game=repo.create(PersonalSection.GAMES,"games",PersonalKind.GAME,null,"Game")
        repo.save(game.withDetails(PersonalRules.changeStatus(PersonalKind.GAME,game.details.copy(
            resume="checkpoint",hours=3.5,resumeChecks=checks),"Пройдено",123L)))
        val custom=repo.create(PersonalSection.GAMES,"custom-1",PersonalKind.SECTION,game.id,"Custom")
        repo.create(PersonalSection.GAMES,custom.area,PersonalKind.NOTE,custom.id,"Strategy")
        val saved=dao.entry(game.id)!!.details
        assertEquals("checkpoint",saved.resume)
        assertEquals(123L,saved.completedAt)
        assertEquals(3.5,saved.hours!!,0.0)
        PersonalRules.validateTree(dao.entries())
    }

    @Test fun insufficientSpaceDoesNotReplaceEntriesOrLeavePartialFiles() = runBlocking {
        val note = repo.create(PersonalSection.NOTES, "notes", PersonalKind.NOTE, null, "Before")
        val kept = repo.importStream(note.id,"keep.txt","text/plain","saved".byteInputStream())
        val s = object : java.io.InputStream() {
            private var first = true
            override fun read(): Int = error("Use bulk reads")
            override fun read(buffer: ByteArray, offset: Int, len: Int): Int {
                if (!first) throw java.io.IOException("ENOSPC: No space left on device")
                first = false
                buffer[offset] = 12
                return 1
            }
        }
        val error = runCatching { repo.importStream(note.id,"partial.bin","application/octet-stream",s) }.exceptionOrNull()
        assertTrue(error is java.io.IOException && error.message!!.contains("ENOSPC"))
        assertEquals(listOf(kept.id),repo.directory.list()!!.toList())
        val archive = File(root,"oversize.skpersonal")
        val incoming = PersonalSnapshot(entries=listOf(note.copy(title="After")),attachments=listOf(kept.copy(size=Long.MAX_VALUE)))
        ZipOutputStream(archive.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("personal.json"))
            z.write(personalJson.encodeToString(incoming).toByteArray())
            z.closeEntry()
            z.putNextEntry(ZipEntry("files/"+kept.id))
            z.closeEntry()
        }
        val failure = runCatching { PersonalBackup(context,repo).withRestoredFile(archive) {} }.exceptionOrNull()
        assertTrue(failure?.message.orEmpty().contains("Недостаточно места"))
        assertEquals("Before",dao.entry(note.id)!!.title)
        assertEquals("saved",repo.file(kept.id).readText())
        assertEquals(listOf(kept.id),repo.directory.list()!!.toList())
    }

    @Test fun hierarchyCopiesAndDeletesFiles() = runBlocking {
        val game = repo.create(PersonalSection.GAMES, "games", PersonalKind.GAME, null, "Game")
        val builds = dao.entries().first { it.parentId == game.id && it.area == "builds" }
        val note = repo.create(PersonalSection.GAMES, "builds", PersonalKind.NOTE, builds.id, "Build")
        val attachment = repo.importStream(note.id, "build.txt", "text/plain", "fixture".byteInputStream())
        val folder = repo.create(PersonalSection.GAMES, "builds", PersonalKind.FOLDER, builds.id, "Nested")
        assertTrue(runCatching { repo.move(folder.id, folder.id) }.isFailure)
        repo.move(note.id, folder.id)
        val duplicateId = repo.duplicate(folder.id)
        val duplicateNote = dao.entries().single { it.parentId == duplicateId }
        val duplicateFile = dao.attachments().single { it.entryId == duplicateNote.id }
        assertNotEquals(attachment.id, duplicateFile.id)
        assertEquals("fixture", repo.file(duplicateFile.id).readText())
        repo.remove(game.id)
        assertTrue(dao.entries().isEmpty())
        assertTrue(dao.attachments().isEmpty())
        assertFalse(repo.file(attachment.id).exists())
        assertFalse(repo.file(duplicateFile.id).exists())
    }

    @Test fun encryptedBackupRestoresWithoutLosingDataOnWrongPasswordOrCorruption() = runBlocking {
        val note = repo.create(PersonalSection.NOTES, "notes", PersonalKind.NOTE, null, "Before")
        repo.save(note.copy(body = "Personal content"))
        val attachment = repo.importStream(note.id, "file.txt", "text/plain", "fixture".byteInputStream())
        repo.save(dao.entry(note.id)!!.withDetails(PersonalDetails(coverId = attachment.id)))
        val backup = PersonalBackup(context, repo)
        val archive = File(root, "backup.skpersonal")
        val uri = Uri.fromFile(archive)
        backup.export(uri, "test-password".toCharArray())
        repo.save(dao.entry(note.id)!!.copy(title = "After"))
        assertTrue(runCatching { backup.restore(uri, "wrong-password".toCharArray()) }.isFailure)
        assertEquals("After", dao.entry(note.id)!!.title)
        assertEquals("fixture", repo.file(attachment.id).readText())
        val corrupted = File(root, "bad.skpersonal").apply { writeBytes(archive.readBytes().dropLast(10).toByteArray()) }
        assertTrue(runCatching { backup.restore(Uri.fromFile(corrupted), "test-password".toCharArray()) }.isFailure)
        assertEquals("After", dao.entry(note.id)!!.title)
        backup.restore(uri, "test-password".toCharArray())
        val restored = dao.entry(note.id)!!
        assertEquals("Before", restored.title)
        assertEquals("Personal content", restored.body)
        val restoredFile = dao.attachments().single()
        assertEquals(restoredFile.id, restored.details.coverId)
        assertEquals("fixture", repo.file(restoredFile.id).readText())
        assertFalse(repo.file(attachment.id).exists())
        assertTrue(File(context.filesDir, "personal-space/restore-points").listFiles()!!.isNotEmpty())
    }
}
