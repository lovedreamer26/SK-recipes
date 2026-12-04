package com.sk.app.data.update

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Ответ GitHub Releases API — только нужные поля. */
@Serializable
private data class GitHubRelease(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val body: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("published_at") val publishedAt: String = "",
    val assets: List<GitHubAsset> = emptyList()
)

/** Вложение релиза — обычно подписанный APK. */
@Serializable
private data class GitHubAsset(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = "",
    val size: Long = 0
)

/**
 * Результат одной проверки обновлений.
 *
 * Причины отказа различаются: приложение обязано сказать пользователю правду.
 * «Нет интернета», «GitHub не отвечает» и «исчерпан лимит запросов» — это
 * разные вещи, и лечить их по-разному.
 */
sealed interface UpdateCheckResult {

    /** Найден опубликованный релиз. */
    data class Found(val release: ReleaseInfo) : UpdateCheckResult

    /** Релизов нет: репозиторий пуст либо релиз скрыт. */
    data object NoRelease : UpdateCheckResult

    /**
     * GitHub отклонил запрос из-за лимита запросов без авторизации.
     *
     * На мобильных сетях внешний адрес часто общий для многих абонентов
     * (CGNAT), поэтому лимит может закончиться не из-за приложения.
     */
    data object RateLimited : UpdateCheckResult

    /** Сети нет либо запрос не успел завершиться. */
    data object NoNetwork : UpdateCheckResult

    /** Ответ получен, но он неожиданный. */
    data class Unexpected(val detail: String) : UpdateCheckResult
}

/** Источник сведений о последнем релизе. */
interface ReleaseSource {
    /** Проверяет наличие новой версии. */
    suspend fun check(): UpdateCheckResult
}

/**
 * Проверка новой версии на GitHub.
 *
 * Запрос идёт по HTTPS к публичному API GitHub без авторизации.
 * Любая ошибка — отсутствие сети, превышение лимита, неожиданный ответ —
 * означает одно и то же: обновлений не найдено. Проверка не должна
 * никогда мешать работе приложения.
 */
class UpdateChecker(
    private val repository: String = DEFAULT_REPOSITORY,
    private val endpoint: String = "https://api.github.com/repos/$repository/releases/latest"
) : ReleaseSource {

    private val json = Json { ignoreUnknownKeys = true }

    /** Последний опубликованный релиз или null, если узнать не удалось. */
    override suspend fun check(): UpdateCheckResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            }
            val code = connection.responseCode
            val body = readBody(connection, code)
            val result = classify(code, body, connection.getHeaderField(HEADER_RATE_LIMIT_REMAINING))
            Log.i(
                TAG,
                "Проверка обновлений: ответ $code, ${body.length} симв., $result, " +
                    "осталось запросов=${connection.getHeaderField(HEADER_RATE_LIMIT_REMAINING)}, " +
                    "сброс=${connection.getHeaderField(HEADER_RATE_LIMIT_RESET)}"
            )
            result
        } catch (e: IOException) {
            // Нет сети, таймаут, обрыв соединения — для пользователя это одно и то же.
            Log.w(TAG, "Проверка обновлений: сеть недоступна (${e.javaClass.simpleName})")
            UpdateCheckResult.NoNetwork
        } catch (e: Exception) {
            Log.w(TAG, "Проверка обновлений не удалась: ${e.javaClass.simpleName}: ${e.message}")
            UpdateCheckResult.Unexpected(e.javaClass.simpleName)
        } finally {
            connection?.disconnect()
        }
    }

    /** Тело ответа: у ошибки оно лежит в отдельном потоке. */
    private fun readBody(connection: HttpURLConnection, code: Int): String {
        val stream = if (code == HttpURLConnection.HTTP_OK) connection.inputStream else connection.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }

    /**
     * Разбирает ответ API в сведения о релизе.
     *
     * Черновики и предварительные выпуски пропускаются: пользователю
     * предлагается только стабильная версия.
     */
    fun parseRelease(text: String): ReleaseInfo? {
        val release = try {
            json.decodeFromString<GitHubRelease>(text)
        } catch (e: Exception) {
            return null
        }
        if (release.draft || release.prerelease) return null
        val version = AppVersion.parse(release.tagName).joinToString(".")
        if (version.isEmpty()) return null
        val apk = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
        return ReleaseInfo(
            version = version,
            tag = release.tagName,
            title = release.name.ifBlank { release.tagName },
            pageUrl = release.htmlUrl,
            apkUrl = apk?.downloadUrl?.takeIf { it.isNotBlank() },
            apkSize = apk?.size?.takeIf { it > 0 },
            publishedAt = release.publishedAt
        )
    }

    /**
     * Определяет результат по ответу сервера.
     *
     * Отдельная чистая функция — её можно проверить без сети.
     */
    internal fun classify(code: Int, body: String, rateLimitRemaining: String?): UpdateCheckResult {
        if (code == HttpURLConnection.HTTP_OK) {
            val release = parseRelease(body)
            if (release != null) return UpdateCheckResult.Found(release)
            // Ответ разобран, но релиза в нём нет: черновик или предварительный выпуск.
            return if (body.trimStart().startsWith("{")) {
                UpdateCheckResult.NoRelease
            } else {
                UpdateCheckResult.Unexpected("непонятный ответ сервера")
            }
        }
        if (code == HTTP_TOO_MANY_REQUESTS || (code == HTTP_FORBIDDEN && isRateLimited(body, rateLimitRemaining))) {
            return UpdateCheckResult.RateLimited
        }
        if (code == HTTP_NOT_FOUND) return UpdateCheckResult.NoRelease
        return UpdateCheckResult.Unexpected("HTTP $code")
    }

    /** Отклонил ли GitHub запрос из-за лимита запросов. */
    private fun isRateLimited(body: String, rateLimitRemaining: String?): Boolean {
        if (rateLimitRemaining == "0") return true
        return body.contains("rate limit", ignoreCase = true) ||
            body.contains("abuse detection", ignoreCase = true)
    }

    companion object {
        const val DEFAULT_REPOSITORY = "lovedreamer26/SK-recipes"
        const val USER_AGENT = "SK-Android"
        private const val TAG = "SkUpdateCheck"
        private const val HEADER_RATE_LIMIT_REMAINING = "X-RateLimit-Remaining"
        private const val HEADER_RATE_LIMIT_RESET = "X-RateLimit-Reset"
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_NOT_FOUND = 404
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 8_000
    }
}
