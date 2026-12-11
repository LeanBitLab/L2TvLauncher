package com.leanbitlab.ltvl.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.leanbitlab.ltvl.data.WatchProgram

/** Local posters only: the app has no network permission, as before. */
class PosterLoader(private val context: Context, private val memory: BitmapMemoryCache) {

    fun load(program: WatchProgram, width: Int, height: Int): Bitmap? {
        if (program.posterUri.isEmpty()) return null
        val key = "poster_${program.id}_${program.posterUri}"
        memory.get(key)?.let { return it }
        return try {
            val uri = Uri.parse(program.posterUri)
            if (uri.scheme != "content" && uri.scheme != "android.resource") return null
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            fun decode() = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            decode()
            options.inSampleSize = 1
            while (options.outWidth / (options.inSampleSize * 2) >= width && options.outHeight / (options.inSampleSize * 2) >= height) {
                options.inSampleSize *= 2
            }
            options.inJustDecodeBounds = false
            decode()?.also { memory.put(key, it) }
        } catch (_: Exception) {
            null // another app's file: the card stays plain
        }
    }
}
