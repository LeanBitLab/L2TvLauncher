package com.leanbitlab.ltvl.media

import android.graphics.Bitmap
import android.util.LruCache

/** Sized in bytes. Evicted bitmaps are never recycled: views may still be drawing them. */
class BitmapMemoryCache(
    maxBytes: Int = (Runtime.getRuntime().maxMemory() / 10).toInt()
) : LruCache<String, Bitmap>(maxBytes) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
}
