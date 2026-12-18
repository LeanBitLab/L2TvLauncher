package com.leanbitlab.ltvl.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPagesTest {
    @Test
    fun everySubPageReturnsToAGroupPage() {
        SUBPAGES.forEach { (page, parent) ->
            assertFalse("$page is both a group and a sub-page", page in GROUPS.keys)
            assertTrue("$page returns to a page that is not a group", parent in GROUPS.keys)
        }
    }
}
