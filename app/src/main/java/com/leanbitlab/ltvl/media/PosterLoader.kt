package com.leanbitlab.ltvl.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.leanbitlab.ltvl.data.WatchProgram

/** Posters from the TV provider: local content, or an http(s) address that is downloaded (the only use of the network permission). */
class PosterLoader(private val context: Context, private val memory: BitmapMemoryCache) {

    fun load(program: WatchProgram, width: Int, height: Int): Bitmap? {
        if (program.posterUri.isEmpty()) return null
        val key = "poster_${program.id}_${program.posterUri}"
        memory.get(key)?.let { return it }
        return try {
            val uri = Uri.parse(program.posterUri)
            val remote = uri.scheme == "http" || uri.scheme == "https"
            if (!remote && uri.scheme != "content" && uri.scheme != "android.resource") return null
            val bytes = if (remote) download(program.posterUri) ?: return null else null
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            fun decode() = if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            else context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            decode()
            options.inSampleSize = 1
            while (options.outWidth / (options.inSampleSize * 2) >= width && options.outHeight / (options.inSampleSize * 2) >= height) {
                options.inSampleSize *= 2
            }
            options.inJustDecodeBounds = false
            options.inPreferredConfig = Bitmap.Config.RGB_565 // half the memory; ignored for pictures with transparency
            decode()?.also { memory.put(key, it) }
        } catch (_: Exception) {
            null // another app's file: the card stays plain
        }
    }

    /** Null on any failure or an oversized file. */
    private fun download(address: String): ByteArray? {
        val conn = openHttp(address) ?: return null
        try {
            return conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > MAX_BYTES) return null
                }
                out.toByteArray()
            }
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val MAX_BYTES = 8 * 1024 * 1024
    }
}
