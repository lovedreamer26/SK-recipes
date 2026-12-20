package com.sk.app

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.Espresso
import androidx.compose.ui.test.assertCountEquals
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

    /** Переход в тематический раздел с главного экрана. */
    private fun openAppSection(title: String) {
        composeRule.onNodeWithContentDescription("Открыть раздел $title").performClick()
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
    fun главныйЭкранПоказываетТематическиеРазделы() {
        composeRule.onAllNodesWithText("Кухня").onFirst().assertExists()
        composeRule.onAllNodesWithText("Финансы").onFirst().assertExists()
        // Раздел «Финансы» больше не заготовка.
        composeRule.onAllNodesWithText("В разработке").assertCountEquals(0)
        // Нижние карточки главного экрана могут быть за пределами экрана.
        scrollUntilVisible("Что посмотреть?")
        composeRule.onAllNodesWithText("Что посмотреть?").onFirst().assertExists()
    }

    @Test
    fun firebaseGuideWithoutLogin() {
        openAppSection("Финансы")
        composeRule.onNodeWithText("Синхронизация финансов").performClick()
        val guide = "Firebase · инструкция и консоль"
        composeRule.onNodeWithText(guide).performScrollTo().performClick()
        composeRule.onNodeWithText("Firebase в SK").assertIsDisplayed()
        for (text in listOf("Открыть консоль Firebase", "Как проверить обмен",
            "Актуальные лимиты Firestore", "Как подключить два телефона", "Как сохранить данные")) {
            val item = composeRule.onNodeWithText(text)
            item.assertExists()
            val scroll = composeRule.onNode(hasScrollAction() and androidx.compose.ui.test.hasAnyDescendant(hasText(text)))
            for (attempt in 0..8) {
                if (runCatching { item.assertIsDisplayed() }.isSuccess) break
                scroll.performTouchInput { swipeUp() }
                composeRule.waitForIdle()
            }
            item.assertIsDisplayed()
        }
        Espresso.pressBack()
        composeRule.onNodeWithText("Firebase в SK").assertDoesNotExist()
        composeRule.onNodeWithText(guide).assertIsDisplayed()
    }

    @Test
    fun открываетсяРазделФинансов() {
        openAppSection("Финансы")
        composeRule.onAllNodesWithText("Текущие средства").onFirst().assertExists()
        composeRule.onAllNodesWithText("Кошелёк").onFirst().assertExists()
        composeRule.onAllNodesWithText("Обязательные платежи").onFirst().assertExists()
        // Нижние карточки раздела находятся за пределами экрана.
        scrollUntilVisible("Статистика")
        composeRule.onAllNodesWithText("Статистика").onFirst().assertExists()
        scrollUntilVisible("Планирование бюджета")
        composeRule.onAllNodesWithText("Планирование бюджета").onFirst().assertExists()
    }

    @Test
    fun открываетсяРазделКухни() {
        openAppSection("Кухня")
        composeRule.onAllNodesWithText("Создать каталог").onFirst().assertExists()
    }

    @Test
    fun открываетсяРазделДосуга() {
        scrollUntilVisible("Что посмотреть?")
        openAppSection("Что посмотреть?")
        composeRule.onAllNodesWithText("Моя медиатека").onFirst().assertExists()
        scrollUntilVisible("Поиск произведений")
        composeRule.onAllNodesWithText("Поиск произведений").onFirst().performClick()
        composeRule.onAllNodesWithText("Название, год или IMDb ID").onFirst().assertExists()
        composeRule.onNodeWithContentDescription("Назад").performClick()
        composeRule.onAllNodesWithText("Поиск произведений").onFirst().assertExists()
        composeRule.onAllNodesWithText("Внешние ресурсы").onFirst().assertExists()
    }

    @Test
    fun открываетсяКоллекцияПроизведений() {
        scrollUntilVisible("Что посмотреть?")
        openAppSection("Что посмотреть?")
        composeRule.onAllNodesWithText("Хочу посмотреть").onFirst().assertExists()
        composeRule.onAllNodesWithText("Посмотренное").onFirst().assertExists()
    }

    @Test
    fun нижняяПанельСодержитШестьРазделов() {
        openAppSection("Кухня")
        listOf("Рецепты", "Продукты", "Создать", "Покупки", "Чеки", "Настройки").forEach { label ->
            composeRule.onNode(navItem(label)).assertExists()
        }
    }

    @Test
    fun открываетсяЭкранКаталогов() {
        openAppSection("Кухня")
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
        openAppSection("Кухня")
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
        openAppSection("Кухня")
        openSection("Создать")
        composeRule.onAllNodesWithText("Получить рецепт из ChatGPT").onFirst().assertExists()
        composeRule.onAllNodesWithText("Создать вручную").onFirst().assertExists()
    }

    @Test
    fun открываетсяРазделНастроек() {
        openAppSection("Кухня")
        openSection("Настройки")
        composeRule.onAllNodesWithText("Оформление").onFirst().assertExists()
        composeRule.onAllNodesWithText("Валюта").onFirst().assertExists()
        // Раздел «Данные» находится внизу списка и появляется только после прокрутки.
        scrollUntilVisible("Данные")
        composeRule.onAllNodesWithText("Данные").onFirst().assertExists()
    }

    @Test
    fun открываетсяРазделПродуктов() {
        openAppSection("Кухня")
        openSection("Продукты")
        composeRule.onAllNodesWithText("Поиск продукта").onFirst().assertExists()
        composeRule.onAllNodesWithText("Все").onFirst().assertExists()
    }

    @Test
    fun открываетсяРазделЧеков() {
        openAppSection("Кухня")
        openSection("Чеки")
        composeRule.onAllNodesWithText("Добавить чек").onFirst().performClick()
        composeRule.onAllNodesWithText("Сфотографировать чек").onFirst().assertExists()
        composeRule.onAllNodesWithText("Выбрать из галереи").onFirst().assertExists()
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
