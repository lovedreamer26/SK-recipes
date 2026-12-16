package com.sk.app.finance.sync

import androidx.room.Entity
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "sync_queue", primaryKeys = ["kind", "rid"])
data class SyncQueueItem(val kind: String, val rid: Long, val token: String)

internal const val TX = "transactions"
internal const val PAY = "payment_instances"
internal val kinds = listOf("settings", "wallet", "expense_categories", "income_sources", "wallet_sources",
    "recurring_payments", PAY, TX, "budget_plans", "budget_items")
internal val references = mapOf("categoryId" to "expense_categories", "incomeSourceId" to "income_sources",
    "walletSourceId" to "wallet_sources", "templateId" to "recurring_payments",
    "planId" to "budget_plans", "linkedPaymentInstanceId" to PAY)
internal typealias Sql = SupportSQLiteDatabase
internal typealias Fields = Map<String, Any?>

internal fun Sql.rows(query: String, vararg args: Any?): List<Fields> =
    query(query, args).use { c ->
        val names = c.columnNames
        buildList {
            while (c.moveToNext()) add(names.mapIndexed { i, key ->
                key to when (c.getType(i)) {
                    android.database.Cursor.FIELD_TYPE_NULL -> null
                    android.database.Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                    else -> c.getString(i)
                }
            }.toMap())
        }
    }

internal fun Sql.runSql(statement: String, vararg args: Any?) = execSQL(statement, args)
internal fun Sql.one(query: String, vararg args: Any?) = rows(query, *args).firstOrNull()
internal fun Fields.str(key: String) = this[key] as? String ?: ""
internal fun Fields.num(key: String) = (this[key] as? Number)?.toLong() ?: 0L

// SQL identifiers only come from the local schema, never from a network field.
internal fun Sql.putRow(kind: String, fields: Fields) {
    require(kind in kinds || kind == "settings")
    val keys = rows("PRAGMA table_info(finance_$kind)").map { it.str("name") }
    require(keys.toSet() == fields.keys)
    val values = keys.map { fields[it] }
    if (one("SELECT id FROM finance_$kind WHERE id=?", fields["id"]) == null) {
        runSql("INSERT INTO finance_$kind (${keys.joinToString()}) VALUES (${keys.joinToString { "?" }})", *values.toTypedArray())
    } else {
        runSql("UPDATE finance_$kind SET ${keys.joinToString { "$it=?" }} WHERE id=?", *values.toTypedArray(), fields["id"])
    }
}

object SyncSchema : RoomDatabase.Callback() {
    // Moved or deleted recurring instances must not be generated a second time.
    fun generated(db: Sql, templateId: Long, date: java.time.LocalDate): Boolean {
        if (db.one("SELECT 1 FROM sqlite_master WHERE name='sync_session'") == null) return false
        val template = db.one("""SELECT doc FROM sync_meta WHERE kind='recurring_payments'
            AND rid=? AND EXISTS (SELECT 1 FROM sync_session)""",templateId) ?: return false
        return db.one("SELECT 1 FROM sync_meta WHERE doc=?",stableId("bill/${template.str("doc")}/$date")) != null
    }

    override fun onCreate(db: Sql) = install(db)
    fun migrate(db: Sql) {
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_backups (id INTEGER PRIMARY KEY, label TEXT, payload TEXT)")
        backup(db, "Перед обновлением SK")
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_queue (kind TEXT NOT NULL, rid INTEGER NOT NULL, token TEXT NOT NULL, PRIMARY KEY(kind,rid))")
        install(db)
    }

