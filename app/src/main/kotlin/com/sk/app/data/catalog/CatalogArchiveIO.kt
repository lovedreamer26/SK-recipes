package com.sk.app.data.catalog

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Чтение и запись архива каталога (ZIP с манифестом, каталогом и изображениями).
 *
 * Импорт защищён: допускаются только известные имена файлов, проверяется размер
 * архива и каждого изображения, изображения проверяются по сигнатуре файла,
 * а путь записи не может выйти за пределы каталога приложения.
 */
object CatalogArchiveIO {

    private val IMAGE_EXTENSIONS = listOf(".webp", ".jpg", ".jpeg", ".png")

    /** Записывает каталог в ZIP-файл. */
    fun write(
        target: File,
        manifest: ArchiveManifest,
        catalog: ArchiveCatalog,
        recipes: List<ArchiveRecipe>,
        photos: Map<String, ByteArray>
    ) {
        target.parentFile?.mkdirs()
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(CatalogArchiveFormat.MANIFEST_NAME))
            zip.write(CatalogArchiveFormat.json.encodeToString(ArchiveManifest.serializer(), manifest).toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry(CatalogArchiveFormat.CATALOG_NAME))
            zip.write(encodeCatalog(catalog, recipes).toByteArray())
            zip.closeEntry()

            photos.forEach { (path, bytes) ->
                val safe = normalizeEntryName(path)
                if (safe == null) return@forEach
                zip.putNextEntry(ZipEntry(safe))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    /** JSON каталога с рецептами — тот же формат, что и во встроенной библиотеке. */
    fun encodeCatalog(catalog: ArchiveCatalog, recipes: List<ArchiveRecipe>): String =
        CatalogArchiveFormat.json.encodeToString(
            ArchivePayload.serializer(),
            ArchivePayload(catalog = catalog, recipes = recipes)
        )

    /** Читает архив и проверяет его безопасность. */
    fun read(source: File): CatalogArchiveContent {
        if (!source.exists() || !source.isFile) {
            throw CatalogArchiveException("Файл не найден")
        }
        if (source.length() > CatalogArchiveFormat.MAX_ARCHIVE_BYTES) {
            throw CatalogArchiveException(
                "Файл слишком большой (${source.length() / 1024 / 1024} МБ)"
            )
        }
        return source.inputStream().buffered().use { read(it) }
    }

    /** Читает архив из потока и проверяет его безопасность. */
    fun read(input: InputStream): CatalogArchiveContent {
        val entries = LinkedHashMap<String, ByteArray>()
        var total = 0L
        var count = 0

        ZipInputStream(input).use { zip ->
            while (true) {
                val entry: ZipEntry = zip.nextEntry ?: break
                count++
                if (count > CatalogArchiveFormat.MAX_ENTRIES) {
                    throw CatalogArchiveException("Слишком много файлов в архиве")
                }
                val name = normalizeEntryName(entry.name)
                    ?: throw CatalogArchiveException("Небезопасное имя файла в архиве: ${entry.name}")
                if (entry.isDirectory) {
                    zip.closeEntry()
                    continue
                }
                if (name.startsWith(CatalogArchiveFormat.PHOTOS_DIR)) {
                    if (entries.size >= CatalogArchiveFormat.MAX_PHOTOS + 2) {
                        throw CatalogArchiveException("Слишком много изображений в архиве")
                    }
                }
                val bytes = readEntry(zip, name) { limit ->
                    if (name.startsWith(CatalogArchiveFormat.PHOTOS_DIR) &&
                        limit > CatalogArchiveFormat.MAX_PHOTO_BYTES
                    ) {
                        throw CatalogArchiveException("Изображение «$name» слишком большое")
                    }
                }
                total += bytes.size
                if (total > CatalogArchiveFormat.MAX_ARCHIVE_BYTES) {
                    throw CatalogArchiveException("Файл слишком большой")
                }
                entries[name] = bytes
                zip.closeEntry()
            }
        }

        val manifestJson = entries[CatalogArchiveFormat.MANIFEST_NAME]
            ?: throw CatalogArchiveException("В архиве нет манифеста")
        val catalogJson = entries[CatalogArchiveFormat.CATALOG_NAME]
            ?: throw CatalogArchiveException("В архиве нет каталога")

        val manifest = CatalogArchiveCodec.parseManifest(manifestJson.toString(Charsets.UTF_8))
        val (catalog, recipes) =
            CatalogArchiveCodec.parseCatalog(catalogJson.toString(Charsets.UTF_8))

        val photos = LinkedHashMap<String, ByteArray>()
        entries.forEach { (name, bytes) ->
            if (!name.startsWith(CatalogArchiveFormat.PHOTOS_DIR)) return@forEach
            if (!isAllowedImage(name)) {
                throw CatalogArchiveException("Недопустимый формат изображения: $name")
            }
            if (!looksLikeImage(bytes)) {
                throw CatalogArchiveException("Файл «$name» не является изображением")
            }
            photos[name] = bytes
        }

        return CatalogArchiveContent(manifest, catalog, recipes, photos)
    }

    private inline fun readEntry(zip: ZipInputStream, name: String, check: (Long) -> Unit): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = zip.read(chunk)
            if (read < 0) break
            total += read
            check(total)
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }

    /**
     * Приводит имя файла к безопасному виду.
     *
     * Возвращает null, если имя может выйти за пределы каталога распаковки
     * (абсолютный путь, «..», обратные слеши, буква диска).
     */
    fun normalizeEntryName(raw: String): String? {
        val name = raw.trim()
        if (name.isEmpty()) return null
        if (name.contains('\\')) return null
        if (name.startsWith("/")) return null
        if (name.contains(":")) return null
        val parts = name.split('/')
        if (parts.any { it == ".." }) return null
        if (parts.any { it == "." }) return null
        val allowed = name == CatalogArchiveFormat.MANIFEST_NAME ||
            name == CatalogArchiveFormat.CATALOG_NAME ||
            name.startsWith(CatalogArchiveFormat.PHOTOS_DIR)
        if (!allowed) return null
        if (name.count { it == '/' } > 3) return null
        return name
    }

    private fun isAllowedImage(name: String): Boolean {
        val lower = name.lowercase()
        return IMAGE_EXTENSIONS.any { lower.endsWith(it) }
    }

    /** Проверка сигнатуры изображения: WEBP, JPEG или PNG. */
    fun looksLikeImage(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        // RIFF....WEBP
        if (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) return true
        // JPEG: FF D8 FF
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
            return true
        }
        // PNG: 89 50 4E 47
        if (bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'N'.code.toByte() && bytes[3] == 'G'.code.toByte()
        ) return true
        return false
    }

    /** Сборка архива из готовых файлов (используется при экспорте каталога). */
    fun writeTo(
        out: OutputStream,
        manifest: ArchiveManifest,
        catalog: ArchiveCatalog,
        recipes: List<ArchiveRecipe>,
        photos: Map<String, ByteArray>
    ) {
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(CatalogArchiveFormat.MANIFEST_NAME))
            zip.write(
                CatalogArchiveFormat.json.encodeToString(ArchiveManifest.serializer(), manifest)
                    .toByteArray()
            )
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(CatalogArchiveFormat.CATALOG_NAME))
            zip.write(encodeCatalog(catalog, recipes).toByteArray())
            zip.closeEntry()
            photos.forEach { (path, bytes) ->
                val safe = normalizeEntryName(path) ?: return@forEach
                zip.putNextEntry(ZipEntry(safe))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }
}
