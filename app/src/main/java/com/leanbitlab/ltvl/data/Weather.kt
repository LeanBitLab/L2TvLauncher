package com.leanbitlab.ltvl.data

import android.content.Context
import android.text.BidiFormatter
import com.leanbitlab.ltvl.R
import org.json.JSONObject
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Locale

/** The first rain, snow or storm of the week. [kind] is a string id, [weekday] as in [Calendar.DAY_OF_WEEK]. */
data class Warning(val kind: Int, val chance: Int?, val daysAhead: Int, val weekday: Int)

/** What the status bar shows; parsed from the JSON Breezy Weather (or Gadgetbridge) broadcasts. */
data class Weather(val tempC: Double?, val warning: Warning?) {
    fun text(context: Context, locale: Locale, fahrenheit: Boolean, warnings: Boolean): String {
        val temp = when {
            tempC == null -> "--°"
            fahrenheit -> "${Math.round(tempC * 9 / 5 + 32)}°F"
            else -> "${Math.round(tempC)}°C"
        }
        if (!warnings || warning == null) return temp
        val day = when (warning.daysAhead) {
            0 -> context.getString(R.string.weather_today)
            1 -> context.getString(R.string.weather_tomorrow)
            else -> DateFormatSymbols.getInstance(locale).shortWeekdays[warning.weekday]
        }
        val what = listOfNotNull(warning.chance?.let { "$it%" }, context.getString(warning.kind), day).joinToString(" ")
        val bidi = BidiFormatter.getInstance(locale) // the temperature reads left to right, the warning may not
        return bidi.unicodeWrap(temp) + " • " + bidi.unicodeWrap(what)
    }

    companion object {
        private val RAIN = setOf(500, 501, 502, 503, 504, 511, 520, 521, 522, 531)
        private val SNOW = setOf(600, 601, 602, 611, 612, 615, 616, 620, 621, 622)
        private val STORM = setOf(200, 201, 202, 210, 211, 212, 221, 230, 231, 232)

        /** Temperatures above 100 are Kelvin (Gadgetbridge WeatherSpec), whole numbers there stand for whole degrees Celsius. */
        private fun temp(value: Any?): Double? {
            val n = ((value as? Number)?.toDouble() ?: (value as? String)?.toDoubleOrNull())?.takeIf { it.isFinite() } ?: return null
            val c = if (n > 100) n - 273.15 else n
            return if (n % 1.0 == 0.0) Math.rint(c) else c
        }

        /** [receivedAt]: when the broadcast came, less than a day ago. Its forecasts begin with the day after that. */
        fun parse(json: String, receivedAt: Long, now: Long = System.currentTimeMillis()): Weather? = runCatching {
            val root = JSONObject(json)
            val forecasts = root.optJSONArray("forecasts")
            var warning: Warning? = null
            val first = if (dayKey(receivedAt) < dayKey(now)) 0 else 1 // yesterday's "tomorrow" is today
            val weekday = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_WEEK)
            for (i in 0 until minOf(forecasts?.length() ?: 0, 7 - first)) { // a week ahead has the name of today
                val day = forecasts!!.optJSONObject(i) ?: continue
                val code = if (day.has("conditionCode")) day.optInt("conditionCode") else continue
                val kind = when (code) { in RAIN -> R.string.weather_rain; in SNOW -> R.string.weather_snow; in STORM -> R.string.weather_storm; else -> continue }
                val chance = day.optInt("precipProbability", 0).takeIf { it > 0 }
                warning = Warning(kind, chance, first + i, (weekday - 1 + first + i) % 7 + 1)
                break
            }
            Weather(temp(root.opt("currentTemp")), warning)
        }.getOrNull()

        /** Asks again 30 minutes after the last answer, but at most every five minutes for the same city. */
        fun due(readAt: Long?, now: Long, newPlace: Boolean, lastTry: Long) =
            (readAt == null || now - readAt > 30 * 60_000) && (newPlace || now - lastTry > 5 * 60_000)
    }
}
