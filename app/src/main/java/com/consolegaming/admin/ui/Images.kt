package com.consolegaming.admin.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Images are stored as "data:image/jpeg;base64,…" strings in Firestore (free plan friendly). */
object Images {
    private val cache = LruCache<String, ImageBitmap>(40)

    suspend fun decode(key: String, dataUrl: String): ImageBitmap? = withContext(Dispatchers.Default) {
        cache.get(key)?.let { return@withContext it }
        val b64 = dataUrl.substringAfter("base64,", "")
        if (b64.isEmpty()) return@withContext null
        runCatching {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()?.also { cache.put(key, it) }
    }

    /** Shrinks a picked photo to a JPEG data URL under ~700 KB. */
    suspend fun compress(ctx: Context, uri: Uri, maxDim: Int = 1400): String = withContext(Dispatchers.IO) {
        val src: Bitmap = if (android.os.Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, _, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            ctx.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) } ?: throw IllegalStateException("Couldn't read that image")
        }
        var dim = maxDim; var q = 80; var out: ByteArray
        while (true) {
            val s = minOf(1f, dim.toFloat() / maxOf(src.width, src.height))
            val bmp = if (s < 1f) Bitmap.createScaledBitmap(src, (src.width * s).toInt(), (src.height * s).toInt(), true) else src
            val bos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, q, bos)
            out = bos.toByteArray()
            if (out.size < 520_000 || dim < 500) break
            dim = (dim * 0.8).toInt(); q = maxOf(55, q - 6)
        }
        "data:image/jpeg;base64," + Base64.encodeToString(out, Base64.NO_WRAP)
    }
}
