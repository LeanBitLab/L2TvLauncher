package com.leanbitlab.ltvl.data

import android.content.Context
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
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
}
