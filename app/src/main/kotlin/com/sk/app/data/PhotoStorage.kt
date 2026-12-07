package com.sk.app.data

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * Хранение фотографий блюд внутри приложения.
 * Файл копируется в приватный каталог — ссылка на внешний Uri не пережила бы очистку кэша.
 */
class PhotoStorage(context: Context) {

    private val appContext: Context = context.applicationContext

    private val dir = File(appContext.filesDir, "photos").apply { mkdirs() }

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

    /** Сохранение фотографии чека: имя файла строится из идентификатора чека. */
    fun saveReceiptImage(uri: Uri, receiptKey: Long): String? = try {
        val target = File(dir, "receipt_${receiptKey}_${System.currentTimeMillis()}.jpg")
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        target.absolutePath
    } catch (e: Exception) {
        null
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
