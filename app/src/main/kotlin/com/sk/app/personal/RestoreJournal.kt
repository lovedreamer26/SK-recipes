package com.sk.app.personal

import android.content.Context
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.settings.AppSettings
import com.sk.app.data.settings.SettingsRepository
import java.io.File
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/**
 * Persist the old rows before committing the personal DB. Attachment files are immutable
 * and remain available until the main DB commits the matching token. The journal lives
 * outside the cache and is removed only after recovery or a successful commit.
 */
internal class RestoreJournal(private val context: Context, private val main: SkDatabase) {
    @Serializable
    private data class Undo(
        val token: String,
        val settings: AppSettings,
        val previous: PersonalSnapshot?,
        val added: List<String>,
        val photos: List<String>
    )

    private val path = File(context.filesDir, "restore-pending.json")
    val pending get() = path.isFile

    fun prepare(settings: AppSettings, previous: PersonalSnapshot?, added: List<String>, photos: List<File>): String {
        check(!pending) { "Перезапустите SK для завершения предыдущего восстановления" }
        val record = Undo(UUID.randomUUID().toString(), settings, previous, added, photos.map { it.name })
        val temp = File(context.filesDir, "restore-pending.tmp")
        try {
            temp.outputStream().use {
                it.write(personalJson.encodeToString(record).toByteArray())
                it.fd.sync()
            }
            check(temp.renameTo(path)) { "Не удалось сохранить журнал восстановления" }
            return record.token
        } finally {
            temp.delete()
        }
    }

    // The marker and all changes to the main database must be in the same transaction.
    fun markCommitted(token: String) {
        val db = main.openHelper.writableDatabase
        check(db.inTransaction())
        db.execSQL("CREATE TABLE IF NOT EXISTS sk_restore_commit (slot INTEGER PRIMARY KEY, token TEXT NOT NULL)")
        db.execSQL("INSERT OR REPLACE INTO sk_restore_commit(slot,token) VALUES(1,?)", arrayOf(token))
    }

    private fun committed(token: String): Boolean {
        val db = main.openHelper.readableDatabase
        db.query("SELECT 1 FROM sqlite_master WHERE type='table' AND name='sk_restore_commit'").use {
            if (!it.moveToFirst()) return false
        }
        return db.query("SELECT token FROM sk_restore_commit WHERE slot=1").use {
            it.moveToFirst() && it.getString(0) == token
        }
    }

    fun finish() {
        check(!pending || path.delete()) { "Не удалось закрыть журнал восстановления" }
    }

    suspend fun recover(personal: PersonalBackup?, photos: File) {
        if (!pending) return
        val undo = personalJson.decodeFromString<Undo>(path.readText())
        val success = committed(undo.token)
        if (undo.previous != null) {
            requireNotNull(personal).recoverRows(undo.previous, undo.added, success)
        }
        if (!success) {
            SettingsRepository(context).restore(undo.settings)
            undo.photos.filter { it.startsWith("restore_") && File(it).name == it }.forEach { File(photos, it).delete() }
        }
        finish()
    }
}
