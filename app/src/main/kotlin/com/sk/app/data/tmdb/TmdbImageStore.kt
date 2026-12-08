package com.sk.app.data.tmdb

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Хранилище картинок TMDB.
 *
 * Постеры и фоны скачиваются один раз и остаются в файлах приложения:
 * так карточки открываются без сети. Файлы именуются по адресу, поэтому
 * повторная загрузка не происходит.
 */
class TmdbImageStore(context: Context) {

    private val dir = File(context.applicationContext.filesDir, "tmdb_images").apply { mkdirs() }

    /**
     * Возвращает локальный файл картинки, скачивая его при необходимости.
     *
     * @param url полный адрес картинки TMDB.
     * @param maxWidth максимальная ширина: большие картинки не нужны.
     */
    suspend fun image(url: String?, maxWidth: Int = 500): File? = withContext(Dispatchers.IO) {
        if (url.isNullOrBlank()) return@withContext null
        val target = File(dir, fileName(url))
        if (target.exists() && target.length() > 0) return@withContext target

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("User-Agent", "SK-Android/1.7.0")
            }
            if (connection.responseCode !in 200..299) return@withContext null
            val bytes = connection.inputStream.use { it.readBytes() }
            if (bytes.isEmpty()) return@withContext null
            val temporary = File(dir, "${fileName(url)}.part")
            temporary.writeBytes(bytes)
            if (!temporary.renameTo(target)) {
                temporary.copyTo(target, overwrite = true)
                temporary.delete()
            }
            target
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    /** Удаление всех картинок — освобождение места. */
    suspend fun clear(): Int = withContext(Dispatchers.IO) {
        val files = dir.listFiles() ?: return@withContext 0
        files.count { it.delete() }
    }

    /** Размер хранилища картинок, байт. */
    suspend fun size(): Long = withContext(Dispatchers.IO) {
        dir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    /** Имя файла по адресу: адрес не должен попасть в имя файла как есть. */
    private fun fileName(url: String): String {
        val hash = url.hashCode().toUInt().toString(16)
        val extension = url.substringAfterLast('.', "").take(3).takeIf { it.isNotBlank() } ?: "jpg"
        return "img_$hash.$extension"
    }
}
