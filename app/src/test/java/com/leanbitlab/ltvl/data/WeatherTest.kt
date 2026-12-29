package com.leanbitlab.ltvl.data

import android.content.Intent
import android.content.res.Configuration
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.system.WeatherReceiver
import java.util.Calendar
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class WeatherTest {
    private val context = RuntimeEnvironment.getApplication()
    private val monday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 14) }.timeInMillis

    @Test fun kelvinAndWarning() {
        val json = """{"currentTemp":300,"forecasts":[{"conditionCode":501,"precipProbability":70}]}"""
        val weather = Weather.parse(json, monday, monday)!!
        assertEquals(27.0, weather.tempC!!, 0.0)
        assertEquals(Warning(R.string.weather_rain, 70, 1, Calendar.TUESDAY), weather.warning)
        assertEquals("27°C • 70% Rain tomorrow", weather.text(context, Locale.US, false, true))
        assertEquals("81°F", weather.text(context, Locale.US, true, false))
    }

    @Test fun laterDayUsesWeekdayAndBadJsonIsNull() {
        val json = """{"currentTemp":"20","forecasts":[{"conditionCode":800},{"conditionCode":212}]}"""
        assertEquals("20°C • Storm Wed", Weather.parse(json, monday, monday)!!.text(context, Locale.US, false, true))
        val german = context.createConfigurationContext(Configuration().apply { setLocale(Locale.GERMAN) })
        assertTrue(Weather.parse(json, monday, monday)!!.text(german, Locale.GERMAN, false, true).startsWith("20°C • Gewitter Mi"))
        assertNull(Weather.parse("not json", monday))
    }

    /** Breezy Weather leaves today out of its list. */
    @Test fun theFirstForecastIsTheDayAfterTheBroadcast() {
        fun at(day: Int, hour: Int) = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, day, hour, 0) }.timeInMillis
        fun shown(rainAt: Int, now: Long) = Weather.parse(
            """{"currentTemp":20,"forecasts":[${List(8) { """{"conditionCode":${if (it == rainAt) 501 else 800}}""" }.joinToString(",")}]}""", at(14, 22), now,
        )!!.text(context, Locale.US, false, true)
        assertEquals("20°C • Rain tomorrow", shown(0, at(14, 23)))
        assertEquals("20°C • Rain today", shown(0, at(15, 8))) // the same broadcast, the next morning
        assertEquals("20°C • Rain tomorrow", shown(1, at(15, 8)))
        assertEquals("20°C • Rain Sun", shown(5, at(14, 23)))
        assertEquals("20°C", shown(6, at(14, 23))) // next Monday would read as today
        assertEquals("20°C • Rain tomorrow", shown(0, at(14, 21))) // the clock was set back
    }

    @Test fun fahrenheitIsCountedFromTheExactTemperature() {
        val weather = Weather.parse("""{"currentTemp":21.6}""", monday)!!
        assertEquals("22°C", weather.text(context, Locale.US, false, false))
        assertEquals("71°F", weather.text(context, Locale.US, true, false)) // 22 °C would be 72
        assertEquals("--°", Weather.parse("""{"currentTemp":"NaN"}""", monday)!!.text(context, Locale.US, false, false))
    }

    @Test fun aNewCityIsAskedForAtOnce() {
        val now = 100_000_000L
        assertTrue(Weather.due(null, now, newPlace = true, lastTry = now - 1000))
        assertFalse(Weather.due(null, now, newPlace = false, lastTry = now - 1000))
        assertFalse(Weather.due(now - 60_000, now, newPlace = true, lastTry = 0))
        assertTrue(Weather.due(now - 31 * 60_000, now, newPlace = false, lastTry = now - 6 * 60_000))
    }

    @Test fun oldBroadcastsGiveWayToTheChosenCity() {
        WeatherReceiver().onReceive(context, Intent().putExtra("WeatherJson", "{}"))
        val now = System.currentTimeMillis()
        assertEquals("{}", WeatherReceiver.latest(context)?.first)
        assertNull(WeatherReceiver.latest(context, now + 25 * 60 * 60_000L))
        WeatherReceiver.clear(context)
        assertNull(WeatherReceiver.latest(context))
    }
}
