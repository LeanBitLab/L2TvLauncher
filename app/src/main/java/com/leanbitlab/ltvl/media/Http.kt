package com.leanbitlab.ltvl.media

import java.net.HttpURLConnection
import java.net.URL

/**
 * A connected 2xx response, following up to 5 redirects (HttpURLConnection will not switch between http and https
 * itself). An https address never falls back to http, and only http(s) is followed. The caller disconnects.
 * Null on any failure. An http start needs [allowHttp]; no new request starts after [until] (System.nanoTime).
 */
internal fun openHttp(address: String, allowHttp: Boolean = false, until: Long = Long.MAX_VALUE): HttpURLConnection? {
    var current = URL(address)
    val secure = !allowHttp || current.protocol == "https"
    repeat(5) {
        if (System.nanoTime() > until) return null
        if (!allowed(secure, current.protocol)) return null
        val conn = current.openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("User-Agent", "L2TvLauncher")
        val code = conn.responseCode
        if (code in 300..399) {
            val next = conn.getHeaderField("Location")
            conn.disconnect()
            current = URL(current, next ?: return null)
        } else if (code in 200..299) {
            return conn
        } else {
            conn.disconnect()
            return null
        }
    }
    return null
}

/** https stays https; an http start may follow http or https; nothing else (file, ftp) is followed. */
internal fun allowed(secure: Boolean, protocol: String) = protocol == "https" || (!secure && protocol == "http")

/** The body as text, or null if it is longer than [max] bytes: reading stops there, so a huge reply never fills memory. */
internal fun HttpURLConnection.readCapped(max: Int): String? {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    inputStream.use { input ->
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (out.size() + n > max) return null
            out.write(buffer, 0, n)
        }
    }
    return out.toString("UTF-8")
}
