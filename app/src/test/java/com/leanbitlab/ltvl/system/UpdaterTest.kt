package com.leanbitlab.ltvl.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test
    fun comparesVersionsNumerically() {
        assertTrue(isNewer("v1.0.1", "1.0.0"))
        assertTrue(isNewer("v1.10.0", "1.9.3"))
        assertFalse(isNewer("v1.0.0", "1.0.0"))
        assertFalse(isNewer("v1.9.9", "2.0.0"))
        assertTrue(isNewer("v1.0.0", "1.0.0-beta"))
        assertFalse(isNewer("v1.0.0-beta", "1.0.0"))
        assertFalse(isNewer("v1.0.0-beta", "1.0.0-beta"))
    }

    @Test
    fun picksTheApkForTheCpu() {
        val names = listOf("a-arm64-v8a-release.apk", "a-armeabi-v7a-release.apk", "a-universal-release.apk")
        assertEquals("a-armeabi-v7a-release.apk", pickApk(names, arrayOf("armeabi-v7a", "armeabi")))
        assertEquals("a-universal-release.apk", pickApk(names, arrayOf("x86_64")))
        assertEquals("a-universal-release.apk", pickApk(listOf("a-x86_64-release.apk", "a-universal-release.apk"), arrayOf("x86")))
    }
}
