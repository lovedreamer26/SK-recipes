package com.sk.app.data.backup

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class BackupArchiveIoTest {
    @Test fun fileNamesRejectTraversalAndNul() {
        assertTrue(BackupArchiveIo.safePhotoName("фото.jpg"))
        listOf("", ".", "..", "../file", "a/b", "a\\b", "a\u0000b").forEach {
            assertFalse(BackupArchiveIo.safePhotoName(it))
        }
        assertTrue(BackupArchiveIo.safeRecoveryName("auto_before_restore_123.skbackup"))
        assertTrue(BackupArchiveIo.safeRecoveryName("auto_before_restore_123_12345678-1234-1234-1234-123456789012.skbackup"))
        assertFalse(BackupArchiveIo.safeRecoveryName("../auto_before_restore_123.skbackup"))
    }

    @Test fun copiesAndLimitsBytes() {
        val file = File.createTempFile("archive-test", ".zip")
        try {
            val payload = ByteArray(150_000) { (it % 239).toByte() }
            ZipOutputStream(file.outputStream()).use {
                it.putNextEntry(ZipEntry("fixture")); it.write(payload); it.closeEntry()
            }
            ZipFile(file).use { zip ->
                assertEquals(setOf("fixture"), BackupArchiveIo.names(zip))
                val output = ByteArrayOutputStream()
                BackupArchiveIo.copyChecked(zip, zip.getEntry("fixture"), output)
                assertArrayEquals(payload, output.toByteArray())
                assertTrue(runCatching { BackupArchiveIo.copyChecked(zip, zip.getEntry("fixture"), ByteArrayOutputStream(), 100) }.isFailure)
            }
        } finally { file.delete() }
    }

    @Test fun tamperedCrcFailsValidation() {
        val file = File.createTempFile("archive-test", ".zip")
        try {
            ZipOutputStream(file.outputStream()).use {
                it.putNextEntry(ZipEntry("fixture")); it.write("example".toByteArray()); it.closeEntry()
            }
            // Change the central directory CRC, retaining a syntactically valid ZIP.
            val bytes = file.readBytes()
            val index = (0..bytes.size - 16).first {
                bytes[it] == 0x50.toByte() && bytes[it + 1] == 0x4b.toByte() &&
                    bytes[it + 2] == 0x01.toByte() && bytes[it + 3] == 0x02.toByte()
            }
            bytes[index + 16] = (bytes[index + 16].toInt() xor 1).toByte()
            file.writeBytes(bytes)
            assertTrue(runCatching {
                ZipFile(file).use { zip -> BackupArchiveIo.copyChecked(zip, zip.getEntry("fixture"), ByteArrayOutputStream()) }
            }.isFailure)
        } finally { file.delete() }
    }
}
