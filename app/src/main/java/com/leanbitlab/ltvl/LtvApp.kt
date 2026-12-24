package com.leanbitlab.ltvl

import android.app.Application
import android.content.ComponentCallbacks2
import com.leanbitlab.ltvl.data.LtvDbHelper
import com.leanbitlab.ltvl.data.PrefsStore
import com.leanbitlab.ltvl.media.PosterLoader
import com.leanbitlab.ltvl.media.BitmapMemoryCache
import com.leanbitlab.ltvl.media.IconDiskCache
import com.leanbitlab.ltvl.media.IconLoader
import com.leanbitlab.ltvl.media.WallpaperLoader
import com.leanbitlab.ltvl.system.AppRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi

class LtvApp : Application() {
    val db by lazy { LtvDbHelper(this) }
    /** Set by a restore. Lives here to survive the recreate that follows; if the process dies, the picture just stays. */
    var askBackdrop = false

    val prefs by lazy { PrefsStore(this) }
    val apps by lazy { AppRepository(this, db) { icons.remove(it); iconLoader.forget(it) } }
    val icons by lazy { IconDiskCache(cacheDir) }
    val bitmaps by lazy { BitmapMemoryCache() }
    val iconLoader by lazy { IconLoader(this, bitmaps, icons, prefs) }
    val posters by lazy { PosterLoader(this, bitmaps) }
    @OptIn(ExperimentalCoroutinesApi::class)
    val iconDispatcher = Dispatchers.IO.limitedParallelism(2)
    /** Network waits must not hold up icons and the wallpaper. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val netDispatcher = Dispatchers.IO.limitedParallelism(2)
    /** Slow poster servers must not hold up the weather and updates either. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val posterDispatcher = Dispatchers.IO.limitedParallelism(2)
    /** One writer at a time, so layout edits cannot overwrite each other. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val dbDispatcher = Dispatchers.IO.limitedParallelism(1)
    val wallpaper by lazy { WallpaperLoader(filesDir, cacheDir) }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) evictBitmaps()
        // Kept (about 4 MB) while merely hidden, so the home screen returns with its picture; dropped when memory runs short.
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) wallpaper.release()
    }

    /** Also for the screensaver to call when it starts. */
    fun evictBitmaps() {
        bitmaps.evictAll()
    }
}
