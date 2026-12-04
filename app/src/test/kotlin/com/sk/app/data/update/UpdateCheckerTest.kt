package com.sk.app.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Проверка обновлений: разбор версий и ответ GitHub API.
 */
class UpdateCheckerTest {

    // ------------------------------------------------------------- версии

    @Test
    fun версияРазбираетсяНаЧасти() {
        assertEquals(listOf(1, 2, 0), AppVersion.parse("1.2.0"))
        assertEquals(listOf(1, 2, 0), AppVersion.parse("v1.2.0"))
        assertEquals(listOf(1, 2, 0), AppVersion.parse(" V1.2.0 "))
        assertEquals(listOf(1, 2, 0, 1), AppVersion.parse("1.2.0.1"))
    }

    @Test
    fun служебныеЧастиВерсииОтбрасываются() {
        assertEquals(listOf(1, 2, 0), AppVersion.parse("v1.2.0-beta"))
        assertEquals(listOf(1, 2, 0), AppVersion.parse("1.2.0+build17"))
        assertEquals(listOf(1, 2, 0), AppVersion.parse("1.2.0-rc1"))
    }

    @Test
    fun бессмысленнаяВерсияНеРазбирается() {
        assertEquals(emptyList<Int>(), AppVersion.parse(""))
        assertEquals(emptyList<Int>(), AppVersion.parse("latest"))
        assertEquals(emptyList<Int>(), AppVersion.parse("v"))
    }

    @Test
    fun новаяВерсияОпределяется() {
        assertTrue(AppVersion.isNewer("1.2.0", "1.1.0"))
        assertTrue(AppVersion.isNewer("2.0", "1.9.9"))
        assertTrue(AppVersion.isNewer("v1.10.0", "1.9.0"))
    }

    @Test
    fun текущаяИСтараяВерсияНеСчитаютсяОбновлением() {
        assertFalse(AppVersion.isNewer("1.1.0", "1.1.0"))
        assertFalse(AppVersion.isNewer("1.0.9", "1.1.0"))
        assertFalse(AppVersion.isNewer("1.1", "1.1.0"))
    }

    @Test
    fun неразбираемаяВерсияНеСчитаетсяОбновлением() {
        assertFalse(AppVersion.isNewer("latest", "1.1.0"))
        assertFalse(AppVersion.isNewer("1.2.0", ""))
    }

    // ------------------------------------------------------- ответ GitHub

    @Test
    fun релизРазбираетсяИзОтветаApi() {
        val checker = UpdateChecker()
        val release = checker.parseRelease(
            """
            {
              "tag_name": "v1.2.0",
              "name": "Система каталогов",
              "html_url": "https://github.com/lovedreamer26/SK-recipes/releases/tag/v1.2.0",
              "body": "Что нового",
              "draft": false,
              "prerelease": false,
              "published_at": "2026-12-10T10:00:00Z",
              "assets": [
                {
                  "name": "SK-1.2.0-release.apk",
                  "browser_download_url": "https://github.com/lovedreamer26/SK-recipes/releases/download/v1.2.0/SK-1.2.0-release.apk",
                  "size": 7833677
                }
              ]
            }
            """.trimIndent()
        )

        assertEquals("1.2.0", release?.version)
        assertEquals("v1.2.0", release?.tag)
        assertEquals("Система каталогов", release?.title)
        assertEquals(7833677L, release?.apkSize)
        assertTrue(release?.apkUrl?.endsWith("SK-1.2.0-release.apk") == true)
    }

    @Test
    fun предварительныйВыпускНеПредлагается() {
        val checker = UpdateChecker()
        val release = checker.parseRelease(
            """{"tag_name":"v1.2.0","name":"Бета","prerelease":true,"draft":false}"""
        )
        assertNull(release)
    }

    @Test
    fun черновикНеПредлагается() {
        val checker = UpdateChecker()
        val release = checker.parseRelease(
            """{"tag_name":"v1.2.0","name":"Черновик","prerelease":false,"draft":true}"""
        )
        assertNull(release)
    }

    @Test
    fun битыйОтветНеЛомаетПроверку() {
        val checker = UpdateChecker()
        assertNull(checker.parseRelease("не json"))
        assertNull(checker.parseRelease("{}"))
        assertNull(checker.parseRelease("""{"tag_name":"vNext"}"""))
    }

    @Test
    fun релизБезВложенияРазбирается() {
        val checker = UpdateChecker()
        val release = checker.parseRelease(
            """{"tag_name":"v1.3.0","name":"Без APK","html_url":"https://example.com","assets":[]}"""
        )
        assertEquals("1.3.0", release?.version)
        assertNull(release?.apkUrl)
        assertNull(release?.apkSize)
    }

    // ------------------------------------------- разбор ответа по коду

    @Test
    fun успешныйОтветДаётРелиз() {
        val checker = UpdateChecker()
        val result = checker.classify(
            200,
            """{"tag_name":"v1.2.0","name":"Каталоги","prerelease":false,"draft":false,"assets":[]}""",
            "59"
        )
        assertTrue(result is UpdateCheckResult.Found)
        assertEquals("1.2.0", (result as UpdateCheckResult.Found).release.version)
    }

    @Test
    fun превышенныйЛимитЗапросовОтличаетсяОтОшибкиСети() {
        val checker = UpdateChecker()
        val body = """{"message":"API rate limit exceeded for 195.72.61.243."}"""
        assertEquals(UpdateCheckResult.RateLimited, checker.classify(403, body, "0"))
        assertEquals(UpdateCheckResult.RateLimited, checker.classify(429, body, null))
    }

    @Test
    fun лимитОпределяетсяПоЗаголовкуДажеБезТекста() {
        val checker = UpdateChecker()
        assertEquals(UpdateCheckResult.RateLimited, checker.classify(403, "", "0"))
    }

    @Test
    fun запретБезПричиныЛимитаНеСчитаетсяЛимитом() {
        val checker = UpdateChecker()
        val result = checker.classify(403, """{"message":"Forbidden"}""", "42")
        assertTrue(result is UpdateCheckResult.Unexpected)
    }

    @Test
    fun отсутствиеРелизовОтличаетсяОтНеожиданногоОтвета() {
        val checker = UpdateChecker()
        assertEquals(UpdateCheckResult.NoRelease, checker.classify(404, "", "58"))
        assertEquals(
            UpdateCheckResult.NoRelease,
            checker.classify(200, """{"tag_name":"v1.2.0","prerelease":true}""", "58")
        )
        assertTrue(checker.classify(200, "не json", "58") is UpdateCheckResult.Unexpected)
    }

    @Test
    fun сервернаяОшибкаНеПутаетсяСЛимитом() {
        val checker = UpdateChecker()
        val result = checker.classify(500, "oops", "58")
        assertTrue(result is UpdateCheckResult.Unexpected)
    }
}
