package com.sk.app.finance.sync

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.lifecycle.*
import androidx.room.InvalidationTracker
import androidx.room.withTransaction
import androidx.work.*
import com.google.firebase.firestore.*
import com.sk.app.SkApplication
import com.sk.app.data.db.SkDatabase
import com.sk.app.domain.FinanceMoney
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class Conflict(val doc: String, val local: String, val remote: String)
data class SyncState(
    val configured: Boolean = false, val uid: String = "", val space: String = "",
    val status: String = "Отключено", val info: Map<String,Any?> = emptyMap(),
    val available: List<Map<String,Any?>> = emptyList(), val pending: Int = 0, val last: Long = 0,
    val code: String = "", val applicant: String = "", val applicantUid: String = "", val request: String = "",
    val conflicts: List<Conflict> = emptyList(), val error: String = "", val busy: Boolean = false,
    val copies: List<Pair<Long,String>> = emptyList(), val authors: Map<Long,String> = emptyMap(),
    val pendingBills: Set<Long> = emptySet()
) {
    val owner get() = uid.isNotEmpty() && uid == info["owner"]
    val active get() = space.isNotEmpty()
}

private fun Fields.summary(): String {
    if (isEmpty()) return "Удалено"
    val amount = listOf("amountMinor","plannedMinor","initialBalanceMinor","initialAmountMinor").find { this[it] is Number }
    return listOf(str("name"),str("comment"),str("currency"),str("type").let { when(it) {
        "income" -> "Доход"; "expense" -> "Расход"; "adjustment" -> "Корректировка"; else -> ""
    } }, amount?.let { FinanceMoney.format(num(it),str("currency").ifEmpty { "RUB" }) }.orEmpty(),
        when (str("status")) { "paid" -> "Оплачено"; "pending" -> "Ожидает оплаты"; "skipped" -> "Пропущено"; else -> "" },
        str("description"), listOf("date","dueDate","startDate","endDate").mapNotNull { key ->
            (this[key] as? Long)?.let { java.text.DateFormat.getDateInstance().format(java.util.Date(it)) }
        }.joinToString(" – "), when (str("period")) {
            "weekly" -> "Еженедельно"; "monthly" -> "Ежемесячно"; "yearly" -> "Ежегодно"; else -> ""
        }).filter(String::isNotEmpty).joinToString(" · ")
}

