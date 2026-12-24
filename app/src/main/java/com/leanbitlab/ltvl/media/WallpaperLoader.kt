package com.leanbitlab.ltvl.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.util.Calendar

// Day is 06:00-17:59, as in the Flutter app. A missing day/night file falls back to "wallpaper".
internal fun wallpaperName(timeBased: Boolean, hour: Int, exists: (String) -> Boolean): String {
    val timed = if (hour in 6..17) "wallpaper_day" else "wallpaper_night"
    return if (timeBased && exists(timed)) timed else "wallpaper"
}

internal fun sampleSize(width: Int, height: Int, maxWidth: Int = 1920, maxHeight: Int = 1080): Int {
    var sample = 1
    while (width / sample > maxWidth || height / sample > maxHeight) sample *= 2
    return sample
}

/**
 * [load] does blocking I/O: call from Dispatchers.IO.limitedParallelism(2).
 * [release] is safe on the main thread.
 */
class WallpaperLoader(private val dir: File) {
    @Volatile private var cached: Pair<String, Bitmap>? = null
    @Volatile private var generation = 0

    private fun file(timeBased: Boolean, hour: Int) = File(dir, wallpaperName(timeBased, hour) { File(dir, it).isFile })

    private fun key(file: File) = "${file.name}:${file.lastModified()}:${file.length()}"

    fun exists(timeBased: Boolean) = file(timeBased, Calendar.getInstance().get(Calendar.HOUR_OF_DAY)).isFile

    /** The current picture if it is still in memory. Cheap enough for the main thread. */
    fun cached(timeBased: Boolean, hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Bitmap? =
        cached?.takeIf { it.first == key(file(timeBased, hour)) }?.second

    fun load(
        timeBased: Boolean,
        hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): Bitmap? {
        cached(timeBased, hour)?.let { return it }
        val file = file(timeBased, hour)
        if (!file.isFile) return null.also { cached = null }
        val key = key(file)

        val startGeneration = generation
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        val turn = orientation(file)
        options.inSampleSize = if (sideways(turn)) sampleSize(options.outHeight, options.outWidth) else sampleSize(options.outWidth, options.outHeight)
        options.inJustDecodeBounds = false
        options.inPreferredConfig = Bitmap.Config.RGB_565
        // A user's file is never deleted here, even if it fails to decode.
        val bitmap = BitmapFactory.decodeFile(file.path, options)?.upright(turn) ?: return null
        // Do not re-retain if release() ran while decoding.
        if (startGeneration == generation) cached = key to bitmap
        return bitmap
    }

    /** The file that is shown at this hour: changes when day turns to night. */
    fun name(timeBased: Boolean) = file(timeBased, Calendar.getInstance().get(Calendar.HOUR_OF_DAY)).name

    fun release() {
        generation++
        cached = null
    }
}