    private fun install(db: Sql) {
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_backups (id INTEGER PRIMARY KEY, label TEXT, payload TEXT)")
        db.execSQL("""CREATE TABLE sync_session (id INTEGER PRIMARY KEY, space TEXT, uid TEXT, name TEXT,
            device TEXT, title TEXT, importing INTEGER DEFAULT 0, initial INTEGER, seconds INTEGER DEFAULT 0,
            nanos INTEGER DEFAULT 0, lastSync INTEGER DEFAULT 0)""")
        db.execSQL("""CREATE TABLE sync_meta (kind TEXT, rid INTEGER, doc TEXT UNIQUE, version INTEGER DEFAULT 0,
            author TEXT, authorName TEXT, device TEXT, editor TEXT, edited INTEGER, confirmed INTEGER,
            flight TEXT, conflict TEXT, PRIMARY KEY(kind,rid))""")
        // The same triggers cover all DAO writers, including shopping, receipts and background jobs.
        for (kind in kinds) for (event in listOf("INSERT", "UPDATE", "DELETE")) {
            val row = if (event == "DELETE") "OLD" else "NEW"
            val linked = "$row.origin='payment' AND $row.originId LIKE 'payment:%' AND EXISTS (SELECT 1 FROM finance_payment_instances WHERE id=CAST(substr($row.originId,9) AS INTEGER))"
            val k = if (kind == TX) "CASE WHEN $linked THEN '$PAY' ELSE '$TX' END" else "'$kind'"
            val id = if (kind == TX) "CASE WHEN $linked THEN CAST(substr($row.originId,9) AS INTEGER) ELSE $row.id END" else "$row.id"
            db.execSQL("""CREATE TRIGGER sk_${kind}_$event AFTER $event ON finance_$kind
                WHEN EXISTS (SELECT 1 FROM sync_session WHERE importing=0)
                BEGIN
                DELETE FROM sync_queue WHERE kind=$k AND rid=$id;
                INSERT INTO sync_queue(kind,rid,token) VALUES ($k,$id,lower(hex(randomblob(16))));
                END""")
        }
    }

    internal fun backup(db: Sql, label: String) {
        val root = JSONObject()
        for (kind in kinds) {
            val array = JSONArray()
            for (row in db.rows("SELECT * FROM finance_$kind")) {
                val json = JSONObject()
                row.forEach { (k,v) -> json.put(k, v ?: JSONObject.NULL) }
                array.put(json)
            }
            root.put(kind, array)
        }
        if (db.one("SELECT 1 FROM sqlite_master WHERE name='sync_meta'") != null) {
            val authors = JSONArray()
            for (m in db.rows("SELECT rid,doc,author,authorName,device FROM sync_meta WHERE kind='transactions' AND author IS NOT NULL")) {
                authors.put(JSONObject(m))
            }
            root.put("authors", authors)
        }
        db.runSql("INSERT INTO sync_backups VALUES(?,?,?)", System.currentTimeMillis(), label, root.toString())
    }

    internal fun clearFinance(db: Sql) {
        for (kind in kinds.reversed().filterNot { it == "settings" }) db.execSQL("DELETE FROM finance_$kind")
        db.execSQL("DELETE FROM sync_meta")
        db.execSQL("DELETE FROM sync_queue")
    }

    internal fun restore(db: Sql, id: Long) {
        require(db.one("SELECT * FROM sync_session") == null)
        val root = JSONObject(requireNotNull(db.one("SELECT * FROM sync_backups WHERE id=?", id)).str("payload"))
        backup(db, "До восстановления")
        clearFinance(db)
        db.execSQL("DELETE FROM finance_settings")
        root.optJSONArray("authors")?.let { authors ->
            repeat(authors.length()) { i ->
                val m = authors.getJSONObject(i)
                db.runSql("INSERT INTO sync_meta(kind,rid,doc,author,authorName,device) VALUES(?,?,?,?,?,?)",
                    TX, m.getLong("rid"), m.getString("doc"), m.getString("author"), m.getString("authorName"), m.getString("device"))
            }
        }
        for (kind in kinds) {
            val rows = root.getJSONArray(kind)
            repeat(rows.length()) { i ->
                val row = rows.getJSONObject(i)
                db.putRow(kind, row.keys().asSequence().associateWith { if (row.isNull(it)) null else row.get(it) })
            }
        }
    }
}
