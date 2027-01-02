package com.leanbitlab.ltvl.ui

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PictureIndexTest {
    @get:Rule val storage = TemporaryFolder()

    @Test
    fun onlyPicturesMissingFromTheIndexAreFound() {
        fun file(path: String) = File(storage.root, path).apply { parentFile!!.mkdirs(); writeText("") }.path
        val missing = listOf("top.JPG", "Download/a.png", "DCIM/Camera/b.webp").map(::file)
        val known = file("Pictures/known.jpg")
        listOf("film.mp4", "Android/data/c.png", ".hidden/d.png", ".e.png", "Private/.nomedia", "Private/f.png", "1/2/3/g.png").forEach(::file)
        File(storage.root, "folder.png").mkdir()
        assertEquals(missing.sorted(), unindexedPictures(storage.root, setOf(known)).sorted())
        assertEquals(emptyList<String>(), unindexedPictures(File(storage.root, "gone"), emptySet()))
    }
}
