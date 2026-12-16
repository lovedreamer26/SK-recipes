package com.sk.app.finance.sync

import com.sk.app.domain.FinancePeriod
import org.json.JSONObject
import java.util.UUID

internal fun stableId(seed: String): String = UUID.nameUUIDFromBytes(seed.toByteArray()).toString()
internal fun newId() = UUID.randomUUID().toString()
internal data class Change(val doc: String, val base: Long, val value: Fields)
internal data class Remote(val doc: String, val value: Fields, val millis: Long)

internal fun decide(change: Change, cloud: Fields?): String = when {
    cloud != null && cloud["token"] == change.value["token"] -> "ack"
    (cloud?.num("version") ?: 0L) == change.base -> "write"
    else -> "conflict"
}

internal fun JSONObject.fields(): Fields = keys().asSequence().associateWith {
    when (val v = get(it)) {
        is JSONObject -> v.fields()
        JSONObject.NULL -> null
        is Int -> v.toLong()
        else -> v
    }
}

@Suppress("UNCHECKED_CAST")
internal fun Fields.map(key: String) = this[key] as? Fields ?: emptyMap()

/** Called only inside a Room transaction. Numeric primary keys never leave the device. */
internal class Ledger(val db: Sql) {
    val session = db.one("SELECT * FROM sync_session")
    private val user get() = requireNotNull(session)
    private fun row(kind: String, id: Long): Fields? {
        require(kind in kinds)
        return db.one("SELECT * FROM finance_$kind WHERE id=?", id)
    }
    private fun meta(kind: String, id: Long) =
        db.one("SELECT * FROM sync_meta WHERE kind=? AND rid=?", kind, id)
    private fun lookup(doc: String) = db.one("SELECT * FROM sync_meta WHERE doc=?", doc)

    private fun identity(kind: String, id: Long, legacy: Boolean = false): String {
        meta(kind, id)?.let { return it.str("doc") }
        val record = row(kind, id).orEmpty()
        val doc = when {
            kind == "wallet" || kind == "settings" -> stableId(kind)
            kind == PAY && record["templateId"] != null -> {
                val template = identity("recurring_payments", record.num("templateId"), legacy)
                stableId("bill/$template/${FinancePeriod.toLocalDate(record.num("dueDate"))}")
            }
            kind == "budget_items" && record["linkedPaymentInstanceId"] != null ->
                stableId("item/${identity("budget_plans",record.num("planId"),legacy)}/${identity(PAY,record.num("linkedPaymentInstanceId"),legacy)}")
            else -> newId()
        }
        val known = !legacy && kind == TX
        db.runSql("""INSERT INTO sync_meta(kind,rid,doc,author,authorName,device) VALUES (?,?,?,?,?,?)""",
            kind, id, doc, if (known) user["uid"] else null, if (known) user["name"] else null,
            if (known) user["device"] else null)
        return doc
    }

    private fun expense(id: Long) = db.one("SELECT * FROM finance_transactions WHERE origin='payment' AND originId=?", "payment:$id")
    private fun expenseIdentity(payment: Long, transaction: Long, legacy: Boolean) {
        if (meta(TX,transaction) != null) return
        val doc = stableId("expense/${identity(PAY,payment)}")
        db.runSql("DELETE FROM sync_meta WHERE doc=?", doc)
        db.runSql("INSERT INTO sync_meta(kind,rid,doc,author,authorName,device) VALUES(?,?,?,?,?,?)",
            TX,transaction,doc,if (legacy) null else user["uid"],if (legacy) null else user["name"],if (legacy) null else user["device"])
    }

    fun seed() {
        db.execSQL("UPDATE sync_session SET importing=1")
        db.execSQL("INSERT OR IGNORE INTO finance_settings VALUES (1,'RUB',1,1,0,0)")
        db.execSQL("UPDATE sync_session SET importing=0")
        for (kind in kinds) {
            for (record in db.rows("SELECT * FROM finance_$kind")) {
                val id = record.num("id")
                if (kind == TX && record["origin"] == "payment") {
                    val payment = record.str("originId").removePrefix("payment:").toLongOrNull()
                    if (payment != null && row(PAY,payment) != null) {
                        expenseIdentity(payment,id,true)
                        continue
                    }
                }
                identity(kind,id,true)
                db.runSql("INSERT INTO sync_queue VALUES(?,?,?)", kind,id,newId())
            }
        }
    }

