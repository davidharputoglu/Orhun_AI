package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StorageManagerTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun formatBytesUsesReadableUnits() {
        assertEquals("0 o", StorageManager.formatBytes(0))
        assertEquals("0 o", StorageManager.formatBytes(-5))
        assertEquals("512 o", StorageManager.formatBytes(512))
        assertEquals("1.5 Ko", StorageManager.formatBytes(1500))
        assertEquals("12.3 Mo", StorageManager.formatBytes(12_300_000))
        assertEquals("2.50 Go", StorageManager.formatBytes(2_500_000_000))
    }

    @Test
    fun percentIsClampedAndSafe() {
        assertEquals(0, StorageManager.percent(0, 0))
        assertEquals(0, StorageManager.percent(0, -10))
        assertEquals(50, StorageManager.percent(50, 100))
        assertEquals(100, StorageManager.percent(200, 100))
        assertEquals(33, StorageManager.percent(1, 3))
    }

    @Test
    fun lowStorageThresholdIsThreeGigabytes() {
        assertTrue(StorageManager.isLowStorage(2_999_999_999))
        assertTrue(StorageManager.isLowStorage(0))
        assertFalse(StorageManager.isLowStorage(3_000_000_000))
        assertFalse(StorageManager.isLowStorage(-1))
        assertTrue(StorageManager.isLowStorage(500, thresholdBytes = 1000))
    }

    @Test
    fun speedHelpersComputeMegabytesPerSecond() {
        assertEquals(10.0, StorageManager.speedFromBytesAndMillis(8_000_000, 800), 0.001)
        assertEquals(8.0, StorageManager.speedFromBytesAndMillis(8_000_000, 1000), 0.001)
        assertEquals(0.0, StorageManager.speedFromBytesAndMillis(0, 1000), 0.001)
        assertEquals(0.0, StorageManager.speedFromBytesAndMillis(8_000_000, 0), 0.001)
        assertEquals("8.0", StorageManager.formatSpeed(8.0))
        assertTrue(StorageManager.isSlowSd(5.9))
        assertFalse(StorageManager.isSlowSd(6.0))
    }

    @Test
    fun estimateTotalIncludesMainFeatures() {
        assertEquals(
            StorageManager.MODEL_ESTIMATE_BYTES + StorageManager.VOICE_ESTIMATE_BYTES +
                StorageManager.NOTES_ESTIMATE_BYTES + StorageManager.EXPORTS_ESTIMATE_BYTES +
                StorageManager.BACKUPS_ESTIMATE_BYTES,
            StorageManager.estimateTotalBytes()
        )
        assertTrue(StorageManager.estimateTotalBytes() >= StorageManager.MODEL_ESTIMATE_BYTES)
    }

    @Test
    fun dirSizeHandlesFilesMissingFoldersAndNestedFiles() {
        assertEquals(0L, StorageManager.dirSizeBytes(null))
        assertEquals(0L, StorageManager.dirSizeBytes(File(temp.root, "absent")))
        val single = temp.newFile("a.bin")
        single.writeBytes(ByteArray(120))
        assertEquals(120L, StorageManager.dirSizeBytes(single))
        val dir = temp.newFolder("nested")
        File(dir, "sub").mkdirs()
        File(dir, "x.bin").writeBytes(ByteArray(10))
        File(File(dir, "sub"), "y.bin").writeBytes(ByteArray(32))
        assertEquals(42L, StorageManager.dirSizeBytes(dir))
    }
}
