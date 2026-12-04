package com.sk.app.data.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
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
) {

    private val json = Json { ignoreUnknownKeys = true }

    /** Последний опубликованный релиз или null, если узнать не удалось. */
    suspend fun latestRelease(): ReleaseInfo? = withContext(Dispatchers.IO) {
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
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseRelease(text)
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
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

    companion object {
        const val DEFAULT_REPOSITORY = "lovedreamer26/SK-recipes"
        const val USER_AGENT = "SK-Android"
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 8_000
    }
}
