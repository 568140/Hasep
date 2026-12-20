package com.calculator.vault.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream

data class CompressedImage(
    val mime: String,
    val base64: String,
    val dataUrl: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Int
)

object ImageUtils {
    fun compressUriToBase64(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = 900,
        maxBytes: Int = 260_000
    ): CompressedImage? = runCatching {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        val rawBitmap = input.use { BitmapFactory.decodeStream(it) } ?: return null
        val maxSide = maxOf(rawBitmap.width, rawBitmap.height)
        val scale = if (maxSide > maxDimensionPx) maxDimensionPx.toFloat() / maxSide else 1f
        val targetW = (rawBitmap.width * scale).toInt().coerceAtLeast(1)
        val targetH = (rawBitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true)
        } else rawBitmap

        var quality = 82
        var bytes: ByteArray
        do {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            bytes = out.toByteArray()
            quality -= 10
        } while (bytes.size > maxBytes && quality >= 28)

        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        CompressedImage(
            mime = "image/jpeg",
            base64 = b64,
            dataUrl = "data:image/jpeg;base64,$b64",
            width = scaled.width,
            height = scaled.height,
            sizeBytes = bytes.size
        )
    }.getOrNull()

    fun decodeDataUrlOrBase64(raw: String?): Bitmap? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val clean = if (raw.startsWith("data:")) raw.substringAfter("base64,", "") else raw
            if (clean.isEmpty()) return null
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }
}
