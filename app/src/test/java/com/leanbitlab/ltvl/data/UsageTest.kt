package com.leanbitlab.ltvl.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class UsageTest {
    @Test
    fun dayKeyUsesLocalDate() {
        val millis = 1_798_758_000_000L // 2026-12-31 23:00 UTC
        assertEquals(20261231, dayKey(millis, TimeZone.getTimeZone("UTC")))
        assertEquals(20270101, dayKey(millis, TimeZone.getTimeZone("Asia/Kolkata")))
    }

    @Test
    fun counterDeltaHandlesFirstPollAndReboot() {
        assertEquals(0, counterDelta(null, 500))
        assertEquals(200, counterDelta(300, 500))
        assertEquals(40, counterDelta(500, 40))
    }
}
