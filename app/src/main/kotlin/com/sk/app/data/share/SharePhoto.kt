package com.sk.app.data.share

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import java.io.ByteArrayOutputStream
import java.util.Base64
import kotlin.math.max

/**
 * Подготовка фотографии рецепта для передачи в сообщении.
 *
 * В сообщение попадает уменьшенная копия: полноразмерный снимок в Base64
 * превратил бы текст в десятки килобайт. Если фотография не влезает
 * в сообщение, она не отправляется вовсе — рецепт остаётся текстовым.
 */
object SharePhoto {

    /** Максимальный размер стороны уменьшенной копии. */
    const val MAX_SIZE = 480

    /** Качество сжатия. */
    private const val QUALITY = 60

    /** Читает файл и возвращает уменьшенную копию в Base64. */
    fun thumbnailBase64(path: String?): String? {
        if (path.isNullOrBlank()) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
            }
            val source = BitmapFactory.decodeFile(path, options) ?: return null
            val scaled = scale(source)
            val bytes = compress(scaled)
            if (scaled != source) scaled.recycle()
            source.recycle()
            if (bytes.isEmpty()) null else Base64.getEncoder().encodeToString(bytes)
        } catch (_: Exception) {
            null
        }
    }

    /** Шаг уменьшения: всегда выбирается степень двойки. */
    private fun sampleSize(width: Int, height: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (max(w, h) / 2 >= MAX_SIZE) {
            w /= 2
            h /= 2
            sample *= 2
        }
        return sample
    }

    /** Доводит меньшую сторону до предела. */
    private fun scale(source: Bitmap): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= MAX_SIZE) return source
        val ratio = MAX_SIZE.toFloat() / longest
        val width = (source.width * ratio).toInt().coerceAtLeast(1)
        val height = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }

    /** Сжатие в WebP — такой формат понимает приложение на всех версиях Android. */
    private fun compress(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        bitmap.compress(format, QUALITY, out)
        return out.toByteArray()
    }
}
