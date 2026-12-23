package com.leanbitlab.ltvl.data

import com.leanbitlab.ltvl.media.openHttp
import com.leanbitlab.ltvl.media.readCapped
import org.json.JSONObject
import java.net.URLEncoder

/** A city picked in settings. Only its name and coordinates are ever sent to open-meteo.com. */
data class Place(val name: String, val lat: Double, val lon: Double)

private const val MAX_BYTES = 64 * 1024

private fun getJson(address: String): JSONObject? = runCatching {
    val conn = openHttp(address) ?: return null
    try {
        val text = conn.readCapped(MAX_BYTES) ?: return null
        JSONObject(text)
    } finally {
        conn.disconnect()
    }
}.getOrNull()

/** Blocks: run off the main thread. Empty if the lookup failed. */
fun searchPlaces(query: String): List<Place> {
    val json = getJson("https://geocoding-api.open-meteo.com/v1/search?count=5&name=" + URLEncoder.encode(query, "UTF-8"))
    val results = json?.optJSONArray("results") ?: return emptyList()
    return (0 until results.length()).mapNotNull { i ->
        val r = results.optJSONObject(i) ?: return@mapNotNull null
        val lat = r.optDouble("latitude")
        val lon = r.optDouble("longitude")
        if (lat.isNaN() || lon.isNaN()) return@mapNotNull null
        val name = listOf(r.optString("name"), r.optString("admin1"), r.optString("country")).filter { it.isNotEmpty() }.joinToString(", ")
        Place(name, lat, lon)
    }
}

/** Blocks: run off the main thread. Null if the request failed. */
fun currentTempC(place: Place): Int? {
    val json = getJson("https://api.open-meteo.com/v1/forecast?current=temperature_2m&latitude=${place.lat}&longitude=${place.lon}")
    return json?.optJSONObject("current")?.optDouble("temperature_2m")?.takeUnless { it.isNaN() }?.let { Math.round(it).toInt() }
}
