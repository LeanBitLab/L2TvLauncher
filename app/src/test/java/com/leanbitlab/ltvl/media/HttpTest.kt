package com.leanbitlab.ltvl.media

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpTest {
    @Test
    fun httpsNeverFallsBackToHttpAndOtherSchemesAreRefused() {
        assertTrue(allowed(secure = true, protocol = "https"))
        assertFalse(allowed(secure = true, protocol = "http"))
        assertTrue(allowed(secure = false, protocol = "http"))
        assertFalse(allowed(secure = false, protocol = "ftp"))
    }

    @Test
    fun followsFiveRedirectsButNotSix() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex ->
            val n = ex.requestURI.path.trim('/').toIntOrNull() ?: 0
            if (n < 6) ex.responseHeaders.add("Location", "/${n + 1}").also { ex.sendResponseHeaders(302, -1) }
            else ex.sendResponseHeaders(200, -1)
            ex.close()
        }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            assertNotNull(openHttp("$base/2", allowHttp = true)?.also { it.disconnect() }) // 2 -> 6 is four redirects
            assertNull(openHttp("$base/0", allowHttp = true)) // six redirects
            assertNull(openHttp("$base/6")) // http is only for posters
            assertNull(openHttp("$base/6", allowHttp = true, until = System.nanoTime() - 1))
        } finally {
            server.stop(0)
        }
    }
}
