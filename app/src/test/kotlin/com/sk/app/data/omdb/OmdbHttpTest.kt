package com.sk.app.data.omdb

import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Настоящий HTTP-транспорт с локальным сервером, без расхода лимита OMDb. */
class OmdbHttpTest {
    private lateinit var server: ServerSocket
    private lateinit var worker: Thread
    private lateinit var client: OmdbClient
    @Volatile private var code = 200
    @Volatile private var body = "{}"
    private var query = ""

    @Before fun setup() {
        server = ServerSocket(0, 10, java.net.InetAddress.getByName("127.0.0.1"))
        worker = thread(isDaemon = true) {
            while (!server.isClosed) {
                try {
                    server.accept().use { socket ->
                        val reader = socket.getInputStream().bufferedReader()
                        val first = reader.readLine().orEmpty()
                        query = first.substringAfter('?').substringBefore(' ')
                        while (!reader.readLine().isNullOrEmpty()) { /* consume headers */ }
                        val bytes = body.toByteArray(Charsets.UTF_8)
                        socket.getOutputStream().apply {
                            write("HTTP/1.1 $code Test\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            write(bytes)
                            flush()
                        }
                    }
                } catch (_: java.net.SocketException) {
                    if (!server.isClosed) throw AssertionError("Local HTTP server failed")
                }
            }
        }
        client = OmdbClient({ "local-test-key" }, 0, "http://127.0.0.1:${server.localPort}/")
    }

    @After fun teardown() { server.close(); worker.join(2000) }

    private fun assertError(kind: OmdbErrorKind, result: OmdbResult<*>) {
        assertTrue(result is OmdbResult.Err)
        assertEquals(kind, (result as OmdbResult.Err).kind)
    }

    @Test fun connectionRequiresValidCard() = runBlocking {
        for (invalid in listOf("{}", "<html>Unavailable</html>", """{"Response":"True"}""", """{"Response":"False"}""")) {
            body = invalid
            assertError(OmdbErrorKind.PARSE, client.check())
        }
    }

    @Test fun connectionChecksExpectedId() = runBlocking {
        body = """{"Response":"True","Title":"The Matrix","imdbID":"tt0133093"}"""
        assertError(OmdbErrorKind.PARSE, client.check())
    }

    @Test fun connectionReportsActualMovieAndRating() = runBlocking {
        body = """{"Response":"True","Title":"The Shawshank Redemption","imdbID":"tt0111161","imdbRating":"9.3"}"""
        val result = client.check()
        assertTrue(result is OmdbResult.Ok)
        assertTrue((result as OmdbResult.Ok).value.contains("9.3"))
        assertTrue(query.contains("i=tt0111161"))
    }

    @Test fun httpErrorsAreClassified() = runBlocking {
        for ((status, kind) in listOf(401 to OmdbErrorKind.INVALID_KEY, 403 to OmdbErrorKind.INVALID_KEY, 429 to OmdbErrorKind.RATE_LIMIT, 503 to OmdbErrorKind.SERVER)) {
            code = status
            assertError(kind, client.check())
        }
    }

    @Test fun apiErrorsAreClassified() = runBlocking {
        for ((error, kind) in listOf("Invalid API key!" to OmdbErrorKind.INVALID_KEY, "API key not activated!" to OmdbErrorKind.INVALID_KEY, "Request limit reached!" to OmdbErrorKind.RATE_LIMIT, "Movie not found!" to OmdbErrorKind.NOT_FOUND)) {
            body = """{"Response":"False","Error":"$error"}"""
            assertError(kind, client.details("tt0133093"))
        }
    }

    @Test fun requestLimitInUnauthorizedResponseIsNotAnInvalidKey() = runBlocking {
        code = 401
        body = """{"Response":"False","Error":"Request limit reached!"}"""
        assertError(OmdbErrorKind.RATE_LIMIT, client.check())
    }

    @Test fun russianQueryIsEncodedAndMissingValuesAreEmpty() = runBlocking {
        body = """{"Response":"True","Search":[{"Title":"Матрица","imdbID":"tt0133093","Poster":"N/A"}],"totalResults":"1"}"""
        val result = client.search("Матрица") as OmdbResult.Ok
        assertEquals("Матрица", result.value.items.single().Title)
        assertTrue(query.contains("s=%D0%9C"))
        body = """{"Response":"True","Title":"The Matrix","imdbID":"tt0133093","Plot":"N/A","Poster":"N/A","imdbRating":"N/A","Runtime":"N/A"}"""
        val work = (client.details("tt0133093") as OmdbResult.Ok).value
        assertEquals("", work.plot)
        assertNull(work.posterUrl)
        assertNull(work.imdbRating)
        assertNull(work.runtimeMinutes)
    }

    @Test fun malformedSearchDoesNotLookEmpty() = runBlocking {
        body = "{}"
        assertError(OmdbErrorKind.PARSE, client.search("matrix"))
    }

    @Test fun offlineErrorDoesNotExposeKey() = runBlocking {
        server.close()
        val result = client.details("tt0133093")
        assertError(OmdbErrorKind.NETWORK, result)
        assertFalse((result as OmdbResult.Err).message.contains("local-test-key"))
    }
}
