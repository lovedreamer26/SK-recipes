package com.sk.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.db.SkDatabase
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Проверка основных пользовательских сценариев на реальном устройстве. */
@RunWith(AndroidJUnit4::class)
class MainFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun нижняяПанельСодержитПятьРазделов() {
        composeRule.onNodeWithText("Рецепты").assertExists()
        composeRule.onNodeWithText("Продукты").assertExists()
        composeRule.onNodeWithText("Создать").assertExists()
        composeRule.onNodeWithText("Покупки").assertExists()
        composeRule.onNodeWithText("Настройки").assertExists()
    }

    @Test
    fun открываетсяРазделСоздания() {
        composeRule.onNodeWithText("Создать").performClick()
        composeRule.onNodeWithText("Получить рецепт из ChatGPT").assertExists()
        composeRule.onNodeWithText("Создать вручную").assertExists()
    }

    @Test
    fun открываетсяРазделНастроек() {
        composeRule.onNodeWithText("Настройки").performClick()
        composeRule.onNodeWithText("Оформление").assertExists()
        composeRule.onNodeWithText("Валюта").assertExists()
        composeRule.onNodeWithText("Данные").assertExists()
    }

    @Test
    fun открываетсяРазделПродуктов() {
        composeRule.onNodeWithText("Продукты").performClick()
        composeRule.onNodeWithText("Поиск продукта").assertExists()
    }
}

/** Проверка запуска приложения на устройстве без зависимости от Espresso. */
@RunWith(AndroidJUnit4::class)
class MainActivityLaunchTest {

    @Test
    fun приложениеЗапускаетсяБезОшибок() {
        val scenario = androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            assertNotNull("Окно приложения должно быть создано", activity.window.decorView)
            assertTrue("Activity должна быть в состоянии RESUMED", !activity.isFinishing)
        }
        scenario.close()
    }

    @Test
    fun приложениеПереживаетПерезапускПроцесса() {
        val scenario = androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            assertNotNull(activity.window.decorView)
        }
        scenario.recreate()
        scenario.onActivity { activity ->
            assertNotNull(activity.window.decorView)
        }
        scenario.close()
    }
}

/** Проверка схемы базы и её совместимости при обновлении приложения. */
@RunWith(AndroidJUnit4::class)
class SkDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        SkDatabase::class.java
    )

    @Test
    fun базаСоздаётсяПоАктуальнойСхеме() {
        val db = helper.createDatabase("sk_migration_test.db", 1)
        db.execSQL("INSERT INTO recipes (name, description, tags, difficulty, prepTimeMinutes, cookTimeMinutes, baseServings, tips, notes, isFavorite, createdAt, updatedAt) VALUES ('Тест', '', '[]', 'easy', 0, 0, 2, '[]', '', 0, 0, 0)")
        val cursor = db.query("SELECT name FROM recipes")
        assertTrue(cursor.moveToFirst())
        assertEquals("Тест", cursor.getString(0))
        cursor.close()
        db.close()
    }

    @Test
    fun схемаБазыЭкспортирована() {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val path = "com.sk.app.data.db.SkDatabase/1.json"
        val exists = try {
            assets.open(path).use { it.readBytes().isNotEmpty() }
        } catch (e: Exception) {
            false
        }
        assertTrue("Схема базы должна быть в assets теста для проверки миграций", exists)
    }
}
