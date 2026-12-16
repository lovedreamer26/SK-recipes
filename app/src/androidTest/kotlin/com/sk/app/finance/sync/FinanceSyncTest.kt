package com.sk.app.finance.sync

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.room.withTransaction
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.*
import com.sk.app.data.repo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDate

class FinanceSyncTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private inline fun SkDatabase.useRoom(block: (SkDatabase) -> Unit) {
        try { block(this) } finally { close() }
    }
    private fun open(name: String) = Room.databaseBuilder(context,SkDatabase::class.java,name)
        .addCallback(SyncSchema).addMigrations(SkDatabase.MIGRATION_14_15).build()
    private suspend fun <T> SkDatabase.local(block: Ledger.() -> T) = withTransaction {
        Ledger(openHelper.writableDatabase).block()
    }
    private suspend fun SkDatabase.attach(id: String, uid: String, name: String) = local {
        db.runSql("INSERT INTO sync_session(id,space,uid,name,device,initial) VALUES(1,?,?,?,?,0)",id,uid,name,newId())
    }
    private val today = LocalDate.now()

    @Test fun migrateAndRecover() = runBlocking {
        val file = "test-sync-15.db"
        context.deleteDatabase(file)
        val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(),SkDatabase::class.java,
            emptyList(), FrameworkSQLiteOpenHelperFactory())
        helper.createDatabase(file,14).use {
            it.execSQL("INSERT INTO finance_wallet VALUES(1,5000000,0,100,100)")
        }
        open(file).useRoom { room ->
            assertEquals(5000000L,FinanceRepository(room).balanceMinor())
            room.local {
                assertEquals(1,db.rows("SELECT id FROM sync_backups").size)
                assertTrue(changes().isEmpty())
            }
            room.attach(newId(),"a","A")
            FinanceRepository(room).addExpense(50000,today)
            val rolledBack = runCatching { room.withTransaction {
                FinanceRepository(room).addIncome(123,today)
                error("rollback")
            } }
            assertTrue(rolledBack.isFailure)
        }
        open(file).useRoom { room ->
            assertEquals(4950000L,FinanceRepository(room).balanceMinor())
            room.local {
                assertEquals(1,changes().size)
                val id = db.one("SELECT id FROM sync_backups")!!.num("id")
                assertTrue(runCatching { SyncSchema.restore(db,id) }.isFailure)
                db.execSQL("DELETE FROM sync_session")
                SyncSchema.restore(db,id)
            }
            assertEquals(5000000L,FinanceRepository(room).balanceMinor())
        }
        context.deleteDatabase(file)
        Unit
    }

    private suspend fun cloud(user: String): FinanceCloud {
        val app = FirebaseApp.initializeApp(context,FirebaseOptions.Builder().setApplicationId("1:12345:android:abc123")
            .setApiKey("fake-emulator-only").setProjectId("demo-sk-sync").build(),newId())
        val auth = FirebaseAuth.getInstance(app)
        val host = if (context.packageName == "com.sk.app.synccheck") "127.0.0.1" else "10.0.2.2"
        auth.useEmulator(host,9195)
        val token = """{"sub":"$user","email":"$user@example.com","email_verified":true}"""
        auth.signInWithCredential(GoogleAuthProvider.getCredential(token,null)).await()
        val store = FirebaseFirestore.getInstance(app)
        store.useEmulator(host,8185)
        return FinanceCloud(auth,store)
    }

    @Test fun exchangeAndReconnect() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("firebaseEmulators") == "true")
        withTimeout(90000) {
            val a = cloud(newId())
            val b = cloud(newId())
            val fileA = "test-${newId()}.db"
            val fileB = "test-${newId()}.db"
            val first = open(fileA)
            val second = open(fileB)
            val left = SyncEngine(context, first, a)
            val right = SyncEngine(context, second, b)
            val fa = FinanceRepository(first)
            val fb = FinanceRepository(second)
            fa.seedCategoriesIfEmpty()
            fa.setInitialBalance(5000000,today)
            fa.setCurrency("EUR")
            fa.addExpense(50000,today)
            fa.addIncomeSource("Work")
            first.financeDao().insertWalletSource(FinanceWalletSourceEntity(name="Card"))
            val rule = first.financePaymentDao().insertTemplate(FinanceRecurringPaymentEntity(
                name="Electricity",amountMinor=75000,startDate=com.sk.app.domain.FinancePeriod.startOfDay(today),
                dayOfMonth=today.dayOfMonth))
            fb.addIncome(100,today)
            left.exchange()
            right.exchange()
            left.create("Shared","Owner").join()
            assertTrue(left.state.value.active)
            assertTrue(left.exchange())
            val id = left.state.value.space
            assertEquals("Синхронизировано",left.state.value.status)
            assertEquals(true,left.state.value.info["ready"])
            assertTrue(left.state.value.authors.isEmpty())
            val invitation = a.invite(id)
            a.closeInvite(id,b.request(invitation,"Partner"),true)
            assertEquals(id,b.existing().single()["id"])
            right.download(id).join()
            assertTrue(right.state.value.active)
            assertTrue(right.exchange())
            assertEquals(4950000L,fb.balanceMinor())
            assertEquals("EUR",fb.currentCurrency())
            assertEquals(1,right.state.value.copies.size)
            val copy = right.state.value.copies.single().first
            val pa = FinancePaymentRepository(first)
            val pb = FinancePaymentRepository(second)
            assertEquals(1,pa.ensureInstances(today,today))
            assertEquals(1,pb.ensureInstances(today,today))
            assertTrue(left.exchange())
            assertTrue(right.exchange())
            assertEquals(1,second.financePaymentDao().observeInstancesOnce().size)
            assertTrue(right.state.value.conflicts.isEmpty())
            val bill = first.financePaymentDao().observeInstancesOnce().single()
            pa.markPaid(bill.id)
            assertTrue(left.exchange())
            assertTrue(right.exchange())
            assertEquals(4875000L,fb.balanceMinor())
            pa.deleteTemplate(rule)
            assertTrue(left.exchange())
            assertTrue(right.exchange())
            assertEquals(4875000L,fb.balanceMinor())
            fb.addIncome(20000,today)
            assertTrue(right.exchange())
            assertTrue(left.exchange())
            assertTrue("Partner" in left.state.value.authors.values)
            assertEquals(4895000L,fa.balanceMinor())
            // No manual exchange after this point until both observers stop.
            left.onStart(androidx.lifecycle.ProcessLifecycleOwner.get())
            right.onStart(androidx.lifecycle.ProcessLifecycleOwner.get())
            val m1 = launch(Dispatchers.IO) { left.monitor() }
            val m2 = launch(Dispatchers.IO) { right.monitor() }
            try {
                delay(900)
                val elapsed = kotlin.system.measureTimeMillis {
                    fa.addIncome(1000,today)
                    withTimeout(12000) {
                        while (fb.balanceMinor() != 4896000L) delay(50)
                    }
                }
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                    .sendStatus(0,android.os.Bundle().apply { putString("stream","Automatic delivery: $elapsed ms\n") })
            } finally {
                m1.cancelAndJoin()
                m2.cancelAndJoin()
            }
            right.disconnect(false).join()
            fb.addIncome(20000,today)
            right.download(id).join()
            assertTrue(right.exchange())
            assertEquals(4896000L,fb.balanceMinor())
            right.disconnect(false).join()
            right.restore(copy).join()
            assertEquals(100L,fb.balanceMinor())
            assertEquals(4896000L,fa.balanceMinor())
            first.close()
            second.close()
            context.deleteDatabase(fileA)
            context.deleteDatabase(fileB)
            Unit
        }
    }

    @Test fun twoClients() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("firebaseEmulators") == "true")
        withTimeout(120000) {
            val a = cloud(newId())
            val b = cloud(newId())
            val space = newId()
            a.create(space,"Home","A")
            val fileA = "test-a-$space.db"
            val fileB = "test-b-$space.db"
            val first = open(fileA)
            val second = open(fileB)
            suspend fun pull(room: SkDatabase,c: FinanceCloud) {
                val docs = c.records(space).get(Source.SERVER).await().documents
                room.local { receive(docs.map { it.remote() }) }
            }
            suspend fun push(room: SkDatabase,c: FinanceCloud) {
                val batch = room.local { changes().also { it.forEach(::sending) } }
                if (batch.isNotEmpty()) c.push(space,batch)
                pull(room,c)
            }
            suspend fun concurrent() = coroutineScope {
                val left = async { push(first,a) }
                val right = async { push(second,b) }
                left.await()
                right.await()
                pull(first,a)
                pull(second,b)
            }
            val fa = FinanceRepository(first)
            val fb = FinanceRepository(second)
            fa.setInitialBalance(5000000,today)
            val category = fa.addCategory("Food","receipt",23)
            val source = fa.addIncomeSource("Salary")
            val bill = FinancePaymentRepository(first).createOneOff("Net",75000,today,category,"")
            first.attach(space,a.uid,"A")
            first.local { Ledger(db).seed() }
            push(first,a)
            a.spaces.document(space).update("ready",true).await()
            val key = b.request(a.invite(space),"B")
            a.closeInvite(space,key,true)
            second.attach(space,b.uid,"B")
            pull(second,b)
            assertEquals(5000000L,fb.balanceMinor())
            b.store.disableNetwork().await()
            fa.addExpense(50000,today,category)
            fb.addExpense(235000,today)
            assertEquals(4765000L,fb.balanceMinor())
            val replay = second.local { changes() }
            b.store.enableNetwork().await()
            concurrent()
            b.push(space,replay)
            pull(first,a)
            for (f in listOf(fa,fb)) {
                assertEquals(4715000L,f.balanceMinor())
                assertEquals(2,f.allTransactions().size)
            }
            val pa = FinancePaymentRepository(first)
            val pb = FinancePaymentRepository(second)
            val other = second.financePaymentDao().observeInstancesOnce().single().id
            pa.markPaid(bill)
            pb.markPaid(other)
            concurrent()
            for (room in listOf(first,second)) {
                assertEquals(4640000L,FinanceRepository(room).balanceMinor())
                assertEquals(1,FinanceRepository(room).allTransactions().count { it.origin == "payment" })
                room.local { assertTrue(db.rows("SELECT * FROM sync_queue").isEmpty()) }
            }
            pb.unmarkPaid(other)
            push(second,b)
            pull(first,a)
            assertEquals(4715000L,fa.balanceMinor())
            val plan = first.financeBudgetDao().insertPlan(FinanceBudgetPlanEntity(name="January"))
            first.financeBudgetDao().insertItem(FinanceBudgetItemEntity(planId=plan,name="Transport",plannedMinor=2000))
            fa.addIncome(10000,today,source)
            push(first,a)
            pull(second,b)
            assertEquals(4725000L,fb.balanceMinor())
            second.local { assertEquals(2000L,db.one("SELECT plannedMinor FROM finance_budget_items")!!.num("plannedMinor")) }
            val x = fa.allTransactions().first { it.amountMinor == 50000L }
            val y = fb.allTransactions().first { it.amountMinor == 50000L }
            fa.updateTransaction(x.id,51000,today,null,null,"left")
            fb.updateTransaction(y.id,52000,today,null,null,"right")
            push(first,a)
            push(second,b)
            second.local {
                val conflict = db.rows("SELECT * FROM sync_meta WHERE conflict IS NOT NULL").single()
                resolve(conflict.str("doc"),false)
            }
            assertEquals(fa.balanceMinor(),fb.balanceMinor())
            fa.deleteTransaction(x.id)
            fb.updateTransaction(y.id,53000,today,null,null,"stale")
            push(first,a)
            push(second,b)
            second.local {
                val conflict = db.rows("SELECT * FROM sync_meta WHERE conflict IS NOT NULL").single()
                resolve(conflict.str("doc"),false)
            }
            assertEquals(fa.balanceMinor(),fb.balanceMinor())
            assertNull(fb.transaction(y.id))
            first.close()
            second.close()
            context.deleteDatabase(fileA)
            context.deleteDatabase(fileB)
            Unit
        }
    }
}
