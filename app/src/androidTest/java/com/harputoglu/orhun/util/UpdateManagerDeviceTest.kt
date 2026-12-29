package com.harputoglu.orhun.util

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Vérifie sur l'appareil la correction d'une installation silencieuse interrompue. */
@RunWith(AndroidJUnit4::class)
class UpdateManagerDeviceTest {

    private lateinit var context: Context
    private lateinit var prefs: UserPreferences
    private var savedStatus = ""
    private var savedDownloadedVersion = ""
    private var savedLastVersion = ""

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        prefs = UserPreferences(context)
        savedStatus = prefs.updateLastStatus
        savedDownloadedVersion = prefs.updateDownloadedVersion
        savedLastVersion = prefs.updateLastVersion
        File(context.cacheDir, "updates").deleteRecursively()
    }

    @After
    fun tearDown() {
        File(context.cacheDir, "updates").deleteRecursively()
        prefs.prefs.edit()
            .putString("update_last_status", savedStatus)
            .putString("update_downloaded_version", savedDownloadedVersion)
            .putString("update_last_version", savedLastVersion)
            .commit()
    }

    @Test
    fun finishedRootInstallMarksInstalledAndCleansCache() = runBlocking {
        val installed = UpdateManager.normalizeVersion(UpdateManager.appVersionName(context))
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        File(dir, "update.apk").writeBytes(ByteArray(64))
        prefs.updateLastStatus = UpdateManager.STATUS_NEEDS_PERMISSION
        prefs.updateDownloadedVersion = installed
        prefs.updateLastVersion = installed

        assertTrue(UpdateManager.reconcileInstalledUpdate(context))

        assertEquals(UpdateManager.STATUS_INSTALLED, prefs.updateLastStatus)
        assertEquals("", prefs.updateDownloadedVersion)
        assertEquals(installed, prefs.updateLastVersion)
        assertFalse(dir.exists())
    }

    @Test
    fun pendingInstallKeepsStatusAndCache() = runBlocking {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        File(dir, "update.apk").writeBytes(ByteArray(64))
        prefs.updateLastStatus = UpdateManager.STATUS_NEEDS_PERMISSION
        prefs.updateDownloadedVersion = "99.0.0"

        assertFalse(UpdateManager.reconcileInstalledUpdate(context))

        assertEquals(UpdateManager.STATUS_NEEDS_PERMISSION, prefs.updateLastStatus)
        assertEquals("99.0.0", prefs.updateDownloadedVersion)
        assertTrue(File(dir, "update.apk").isFile)
    }
}
