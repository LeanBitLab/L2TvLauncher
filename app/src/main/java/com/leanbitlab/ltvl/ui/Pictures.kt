package com.leanbitlab.ltvl.ui

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.media.MediaScannerConnection
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import android.view.View
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.media.IconLoader
import com.leanbitlab.ltvl.media.replaceFile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

// Picking the wallpaper and the banners from the home screen.

/** A gradient replaces any picture, which would otherwise stay on top of it. */
fun LauncherActivity.setBackdrop(id: String) {
    File(filesDir, "wallpaper").delete() // the day and night pictures stay for when that mode is turned on again
    app.prefs.gradientId = id
    app.prefs.timeBasedWallpaper = false
    app.wallpaper.release()
    loadWallpaper()
}

fun LauncherActivity.pickBanner(packageName: String) {
    bannerFor = packageName
    listPictures(REQUEST_BANNER)
}

/** The file picker of the TV, for a picture that our own list cannot show. */
fun LauncherActivity.pickFile(request: Int) =
    startPicker(Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), request)

/** Opens a file picker. False if the TV has none, or only the stand-in of Android TV, which shows an error and returns nothing. */
fun LauncherActivity.startPicker(pick: Intent, request: Int): Boolean {
    if (pick.resolveActivity(packageManager)?.packageName.orEmpty().endsWith(".frameworkpackagestubs")) return false
    return try {
        @Suppress("DEPRECATION")
        startActivityForResult(pick, request)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

/** Blocks. Copies the picked picture to [to], and throws if it cannot be shown. */
private fun LauncherActivity.copyPicture(uri: Uri, to: File): Bitmap {
    (contentResolver.openInputStream(uri) ?: throw java.io.IOException("Cannot open"))
        .use { input -> to.outputStream().use { input.copyTo(it) } }
    return IconLoader.decode(to) ?: throw java.io.IOException("Not an image")
}

fun LauncherActivity.setBanner(packageName: String, uri: Uri) {
    scope.launch {
        val saved = withContext(app.iconDispatcher) {
            runCatching {
                val target = File(filesDir, "custom_banner_${packageName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.png")
                replaceFile(target, cacheDir) { part ->
                    val bitmap = copyPicture(uri, part)
                    check(part.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) })
                }
                app.prefs.setCustomBanner(packageName, target.path)
            }
        }
        if (saved.isFailure) failed() else bannersChanged(packageName)
    }
}

fun LauncherActivity.hasCustomBanner(packageName: String) = app.prefs.customBanner(packageName) != null

fun LauncherActivity.clearBanner(packageName: String) {
    // Only our own copy: the stored path is a setting, never trusted to point elsewhere.
    app.prefs.customBanner(packageName)?.let { File(it).takeIf { f -> f.canonicalFile.parentFile == filesDir.canonicalFile }?.delete() }
    app.prefs.setCustomBanner(packageName, null)
    bannersChanged(packageName)
}

private fun LauncherActivity.bannersChanged(packageName: String) {
    app.iconLoader.forget(packageName)
    restyle() // rebinds every card
}

fun LauncherActivity.pickPicture(target: String) {
    pictureTarget = target
    listPictures(REQUEST_PICTURE)
}

fun LauncherActivity.setPicture(uri: Uri) {
    val target = pictureTarget
    scope.launch {
        val result = withContext(app.iconDispatcher) {
            runCatching { replaceFile(File(filesDir, target), cacheDir) { copyPicture(uri, it).recycle() } }
        }
        if (result.isFailure) { failed(); return@launch } // the old picture and mode stay
        if (target == "wallpaper") app.prefs.timeBasedWallpaper = false
        app.wallpaper.release()
        loadWallpaper()
    }
}

private const val PICTURES_IN_PAGE = PICTURES_IN_ROW * PICTURE_ROWS

private val PICTURE_TYPES = setOf("jpg", "jpeg", "png", "webp")

private val PICTURES_PERMISSION =
    if (Build.VERSION.SDK_INT >= 33) "android.permission.READ_MEDIA_IMAGES" else "android.permission.READ_EXTERNAL_STORAGE"

