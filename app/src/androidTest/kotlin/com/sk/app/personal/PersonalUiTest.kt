package com.sk.app.personal

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.sk.app.MainActivity
import com.sk.app.SkApplication
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import java.util.UUID
import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.settings.ThemeMode
import java.io.File

/** Acts only on the debuggable package. Each test owns a uniquely named fixture. */
class PersonalUiTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val label = "Test-" + UUID.randomUUID().toString().take(7)
    private val repo get() = (ui.activity.application as SkApplication).container.personal

    private fun open(section: String) {
        check(ui.activity.packageName != "com.sk.app")
        ui.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasContentDescription("Открыть раздел $section"))
        ui.onNodeWithContentDescription("Открыть раздел $section").performClick()
        ui.waitForIdle()
    }

    private fun waitFor(text: String) {
        ui.waitUntil(8000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun card() {
        ui.onNodeWithContentDescription("Создать").performClick()
        waitFor("Новая запись")
        ui.onNode(hasSetTextAction() and hasText("Название")).performTextInput(label)
        ui.onNodeWithText("Создать").performClick()
        waitFor("Автосохранение")
    }

    private fun field(name: String, text: String) {
        ui.onNode(hasSetTextAction() and hasText(name)).performScrollTo().performTextInput(text)
        waitFor("Автосохранение")
    }

    private fun closeEditor() {
        waitFor("Автосохранение")
        ui.onNodeWithContentDescription("Назад").performClick()
        ui.waitForIdle()
    }

    @Test fun gameResumeStatusAndStatistics() {
        open("Игры")
        card()
        ui.onNodeWithText("Статус: Хочу поиграть").performClick()
        ui.onNodeWithText("Пройдено").performClick()
        field("Продолжить с…","checkpoint")
        closeEditor()
        ui.onNodeWithText(label).performClick()
        waitFor("checkpoint")
        ui.onNodeWithContentDescription("Действия").performClick()
        ui.onNodeWithText("Статистика игр").performClick()
        ui.onNodeWithText("Всего игр",substring=true).assertExists()
        val game=runBlocking { repo.dao.entries().single { it.title==label } }
        assertEquals("Пройдено",game.details.status)
        assertEquals("checkpoint",game.details.resume)
    }

    @Test fun workplaceDiaryAndTasks() {
        open("Работа")
        card()
        field("Должность","Engineer")
        closeEditor()
        ui.onNodeWithText(label).performClick()
        waitFor("Редактировать карточку")
        ui.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Рабочий дневник"))
        ui.onNodeWithText("Рабочий дневник").performClick()
        ui.onNodeWithContentDescription("Создать").performClick()
        waitFor("Дневник")
        field("Название","Diary-"+label)
        closeEditor()
        waitFor("Diary-"+label)
        ui.onNodeWithContentDescription("Назад").performClick()
        ui.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Задачи"))
        ui.onNodeWithText("Задачи").performClick()
        ui.onNodeWithContentDescription("Создать").performClick()
        waitFor("Новая запись")
    }

    @Test fun diaryCalendarAndEdit() {
        open("Заметник")
        ui.onNodeWithText("Личный дневник").performClick()
        ui.onNodeWithText("Календарь").performClick()
        ui.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Все даты"))
        ui.onNodeWithText("Все даты").performClick()
        ui.onNodeWithContentDescription("Создать").performClick()
        waitFor("Дневник")
        field("Название",label)
        field("Настроение","OK")
        closeEditor()
        ui.onNodeWithText("Лента").performClick()
        ui.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(label))
        waitFor(label)
        ui.onNodeWithText(label).performClick()
        waitFor("Дневник")
        ui.onNode(hasSetTextAction() and hasText(label)).performTextReplacement(label+"-edit")
        closeEditor()
        waitFor(label+"-edit")
    }

    @Test fun searchFavoritesArchiveAndOrder() {
        val repository=repo
        check(ui.activity.packageName != "com.sk.app")
        runBlocking {
            for ((index,name) in listOf("B","A","C").withIndex()) {
                val row=repository.create(PersonalSection.NOTES,"notes",PersonalKind.NOTE,null,"$label-$name")
                repository.save(row.copy(favorite=index==1,archived=index==2,body="needle-$label"))
            }
        }
        open("Заметник")
        ui.onNodeWithText("Заметки").performClick()
        waitFor("$label-A")
        ui.onNodeWithText("Название").performClick()
        fun top(name:String) = ui.onNodeWithText("$label-$name").fetchSemanticsNode().boundsInRoot.top
        assertTrue(top("A") < top("B"))
        ui.onNodeWithText("Создание").performClick()
        assertTrue(top("A") < top("B"))
        ui.onNodeWithText("Вручную").performScrollTo().performClick()
        assertTrue(top("B") < top("A"))
        ui.onNode(hasText("Избранное") and isSelectable()).performClick()
        ui.onNodeWithText("$label-A").assertExists()
        ui.onNodeWithText("$label-B").assertDoesNotExist()
        ui.onNodeWithText("Архив").performClick()
        ui.onNodeWithText("$label-C").assertExists()
        ui.onNodeWithText("Все").performClick()
        ui.onNode(hasSetTextAction() and hasText("Поиск в разделе")).performTextInput("needle-$label")
        ui.onNodeWithText("$label-A").assertExists()
        ui.onNodeWithText("$label-B").assertExists()
        ui.onNodeWithText("$label-C").assertDoesNotExist()
    }

    @Test fun themesPersistInSettings() {
        check(ui.activity.packageName != "com.sk.app")
        val settings=(ui.activity.application as SkApplication).container.settings
        val before=runBlocking { settings.snapshot() }
        try {
            ui.onNodeWithContentDescription("Настройки").performClick()
            for ((title,mode) in listOf("Тёмная" to ThemeMode.DARK,"Светлая" to ThemeMode.LIGHT)) {
                ui.onNodeWithText(title).performClick()
                ui.waitUntil(5000) { runBlocking { settings.snapshot().themeMode==mode } }
                ui.activityRule.scenario.recreate()
                ui.waitForIdle()
                assertEquals(mode,runBlocking { settings.snapshot().themeMode })
            }
        } finally { runBlocking { settings.restore(before) } }
    }

    @Test fun pickerAndCameraCallbacksStorePrivateCopies() {
        val ctx=ui.activity.applicationContext
        check(ctx.packageName != "com.sk.app")
        val dir=File(ctx.cacheDir,"shared").apply { mkdirs() }
        val textFile=File(dir,"$label.txt").apply { writeText(label) }
        val photo=File(dir,"$label.jpg")
        photo.outputStream().use { Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG,90,it) }
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val monitor=object:Instrumentation.ActivityMonitor(){
            @Suppress("DEPRECATION")
            override fun onStartActivity(intent:Intent):Instrumentation.ActivityResult? {
                val result=Intent()
                when(intent.action) {
                    Intent.ACTION_OPEN_DOCUMENT -> {
                        val input=if(intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE,false)) textFile else photo
                        result.data=FileProvider.getUriForFile(ctx,ctx.packageName+".fileprovider",input)
                    }
                    MediaStore.ACTION_IMAGE_CAPTURE -> {
                        val dest=requireNotNull(intent.getParcelableExtra<Uri>(MediaStore.EXTRA_OUTPUT))
                        requireNotNull(ctx.contentResolver.openOutputStream(dest)).use { it.write(photo.readBytes()) }
                    }
                    else -> return null
                }
                return Instrumentation.ActivityResult(Activity.RESULT_OK,result)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            open("Заметник")
            ui.onNodeWithContentDescription("Создать").performClick()
            waitFor("Запись")
            field("Название",label)
            val repository=repo
            val note=runBlocking { repository.dao.entries().single { it.title==label } }
            for ((i,button) in listOf("Файлы","Галерея","Камера").withIndex()) {
                ui.onNodeWithText(button).performScrollTo().performClick()
                ui.waitUntil(6000) { runBlocking { repository.dao.attachments().count { it.entryId==note.id }==i+1 } }
            }
            val files=runBlocking { repository.dao.attachments().filter { it.entryId==note.id } }
            assertEquals(2,files.count { repository.file(it.id).readBytes().contentEquals(photo.readBytes()) })
            assertTrue(files.any { repository.file(it.id).readBytes().contentEquals(textFile.readBytes()) })
        } finally {
            instrumentation.removeMonitor(monitor)
            photo.delete()
            textFile.delete()
        }
    }

    @Test fun protectedSectionShowsLockAndSecureWindow() {
        check(ui.activity.packageName != "com.sk.app")
        val section=PersonalSection.NOTES
        val before=repo.locked(section)
        try {
            repo.setLocked(section,true)
            open("Заметник")
            waitFor("Разблокировать")
            ui.onNodeWithText("Личный дневник").assertDoesNotExist()
            ui.runOnIdle {
                assertTrue(ui.activity.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE != 0)
            }
            ui.activityRule.scenario.recreate()
            waitFor("Разблокировать")
            ui.onNodeWithText("Личный дневник").assertDoesNotExist()
        } finally { repo.setLocked(section,before) }
    }
}