    private fun encode(record: Fields): Fields {
        val fields = if ("notificationsEnabled" in record)
            record - "notificationsEnabled" - "remindDaysBefore" else record
        return (fields - "id" - "originId").mapValues { (key,value) ->
            val ref = references[key]
            if (ref != null && value is Long) identity(ref,value) else value
        }
    }

    fun changes(limit: Int = 24): List<Change> {
        val order = kinds.mapIndexed { i,k -> "WHEN '$k' THEN $i" }.joinToString(" ")
        return db.rows("""SELECT q.* FROM sync_queue q LEFT JOIN sync_meta m ON m.kind=q.kind AND m.rid=q.rid
            WHERE m.conflict IS NULL ORDER BY CASE q.kind $order END, q.rid LIMIT ?""",limit).map { q ->
            val kind = q.str("kind")
            val id = q.num("rid")
            val doc = identity(kind,id)
            val record = row(kind,id)
            val tx = if (kind == PAY && record != null) expense(id) else null
            if (tx != null) expenseIdentity(id,tx.num("id"),false)
            val m = meta(kind,id)!!
            val author = if (tx != null) meta(TX,tx.num("id"))!! else if (kind == PAY) emptyMap() else m
            val base = m.num("version")
            val data = mapOf("kind" to kind,"body" to encode(record.orEmpty()),
                "expense" to encode(tx.orEmpty()), "expenseId" to if (tx != null) author["doc"] else null,
                "deleted" to (record == null), "version" to base + 1,
                "token" to q["token"], "author" to author["author"], "authorName" to author["authorName"],
                "device" to author["device"], "editor" to user["uid"], "edited" to System.currentTimeMillis())
            Change(doc,base,data)
        }
    }

    fun sending(change: Change) {
        db.runSql("UPDATE sync_meta SET flight=? WHERE doc=?", change.value["token"],change.doc)
    }

    // Allocate ids up front so an entire snapshot can be applied in foreign-key order.
    private fun allocate(kind: String, doc: String): Long {
        require(kind in kinds && UUID.fromString(doc).toString() == doc)
        lookup(doc)?.let { require(it["kind"] == kind); return it.num("rid") }
        val id = if (kind == "wallet" || kind == "settings") 1L else db.one("""SELECT MAX(
            COALESCE((SELECT MAX(rid) FROM sync_meta WHERE kind=?),0),
            COALESCE((SELECT seq FROM sqlite_sequence WHERE name=?),0),
            COALESCE((SELECT MAX(id) FROM finance_$kind),0)) + 1 AS next""",kind,"finance_$kind")!!.num("next")
        db.runSql("INSERT INTO sync_meta(kind,rid,doc) VALUES(?,?,?)",kind,id,doc)
        return id
    }

    private fun decode(kind: String, id: Long, body: Fields, payment: Long? = null): Fields {
        val fields = body.mapValues { (key,v) ->
            val ref = references[key]
            if (ref == null || v == null) v else {
                val mapped = lookup(v as String)
                val target = mapped?.num("rid")
                if (target != null && mapped["kind"] == ref && row(ref,target) != null) target else null
            }
        }.toMutableMap()
        if (kind == "settings") {
            val previous = row(kind,id)
            fields["notificationsEnabled"] = previous?.get("notificationsEnabled") ?: 1L
            fields["remindDaysBefore"] = previous?.get("remindDaysBefore") ?: 1L
        }
        fields["id"] = id
        if (kind == TX) fields["originId"] = if (payment == null) row(TX,id)?.get("originId") else "payment:$payment"
        return fields
    }

