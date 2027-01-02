package com.leanbitlab.ltvl.ui

import android.content.Intent
import android.os.Looper
import android.os.UserManager
import com.leanbitlab.ltvl.LtvApp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = LtvApp::class)
class WaitingActivityTest {
    private val app = RuntimeEnvironment.getApplication()

    private fun start(unlocked: Boolean) = shadowOf(app.getSystemService(UserManager::class.java)).setUserUnlocked(unlocked)
        .let { Robolectric.buildActivity(WaitingActivity::class.java).create().get() }

    @Test
    fun itStaysUntilTheStorageIsUnlocked() {
        val activity = start(unlocked = false)
        assertFalse(activity.isFinishing)
        app.sendBroadcast(Intent(Intent.ACTION_USER_UNLOCKED))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.isFinishing)
    }

    @Test
    fun itClosesAtOnceWhenTheStorageIsAlreadyUnlocked() = assertTrue(start(unlocked = true).isFinishing)
}
