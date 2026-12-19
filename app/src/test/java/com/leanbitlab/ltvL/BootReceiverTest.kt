package com.leanbitlab.ltvL

import android.content.Context
import android.content.Intent
import com.leanbitlab.ltvl.data.PrefsStore
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class BootReceiverTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun boot() {
        BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
    }

    @Test
    fun startsOnlyWhenTurnedOn() {
        boot()
        assertNull(shadowOf(context).nextStartedActivity)
        PrefsStore(context).startOnBoot = true
        boot()
        assertNotNull(shadowOf(context).nextStartedActivity)
    }
}
