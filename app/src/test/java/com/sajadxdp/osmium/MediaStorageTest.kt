package com.sajadxdp.osmium

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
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
        val saved = MediaStorage.save(
            root,
            "travel.mp4",
            "video/mp4; codecs=avc1",
            ByteArrayInputStream(byteArrayOf(1, 2, 3)),
        )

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
        val body = object : InputStream() {
            override fun read(): Int = throw IllegalStateException("stream failed")
        }

        assertNull(MediaStorage.save(root, "broken.jpg", "image/jpeg", body))
        assertTrue(MediaStorage.list(root).isEmpty())
        assertTrue(File(root, "images").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun savesMediaNamedWithTheLegacyMetadataSuffix() {
        val root = temporaryFolder.newFolder("metadata-suffix")
        val suffixFile = MediaStorage.save(
            root,
            "capture.mime",
            "image/png",
            ByteArrayInputStream(byteArrayOf(1, 2, 3)),
        )
        val baseFile = MediaStorage.save(
            root,
            "capture",
            "image/png",
            ByteArrayInputStream(byteArrayOf(4, 5, 6)),
        )

        assertNotNull(suffixFile)
        assertNotNull(baseFile)
        assertEquals("capture.mime", suffixFile!!.name)
        assertEquals(setOf("capture", "capture.mime"), MediaStorage.list(root).map { it.name }.toSet())

        assertTrue(MediaStorage.delete(root, baseFile!!.id))
        assertEquals(listOf(suffixFile), MediaStorage.list(root))
        assertTrue(MediaStorage.delete(root, suffixFile.id))
        assertTrue(MediaStorage.list(root).isEmpty())
    }

    @Test
    fun readsAndDeletesLegacySidecarMedia() {
        val root = temporaryFolder.newFolder("legacy-media")
        val directory = File(root, "images").apply { assertTrue(mkdirs()) }
        val media = File(directory, "legacy.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val metadata = File(media.path + ".mime").apply { writeText("image/png") }

        val listed = MediaStorage.list(root)

        assertEquals(1, listed.size)
        assertEquals("legacy.png", listed.single().name)
        assertTrue(MediaStorage.delete(root, listed.single().id))
        assertFalse(metadata.exists())
    }

    @Test
    fun listingDoesNotDeleteMediaWhileItsDownloadIsInProgress() {
        val root = temporaryFolder.newFolder("in-progress-media")
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val body = object : InputStream() {
            private var sentByte = false

            override fun read(): Int {
                if (!sentByte) {
                    sentByte = true
                    return 1
                }
                started.countDown()
                check(finish.await(10, TimeUnit.SECONDS))
                return -1
            }
        }
        val executor = Executors.newSingleThreadExecutor()
        val saving = executor.submit<StoredMedia?> {
            MediaStorage.save(root, "capture.png", "image/png", body)
        }
        val partialFile = File(root, "images/capture.png")

        try {
            val downloadStarted = started.await(10, TimeUnit.SECONDS)
            val fileExistedBeforeList = partialFile.isFile
            val listedDuringDownload = MediaStorage.list(root)
            val fileExistedAfterList = partialFile.isFile
            finish.countDown()
            val saved = saving.get(10, TimeUnit.SECONDS)

            assertTrue("download did not start", downloadStarted)
            assertTrue(fileExistedBeforeList)
            assertTrue(listedDuringDownload.isEmpty())
            assertTrue("listing removed the in-progress download", fileExistedAfterList)
            assertNotNull(saved)
            assertEquals(listOf(saved), MediaStorage.list(root))
        } finally {
            finish.countDown()
            executor.shutdownNow()
        }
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
