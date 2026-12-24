package com.leanbitlab.ltvL

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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

    private val app = RuntimeEnvironment.getApplication()

    private fun connect() = Robolectric.setupService(LauncherAccessibilityService::class.java).also {
        LauncherAccessibilityService::class.java.getDeclaredMethod("onServiceConnected").apply { isAccessible = true }.invoke(it)
    }

    /** Presses the key and returns how many times Back has been sent so far. */
    private fun LauncherAccessibilityService.backsAfter(code: Int): Int {
        LauncherAccessibilityService::class.java.getDeclaredMethod("onKeyEvent", KeyEvent::class.java)
            .apply { isAccessible = true }.invoke(this, KeyEvent(KeyEvent.ACTION_DOWN, code))
        return shadowOf(this).globalActionsPerformed.count { it == AccessibilityService.GLOBAL_ACTION_BACK }
    }

    private fun boot(count: Int) = Settings.Global.putInt(app.contentResolver, "boot_count", count)

    private fun dream(action: String) {
        app.sendBroadcast(Intent(action))
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun aServiceRestartedDuringAScreensaverStillClosesIt() {
        boot(5)
        connect().also { dream(Intent.ACTION_DREAMING_STARTED) }.onUnbind(null)
        val restarted = connect()
        assertEquals(1, restarted.backsAfter(KeyEvent.KEYCODE_HOME))
        assertEquals(1, restarted.backsAfter(KeyEvent.KEYCODE_HOME)) // no stray Back once it has been used
    }

    @Test
    fun aScreensaverThatIsOverSendsNoBack() {
        boot(5)
        val first = connect()
        dream(Intent.ACTION_DREAMING_STARTED)
        first.onUnbind(null)
        val otherKeyFirst = connect()
        assertEquals(0, otherKeyFirst.backsAfter(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(0, otherKeyFirst.backsAfter(KeyEvent.KEYCODE_HOME))
        otherKeyFirst.onUnbind(null)

        boot(6) // unplugged during the screensaver
        val rebooted = connect()
        assertEquals(0, rebooted.backsAfter(KeyEvent.KEYCODE_HOME))
        dream(Intent.ACTION_DREAMING_STARTED)
        dream(Intent.ACTION_DREAMING_STOPPED)
        rebooted.onUnbind(null)
        assertEquals(0, connect().backsAfter(KeyEvent.KEYCODE_HOME))
    }
}
