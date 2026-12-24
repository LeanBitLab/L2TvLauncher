package com.leanbitlab.ltvl.media

import android.graphics.Bitmap
import com.leanbitlab.ltvl.data.WatchProgram
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PosterLoaderTest {
    private var requests = 0
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { start() }
    private val program = WatchProgram(1, "a.b", "Title", "", 0, 0, 0, "", "http://127.0.0.1:${server.address.port}/poster")
    private val posters = PosterLoader(RuntimeEnvironment.getApplication(), BitmapMemoryCache(), maxNanos = 500_000_000)

    @After fun stop() = server.stop(0)

    private fun answer(reply: (HttpExchange) -> Unit) {
        server.createContext("/") { ex -> requests++; runCatching { reply(ex) }; ex.close() }
    }

    private fun answerWithAPicture() {
        val bytes = ByteArrayOutputStream().also { Bitmap.createBitmap(800, 448, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        answer { it.sendResponseHeaders(200, bytes.size.toLong()); it.responseBody.write(bytes) }
    }

    @Test
    fun aLargerCardGetsASharperPoster() {
        answerWithAPicture()
        val small = posters.load(program, 200, 112)!!
        val large = posters.load(program, 400, 224)!!
        assertEquals(200 to 400, small.width to large.width)
        assertNotNull(posters.cached(program, 400, 224))
        assertEquals(2, requests)
    }

    @Test
    fun aFailedPosterIsNotAskedForAgainAtOnce() {
        answer { it.sendResponseHeaders(404, -1) }
        repeat(3) { assertNull(posters.load(program, 200, 112)) }
        assertEquals(1, requests)
    }

    @Test
    fun aCancelledPosterIsNoFailure() {
        answerWithAPicture()
        assertNull(posters.load(program, 200, 112) { false })
        assertNotNull(posters.load(program, 200, 112))
    }

    @Test
    fun aDrippingServerIsGivenUp() {
        answer { it.sendResponseHeaders(200, 0); repeat(60) { _ -> it.responseBody.write(1); it.responseBody.flush(); Thread.sleep(100) } }
        val start = System.nanoTime()
        assertNull(posters.load(program, 200, 112))
        assertTrue((System.nanoTime() - start) / 1_000_000 < 3000)
    }
}
