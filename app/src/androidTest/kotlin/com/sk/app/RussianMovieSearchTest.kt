package com.sk.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.omdb.OmdbSettingsStore
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RussianMovieSearchTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun russianTitleOpensOmdbAndCanBeSaved() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val key = InstrumentationRegistry.getArguments().getString("omdbLiveKey").orEmpty()
        assumeTrue(key.isNotBlank())
        val context = instrumentation.targetContext
        val settings = OmdbSettingsStore(context)
        runBlocking { settings.setApiKey(key) }
        try {
            compose.onNodeWithContentDescription("Открыть раздел Что посмотреть?").performClick()
            val field = compose.onNode(hasSetTextAction())
            field.performTextInput("Крепкий орешек 1988")
            compose.waitUntil(35_000) {
                compose.onAllNodesWithText("Die Hard", substring = false).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onAllNodesWithText("Крепкий орешек", substring = false).onFirst().performClick()
            compose.waitUntil(30_000) {
                compose.onAllNodesWithText("рейтинг IMDb", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Хочу посмотреть").performClick()
            compose.waitUntil(25_000) {
                compose.onAllNodesWithText("в списке", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            runBlocking { settings.clearApiKey() }
        }
    }
}
