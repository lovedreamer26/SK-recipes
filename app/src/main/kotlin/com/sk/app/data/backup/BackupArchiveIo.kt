package com.sk.app.data.backup

import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/** No Android dependencies: validate metadata and stream large archive members safely. */
internal object BackupArchiveIo {
    fun safePhotoName(name: String): Boolean =
        name.isNotBlank() && name != "." && name != ".." && '/' !in name && '\\' !in name &&
            '\u0000' !in name && name.length <= 255

    fun safeRecoveryName(name: String): Boolean =
        name.matches(Regex("auto_before_restore_[0-9]+(?:_[0-9a-f-]{36})?[.]skbackup"))

    fun names(zip: ZipFile): Set<String> {
        val names = zip.entries().asSequence().filterNot { it.isDirectory }.map { it.name }.toList()
        require(names.size == names.toSet().size) { "Повторяющиеся имена файлов архива" }
        return names.toSet()
    }

    fun copyChecked(zip: ZipFile, entry: ZipEntry?, output: OutputStream, limit: Long = Long.MAX_VALUE) {
        requireNotNull(entry) { "В архиве отсутствует файл" }
        require(entry.size in 0..limit) { "Недопустимый размер файла архива" }
        val crc = CRC32()
        var size = 0L
        zip.getInputStream(entry).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (n == 0) continue
                require(n.toLong() <= entry.size - size) { "Повреждён размер файла архива" }
                size += n
                crc.update(buffer, 0, n)
                output.write(buffer, 0, n)
            }
        }
        require(size == entry.size && crc.value == entry.crc) { "Нарушена целостность файла архива: ${entry.name}" }
    }
}