class SyncEngine internal constructor(
    private val app: Context,
    private val db: SkDatabase,
    private val testCloud: FinanceCloud? = null
) : DefaultLifecycleObserver {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val prefs = app.getSharedPreferences(if (testCloud == null) "sk_finance_sync" else "sync-test-${testCloud.uid}",Context.MODE_PRIVATE)
    private val cloud by lazy { testCloud ?: FinanceCloud.connect(app) }
    private val work by lazy { WorkManager.getInstance(app) }
    private val net = app.getSystemService(ConnectivityManager::class.java)
    private val mutable = MutableStateFlow(SyncState())
    val state = mutable.asStateFlow()
    private val current get() = state.value
    private val listeners = mutableListOf<ListenerRegistration>()
    @Volatile private var listening = ""
    @Volatile private var foreground = false
    private val wake = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)

    private suspend fun <T> local(block: Ledger.() -> T) = db.withTransaction {
        Ledger(db.openHelper.writableDatabase).block()
    }

    private val observer = object : InvalidationTracker.Observer("sync_queue") {
        override fun onInvalidated(tables: Set<String>) { wake.trySend(Unit) }
    }
    fun start() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        scope.launch {
            if (local { session } != null) schedule(false)
            cloud?.auth?.addAuthStateListener { wake.trySend(Unit) }
            net.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { wake.trySend(Unit) }
                override fun onLost(network: Network) { wake.trySend(Unit) }
            })
            monitor()
        }
    }

    internal suspend fun monitor() {
        db.invalidationTracker.addObserver(observer)
        try {
            wake.trySend(Unit)
            for (event in wake) {
                delay(180)
                while (wake.tryReceive().isSuccess) { /* coalesce a burst of DAO events */ }
                exchange()
            }
        } finally {
            db.invalidationTracker.removeObserver(observer)
            unsubscribe()
        }
    }

    override fun onStart(owner: LifecycleOwner) { foreground = true; wake.trySend(Unit) }
    override fun onStop(owner: LifecycleOwner) {
        foreground = false
        scope.launch { lock.withLock { if (!foreground) unsubscribe() } }
    }

    private fun unsubscribe() {
        listeners.forEach { it.remove() }
        listeners.clear()
        listening = ""
    }

    private fun schedule(retry: Boolean) {
        if (testCloud != null) return
        val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        if (retry) {
            work.enqueueUniqueWork("finance-retry",ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<FinanceSyncWorker>().setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build())
        } else {
            work.enqueueUniquePeriodicWork("finance-periodic",ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<FinanceSyncWorker>(30,TimeUnit.MINUTES).setConstraints(constraints).build())
        }
    }

    private suspend fun refresh() = local {
        val conflicts = db.rows("SELECT * FROM sync_meta WHERE conflict IS NOT NULL").map { row ->
            val kind = row.str("kind")
            require(kind in kinds)
            val here = db.one("SELECT * FROM finance_$kind WHERE id=?",row["rid"]).orEmpty()
            Conflict(row.str("doc"),here.summary(),JSONObject(row.str("conflict")).fields().map("body").summary())
        }
        val count = db.one("SELECT count(*) AS n FROM sync_queue")!!.num("n").toInt()
        val bills = db.rows("SELECT rid FROM sync_queue WHERE kind=?",PAY).map { it.num("rid") }.toSet()
        val authors = db.rows("SELECT rid,authorName FROM sync_meta WHERE kind=? AND authorName IS NOT NULL",TX)
            .associate { it.num("rid") to it.str("authorName") }
        val copies = db.rows("SELECT id,label FROM sync_backups ORDER BY id DESC").map { it.num("id") to it.str("label") }
        mutable.update { it.copy(configured=cloud!=null,uid=cloud?.auth?.currentUser?.uid.orEmpty(),
            space=session?.str("space").orEmpty(),last=session?.num("lastSync") ?: 0L,
            pending=count,pendingBills=bills,conflicts=conflicts,authors=authors,copies=copies) }
    }

    private fun subscribe(c: FinanceCloud, session: Fields?, info: Fields) {
        val id = session?.str("space").orEmpty()
        val invite = if (id.isEmpty()) prefs.getString("request","").orEmpty()
            else if (info["owner"] == c.uid) info.str("invite") else ""
        val key = "${c.uid}/$id/$invite"
        if (!foreground || key == listening) return
        unsubscribe()
        listening = key
        fun failed() {
            if (listening == key) {
                listening = ""
                mutable.update { it.copy(status="Ошибка синхронизации") }
                if (current.active) schedule(true)
            }
        }
        if (session != null) {
            listeners += c.spaces.document(id).addSnapshotListener { snap, err ->
                if (err != null) failed()
                else if (snap != null && !snap.metadata.isFromCache && snap.data != current.info) wake.trySend(Unit)
            }
            listeners += c.delta(id,session).addSnapshotListener { snap,err ->
                if (err != null) failed()
                else if (snap != null && !snap.metadata.isFromCache && snap.documentChanges.isNotEmpty()) wake.trySend(Unit)
            }
        }
        if (invite.isNotEmpty()) listeners += c.invitations.document(invite).addSnapshotListener { snap,err ->
            if (listening != key) return@addSnapshotListener
            if (err != null) failed()
            else if (snap != null && !snap.metadata.isFromCache) {
                if (id.isNotEmpty()) mutable.update { it.copy(applicant=snap.getString("name").orEmpty(),applicantUid=snap.getString("applicant").orEmpty()) }
                else {
                    val status = snap.getString("state")
                    mutable.update { it.copy(request=when(status) {
                        "approved" -> "Подтверждено. Выберите пространство ниже."
                        "cancelled" -> "Приглашение отменено"
                        else -> "Ожидаем подтверждения владельца"
                    }) }
                    if (status == "approved") loadSpaces()
                }
            }
        }
    }

    private suspend fun pull(c: FinanceCloud,id: String) {
        val s = local { session!! }
        val docs = c.delta(id,s).get(Source.SERVER).await().documents
        val latest = docs.mapNotNull { it.getTimestamp("server") }.maxOrNull()
        local {
            receive(docs.map { it.remote() })
            if (latest != null) db.runSql("UPDATE sync_session SET seconds=?,nanos=?",latest.seconds,latest.nanoseconds)
        }
    }

    internal suspend fun exchange(): Boolean = lock.withLock {
        try {
            refresh()
            val c = cloud
            val s = local { session }
            if (c == null || c.auth.currentUser == null || s?.get("uid")?.let { it != c.uid } == true) {
                unsubscribe()
                mutable.update { it.copy(status=if (s == null) "Отключено" else "Войдите в исходный аккаунт") }
                return@withLock true
            }
            if (s == null) {
                mutable.update { it.copy(status="Отключено") }
                subscribe(c,null,emptyMap())
                return@withLock true
            }
            if (net.activeNetwork == null) {
                mutable.update { it.copy(status="Автономный режим") }
                schedule(true)
                return@withLock false
            }
            mutable.update { it.copy(status=if (it.pending > 0) "Ожидают отправки" else "Синхронизация") }
            val id = s.str("space")
            val ref = c.spaces.document(id)
            if (s.num("initial") == 2L) {
                val existing = c.existing()
                if (existing.none { it["id"] == id }) {
                    check(existing.isEmpty())
                    c.create(id,s.str("title"),s.str("name"))
                }
                local { db.execSQL("UPDATE sync_session SET initial=1") }
            }
            var info = requireNotNull(ref.get(Source.SERVER).await().data)
            pull(c,id)
            for (page in 1..40) {
                val batch = local { changes().also { it.forEach(::sending) } }
                if (batch.isEmpty()) break
                val seen = c.push(id,batch)
                if (seen.isNotEmpty()) local { receive(seen) }
                pull(c,id)
            }
            refresh()
            if (current.pending == 0) {
                if (s.num("initial") != 0L) {
                    val confirmed = c.records(id).get(Source.SERVER).await().documents.associateBy { it.id }
                    val paid = confirmed.values.mapNotNull { it.getString("expenseId") }.toSet()
                    local {
                        for (m in db.rows("SELECT doc,version FROM sync_meta WHERE version>0")) {
                            check((confirmed[m.str("doc")]?.getLong("version") ?: 0) >= m.num("version") ||
                                m.str("doc") in paid)
                        }
                        check(db.one("SELECT 1 FROM sync_queue") == null)
                    }
                    c.store.runTransaction { it.update(ref,"ready",true) }.await()
                    info = info + ("ready" to true)
                }
                local { db.runSql("UPDATE sync_session SET initial=0,lastSync=?",System.currentTimeMillis()) }
            }
            refresh()
            mutable.update { it.copy(info=info,status=when {
                it.conflicts.isNotEmpty() -> "Требуется внимание"
                it.pending > 0 -> "Ожидают отправки"
                else -> "Синхронизировано"
            }) }
            subscribe(c,s,info)
            if (current.pending > current.conflicts.size) schedule(true)
            true
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            val denied = (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            if (denied) {
                unsubscribe()
                mutable.update { it.copy(info=emptyMap(),code="",applicant="") }
            }
            mutable.update { it.copy(status=when {
                denied -> "Нет доступа к пространству"
                net.activeNetwork == null -> "Автономный режим"
                (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> "Лимит Firebase. Очередь сохранена"
                else -> "Ошибка синхронизации"
            }) }
            if (current.active && !denied) schedule(true)
            denied
        }
    }

    private fun action(block: suspend () -> Unit): Job =
        scope.launch {
            lock.withLock {
                mutable.update { it.copy(error="",busy=true) }
                try { block(); refresh() }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    mutable.update { it.copy(error="Действие не завершено. Проверьте сеть, аккаунт и права доступа.") }
                } finally { mutable.update { it.copy(busy=false) } }
            }
            wake.trySend(Unit)
        }
    fun sync() { wake.trySend(Unit) }
    fun login(activity: Activity) = action {
        val c = requireNotNull(cloud)
        withContext(Dispatchers.Main) { c.login(activity) }
        val list = c.existing()
        mutable.update { it.copy(available=list) }
    }
    fun loadSpaces() = action { val list = cloud!!.existing(); mutable.update { it.copy(available=list) } }
    fun create(title: String,name: String) = action {
        val c = cloud!!
        check(!current.active && c.existing().isEmpty() && title.isNotBlank() && name.isNotBlank())
        val id = newId()
        local {
            check(session == null)
            SyncSchema.backup(db,"Перед созданием пространства")
            db.execSQL("DELETE FROM sync_meta")
            db.runSql("INSERT INTO sync_session(id,space,uid,name,device,title,initial) VALUES(1,?,?,?,?,?,2)",id,c.uid,name,newId(),title)
            Ledger(db).seed()
        }
        schedule(false)
    }
    fun join(code: String,name: String) = action {
        check(!current.active)
        val key = cloud!!.request(code,name)
        prefs.edit().putString("request",key).commit()
        mutable.update { it.copy(request="Ожидаем подтверждения владельца") }
    }
    fun download(id: String) = action {
        check(!current.active)
        val c = cloud!!
        val info = c.spaces.document(id).get(Source.SERVER).await().data!!
        check(info["ready"] == true)
        val name = info.str(if (info["owner"] == c.uid) "ownerName" else "memberName")
        val docs = c.records(id).get(Source.SERVER).await().documents
        local {
            check(session == null)
            SyncSchema.backup(db,"До подключения")
            SyncSchema.clearFinance(db)
            db.runSql("INSERT INTO sync_session(id,space,uid,name,device,initial) VALUES(1,?,?,?,?,0)",id,c.uid,name,newId())
            Ledger(db).receive(docs.map { it.remote() })
            docs.mapNotNull { it.getTimestamp("server") }.maxOrNull()?.let {
                db.runSql("UPDATE sync_session SET seconds=?,nanos=?",it.seconds,it.nanoseconds)
            }
        }
        prefs.edit().remove("request").apply()
        schedule(false)
    }
    fun invite() = action {
        val code = cloud!!.invite(current.space)
        mutable.update { it.copy(code=code) }
    }
    fun approve(yes: Boolean) = action {
        cloud!!.closeInvite(current.space,current.info.str("invite"),yes)
        mutable.update { it.copy(applicant="",code="") }
    }
    fun rename(title: String) = action {
        val ref = cloud!!.spaces.document(current.space)
        cloud!!.store.runTransaction { it.update(ref,"title",title) }.await()
    }
    fun exclude() = action {
        val ref = cloud!!.spaces.document(current.space)
        cloud!!.store.runTransaction { it.update(ref,mapOf("member" to null,"memberName" to null)) }.await()
    }
    fun resolve(doc: String,localChoice: Boolean) = action { local { resolve(doc,localChoice) } }
    fun backup() = action { local { SyncSchema.backup(db,"Вручную") } }
    fun restore(id: Long) = action { local { SyncSchema.restore(db,id) } }
    fun disconnect(logout: Boolean) = action {
        unsubscribe()
        local {
            if (session != null) SyncSchema.backup(db,"До отключения")
            db.execSQL("DELETE FROM sync_session")
            db.execSQL("DELETE FROM sync_queue")
            db.execSQL("UPDATE sync_meta SET conflict=NULL,flight=NULL")
        }
        if (testCloud == null) {
            work.cancelUniqueWork("finance-retry")
            work.cancelUniqueWork("finance-periodic")
        }
        prefs.edit().clear().apply()
        mutable.value = SyncState()
        if (logout) cloud?.logout(app)
    }
}

class FinanceSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context,params) {
    override suspend fun doWork() =
        if ((applicationContext as SkApplication).container.sync.exchange()) Result.success() else Result.retry()
}
