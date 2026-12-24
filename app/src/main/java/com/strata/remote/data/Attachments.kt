package com.strata.remote.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import java.io.ByteArrayOutputStream

/**
 * Reads what the user picked into [Attachment] objects, off the main thread.
 * Photos are downscaled and re-encoded as JPEG before going on the wire: a raw
 * 12 MP camera shot would otherwise become a ~10 MB base64 blob that most
 * vision models never see anyway. Text files are capped and checked for text-ness.
 */
object Attachments {

    const val MAX_IMAGES = 4
    const val MAX_TEXT_FILES = 6
    private const val MAX_IMAGE_BYTES = 20L * 1024 * 1024
    private const val MAX_TEXT_BYTES = 100 * 1024
    private const val MAX_DIM = 1600
    private const val JPEG_QUALITY = 85

    /** One failure per pick: shown in the chat as the error line, never thrown. */
    sealed interface Result {
        data class Ok(val attachment: Attachment) : Result
        data class Fail(val name: String, val reason: String) : Result
    }

    fun displayName(context: Context, uri: Uri): String {
        val fromCursor = runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            }
        }.getOrNull()
        return fromCursor ?: uri.lastPathSegment?.substringAfterLast('/') ?: "attachment"
    }

    /** Photo -> downscaled JPEG data: URL. Call off the main thread. */
    fun readImage(context: Context, uri: Uri): Result {
        val name = displayName(context, uri)
        return try {
            val size = context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1
            if (size > MAX_IMAGE_BYTES) {
                return Result.Fail(name, "immagine troppo grande (max 20 MB)")
            }
            // First pass: just the bounds, to pick a safe sample size.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0) return Result.Fail(name, "formato immagine non riconosciuto")
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= MAX_DIM || bounds.outHeight / (sample * 2) >= MAX_DIM) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return Result.Fail(name, "immagine non leggibile")
            var bitmap: Bitmap = decoded
            if (decoded.width > MAX_DIM || decoded.height > MAX_DIM) {
                val scale = MAX_DIM.toFloat() / maxOf(decoded.width, decoded.height)
                bitmap = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
                if (bitmap !== decoded) decoded.recycle()
            }
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            if (bitmap !== decoded) bitmap.recycle()
            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            Result.Ok(Attachment(kind = "image", name = name, data = "data:image/jpeg;base64,$b64"))
        } catch (e: Exception) {
            Result.Fail(name, e.message ?: "immagine non leggibile")
        }
    }

    /** Text/code file -> content inlined in the prompt. Call off the main thread. */
    fun readTextFile(context: Context, uri: Uri): Result {
        val name = displayName(context, uri)
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val buffer = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = stream.read(chunk)
                    if (read < 0) break
                    total += read
                    if (total > MAX_TEXT_BYTES) {
                        return Result.Fail(name, "file troppo grande (max ${MAX_TEXT_BYTES / 1024} KB)")
                    }
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: return Result.Fail(name, "file non leggibile")
            if (bytes.isEmpty()) return Result.Fail(name, "file vuoto")
            val text = String(bytes, Charsets.UTF_8)
            val suspicious = text.count { it == '\uFFFD' }
            if (suspicious > 16 || text.any { it == '\u0000' }) {
                return Result.Fail(name, "non sembra un file di testo")
            }
            Result.Ok(Attachment(kind = "text", name = name, data = text))
        } catch (e: Exception) {
            Result.Fail(name, e.message ?: "file non leggibile")
        }
    }
}