package com.leanbitlab.ltvl.system

import com.leanbitlab.ltvl.data.AppEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class AppDiffTest {
    private fun app(name: String, version: Long = 1, hidden: Boolean = false) =
        AppEntry(name, name, version, false, hidden, 0)

    @Test
    fun onlyRealChangesAreReported() {
        val stored = listOf(app("same", hidden = true), app("updated"), app("gone"))
        val installed = listOf(app("same"), app("updated", version = 2), app("new"))
        val (changed, removed) = diff(stored, installed)
        assertEquals(listOf("updated", "new"), changed.map { it.packageName })
        assertEquals(listOf("gone"), removed)
    }
}
