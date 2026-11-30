package com.sajadxdp.osmium

import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadFilesTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun sanitizesPathCharactersAndUnsafeDotNames() {
        assertEquals("_report_..txt", DownloadFiles.sanitizeFilename(" ../report:..txt "))
        assertEquals("download", DownloadFiles.sanitizeFilename("..."))
        assertTrue(DownloadFiles.sanitizeFilename("a".repeat(200)).length <= 120)
    }

    @Test
    fun reservesDistinctFilesForRepeatedDownloadNames() {
        val directory = temporaryFolder.newFolder("downloads")
        val first = DownloadFiles.create(directory, "report.bin")!!
        val second = DownloadFiles.create(directory, "report.bin")!!

        assertEquals("report.bin", first.name)
        assertEquals("report-1.bin", second.name)
        assertNotEquals(first.absolutePath, second.absolutePath)
        assertTrue(first.isFile)
        assertTrue(second.isFile)
    }

    @Test
    fun concurrentReservationsNeverShareAPath() {
        val directory = temporaryFolder.newFolder("concurrent-downloads")
        val workers = 8
        val downloadCount = 16
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(workers)
        try {
            val futures = (1..downloadCount).map {
                executor.submit(Callable {
                    start.await()
                    DownloadFiles.create(directory, "same.bin")!!
                })
            }
            start.countDown()
            val files = futures.map { it.get(10, TimeUnit.SECONDS) }

            assertEquals(downloadCount, files.map { it.absolutePath }.toSet().size)
            assertTrue(files.all { it.isFile })
            assertTrue(files.all { it.parentFile == directory })
        } finally {
            executor.shutdownNow()
        }
    }
}
