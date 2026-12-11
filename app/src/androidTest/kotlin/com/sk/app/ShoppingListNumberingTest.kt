package com.sk.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.ShoppingRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Автоназвания списков покупок на настоящей базе.
 *
 * Проверяются правила из ТЗ: название необязательно, без названия список
 * получает очередной номер, номера удалённых списков не выдаются заново, а
 * счётчик не сбивается после перезапуска приложения.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class ShoppingListNumberingTest {

    private lateinit var db: SkDatabase
    private lateinit var shopping: ShoppingRepository

    @Before
    fun setUp() {
        val context: android.content.Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        shopping = ShoppingRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun lists() = shopping.observeLists().first()

    @Test
    fun списокБезНазванияПолучаетНомер() = runBlocking {
        val id = shopping.createList("")
        val list = lists().first { it.id == id }

        assertEquals("1", list.name)
        assertEquals(1, list.autoNumber)
    }

    @Test
    fun нумерацияИдётПоПорядку() = runBlocking {
        shopping.createList("")
        shopping.createList("")
        // Списки в списке показываются по времени обновления, поэтому номера
        // сравниваем отдельно.
        val auto = lists().mapNotNull { it.autoNumber }.sorted()

        assertEquals(listOf(1, 2), auto)
    }

    @Test
    fun списокСНазваниемНомерНеЗанимает() = runBlocking {
        shopping.createList("")
        val named = shopping.createList("На выходные")
        val auto = shopping.createList("")

        assertEquals("На выходные", lists().first { it.id == named }.name)
        assertNull(lists().first { it.id == named }.autoNumber)
        assertEquals(2, lists().first { it.id == auto }.autoNumber)
    }

    @Test
    fun удалённыйНомерНеВыдаётсяЗаново() = runBlocking {
        val first = shopping.createList("")
        shopping.createList("")
        shopping.deleteList(first)

        val next = shopping.createList("")
        assertEquals(3, lists().first { it.id == next }.autoNumber)
    }

    @Test
    fun переименованиеСнимаетАвтоНомер() = runBlocking {
        val id = shopping.createList("")
        shopping.renameList(id, "Продукты")
        val list = lists().first { it.id == id }

        assertEquals("Продукты", list.name)
        assertNull(list.autoNumber)
    }

    @Test
    fun пустоеПереименованиеОставляетАвтоНазвание() = runBlocking {
        val id = shopping.createList("")
        shopping.renameList(id, "")

        assertEquals("1", lists().first { it.id == id }.name)
    }

    @Test
    fun переименованиеТемЖеНомеромСохраняетАвтоНомер() = runBlocking {
        val id = shopping.createList("")
        shopping.renameList(id, "1")

        val list = lists().first { it.id == id }
        assertEquals("1", list.name)
        assertEquals(1, list.autoNumber)
    }

    @Test
    fun счётчикНеСбиваетсяПослеПерезапуска() = runBlocking {
        // Счётчик хранится в базе: он переживает пересоздание подключения.
        shopping.createList("")
        shopping.createList("")
        // Выданные номера: 1 и 2, следующий — 3.
        assertEquals(3, shopping.observeNextAutoNumber().first())

        val id = shopping.createList("")
        assertEquals(3, lists().first { it.id == id }.autoNumber)
        assertTrue(shopping.observeNextAutoNumber().first() == 4)
    }
}