/** The pictures in Android's own index, newest first, from number [from] on. It covers the shared storage and most USB sticks. */
fun LauncherActivity.listPictures(request: Int, from: Int = 0, turn: Boolean = false) {
    if (ContextCompat.checkSelfPermission(this, PICTURES_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
        if (Build.VERSION.SDK_INT >= 23) askPermission(PICTURES_PERMISSION, request)
        return
    }
    picturesJob?.cancel()
    picturesJob = scope.launch {
        val found = withContext(app.iconDispatcher) {
            if (!turn) indexPictures()
            queryPictures(from)
        }
        if (turn && !showsPictures) return@launch // left meanwhile
        if (found.isEmpty()) {
            if (from > 0) listPictures(request) // deleted meanwhile
            else if (!pickFile(request)) Toast.makeText(this@listPictures, R.string.no_pictures, Toast.LENGTH_LONG).show()
            return@launch
        }
        val shown = found.take(PICTURES_IN_PAGE)
        val thumbs = shown.map { Thumb() }
        fun page(first: Int) = { listPictures(request, first, turn = true) }
        drawerPage { root ->
            pictures(
                thumbs.zip(shown) { thumb, (_, name) -> thumb to name },
                page(maxOf(0, from - PICTURES_IN_PAGE)).takeIf { from > 0 },
                page(from + PICTURES_IN_PAGE).takeIf { found.size > shown.size },
                root,
            ) { usePicture(request, shown[it].first) }
        }
        val height = (PICTURE_HEIGHT * resources.displayMetrics.density).toInt()
        val size = Size(height * 16 / 9, height)
        for ((thumb, picture) in thumbs.zip(shown)) {
            if ((thumb.callback as? View)?.isShown != true) break // the page was closed
            thumb.picture = withContext(app.iconDispatcher) { thumbnail(picture.first, size) }
        }
    }
}

fun LauncherActivity.usePicture(request: Int, uri: Uri) {
    if (request == REQUEST_BANNER) bannerFor?.let { setBanner(it, uri) } else setPicture(uri)
}

/**
 * Blocks. Before Android 11 a file copied over adb, the network or by some file managers is missing from the index until a restart.
 * shortcut: Android 10 does not let an app list these folders, so there it still takes the restart.
 */
@Suppress("DEPRECATION") // the replacements start with Android 10
private fun LauncherActivity.indexPictures() {
    if (Build.VERSION.SDK_INT >= 29) return
    val known = contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media.DATA), null, null, null)
        ?.use { rows -> generateSequence { if (rows.moveToNext()) rows.getString(0).orEmpty() else null }.toSet() }.orEmpty()
    val missing = unindexedPictures(Environment.getExternalStorageDirectory(), known)
    if (missing.isEmpty()) return
    val left = CountDownLatch(missing.size)
    MediaScannerConnection.scanFile(this, missing.toTypedArray(), null) { _, _ -> left.countDown() }
    left.await(5, TimeUnit.SECONDS) // the rest shows up the next time
}

/** Pictures in [storage] and two folders down (Download, DCIM/Camera), without the folders Android or the user keeps out of galleries. */
internal fun unindexedPictures(storage: File, known: Set<String>): List<String> = storage.walkTopDown().maxDepth(3)
    .onEnter { it == storage || it.name != "Android" && !it.name.startsWith(".") && !File(it, ".nomedia").exists() }
    .filter { it.extension.lowercase(Locale.ROOT) in PICTURE_TYPES && !it.name.startsWith(".") && it.path !in known && it.isFile }
    .map { it.path }.take(200).toList()

/** Blocks. One more than a page, if there are more. */
private fun LauncherActivity.queryPictures(from: Int): List<Pair<Uri, String>> {
    val all = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val columns = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME)
    val newest = "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC"
    return contentResolver.query(all, columns, null, null, newest)?.use { rows ->
        (from..from + PICTURES_IN_PAGE).filter(rows::moveToPosition)
            .map { rows.moveToPosition(it); ContentUris.withAppendedId(all, rows.getLong(0)) to rows.getString(1).orEmpty() }
    }.orEmpty()
}

/** Blocks. Null if Android cannot make one: the box then stays grey. */
@Suppress("DEPRECATION")
private fun LauncherActivity.thumbnail(uri: Uri, size: Size): Bitmap? = try {
    val picture = if (Build.VERSION.SDK_INT >= 29) contentResolver.loadThumbnail(uri, Size(size.width, size.width), null) // square: an upright picture is cropped
    else MediaStore.Images.Thumbnails.getThumbnail(contentResolver, ContentUris.parseId(uri), MediaStore.Images.Thumbnails.MINI_KIND, null)
    ThumbnailUtils.extractThumbnail(picture, size.width, size.height, ThumbnailUtils.OPTIONS_RECYCLE_INPUT)
} catch (e: java.io.IOException) {
    Log.w("Pictures", "No thumbnail for $uri", e)
    null
}

/** A grey box until [picture] is there. */
private class Thumb : ColorDrawable(0x33FFFFFF) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    var picture: Bitmap? = null
        set(value) { field = value; invalidateSelf() }

    override fun draw(canvas: Canvas) {
        val shown = picture
        if (shown == null) super.draw(canvas) else canvas.drawBitmap(shown, null, bounds, paint)
    }
}
