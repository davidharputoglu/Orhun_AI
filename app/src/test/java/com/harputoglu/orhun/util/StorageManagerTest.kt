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
        assertTrue(StorageManager.isLowSpace(2_999_999_999))
        assertFalse(StorageManager.isLowSpace(3_000_000_000))
        assertTrue(StorageManager.isLowSpace(500, thresholdBytes = 1000))
    }

    @Test
    fun bigKindsIncludeNoteImages() {
        assertTrue(StorageManager.BIG_KINDS.contains(StorageManager.NOTE_IMAGES_KIND))
        assertTrue(StorageManager.BIG_KINDS.containsAll(listOf("models", "vosk", "fonts")))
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

    @Test
    fun moveTreeCopiesNestedFilesThenDeletesSource() {
        val src = temp.newFolder("models")
        File(File(src, "m"), "a.bin").apply { parentFile?.mkdirs(); writeBytes(ByteArray(10)) }
        File(src, "installed.json").writeBytes(ByteArray(5))
        val dst = File(temp.root, "sd/models")
        val result = StorageManager.moveTree(src, dst)
        assertTrue(result.ok)
        assertEquals(2, result.moved)
        assertEquals(15L, result.bytes)
        assertEquals(10L, File(dst, "m/a.bin").length())
        assertEquals(5L, File(dst, "installed.json").length())
        assertFalse(src.exists())
    }

    @Test
    fun moveTreeKeepsSourceWhenCopyFails() {
        val src = temp.newFolder("fonts")
        File(src, "custom_font.ttf").writeBytes(ByteArray(7))
        val blocker = temp.newFile("blocker")
        val result = StorageManager.moveTree(src, File(blocker, "fonts"))
        assertTrue(!result.ok)
        assertTrue(File(src, "custom_font.ttf").exists())
        assertEquals(7L, File(src, "custom_font.ttf").length())
    }

    @Test
    fun rebasePathMovesOnlyPathsUnderTheSourceBase() {
        val internal = temp.newFolder("files")
        val sd = temp.newFolder("sd")
        val internalFonts = File(internal, "fonts")
        val sdFonts = File(sd, "fonts")
        val oldPath = File(internalFonts, "custom_font.ttf").path
        val expected = File(sdFonts.canonicalPath, "custom_font.ttf").path
        assertEquals(expected, StorageManager.rebasePath(oldPath, internalFonts, sdFonts))
        val other = File(temp.root, "other/font.ttf").path
        assertEquals(other, StorageManager.rebasePath(other, internalFonts, sdFonts))
        assertEquals("", StorageManager.rebasePath("", internalFonts, sdFonts))
    }
}
