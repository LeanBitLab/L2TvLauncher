package com.leanbitlab.ltvl.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import java.io.File
import java.io.IOException

enum class IconFormat { PNG, WEBP, WEBP_LOSSY, WEBP_LOSSLESS }

fun iconFormat(sdk: Int, banner: Boolean, hasAlpha: Boolean): IconFormat = when {
    sdk >= 30 -> if (banner) IconFormat.WEBP_LOSSY else IconFormat.WEBP_LOSSLESS
    sdk >= 22 -> IconFormat.WEBP
    else -> if (hasAlpha) IconFormat.PNG else IconFormat.WEBP
}

// Package names may contain '_', so a plain prefix match would hit other packages.
internal fun isEntryOf(fileName: String, packageName: String): Boolean =
    Regex(Regex.escape(packageName) + "_\\d+(_banner)?").matches(fileName)

/**
 * Icons and banners in cacheDir/icons. Every call does blocking I/O: call from
 * Dispatchers.IO.limitedParallelism(2).
 */
class IconDiskCache(cacheDir: File, private val maxBytes: Long = 32L * 1024 * 1024) {
    private val dir = File(cacheDir, "icons")

    fun get(packageName: String, versionCode: Long, banner: Boolean = false): Bitmap? {
        val file = file(packageName, versionCode, banner)
        if (!file.isFile) return null
        // The decoder ignores RGB_565 for images with alpha; icons never ask for it.
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = if (banner) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.path, options) ?: run { file.delete(); null }
    }

    fun put(packageName: String, versionCode: Long, bitmap: Bitmap, banner: Boolean = false) {
        if (!dir.isDirectory && !dir.mkdirs()) return
        val target = file(packageName, versionCode, banner)
        var temp: File? = null
        try {
            temp = File.createTempFile("put", ".tmp", dir)
            val written = temp.outputStream().use {
                bitmap.compress(compressFormat(banner, bitmap.hasAlpha()), if (banner) 90 else 100, it)
            }
            if (written && temp.renameTo(target)) {
                val current = "${packageName}_$versionCode"
                delete { isEntryOf(it, packageName) && it != current && it != "${current}_banner" }
                prune()
            }
        } catch (_: IOException) {
            // A full disk only costs a cache entry; the caller still has the bitmap.
        } finally {
            temp?.delete()
        }
    }

    fun remove(packageName: String) = delete { isEntryOf(it, packageName) }

    private fun file(packageName: String, versionCode: Long, banner: Boolean) =
        File(dir, "${packageName}_$versionCode" + if (banner) "_banner" else "")

    private fun delete(match: (String) -> Boolean) {
        dir.listFiles()?.forEach { if (match(it.name)) it.delete() }
    }

    private fun prune() {
        val staleTemp = System.currentTimeMillis() - 60_000
        // Recent temp files belong to a put still running on the other thread.
        val files = dir.listFiles()
            ?.filter { !it.name.endsWith(".tmp") || it.lastModified() < staleTemp }
            ?.map { Triple(it, it.lastModified(), it.length()) }
            ?.sortedBy { it.second } ?: return
        var total = files.sumOf { it.third }
        for ((file, _, size) in files) {
            if (total <= maxBytes) break
            if (file.delete()) total -= size
        }
    }

    @Suppress("DEPRECATION", "NewApi") // iconFormat only returns the new values on API 30+
    private fun compressFormat(banner: Boolean, hasAlpha: Boolean) =
        when (iconFormat(Build.VERSION.SDK_INT, banner, hasAlpha)) {
            IconFormat.PNG -> Bitmap.CompressFormat.PNG
            IconFormat.WEBP -> Bitmap.CompressFormat.WEBP
            IconFormat.WEBP_LOSSY -> Bitmap.CompressFormat.WEBP_LOSSY
            IconFormat.WEBP_LOSSLESS -> Bitmap.CompressFormat.WEBP_LOSSLESS
        }
}
