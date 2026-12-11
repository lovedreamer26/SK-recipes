package com.sk.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.FinanceRepository
import com.sk.app.domain.FinanceWalletSourceKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Источники кошелька на настоящей базе.
 *
 * Проверяются правила из ТЗ: источник создаётся по желанию, в него можно
 * положить и списать деньги, а общий баланс кошелька равен сумме источников.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class FinanceWalletSourceTest {

    private lateinit var db: SkDatabase
    private lateinit var finance: FinanceRepository

    private val today = LocalDate.now()

    @Before
    fun setUp() {
        val context: android.content.Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        finance = FinanceRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun balances() = finance.observeWalletSourceBalances().first()

    @Test
    fun источникСоздаётсяСНулевымБалансом() = runBlocking {
        val id = finance.addWalletSource("Сбербанк", FinanceWalletSourceKind.BANK)
        assertTrue(id > 0)

        val list = balances()
        assertEquals(2, list.size)
        assertTrue(list[0].isDefault)
        assertEquals("Обычный кошелёк", list[0].name)
        assertEquals(0L, list[0].balanceMinor)
        assertEquals("Сбербанк", list[1].name)
        assertEquals(0L, list[1].balanceMinor)
    }

    @Test
    fun обычныйКошелёкЕстьВсегдаДажеБезИсточников() = runBlocking {
        val list = balances()
        assertEquals(1, list.size)
        assertTrue(list[0].isDefault)
        assertNull(list[0].id)
    }

    @Test
    fun пополнениеИсточникаУвеличиваетЕгоБалансИОбщийБаланс() = runBlocking {
        val id = finance.addWalletSource("Наличные", FinanceWalletSourceKind.CASH)
        finance.topUp(500000L, today, "Пополнение наличными", id)

        val list = balances()
        assertEquals(500000L, list.first { it.id == id }.balanceMinor)
        assertEquals(500000L, finance.balanceMinor())
    }

    @Test
    fun списаниеИсточникаУменьшаетЕгоБаланс() = runBlocking {
        val id = finance.addWalletSource("Наличные", FinanceWalletSourceKind.CASH)
        finance.topUp(500000L, today, "Пополнение", id)
        finance.withdraw(120000L, today, "Списание", id)

        val list = balances()
        assertEquals(380000L, list.first { it.id == id }.balanceMinor)
        assertEquals(380000L, finance.balanceMinor())
    }

    @Test
    fun суммаБалансовИсточниковРавнаОбщемуБалансу() = runBlocking {
        val cash = finance.addWalletSource("Наличные", FinanceWalletSourceKind.CASH)
        val bank = finance.addWalletSource("Сбербанк", FinanceWalletSourceKind.BANK)
        finance.topUp(100000L, today, "Обычный кошелёк")
        finance.topUp(500000L, today, "В банк", bank)
        finance.withdraw(70000L, today, "Из наличных", cash)

        val list = balances()
        assertEquals(list.sumOf { it.balanceMinor }, finance.balanceMinor())
    }

    @Test
    fun удалениеИсточникаПереноситДеньгиВОбычныйКошелёк() = runBlocking {
        val cash = finance.addWalletSource("Наличные", FinanceWalletSourceKind.CASH)
        finance.topUp(500000L, today, "Пополнение", cash)
        assertEquals(500000L, finance.balanceMinor())

        finance.deleteWalletSource(cash)

        val list = balances()
        assertEquals(1, list.size)
        assertEquals(500000L, list[0].balanceMinor)
        assertEquals(500000L, finance.balanceMinor())
    }

    @Test
    fun начальныйБалансОтноситсяКОбычномуКошельку() = runBlocking {
        val bank = finance.addWalletSource("Сбербанк", FinanceWalletSourceKind.BANK)
        finance.setInitialBalance(100000L, today)

        val list = balances()
        assertEquals(100000L, list.first { it.isDefault }.balanceMinor)
        assertEquals(0L, list.first { it.id == bank }.balanceMinor)
        assertEquals(100000L, finance.balanceMinor())
    }

    @Test
    fun одинаковоеНазваниеИсточникаОтклоняется() = runBlocking {
        finance.addWalletSource("Сбербанк", FinanceWalletSourceKind.BANK)
        val failed = runCatching {
            finance.addWalletSource("Сбербанк", FinanceWalletSourceKind.CARD)
        }
        assertTrue(failed.isFailure)
        assertEquals(1, finance.walletSources().size)
    }

    @Test
    fun источникМожноПереименоватьИСменитьВид() = runBlocking {
        val id = finance.addWalletSource("Накопительный", FinanceWalletSourceKind.OTHER)
        finance.updateWalletSource(id, "Сбербанк", FinanceWalletSourceKind.BANK)

        val source = finance.walletSource(id)
        assertNotNull(source)
        assertEquals("Сбербанк", source!!.name)
        assertEquals(FinanceWalletSourceKind.BANK.key, source.kind)
    }
}
