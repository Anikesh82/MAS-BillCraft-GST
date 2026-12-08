package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Downscales and encodes an optional business logo selected via Android Photo Picker
 * into a compact Base64 PNG string safe for cross-device Firestore sync (< 180 KB)
 * and decodes it back for Compose preview and A4 PDF rendering.
 */
object LogoImageHelper {

    private const val MAX_DIMENSION_PX = 320
    private const val MAX_BASE64_CHARS = 220_000

    fun uriToCompressedBase64(context: Context, uri: Uri): String? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val origW = boundsOpts.outWidth
            val origH = boundsOpts.outHeight
            if (origW <= 0 || origH <= 0) return null

            var sampleSize = 1
            while (max(origW / sampleSize, origH / sampleSize) > MAX_DIMENSION_PX * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val scale = MAX_DIMENSION_PX.toFloat() / max(decoded.width, decoded.height).toFloat()
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                decoded
            }

            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.PNG, 90, out)
            var bytes = out.toByteArray()
            var encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)

            // Fallback to JPEG if PNG is unusually dense
            if (encoded.length > MAX_BASE64_CHARS) {
                out.reset()
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                bytes = out.toByteArray()
                encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            }

            if (scaled !== decoded) decoded.recycle()
            if (encoded.length > MAX_BASE64_CHARS) null else encoded
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }
}
