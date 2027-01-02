package com.leanbitlab.ltvl.data

import android.content.Context
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
class BackupSettingsTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val prefs = PrefsStore(context)
    private val raw = context.getSharedPreferences("ltv_prefs", Context.MODE_PRIVATE)
    private val backup = BackupManager(context, LtvDbHelper(context))

    private fun exported(change: JSONObject.() -> Unit = {}): ByteArrayInputStream {
        val out = ByteArrayOutputStream().also(backup::export)
        val json = JSONObject(out.toString())
        json.getJSONObject("settings").change()
        return ByteArrayInputStream(json.toString().toByteArray())
    }

    @Test
    fun iconOpacitySurvivesBackupRestore() {
        prefs.iconOpacity = 60
        val file = exported()
        raw.edit().clear().commit()
        backup.import(file)
        assertEquals(60, prefs.iconOpacity)
    }

    @Test
    fun hiddenShadowSurvivesBackupRestore() {
        prefs.hideFocusShadow = true
        val file = exported()
        raw.edit().clear().commit()
        backup.import(file)
        assertTrue(prefs.hideFocusShadow)
    }

    @Test
    fun wrongTypeForAnUnsetKnownSettingIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { backup.import(exported { put("weather_place", 5) }) }
    }

    @Test
    fun unknownSettingsAreSkipped() {
        backup.import(exported { put("not_ours", "x") })
        assertFalse(raw.contains("not_ours"))
    }

    @Test
    fun wholeDecimalIsStoredAsWholeNumber() {
        backup.import(exported { put("status_bar_clock_size", 24.0) })
        assertEquals(24, prefs.clockSize) // a float here would throw in getLong
    }

    @Test
    fun fractionForAWholeNumberSettingIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { backup.import(exported { put("status_bar_clock_size", 24.5) }) }
    }

    @Test
    fun bannerPathsAreNeitherExportedNorRestored() {
        prefs.setCustomBanner("a.b", "/data/x")
        assertFalse(JSONObject(ByteArrayOutputStream().also(backup::export).toString()).getJSONObject("settings").has("custom_banner_a.b"))
        backup.import(exported { put("custom_banner_a.b", "/etc/hosts") })
        assertEquals("/data/x", prefs.customBanner("a.b"))
    }

    /** What describes one TV. Banner paths have their own test. */
    private val local = setOf("defaults_created", "import_offered", "last_seen_build", "weather_cache", "hidden_watch_next_program_ids", "disabled_apps")

    @Test
    fun everySettingIsInTheBackup() {
        // Java lists methods in any order, and a new weather place clears the temperature: set that one last.
        val setters = PrefsStore::class.java.methods.filter { it.name.startsWith("set") && it.parameterTypes.size == 1 }
            .sortedBy { it.name == "setWeatherCache" }
        setters.forEach {
            val sample: Any = when (val type = it.parameterTypes[0]) {
                Boolean::class.java, java.lang.Boolean::class.java -> true
                Int::class.java, Integer::class.java -> 3
                Long::class.java, java.lang.Long::class.java -> 3L
                String::class.java -> "H"
                Set::class.java -> setOf("7")
                Pair::class.java -> 3 to 3L
                Place::class.java -> Place("City", 1.0, 2.0)
                else -> throw AssertionError("No sample for $type")
            }
            it.invoke(prefs, sample)
        }
        prefs.hideWatchPackage("a.b")
        prefs.blockNotifications("a.b", true)
        val saved = JSONObject(ByteArrayOutputStream().also(backup::export).toString()).getJSONObject("settings").keys().asSequence().toSet()
        assertEquals(local.sorted(), (raw.all.keys - saved).sorted())
        assertEquals(true, saved.size > 40) // positive control: the setters did run
    }

    @Test
    fun aSettingThatIsNotInTheFileGoesBackToItsDefault() {
        prefs.accentColor = "FF0000"
        prefs.lastSeenBuild = 5
        prefs.setCustomBanner("a.b", "/data/x")
        prefs.hiddenWatchIds = setOf("7")
        backup.import(exported { keys().asSequence().toList().forEach(::remove); put("hidden_watch_next_program_ids", org.json.JSONArray(listOf("12"))) })
        assertEquals("FFFFFF", prefs.accentColor)
        assertEquals(5L, prefs.lastSeenBuild)
        assertEquals("/data/x", prefs.customBanner("a.b"))
        assertEquals(setOf("7"), prefs.hiddenWatchIds)
    }

    @Test
    fun anOldTemperatureDoesNotComeBack() {
        raw.edit().putString("weather_cache", "old").commit()
        backup.import(exported { put("weather_cache", "older") })
        assertFalse(raw.contains("weather_cache"))
    }

    @Test
    fun anUnusableTimeFormatIsSkipped() {
        for (bad in listOf("bbb", " ")) {
            backup.import(exported { put("time_format", bad); put("accent_color", "FF0000") })
            assertEquals("H:mm", prefs.timeFormat)
            assertEquals("FF0000", prefs.accentColor)
        }
    }

    @Test
    fun oldCardSizeNamesMatchAnOption() {
        raw.edit().putString("continue_watching_card_size", "compact").commit()
        assertEquals(110, prefs.watchCardHeight)
        raw.edit().putString("continue_watching_card_size", "large").commit()
        assertEquals(160, prefs.watchCardHeight)
    }
}
