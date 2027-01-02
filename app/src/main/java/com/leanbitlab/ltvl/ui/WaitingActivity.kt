package com.leanbitlab.ltvl.ui

import android.annotation.TargetApi
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.UserManager

/**
 * An empty home screen from power-on until the storage is unlocked. Android has its own, but some TVs
 * lack it and never finish starting. It must not read settings or files: they are still locked.
 */
@TargetApi(24) // never turned on before that
class WaitingActivity : Activity() {
    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_UNLOCKED))
        // After registering, so that an unlock in between is not missed.
        if (getSystemService(UserManager::class.java).isUserUnlocked) finish()
    }

    override fun onDestroy() {
        unregisterReceiver(unlocked)
        super.onDestroy()
    }
}
