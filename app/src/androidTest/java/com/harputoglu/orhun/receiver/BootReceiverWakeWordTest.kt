package com.harputoglu.orhun.receiver

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.harputoglu.orhun.ai.VoskCatalog
import com.harputoglu.orhun.ai.VoskEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.WakeWordService
import com.harputoglu.orhun.util.StorageManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Vérifie que le redémarrage relance l'écoute du mot d'activation si elle est activée. */
@RunWith(AndroidJUnit4::class)
class BootReceiverWakeWordTest {

    private lateinit var context: Context
    private lateinit var prefs: UserPreferences
    private var savedEnabled = false
    private var savedWakeWord = ""
    private var savedIncognito = false
    private var savedBigDir: String? = null

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        prefs = UserPreferences(context)
        savedEnabled = prefs.wakeWordEnabled
        savedWakeWord = prefs.wakeWord
        savedIncognito = prefs.incognito
        savedBigDir = prefs.prefs.getString(StorageManager.KEY_STORAGE_BIG_DIR, null)
        // Modèle factice dans le dossier de test du RecordingContext : stockage interne.
        prefs.prefs.edit().putString(StorageManager.KEY_STORAGE_BIG_DIR, "internal").apply()
    }

    @After
    fun tearDown() {
        prefs.wakeWordEnabled = savedEnabled
        prefs.wakeWord = savedWakeWord
        prefs.incognito = savedIncognito
        if (savedBigDir == null) prefs.prefs.edit().remove(StorageManager.KEY_STORAGE_BIG_DIR).apply()
        else prefs.prefs.edit().putString(StorageManager.KEY_STORAGE_BIG_DIR, savedBigDir).apply()
    }

    /**
     * Contexte isolé : note les demandes de démarrage de service sans lancer de vrai
     * service, et fournit un dossier de fichiers et une permission micro simulés.
     */
    private class RecordingContext(base: Context) : ContextWrapper(base) {
        val started = mutableListOf<Intent>()
        val filesRoot = File(base.cacheDir, "boot-wake-test").apply {
            deleteRecursively()
            mkdirs()
        }
        var micGranted = true

        override fun getApplicationContext(): Context = this

        override fun getFilesDir(): File = filesRoot

        override fun checkSelfPermission(permission: String): Int =
            if (permission == Manifest.permission.RECORD_AUDIO) {
                if (micGranted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
            } else {
                super.checkSelfPermission(permission)
            }

        override fun checkPermission(permission: String, pid: Int, uid: Int): Int =
            if (permission == Manifest.permission.RECORD_AUDIO) {
                if (micGranted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
            } else {
                super.checkPermission(permission, pid, uid)
            }

        override fun startForegroundService(service: Intent): ComponentName? {
            started += service
            return service.component
        }

        override fun startService(service: Intent): ComponentName? {
            started += service
            return service.component
        }

        fun installFakeModel() {
            val model = VoskCatalog.forLanguage(UserPreferences(this).uiLanguage) ?: return
            val dir = VoskEngine.modelDir(this, model)
            File(dir, "am").mkdirs()
            File(dir, "conf").mkdirs()
            File(dir, "graph").mkdirs()
        }

        fun release() {
            filesRoot.deleteRecursively()
        }
    }

    private fun receive(action: String, installModel: Boolean = true, micGranted: Boolean = true): RecordingContext {
        val recording = RecordingContext(context)
        recording.micGranted = micGranted
        if (installModel) recording.installFakeModel()
        BootReceiver().onReceive(recording, Intent(action))
        return recording
    }

    private fun RecordingContext.wakeStarts(): List<Intent> {
        val starts = started.filter { it.component?.className == WakeWordService::class.java.name }
        release()
        return starts
    }

    private fun enableWake() {
        prefs.incognito = false
        prefs.wakeWord = "Orhun"
        prefs.wakeWordEnabled = true
    }

    @Test
    fun bootRestartsWakeWordWhenEnabled() {
        enableWake()

        assertEquals(1, receive(Intent.ACTION_BOOT_COMPLETED).wakeStarts().size)
    }

    @Test
    fun packageReplacedRestartsWakeWordWhenEnabled() {
        enableWake()

        assertEquals(1, receive(Intent.ACTION_MY_PACKAGE_REPLACED).wakeStarts().size)
    }

    @Test
    fun bootDoesNotStartWakeWordWhenDisabledBlankOrIncognito() {
        enableWake()
        prefs.wakeWordEnabled = false
        assertTrue(receive(Intent.ACTION_BOOT_COMPLETED).wakeStarts().isEmpty())

        enableWake()
        prefs.wakeWord = "   "
        assertTrue(receive(Intent.ACTION_BOOT_COMPLETED).wakeStarts().isEmpty())

        enableWake()
        prefs.incognito = true
        assertTrue(receive(Intent.ACTION_BOOT_COMPLETED).wakeStarts().isEmpty())
    }

    @Test
    fun bootDoesNotStartWakeWordWithoutModelOrMicPermission() {
        enableWake()
        assertTrue(receive(Intent.ACTION_BOOT_COMPLETED, installModel = false).wakeStarts().isEmpty())
        assertTrue(receive(Intent.ACTION_BOOT_COMPLETED, micGranted = false).wakeStarts().isEmpty())
    }

    @Test
    fun otherActionDoesNotStartWakeWord() {
        enableWake()

        assertTrue(receive("com.harputoglu.orhun.action.OTHER").wakeStarts().isEmpty())
    }
}
