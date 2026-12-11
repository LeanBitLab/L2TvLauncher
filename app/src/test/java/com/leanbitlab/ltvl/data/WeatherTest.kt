package com.leanbitlab.ltvl.data

import java.util.Calendar
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

@RunWith(RobolectricTestRunner::class)
class WeatherTest {
    private val monday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 14) }

    @Test fun kelvinAndWarning() {
        val json = """{"currentTemp":300,"forecasts":[{"conditionCode":800},{"conditionCode":501,"precipProbability":70}]}"""
        val weather = Weather.parse(json, monday)!!
        assertEquals(27, weather.tempC)
        assertEquals("70% Rain tomorrow", weather.warning)
        assertEquals("27°C • 70% Rain tomorrow", weather.text(false, true))
        assertEquals("81°F", weather.text(true, false))
    }

    @Test fun laterDayUsesWeekdayAndBadJsonIsNull() {
        val json = """{"currentTemp":"20","forecasts":[{"conditionCode":800},{"conditionCode":800},{"conditionCode":212}]}"""
        assertEquals("Storm on Wed", Weather.parse(json, monday)!!.warning)
        assertNull(Weather.parse("not json"))
    }
}
