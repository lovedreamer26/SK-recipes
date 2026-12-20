package com.sk.app.personal

import android.content.Context
import android.content.ContextWrapper
import androidx.room.Room
import androidx.room.withTransaction
import com.sk.app.data.settings.SettingsRepository
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sk.app.data.PhotoStorage
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.BackupRepository
import com.sk.app.data.repo.BackupResult
import com.sk.app.data.repo.ProductInput
import com.sk.app.data.repo.ProductRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.math.BigDecimal
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class CombinedBackupTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val root = File(app.cacheDir, "combined-test-${UUID.randomUUID()}").apply { mkdirs() }
    private val context = object : ContextWrapper(app) {
        override fun getApplicationContext(): Context = this
        override fun getFilesDir(): File = File(root, "files").apply { mkdirs() }
        override fun getCacheDir(): File = File(root, "cache").apply { mkdirs() }
    }
    private val mainDb = Room.inMemoryDatabaseBuilder(app, SkDatabase::class.java).build()
    private val db = Room.inMemoryDatabaseBuilder(app, PersonalDatabase::class.java).build()
    private val repo = PersonalRepository(context, db)
    private val personal = PersonalBackup(context, repo)
    private val backup = BackupRepository(context, mainDb, PhotoStorage(context), personal = personal)
    private val products = ProductRepository(mainDb)

    @After fun cleanup() { mainDb.close(); db.close(); root.deleteRecursively() }

    @Test fun crashBeforeMainCommitRollsBothStoresBack() = runBlocking { interrupt(false) }
    @Test fun crashAfterMainCommitKeepsBothStores() = runBlocking { interrupt(true) }

    private suspend fun interrupt(commit: Boolean) {
        val note = repo.create(PersonalSection.NOTES, "notes", PersonalKind.NOTE, null, "Old")
        val old = repo.importStream(note.id, "old.txt", "text/plain", "old".byteInputStream())
        val previous = PersonalSnapshot(entries = db.personalDao().entries(), attachments = db.personalDao().attachments())
        val settings = SettingsRepository(context)
        val before = settings.snapshot()
        val added = UUID.randomUUID().toString()
        repo.file(added).writeText("new")
        val stagedPhoto = File(PhotoStorage(context).photoDirectory(), "restore_test.jpg").apply { writeText("new") }
        val journal = RestoreJournal(context, mainDb)
        val token = journal.prepare(before, previous, listOf(added), listOf(stagedPhoto))
        db.withTransaction {
            db.personalDao().clear()
            db.personalDao().upsert(note.copy(title="New"))
            db.personalDao().upsertAttachment(old.copy(id=added))
        }
        try {
            settings.restore(before.copy(currency="EUR"))
            val committed = runCatching {
                mainDb.withTransaction {
                    journal.markCommitted(token)
                    if (!commit) error("interrupted")
                }
            }.isSuccess
            assertEquals(commit, committed)
            // Simulate process recreation, with no in-memory state from the import.
            val reopened = BackupRepository(context, mainDb, PhotoStorage(context), personal=PersonalBackup(context, repo))
            assertTrue(reopened.recoveryPending)
            reopened.recoverInterruptedImport()
            reopened.recoverInterruptedImport()
            assertFalse(reopened.recoveryPending)
            assertEquals(if (commit) "New" else "Old", db.personalDao().entries().single().title)
            assertEquals(if (commit) "new" else "old", repo.file(db.personalDao().attachments().single().id).readText())
            assertEquals(commit, stagedPhoto.exists())
            assertEquals(commit, repo.file(added).exists())
            assertEquals(!commit, repo.file(old.id).exists())
            assertEquals(if (commit) "EUR" else before.currency, settings.snapshot().currency)
        } finally { settings.restore(before) }
    }

    @Test fun encryptedPersonalBlockAndMainDataRestoreTogether() = runBlocking {
        products.saveProduct(ProductInput(name = "Before", packQuantity = BigDecimal.ONE, packUnit = "pcs"))
        val note = repo.create(PersonalSection.NOTES, "notes", PersonalKind.NOTE, null, "Before")
        val photo = repo.importStream(note.id, "file.txt", "text/plain", "fixture".byteInputStream())
        val archive = File(root, "combined.skbackup")
        assertTrue(backup.exportTo(archive, "password".toCharArray()) is BackupResult.Success)
        ZipFile(archive).use { zip ->
            assertNotNull(zip.getEntry(BackupRepository.PERSONAL_NAME))
            val text = zip.getInputStream(zip.getEntry("manifest.json")).bufferedReader().use { it.readText() }
            assertEquals(com.sk.app.BuildConfig.VERSION_NAME, org.json.JSONObject(text).getString("app_version"))
        }

        mainDb.clearAllTables()
        products.saveProduct(ProductInput(name = "After", packQuantity = BigDecimal.ONE, packUnit = "pcs"))
        repo.save(db.personalDao().entry(note.id)!!.copy(title = "After"))
        assertTrue(backup.importFrom(archive, "wrong".toCharArray()) is BackupResult.Failure)
        assertEquals("After", db.personalDao().entry(note.id)!!.title)
        assertEquals("After", mainDb.productDao().getAll().single().product.name)
        assertEquals("fixture", repo.file(photo.id).readText())

        // Recreate a structurally valid outer zip while damaging the encrypted member.
        val damaged = File(root, "damaged.skbackup")
        ZipFile(archive).use { source ->
            ZipOutputStream(damaged.outputStream()).use { target ->
                source.entries().asSequence().forEach { entry ->
                    target.putNextEntry(ZipEntry(entry.name))
                    source.getInputStream(entry).use { input ->
                        if (entry.name == BackupRepository.PERSONAL_NAME) target.write(input.readBytes().dropLast(10).toByteArray())
                        else input.copyTo(target)
                    }
                    target.closeEntry()
                }
            }
        }
        assertTrue(backup.importFrom(damaged, "password".toCharArray()) is BackupResult.Failure)
        assertEquals("After", mainDb.productDao().getAll().single().product.name)
        assertEquals("After", db.personalDao().entry(note.id)!!.title)

        val result = backup.importFrom(archive, "password".toCharArray())
        assertTrue(result.toString(), result is BackupResult.Success)
        assertEquals("Before", mainDb.productDao().getAll().single().product.name)
        assertEquals("Before", db.personalDao().entry(note.id)!!.title)
        assertEquals("fixture", repo.file(db.personalDao().attachments().single().id).readText())
        assertFalse(repo.file(photo.id).exists())
    }

    @Test fun legacyBackupDoesNotDeletePersonalData() = runBlocking {
        val note = repo.create(PersonalSection.NOTES, "notes", PersonalKind.NOTE, null, "Local")
        val legacy = BackupRepository(context, mainDb, PhotoStorage(context))
        val archive = File(root, "legacy.skbackup")
        assertTrue(legacy.exportTo(archive) is BackupResult.Success)
        assertTrue(backup.importFrom(archive) is BackupResult.Success)
        assertEquals("Local", db.personalDao().entry(note.id)?.title)
    }

    @Test fun failedMainActionRollsPersonalRowsAndFilesBack() = runBlocking {
        val note = repo.create(PersonalSection.NOTES, "notes", PersonalKind.NOTE, null, "Before")
        val attachment = repo.importStream(note.id, "f.txt", "text/plain", "original".byteInputStream())
        val archive = File(root, "only-personal.skpersonal")
        personal.exportFile(archive)
        repo.save(db.personalDao().entry(note.id)!!.copy(title = "After"))
        val failed = runCatching {
            personal.withRestoredFile(archive) {
                assertEquals("Before", db.personalDao().entry(note.id)!!.title)
                error("Simulated failure of main transaction")
            }
        }
        assertTrue(failed.isFailure)
        assertEquals("After", db.personalDao().entry(note.id)!!.title)
        assertEquals(attachment.id, db.personalDao().attachments().single().id)
        assertEquals("original", repo.file(attachment.id).readText())
    }
}
