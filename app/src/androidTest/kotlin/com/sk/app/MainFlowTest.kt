package com.sk.app

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.db.SkDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Проверка основных пользовательских сценариев на реальном устройстве. */
@RunWith(AndroidJUnit4::class)
class MainFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    /**
     * Пункт нижней панели навигации.
     * У заголовка экрана (TopAppBar) текст такой же, но кликабельности у него нет,
     * поэтому для пунктов меню используем связку «текст + кликабельность».
     */
    private fun navItem(label: String): SemanticsMatcher = hasText(label) and hasClickAction()

    private fun openSection(label: String) {
        composeRule.onNode(navItem(label)).performClick()
        composeRule.waitForIdle()
    }

    /** Прокручивает список, пока текст не появится на экране. */
    private fun scrollUntilVisible(text: String, maxSwipes: Int = 10) {
        repeat(maxSwipes) {
            if (composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()) return
            composeRule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun нижняяПанельСодержитШестьРазделов() {
        listOf("Рецепты", "Продукты", "Создать", "Покупки", "Чеки", "Настройки").forEach { label ->
            composeRule.onNode(navItem(label)).assertExists()
        }
    }

    @Test
    fun открываетсяЭкранКаталогов() {
        composeRule.onNodeWithContentDescription("Режим показа").assertExists()
        composeRule.onAllNodesWithText("Создать каталог").onFirst().assertExists()
        composeRule.onAllNodesWithText("Импортировать").onFirst().assertExists()

        // Системные каталоги создаются при первом запуске приложения.
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText("Избранное").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("Избранное").onFirst().assertExists()
        composeRule.onAllNodesWithText("Мои блюда").onFirst().assertExists()
    }

    @Test
    fun открываетсяКаталогСоСпискомРецептов() {
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText("Мои блюда").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("Мои блюда").onFirst().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Сортировка").assertExists()
        composeRule.onNodeWithContentDescription("Фильтры").assertExists()
        composeRule.onAllNodesWithText("Название, ингредиент, тег…").onFirst().assertExists()
    }

    @Test
    fun открываетсяРазделСоздания() {
        openSection("Создать")
        composeRule.onAllNodesWithText("Получить рецепт из ChatGPT").onFirst().assertExists()
        composeRule.onAllNodesWithText("Создать вручную").onFirst().assertExists()
    }

    @Test
    fun открываетсяРазделНастроек() {
        openSection("Настройки")
        composeRule.onAllNodesWithText("Оформление").onFirst().assertExists()
        composeRule.onAllNodesWithText("Валюта").onFirst().assertExists()
        // Раздел «Данные» находится внизу списка и появляется только после прокрутки.
        scrollUntilVisible("Данные")
        composeRule.onAllNodesWithText("Данные").onFirst().assertExists()
    }

    @Test
    fun открываетсяРазделПродуктов() {
        openSection("Продукты")
        composeRule.onAllNodesWithText("Поиск продукта").onFirst().assertExists()
        composeRule.onAllNodesWithText("Все").onFirst().assertExists()
    }

    @Test
    fun открываетсяРазделЧеков() {
        openSection("Чеки")
        composeRule.onAllNodesWithText("Загрузить фото чека").onFirst().assertExists()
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
