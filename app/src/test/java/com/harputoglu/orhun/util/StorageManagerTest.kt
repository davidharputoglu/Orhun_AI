package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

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

    @Test
    fun backupNameContainsTimestampAndExtension() {
        val name = StorageMigration.formatBackupName(timestamp = 0L, encrypted = false)
        assertTrue(name.startsWith("orhun_full_"))
        assertTrue(name.endsWith(".zip"))
        val encrypted = StorageMigration.formatBackupName(timestamp = 0L, encrypted = true, prefix = StorageMigration.PREFIX_AUTO)
        assertTrue(encrypted.startsWith("orhun_auto_"))
        assertTrue(encrypted.endsWith(".orhun"))
        assertEquals(0, StorageMigration.clampAutoBackupDays(-5))
        assertEquals(30, StorageMigration.clampAutoBackupDays(99))
        assertEquals(7, StorageMigration.clampAutoBackupDays(7))
    }

    @Test
    fun zipRoundTripVerifiesChecksumsAndManifest() {
        val files = temp.newFolder("data")
        File(files, "notes.txt").writeText("bonjour Orhun")
        File(File(files, "sub"), "doc.json").apply { parentFile?.mkdirs(); writeText("{\"a\":1}") }
        File(files, "ignore.tmp").writeText("temp")
        val zip = File(temp.root, "backup.zip")
        val result = StorageMigration.zipDirs(listOf("data/files" to files), zip)
        assertTrue(result.ok)
        assertEquals(2, result.files)
        val check = StorageMigration.verifyZip(zip)
        assertTrue(check.ok)
        assertEquals(2, check.fileCount)
        assertEquals(result.bytes, check.totalBytes)
        assertTrue(StorageMigration.isZipFile(zip))
        assertFalse(StorageMigration.isEncryptedFile(zip))
        val out = temp.newFolder("out")
        assertTrue(StorageMigration.extractZipSafely(zip, out))
        assertEquals("bonjour Orhun", File(out, "data/files/notes.txt").readText())
        assertEquals("{\"a\":1}", File(out, "data/files/sub/doc.json").readText())
    }

    @Test
    fun verifyRejectsNonZipAndIncompleteManifest() {
        val plain = temp.newFile("plain.bin")
        plain.writeText("not a zip")
        assertFalse(StorageMigration.verifyZip(plain).ok)
        val bad = temp.newFile("bad.zip")
        ZipOutputStream(bad.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write("{\"format\":1,\"fileCount\":2,\"entries\":[]}".toByteArray())
            zip.closeEntry()
        }
        assertFalse(StorageMigration.verifyZip(bad).ok)
    }

    @Test
    fun extractRejectsPathTraversal() {
        val evil = temp.newFile("evil.zip")
        ZipOutputStream(evil.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("../outside.txt"))
            zip.write("x".toByteArray())
            zip.closeEntry()
        }
        val out = temp.newFolder("safe")
        assertFalse(StorageMigration.extractZipSafely(evil, out))
        assertFalse(File(temp.root, "outside.txt").exists())
    }

    @Test
    fun encryptedFileRoundTripNeedsPassword() {
        val src = temp.newFile("source.bin")
        src.writeBytes(ByteArray(20_000) { (it * 7).toByte() })
        val enc = File(temp.root, "source.orhun")
        assertTrue(StorageMigration.encryptFile(src, enc, "secret"))
        assertTrue(StorageMigration.isEncryptedFile(enc))
        assertFalse(StorageMigration.isZipFile(enc))
        val out = File(temp.root, "out.bin")
        assertTrue(StorageMigration.decryptFile(enc, out, "secret"))
        assertTrue(src.readBytes().contentEquals(out.readBytes()))
        val wrong = File(temp.root, "wrong.bin")
        assertFalse(StorageMigration.decryptFile(enc, wrong, "mauvais"))
        assertFalse(wrong.exists())
    }

    @Test
    fun compressOldFilesSkipsZipAndDeletesSource() {
        val dir = temp.newFolder("backups")
        val old = File(dir, "notes.txt").apply { writeText("a".repeat(2000)) }
        val already = File(dir, "already.zip").apply { writeText("zip") }
        val summary = StorageMigration.compressOldFilesInDir(dir)
        assertTrue(summary.ok)
        assertEquals(1, summary.filesCompressed)
        assertFalse(old.exists())
        assertTrue(File(dir, "notes.txt.zip").isFile)
        assertEquals("zip", already.readText())
        assertTrue(summary.bytesAfter > 0L)
    }

    @Test
    fun fullDataLocationConstantsExist() {
        assertEquals("storage_full_dir", StorageManager.KEY_STORAGE_FULL_DIR)
        assertEquals("sd_auto_backup_days", StorageManager.KEY_AUTO_BACKUP_DAYS)
        assertEquals("sd_last_auto_backup", StorageManager.KEY_SD_LAST_AUTO_BACKUP)
        assertEquals("sd_full_migration_at", StorageManager.KEY_SD_FULL_MIGRATION_AT)
    }
}
