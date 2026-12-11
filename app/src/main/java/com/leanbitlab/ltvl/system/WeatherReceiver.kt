package com.leanbitlab.ltvl.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONObject

/** Stores the weather another app broadcasts. Any app can send it, so only a sized JSON object is kept. */
class WeatherReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val json = intent.getStringExtra("WeatherJson")?.takeIf { it.isNotEmpty() && it.length <= MAX_JSON } ?: return
        if (runCatching { JSONObject(json) }.isFailure) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, json).apply()
        context.sendBroadcast(Intent(ACTION_STORED).setPackage(context.packageName))
    }

    companion object {
        const val ACTION_STORED = "com.leanbitlab.ltvl.WEATHER_STORED"
        private const val PREFS = "ltv_weather"
        private const val KEY = "weather_json"
        private const val MAX_JSON = 256 * 1024

        fun latest(context: Context): String? =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
    }
}
