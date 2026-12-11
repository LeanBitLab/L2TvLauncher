package com.leanbitlab.ltvL

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class HomeFixServiceTest {
    @Test
    fun homeOpensTheLauncherAndOtherKeysPass() {
        val service = Robolectric.setupService(LauncherAccessibilityService::class.java)
        val press = LauncherAccessibilityService::class.java
            .getDeclaredMethod("onKeyEvent", KeyEvent::class.java).apply { isAccessible = true }
        fun send(action: Int, code: Int) = press.invoke(service, KeyEvent(action, code)) as Boolean

        assertEquals(false, send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        assertNull(shadowOf(service).nextStartedActivity)
        assertTrue(send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_HOME))
        assertTrue(send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_HOME))
        assertEquals("com.leanbitlab.ltvl.ui.LauncherActivity", shadowOf(service).nextStartedActivity.component?.className)
        assertNull(shadowOf(service).nextStartedActivity) // the release does not open it twice
    }
}
