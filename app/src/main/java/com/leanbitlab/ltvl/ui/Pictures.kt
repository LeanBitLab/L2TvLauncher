package com.leanbitlab.ltvl.ui

import android.graphics.Bitmap
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.media.IconLoader
import com.leanbitlab.ltvl.media.replaceFile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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
    val pick = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
    if (!startPicker(pick, REQUEST_BANNER)) failed()
}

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
    val pick = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
    if (!startPicker(pick, REQUEST_PICTURE)) failed()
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
