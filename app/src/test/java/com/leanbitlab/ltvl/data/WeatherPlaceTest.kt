package com.leanbitlab.ltvl.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class WeatherPlaceTest {
    private val prefs = PrefsStore(RuntimeEnvironment.getApplication())

    @Test
    fun placeSurvivesAndKeepsPipesInItsName() {
        assertNull(prefs.place)
        prefs.place = Place("A|B, X", 12.5, -3.25)
        assertEquals(Place("A|B, X", 12.5, -3.25), prefs.place)
    }

    @Test
    fun changingThePlaceDropsTheCachedTemperature() {
        prefs.place = Place("One", 1.0, 2.0)
        prefs.weatherCache = 21.6 to 1000L
        assertEquals(21.6 to 1000L, prefs.weatherCache)
        prefs.place = Place("Two", 3.0, 4.0)
        assertNull(prefs.weatherCache)
    }
}
