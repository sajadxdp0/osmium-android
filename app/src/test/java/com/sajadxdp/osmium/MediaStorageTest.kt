package com.sajadxdp.osmium

import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MediaStorageTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun savesListsAndDeletesMediaByCategory() {
        val root = temporaryFolder.newFolder("media")
        val saved = MediaStorage.save(root, "travel.mp4", "video/mp4; codecs=avc1", ByteArrayInputStream(byteArrayOf(1, 2, 3)))

        assertNotNull(saved)
        assertEquals(MediaKind.VIDEO, saved!!.kind)
        assertEquals("video/mp4", saved.mimeType)
        assertEquals(3, saved.sizeBytes)
        assertEquals(listOf(saved), MediaStorage.list(root))
        assertNotNull(MediaStorage.resolve(root, saved.id))
        assertTrue(MediaStorage.delete(root, saved.id))
        assertTrue(MediaStorage.list(root).isEmpty())
        assertNull(MediaStorage.resolve(root, saved.id))
    }

    @Test
    fun rejectsNonMediaTypesAndUnsafeIdentifiers() {
        val root = temporaryFolder.newFolder("media")
        assertNull(MediaStorage.save(root, "page.html", "text/html", ByteArrayInputStream(byteArrayOf(1))))
        assertNull(MediaStorage.save(root, "file.bin", "application/octet-stream", ByteArrayInputStream(byteArrayOf(1))))
        assertFalse(MediaStorage.delete(root, "../outside"))
        assertFalse(MediaStorage.delete(root, "videos/../../outside"))
        assertTrue(MediaStorage.list(root).isEmpty())
    }

    @Test
    fun removesPartialFilesWhenMediaStreamFails() {
        val root = temporaryFolder.newFolder("failed-media")
        val body = object : java.io.InputStream() {
            override fun read(): Int = throw IllegalStateException("stream failed")
        }

        assertNull(MediaStorage.save(root, "broken.jpg", "image/jpeg", body))
        assertTrue(MediaStorage.list(root).isEmpty())
        assertTrue(File(root, "images").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun canonicalizesMimeTypesAndRejectsInvalidValues() {
        assertEquals(MediaKind.IMAGE, MediaKind.fromMimeType(" IMAGE/PNG ; charset=binary"))
        assertEquals(MediaKind.AUDIO, MediaKind.fromMimeType("audio/mpeg"))
        assertNull(MediaKind.fromMimeType("image"))
        assertNull(MediaKind.fromMimeType("image/../video"))
        assertNull(MediaKind.fromMimeType("text/html"))
    }
}
