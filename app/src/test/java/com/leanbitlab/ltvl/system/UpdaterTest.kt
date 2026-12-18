package com.leanbitlab.ltvl.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test
    fun comparesVersionsNumerically() {
        assertTrue(isNewer("v2026.12.17", "2026.12.11"))
        assertTrue(isNewer("2026.12.100", "2026.12.99"))
        assertFalse(isNewer("v2026.12.11", "2026.12.11"))
        assertFalse(isNewer("2026.11.30", "2026.12.1"))
    }

    @Test
    fun picksTheApkForTheCpu() {
        val names = listOf("a-arm64-v8a-release.apk", "a-armeabi-v7a-release.apk", "a-universal-release.apk")
        assertEquals("a-armeabi-v7a-release.apk", pickApk(names, arrayOf("armeabi-v7a", "armeabi")))
        assertEquals("a-universal-release.apk", pickApk(names, arrayOf("x86_64")))
    }
}
