package com.leanbitlab.ltvl.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.util.LruCache
import com.leanbitlab.ltvl.data.WatchProgram

/** Posters from the TV provider: local content, or an http(s) address that is downloaded (the only use of the network permission). */
class PosterLoader(private val context: Context, private val memory: BitmapMemoryCache, private val maxNanos: Long = 15_000_000_000) {

    private val failed = LruCache<String, Long>(100)

    private fun key(program: WatchProgram, width: Int, height: Int) = "poster_${program.id}_${program.posterUri}_${width}x$height"

    /** The poster if it is still in memory. */
    fun cached(program: WatchProgram, width: Int, height: Int): Bitmap? = memory.get(key(program, width, height))

    /** Blocks. Stops early once [active] is false. A poster that failed is not tried again for 5 minutes. */
    fun load(program: WatchProgram, width: Int, height: Int, active: () -> Boolean = { true }): Bitmap? {
        if (program.posterUri.isEmpty()) return null
        cached(program, width, height)?.let { return it }
        failed.get(program.posterUri)?.let { if (SystemClock.elapsedRealtime() - it < 5 * 60_000) return null }
        return fetch(program, width, height, active)
            .also { if (it == null && active()) failed.put(program.posterUri, SystemClock.elapsedRealtime()) }
    }

    private fun fetch(program: WatchProgram, width: Int, height: Int, active: () -> Boolean): Bitmap? {
        return try {
            val uri = Uri.parse(program.posterUri)
            val remote = uri.scheme == "http" || uri.scheme == "https"
            if (!remote && uri.scheme != "content" && uri.scheme != "android.resource") return null
            val bytes = if (remote) download(program.posterUri, active) ?: return null else null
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
            decode()?.also { memory.put(key(program, width, height), it) }
        } catch (_: Exception) {
            null // another app's file: the card stays plain
        }
    }

    /** Null on any failure, an oversized file or a server that takes too long. */
    private fun download(address: String, active: () -> Boolean): ByteArray? {
        val end = System.nanoTime() + maxNanos
        val conn = openHttp(address, allowHttp = true, until = end) ?: return null
        try {
            return conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (!active() || System.nanoTime() > end) return null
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