    private fun stamp(doc: String, value: Fields, millis: Long) {
        db.runSql("""UPDATE sync_meta SET version=?,author=?,authorName=?,device=?,editor=?,edited=?,
            confirmed=?,flight=NULL,conflict=NULL WHERE doc=?""",value["version"],value["author"],value["authorName"],
            value["device"],value["editor"],value["edited"],millis,doc)
    }

    fun receive(batch: List<Remote>) {
        // Resolve locally generated bills before allocating ids for the competing snapshot.
        for (q in db.rows("SELECT * FROM sync_queue WHERE kind IN ('payment_instances','budget_items','wallet','settings')")) {
            identity(q.str("kind"),q.num("rid"))
            if (q["kind"] == PAY) {
                val id = q.num("rid")
                expense(id)?.let { expenseIdentity(id,it.num("id"),false) }
            }
        }
        db.execSQL("UPDATE sync_session SET importing=1")
        for (remote in batch) allocate(remote.value.str("kind"),remote.doc)
        for ((doc,v,time) in batch.sortedBy { kinds.indexOf(it.value.str("kind")) }) {
            val m = lookup(doc)!!
            if (m.num("version") >= v.num("version")) continue
            val kind = m.str("kind")
            val id = m.num("rid")
            val dirty = db.one("SELECT * FROM sync_queue WHERE kind=? AND rid=?",kind,id)
            if (dirty != null) {
                if (v["token"] == dirty["token"] || v["token"] == m["flight"]) {
                    db.runSql("DELETE FROM sync_queue WHERE token=?",v["token"])
                    stamp(doc,v,time)
                    if (v["expenseId"] != null) stamp(v.str("expenseId"),v,time)
                    else if (kind == PAY && expense(id) == null)
                        db.runSql("DELETE FROM sync_meta WHERE doc=?",stableId("expense/$doc"))
                    continue
                }
                val here = row(kind,id)
                val equivalent = kind == PAY && here != null &&
                    (m.num("version") == 0L || (here["status"] == "paid" && expense(id)?.let {
                        encode(it) - setOf("createdAt","updatedAt","date") == v.map("expense") - setOf("createdAt","updatedAt","date")
                    } == true)) &&
                    encode(here) - setOf("updatedAt","createdAt","paidAt") == v.map("body") - setOf("updatedAt","createdAt","paidAt")
                if (!equivalent) {
                    db.runSql("UPDATE sync_meta SET conflict=?,confirmed=? WHERE doc=?", JSONObject(v).toString(),time,doc)
                    continue
                }
                db.runSql("DELETE FROM sync_queue WHERE kind=? AND rid=?",kind,id)
            }
            if (kind == PAY) {
                val old = expense(id)
                if (old != null && v["expenseId"] == null) {
                    db.runSql("DELETE FROM finance_transactions WHERE id=?",old["id"])
                    db.runSql("DELETE FROM sync_meta WHERE kind=? AND rid=?",TX,old["id"])
                }
                if (v["expenseId"] != null) {
                    val key = stableId("expense/$doc")
                    require(v["expenseId"] == key)
                    val txId = allocate(TX,key)
                    db.putRow(TX,decode(TX,txId,v.map("expense"),id))
                    stamp(key,v,time)
                }
            }
            if (v["deleted"] == true) {
                db.runSql("DELETE FROM finance_$kind WHERE id=?",id)
            } else {
                db.putRow(kind,decode(kind,id,v.map("body")))
            }
            stamp(doc,v,time)
        }
        db.execSQL("UPDATE sync_session SET importing=0")
    }

    fun resolve(doc: String, local: Boolean) {
        val m = requireNotNull(lookup(doc))
        val remote = JSONObject(m.str("conflict")).fields()
        if (local) {
            db.runSql("UPDATE sync_meta SET version=?,conflict=NULL,flight=NULL WHERE doc=?",remote["version"],doc)
            db.runSql("UPDATE sync_queue SET token=? WHERE kind=? AND rid=?",newId(),m["kind"],m["rid"])
        } else {
            db.runSql("DELETE FROM sync_queue WHERE kind=? AND rid=?",m["kind"],m["rid"])
            receive(listOf(Remote(doc,remote,m.num("confirmed"))))
        }
    }
}
