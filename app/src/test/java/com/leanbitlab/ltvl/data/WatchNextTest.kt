package com.leanbitlab.ltvl.data

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WatchNextTest {
    private fun program(id: Long, pkg: String = "a", position: Long = 0, engaged: Long = id) =
        WatchProgram(id, pkg, "t$id", "", position, 100, engaged, "", "")

    @Test
    fun filtersHiddenAndFinishedNewestFirst() {
        val all = listOf(program(1), program(2, "hidden"), program(3), program(4, position = 95), program(5))
        val ids = visiblePrograms(all, setOf("hidden"), setOf("3"), 90, 0).map { it.id }
        assertEquals(listOf(5L, 1L), ids)
        assertEquals(listOf(5L), visiblePrograms(all, emptySet(), emptySet(), 0, 1).map { it.id })
    }

    @Test
    fun linkCannotGrantAccessToOurFiles() {
        val hostile = Intent(Intent.ACTION_VIEW)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            .toUri(Intent.URI_INTENT_SCHEME)
        val safe = watchIntent(hostile)!!
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, safe.flags)
        assertNull(watchIntent(""))
    }
}
