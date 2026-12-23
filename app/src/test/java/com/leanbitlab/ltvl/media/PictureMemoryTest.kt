package com.leanbitlab.ltvl.media

import android.graphics.Bitmap
import android.widget.FrameLayout
import android.widget.ImageView
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.ui.dropPictures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PictureMemoryTest {
    private fun picture(width: Int, height: Int) = File.createTempFile("banner", ".jpg").also { file ->
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    @Test
    fun aTallBannerIsShrunkAndUsesHalfTheMemory() {
        val bitmap = IconLoader.decode(picture(600, 5000), Bitmap.Config.RGB_565)!!
        assertTrue("${bitmap.width}x${bitmap.height}", bitmap.height <= 1280)
        assertEquals(bitmap.width * bitmap.height * 2, bitmap.byteCount)
    }

    @Test
    fun aNormalBannerKeepsItsSize() {
        val bitmap = IconLoader.decode(picture(640, 360), Bitmap.Config.RGB_565)!!
        assertEquals(640 to 360, bitmap.width to bitmap.height)
    }

    @Test
    fun hiddenCardsLetGoOfTheirPictures() {
        val row = FrameLayout(RuntimeEnvironment.getApplication())
        val card = ImageView(row.context).apply { id = R.id.image; setImageBitmap(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)) }
        row.addView(FrameLayout(row.context).apply { addView(card) })
        assertNotNull(card.drawable)
        dropPictures(row)
        assertNull(card.drawable)
    }
}
