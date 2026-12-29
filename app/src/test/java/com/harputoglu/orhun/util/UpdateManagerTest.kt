package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UpdateManagerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun cacheWithApk(): File {
        val dir = File(temp.root, "updates").apply { mkdirs() }
        File(dir, "update.apk").writeBytes(ByteArray(16) { 1 })
        return dir
    }

    @Test
    fun rootSilentInstallIsMarkedInstalledAtRestartAndCacheIsCleaned() {
        // Après « pm install -r » root, Orhun est tué avant d'écrire le statut :
        // la version téléchargée (0.2.8) est maintenant la version installée.
        val dir = cacheWithApk()
        assertEquals(
            "0.2.8",
            UpdateManager.finalizeStaleInstall("0.2.8", "0.2.8", incognito = false, updateDir = dir)
        )
        assertFalse(dir.exists())
    }

    @Test
    fun newerInstalledVersionAlsoFinalizesAndCleansCache() {
        val dir = cacheWithApk()
        assertEquals(
            "0.2.10",
            UpdateManager.finalizeStaleInstall("0.2.9", "0.2.10", incognito = false, updateDir = dir)
        )
        assertFalse(dir.exists())
    }

    @Test
    fun pendingUpdateKeepsStatusAndCacheWhenInstallDidNotHappen() {
        val dir = cacheWithApk()
        assertNull(UpdateManager.finalizeStaleInstall("0.2.8", "0.2.7", incognito = false, updateDir = dir))
        assertTrue(File(dir, "update.apk").isFile)
    }

    @Test
    fun noDownloadedVersionOrIncognitoLeavesEverythingUntouched() {
        val dir = cacheWithApk()
        assertNull(UpdateManager.finalizeStaleInstall("", "0.2.8", incognito = false, updateDir = dir))
        assertTrue(dir.exists())
        assertNull(UpdateManager.finalizeStaleInstall("0.2.8", "0.2.8", incognito = true, updateDir = dir))
        assertTrue(File(dir, "update.apk").isFile)
    }
}
