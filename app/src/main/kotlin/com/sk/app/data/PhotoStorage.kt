package com.sk.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File

/**
 * Хранение фотографий блюд внутри приложения.
 * Файл копируется в приватный каталог — ссылка на внешний Uri не пережила бы очистку кэша.
 */
class PhotoStorage(context: Context) {

    private val appContext: Context = context.applicationContext

    private val dir = File(appContext.filesDir, "photos").apply { mkdirs() }

    private companion object {
        /** Максимальная сторона постера после сжатия. */
        const val MAX_POSTER_SIDE = 900

        /** Качество JPEG после сжатия. */
        const val POSTER_QUALITY = 82
    }

    fun saveImage(uri: Uri, recipeKey: Long): String? = try {
        val target = File(dir, "recipe_${recipeKey}_${System.currentTimeMillis()}.jpg")
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        target.absolutePath
    } catch (e: Exception) {
        null
    }

    /** Сохранение обложки каталога: имя файла строится из идентификатора каталога. */
    fun saveImage(uri: Uri, catalogId: String): String? = try {
        val safeKey = catalogId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(40)
        val target = File(dir, "catalog_${safeKey}_${System.currentTimeMillis()}.jpg")
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        target.absolutePath
    } catch (e: Exception) {
        null
    }

    /** Копирует снимок в постоянное хранилище без перекодирования. */
    fun saveReceiptImage(uri: Uri): String? = copyReceiptImage(uri, dir, "receipt_")

    /** Копия для предпросмотра, пока пользователь выбирает фотографию. */
    fun stageReceiptImage(uri: Uri): String? = copyReceiptImage(uri, receiptCaptureDirectory(), "preview_")

    fun receiptCaptureDirectory(): File = File(appContext.cacheDir, "receipt-capture").apply { mkdirs() }

    private fun copyReceiptImage(uri: Uri, destination: File, prefix: String): String? {
        var target: File? = null
        return try {
            val extension = when (appContext.contentResolver.getType(uri)) {
                "image/png" -> ".png"
                "image/webp" -> ".webp"
                "image/heic", "image/heif" -> ".heic"
                "image/gif" -> ".gif"
                else -> uri.lastPathSegment?.substringAfterLast('.', "")
                    ?.lowercase()?.takeIf { it in setOf("png", "webp", "heic", "heif", "gif") }
                    ?.let { ".$it" } ?: ".jpg"
            }
            val file = File.createTempFile(prefix, extension, destination)
            target = file
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) file.absolutePath
            else { file.delete(); null }
        } catch (_: Exception) {
            target?.delete()
            null
        }
    }

    // ------------------------------------------------------------------ постеры

    /**
     * Сохранение постера из галереи телефона.
     *
     * Изображение сжимается: постеры — это картинки, а не фотографии блюд,
     * поэтому полный размер ни к чему.
     */
    fun savePoster(uri: Uri, titleKey: Long): String? {
        val bytes = try {
            appContext.contentResolver.openInputStream(uri)?.use { input -> input.readBytes() }
        } catch (_: Exception) {
            null
        } ?: return null
        return savePosterBytes(bytes, titleKey)
    }

    /** Сохранение постера из готовых байтов — загрузка по ссылке или восстановление копии. */
    fun savePosterBytes(bytes: ByteArray, titleKey: Long): String? {
        val compressed = compressImage(bytes) ?: return null
        val target = File(dir, "poster_${titleKey}_${System.currentTimeMillis()}.jpg")
        return try {
            target.writeBytes(compressed)
            target.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    /** Замена постера: прежний файл удаляется, новый сохраняется. */
    fun replacePoster(oldPath: String?, uri: Uri, titleKey: Long): String? {
        val saved = savePoster(uri, titleKey)
        if (saved != null) delete(oldPath)
        return saved
    }

    /** Замена постера из байтов. */
    fun replacePoster(oldPath: String?, bytes: ByteArray, titleKey: Long): String? {
        val saved = savePosterBytes(bytes, titleKey)
        if (saved != null) delete(oldPath)
        return saved
    }

    /**
     * Сжатие изображения: не длиннее 900 пикселей по большей стороне, JPEG 82.
     *
     * Если сжать не удалось, возвращается исходный массив — лучше крупный
     * постер, чем никакого.
     */
    private fun compressImage(bytes: ByteArray): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxSide / sample > MAX_POSTER_SIDE * 2) sample *= 2

        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null

        val scale = MAX_POSTER_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }

        val output = java.io.ByteArrayOutputStream()
        val ok = scaled.compress(Bitmap.CompressFormat.JPEG, POSTER_QUALITY, output)
        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()
        if (!ok) return null
        return output.toByteArray()
    }

    /**
     * Загрузка изображения по прямой ссылке.
     *
     * Сеть используется только здесь и только по явному действию пользователя:
     * приложение остаётся работоспособным без интернета.
     */
    fun downloadImage(url: String): ByteArray? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
        var connection: java.net.HttpURLConnection? = null
        return try {
            connection = (java.net.URL(trimmed).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                requestMethod = "GET"
            }
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.use { it.readBytes() }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    fun delete(path: String?) {
        if (path.isNullOrBlank()) return
        val file = File(path)
        if (file.parentFile?.absolutePath == dir.absolutePath && file.exists()) {
            file.delete()
        }
    }

    fun exists(path: String?): Boolean = !path.isNullOrBlank() && File(path).exists()

    /** Каталог с фотографиями. */
    fun photoDirectory(): File = dir

    /** Восстановление фотографии из резервной копии. */
    fun restorePhoto(name: String, bytes: ByteArray?): String? {
        if (bytes == null || bytes.isEmpty()) return null
        return try {
            val target = File(dir, name)
            target.writeBytes(bytes)
            target.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Сохранение изображения из архива каталога.
     *
     * Имя файла формируется внутри каталога приложения, поэтому файл не может
     * оказаться за его пределами.
     */
    fun saveBytes(prefix: String, bytes: ByteArray, extension: String): String? {
        if (bytes.isEmpty()) return null
        return try {
            val safeExt = extension.lowercase().let {
                if (it in listOf(".webp", ".jpg", ".jpeg", ".png")) it else ".jpg"
            }
            val target = File(dir, "${prefix}_${System.currentTimeMillis()}$safeExt")
            target.writeBytes(bytes)
            target.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    /** Чтение изображения из файла (для экспорта каталога). */
    fun readBytes(path: String?): ByteArray? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists() || !file.isFile) return null
        return try {
            file.readBytes()
        } catch (_: Exception) {
            null
        }
    }

    /** Имя файла без пути и расширения — ключ для архива. */
    fun fileName(path: String?): String? {
        if (path.isNullOrBlank()) return null
        return File(path).name
    }
}
