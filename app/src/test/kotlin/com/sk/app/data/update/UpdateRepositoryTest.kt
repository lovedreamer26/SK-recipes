package com.sk.app.data.update

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Поведение проверки обновлений: что показывается пользователю
 * при разных ответах сервера и что происходит с уже найденным обновлением.
 */
class UpdateRepositoryTest {

    /** Подставной источник: отдаёт заранее заданные ответы по очереди. */
    private class FakeSource(private vararg val answers: UpdateCheckResult) : ReleaseSource {
        var calls = 0
            private set

        override suspend fun check(): UpdateCheckResult {
            val answer = answers.getOrElse(calls) { answers.last() }
            calls++
            return answer
        }
    }

    private fun release(version: String) = ReleaseInfo(
        version = version,
        tag = "v$version",
        title = "SK $version",
        pageUrl = "https://example.com/v$version",
        apkUrl = null,
        apkSize = null,
        publishedAt = "2026-12-04T09:00:00Z"
    )

    @Test
    fun новаяВерсияПредлагаетсяКОбновлению() = runTest {
        val repo = UpdateRepository(
            source = FakeSource(UpdateCheckResult.Found(release("1.2.0"))),
            currentVersion = "1.1.0"
        )
        val state = repo.checkManually()
        assertTrue(state is UpdateState.Available)
        assertEquals("1.2.0", (state as UpdateState.Available).release.version)
    }

    @Test
    fun актуальнаяВерсияСообщаетсяПользователю() = runTest {
        val repo = UpdateRepository(
            source = FakeSource(UpdateCheckResult.Found(release("1.1.0"))),
            currentVersion = "1.1.0"
        )
        assertTrue(repo.checkManually() is UpdateState.UpToDate)
    }

    @Test
    fun превышениеЛимитаОтличаетсяОтОтсутствияСети() = runTest {
        val limited = UpdateRepository(
            source = FakeSource(UpdateCheckResult.RateLimited),
            currentVersion = "1.1.0"
        )
        val offline = UpdateRepository(
            source = FakeSource(UpdateCheckResult.NoNetwork),
            currentVersion = "1.1.0"
        )
        assertEquals(
            UpdateRepository.MESSAGE_RATE_LIMIT,
            (limited.checkManually() as UpdateState.Failed).message
        )
        assertEquals(
            UpdateRepository.MESSAGE_NO_NETWORK,
            (offline.checkManually() as UpdateState.Failed).message
        )
    }

    @Test
    fun найденноеОбновлениеНеПропадаетИзЗаОшибки() = runTest {
        val source = FakeSource(
            UpdateCheckResult.Found(release("1.2.0")),
            UpdateCheckResult.NoNetwork
        )
        val repo = UpdateRepository(source = source, currentVersion = "1.1.0")
        assertTrue(repo.checkManually() is UpdateState.Available)
        val state = repo.checkManually()
        assertTrue("Найденное обновление должно сохраниться", state is UpdateState.Available)
    }

    @Test
    fun найденноеОбновлениеНеПропадаетИзЗаЛимита() = runTest {
        val source = FakeSource(
            UpdateCheckResult.Found(release("1.2.0")),
            UpdateCheckResult.RateLimited
        )
        val repo = UpdateRepository(source = source, currentVersion = "1.1.0")
        repo.checkManually()
        val state = repo.checkManually()
        assertTrue("Найденное обновление должно сохраниться", state is UpdateState.Available)
    }

    @Test
    fun тихаяПроверкаНеПоказываетОшибки() = runTest {
        val repo = UpdateRepository(
            source = FakeSource(UpdateCheckResult.NoNetwork),
            currentVersion = "1.1.0"
        )
        repo.checkSilently()
        assertEquals(UpdateState.Idle, repo.state.value)
    }

    @Test
    fun тихаяПроверкаНеПредлагаетСтаруюВерсию() = runTest {
        val repo = UpdateRepository(
            source = FakeSource(UpdateCheckResult.Found(release("1.0.0"))),
            currentVersion = "1.1.0"
        )
        repo.checkSilently()
        assertEquals(UpdateState.Idle, repo.state.value)
    }

    @Test
    fun тихаяПроверкаПредлагаетНовуюВерсию() = runTest {
        val repo = UpdateRepository(
            source = FakeSource(UpdateCheckResult.Found(release("1.2.0"))),
            currentVersion = "1.1.0"
        )
        repo.checkSilently()
        assertTrue(repo.state.value is UpdateState.Available)
    }

    @Test
    fun послеЛимитаПроверкиНеЧастятся() = runTest {
        val source = FakeSource(UpdateCheckResult.RateLimited)
        val repo = UpdateRepository(source = source, currentVersion = "1.1.0")
        repo.checkSilently()
        repo.checkSilently()
        repo.checkSilently()
        assertEquals("После лимита запросы не повторяются", 1, source.calls)
    }

    @Test
    fun повторнаяТихаяПроверкаИдётНеЧащеРазаВЧас() = runTest {
        val source = FakeSource(UpdateCheckResult.Found(release("1.2.0")))
        val repo = UpdateRepository(source = source, currentVersion = "1.1.0")
        val start = 1_000_000L
        repo.checkSilently(now = start)
        repo.checkSilently(now = start + 60_000L)
        assertEquals("В пределах паузы проверка не повторяется", 1, source.calls)
        repo.checkSilently(now = start + UpdateRepository.DEFAULT_THROTTLE_MS + 1)
        assertEquals(2, source.calls)
    }
}
