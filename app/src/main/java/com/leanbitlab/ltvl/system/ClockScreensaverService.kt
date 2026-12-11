package com.leanbitlab.ltvL // the Flutter app's name, so a chosen screensaver survives the upgrade

import android.service.dreams.DreamService
import com.leanbitlab.ltvl.LtvApp
import com.leanbitlab.ltvl.ui.DriftingClock

class ClockScreensaverService : DreamService() {
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isFullscreen = true
        isInteractive = false
        (application as LtvApp).evictBitmaps()
        setContentView(DriftingClock(this))
    }
}
