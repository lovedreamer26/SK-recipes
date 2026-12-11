package com.sk.app

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.PhotoStorage
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.omdb.OmdbErrorKind
import com.sk.app.data.omdb.OmdbResult
import com.sk.app.data.omdb.OmdbSearchPage
import com.sk.app.data.repo.*
import com.sk.app.domain.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PersonalLibraryTest {
    @get:Rule val migrations = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(), SkDatabase::class.java)
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java).build()
    private val photos = PhotoStorage(context)
    private val media = MediaRepository(db, photos)
    private val dao = db.libraryImportDao()

    @After fun close() { db.close() }

    @Test fun migrationAddsNullableTiers() {
        val name = "personal-library-13-14"
        context.deleteDatabase(name)
        try {
            migrations.createDatabase(name, 13).close()
            migrations.runMigrationsAndValidate(name, 14, true, SkDatabase.MIGRATION_13_14).use {
                it.query("SELECT preferenceTier, mediaCategory FROM media_titles").use { rows ->
                    assertEquals(2, rows.columnCount)
                }
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun checksThousandRowsAndResumesAfterRateLimit() = runBlocking {
        var limit = true
        var calls = 0
        val repo = repository { _, _, _ ->
            calls++
            if (limit && calls == 11) OmdbResult.Err(OmdbErrorKind.RATE_LIMIT, "rate limit")
            else OmdbResult.Ok(OmdbSearchPage(emptyList(), 0, 1))
        }
        val id = repo.create("1000", LibraryDocument(null, (1..1000).map { LibraryEntry("Fixture $it") }, 0))
        repo.runQueued()
        assertEquals(11, calls)
        assertEquals("paused", dao.session(id)?.state)
        assertEquals(990, dao.items(id).count { it.state == "queued" })
        assertNotNull(dao.session(id)?.resumeAt)
        repo.changeState(id, "queued")
        assertEquals("paused", dao.session(id)?.state)
        dao.update(requireNotNull(dao.session(id)).copy(resumeAt = 1))
        limit = false
        repo.changeState(id, "queued")
        repo.runQueued()
        assertEquals("review", dao.session(id)?.state)
        assertEquals(1000, dao.items(id).count { it.state == "missing" })
        assertEquals(1001, calls)
    }

    @Test fun commitsNoInventedDatesAndUndoKeepsEdits() = runBlocking {
        val repo = repository()
        val id = repo.create("History", LibraryDocument(null, listOf(
            LibraryEntry("Fixture first", status = "watched", tier = "S", personalRating = 9),
            LibraryEntry("Fixture second", status = "watched", watchedAt = 1650000000000, rewatchCount = 3)
        ), 0))
        repo.runQueued()
        dao.items(id).forEach { repo.choose(it, null) }
        assertEquals(2, repo.applyReady(id))
        val first = media.allTitles().first { it.title == "Fixture first" }
        val second = media.allTitles().first { it.title == "Fixture second" }
        assertEquals(PreferenceTier.S, first.preferenceTier)
        assertNull(db.mediaDiaryDao().forMedia(first.id).single().watchedAt)
        assertEquals(1650000000000, db.mediaDiaryDao().forMedia(second.id).single().watchedAt)
        assertEquals(3, second.importedRewatchCount)
        media.updatePersonal(first.id, 8, "Edited after import")
        assertEquals(1, repo.conflicts(id))
        assertEquals(1, repo.undo(id))
        assertEquals("Edited after import", media.allTitles().single().comment)
    }

    @Test fun mergeKeepsExistingRatingAndCommentAndBackupRestoresTier() = runBlocking {
        val known = media.save(MediaTitleInput(title = "Fixture", type = MediaType.MOVIE,
            rating = 8, comment = "Original", status = MediaStatus.PLANNED))
        val repo = repository()
        repo.assign(listOf(known), PreferenceTier.A)
        val id = repo.create("Merge", LibraryDocument(null, listOf(
            LibraryEntry("Fixture", type = "movie", status = "watched", personalRating = 4,
                comment = "Incoming", tier = "F")), 0))
        repo.runQueued()
        val item = dao.items(id).single()
        assertEquals("existing", item.state)
        repo.applyExisting(item, replaceTier = false, changeStatus = true)
        val merged = requireNotNull(media.get(known))
        assertEquals(8, merged.rating)
        assertEquals("Original", merged.comment)
        assertEquals(PreferenceTier.A, merged.preferenceTier)
        assertEquals(MediaStatus.WATCHED, merged.status)
        val pending = repo.create("Pending", LibraryDocument(null, listOf(LibraryEntry("Tomorrow")), 0))
        repo.saveAssignment(Json.encodeToString(TierAssignmentProgress.serializer(),
            TierAssignmentProgress(pending = listOf(known))))
        val archive = File.createTempFile("personal_library", ".skbackup", context.cacheDir)
        try {
            val backup = BackupRepository(context, db, photos)
            assertTrue(backup.exportTo(archive) is BackupResult.Success)
            assertTrue(backup.importFrom(archive) is BackupResult.Success)
            val restored = media.allTitles().single()
            assertEquals(PreferenceTier.A, restored.preferenceTier)
            assertEquals("paused", dao.session(pending)?.state)
            assertEquals("queued", dao.items(pending).single().state)
            assertEquals(listOf(restored.id), TierAssignmentProgress.decode(dao.settings()!!.assignment).pending)
            assertEquals(0, repo.undo(id))
            assertEquals(MediaStatus.PLANNED, media.allTitles().single().status)
            assertEquals(0, db.mediaDiaryDao().history().size)
        } finally { archive.delete() }
    }

    private fun repository(search: suspend (String, OmdbType?, Int?) -> OmdbResult<OmdbSearchPage> =
        { _, _, _ -> OmdbResult.Err(OmdbErrorKind.NO_KEY, "Missing key") }) =
        LibraryImportRepository(db, search, { OmdbResult.Err(OmdbErrorKind.NOT_FOUND, "Missing") }, requestSpacingMs = 0)
}
