package com.leanbitlab.ltvl.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONObject
import kotlin.math.abs

/** Stores the weather another app broadcasts. Any app can send it, so only a sized JSON object is kept. */
class WeatherReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val json = intent.getStringExtra("WeatherJson")?.takeIf { it.isNotEmpty() && it.length <= MAX_JSON } ?: return
        if (runCatching { JSONObject(json) }.isFailure) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, json).putLong(KEY_AT, System.currentTimeMillis()).apply()
        context.sendBroadcast(Intent(ACTION_STORED).setPackage(context.packageName))
    }

    companion object {
        const val ACTION_STORED = "com.leanbitlab.ltvl.WEATHER_STORED"
        private const val PREFS = "ltv_weather"
        private const val KEY = "weather_json"
        private const val KEY_AT = "weather_at"
        private const val MAX_AGE = 24 * 60 * 60_000L
        private const val MAX_JSON = 64 * 1024

        /** Null once the sender has been silent for a day, so that the chosen city takes over. */
        fun latest(context: Context, now: Long = System.currentTimeMillis()): String? {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return prefs.getString(KEY, null)?.takeIf { abs(now - prefs.getLong(KEY_AT, 0)) < MAX_AGE }
        }

        /** A newly chosen city shows at once. The next broadcast wins again. */
        fun clear(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
