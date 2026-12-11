package com.leanbitlab.ltvl.data

import org.json.JSONObject
import java.util.Calendar

/** What the status bar shows; parsed from the JSON Breezy Weather (or Gadgetbridge) broadcasts. */
data class Weather(val tempC: Int?, val warning: String?) {
    fun text(fahrenheit: Boolean, warnings: Boolean): String {
        val temp = when {
            tempC == null -> "--°"
            fahrenheit -> "${Math.round(tempC * 9f / 5 + 32)}°F"
            else -> "$tempC°C"
        }
        return if (warnings && warning != null) "$temp • $warning" else temp
    }

    companion object {
        private val RAIN = setOf(500, 501, 502, 503, 504, 511, 520, 521, 522, 531)
        private val SNOW = setOf(600, 601, 602, 611, 612, 615, 616, 620, 621, 622)
        private val STORM = setOf(200, 201, 202, 210, 211, 212, 221, 230, 231, 232)
        private val DAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

        /** Temperatures above 100 are Kelvin (Gadgetbridge WeatherSpec). */
        private fun temp(value: Any?): Int? {
            val n = (value as? Number)?.toDouble() ?: (value as? String)?.toDoubleOrNull() ?: return null
            return Math.round(if (n > 100) n - 273.15 else n).toInt()
        }

        fun parse(json: String, today: Calendar = Calendar.getInstance()): Weather? = runCatching {
            val root = JSONObject(json)
            val forecasts = root.optJSONArray("forecasts")
            var warning: String? = null
            for (i in 0 until minOf(forecasts?.length() ?: 0, 7)) {
                val day = forecasts!!.optJSONObject(i) ?: continue
                val code = if (day.has("conditionCode")) day.optInt("conditionCode") else continue
                val kind = when (code) { in RAIN -> "Rain"; in SNOW -> "Snow"; in STORM -> "Storm"; else -> continue }
                val chance = day.optInt("precipProbability", 0).takeIf { it > 0 }?.let { "$it% " }.orEmpty()
                val when_ = when (i) {
                    0 -> "today"
                    1 -> "tomorrow"
                    else -> "on " + DAYS[(today.get(Calendar.DAY_OF_WEEK) - 1 + i) % 7]
                }
                warning = "$chance$kind $when_"
                break
            }
            Weather(temp(root.opt("currentTemp")), warning)
        }.getOrNull()
    }
}
