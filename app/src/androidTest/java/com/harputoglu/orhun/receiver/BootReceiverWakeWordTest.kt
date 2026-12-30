package com.harputoglu.orhun.receiver

import android.Manifest
import android.app.Instrumentation
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.VoskCatalog
import com.harputoglu.orhun.ai.VoskEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.WakeWordService
import com.harputoglu.orhun.ui.WakeWordBootActivity
import com.harputoglu.orhun.util.StorageManager
import com.harputoglu.orhun.util.WakeWordBootNotifier
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Vérifie que le redémarrage relance l'écoute du mot d'activation si elle est activée :
 * par une activité transparente jusqu'à Android 12 avec la permission d'affichage
 * par-dessus, sinon par une notification à toucher (Android 13+ ou sans cette permission).
 */
@RunWith(AndroidJUnit4::class)
class BootReceiverWakeWordTest {

    private lateinit var context: Context
    private lateinit var prefs: UserPreferences
    private var savedEnabled = false
    private var savedWakeWord = ""
    private var savedIncognito = false
    private var savedBigDir: String? = null
    private var savedOverlay = false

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
        savedOverlay = Settings.canDrawOverlays(context)
        setOverlayAllowed(false)
        WakeWordBootNotifier.cancel(context)
        grantNotificationPermission()
    }

    @After
    fun tearDown() {
        WakeWordBootNotifier.cancel(context)
        prefs.wakeWordEnabled = savedEnabled
        prefs.wakeWord = savedWakeWord
        prefs.incognito = savedIncognito
        if (savedBigDir == null) prefs.prefs.edit().remove(StorageManager.KEY_STORAGE_BIG_DIR).apply()
        else prefs.prefs.edit().putString(StorageManager.KEY_STORAGE_BIG_DIR, savedBigDir).apply()
        setOverlayAllowed(savedOverlay)
        File(context.cacheDir, "boot-wake-test").deleteRecursively()
    }

    /** Autorise ou retire l'affichage par-dessus les autres applications pour l'application testée. */
    private fun setOverlayAllowed(allowed: Boolean) {
        val mode = if (allowed) "allow" else "default"
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val pfd = instrumentation.uiAutomation
            .executeShellCommand("appops set ${context.packageName} SYSTEM_ALERT_WINDOW $mode")
        ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
        val deadline = System.currentTimeMillis() + 3000
        while (System.currentTimeMillis() < deadline && Settings.canDrawOverlays(context) != allowed) {
            Thread.sleep(50)
        }
    }

    /** Autorise les notifications (Android 13+) pour que la relance puisse s'afficher. */
    private fun grantNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) return
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val grant = instrumentation.uiAutomation.executeShellCommand(
            "pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS"
        )
        ParcelFileDescriptor.AutoCloseInputStream(grant).use { it.readBytes() }
        val allow = instrumentation.uiAutomation.executeShellCommand(
            "appops set ${context.packageName} POST_NOTIFICATION allow"
        )
        ParcelFileDescriptor.AutoCloseInputStream(allow).use { it.readBytes() }
        val deadline = System.currentTimeMillis() + 3000
        while (System.currentTimeMillis() < deadline &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Thread.sleep(50)
        }
    }

    /**
     * Contexte isolé : note les demandes de démarrage de service et d'activité sans rien
     * lancer, et fournit un dossier de fichiers et une permission micro simulés.
     */
    private class RecordingContext(base: Context) : ContextWrapper(base) {
        val started = mutableListOf<Intent>()
        val startedActivities = mutableListOf<Intent>()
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

        override fun startActivity(intent: Intent) {
            startedActivities += intent
        }

        override fun startActivity(intent: Intent, options: Bundle?) {
            startedActivities += intent
        }

        fun installFakeModel() {
            val model = VoskCatalog.forLanguage(UserPreferences(this).uiLanguage) ?: return
            val dir = VoskEngine.modelDir(this, model)
            File(dir, "am").mkdirs()
            File(dir, "conf").mkdirs()
            File(dir, "graph").mkdirs()
        }
    }

    private fun recording(installModel: Boolean, micGranted: Boolean): RecordingContext {
        val recording = RecordingContext(context)
        recording.micGranted = micGranted
        if (installModel) recording.installFakeModel()
        return recording
    }

    private fun restart(
        sdkInt: Int,
        installModel: Boolean = true,
        micGranted: Boolean = true
    ): RecordingContext {
        val recording = recording(installModel, micGranted)
        BootReceiver().restartWakeWord(recording, sdkInt)
        return recording
    }

    private fun receive(
        action: String,
        sdkInt: Int = Build.VERSION.SDK_INT,
        installModel: Boolean = true,
        micGranted: Boolean = true
    ): RecordingContext {
        val recording = recording(installModel, micGranted)
        BootReceiver().handle(recording, Intent(action), sdkInt)
        return recording
    }

    private fun RecordingContext.wakeStarts(): List<Intent> =
        started.filter { it.component?.className == WakeWordService::class.java.name }

    private fun RecordingContext.wakeBootActivities(): List<Intent> =
        startedActivities.filter { it.component?.className == WakeWordBootActivity::class.java.name }

    private fun activeBootNotification(): Notification? {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return null
        return nm.activeNotifications
            .firstOrNull { it.id == WakeWordBootNotifier.NOTIFICATION_ID }?.notification
    }

    private fun waitForBootNotification(timeoutMs: Long = 3000): Notification? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            activeBootNotification()?.let { return it }
            Thread.sleep(50)
        }
        return activeBootNotification()
    }

    private fun waitForNoBootNotification(timeoutMs: Long = 3000): Notification? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline && activeBootNotification() != null) {
            Thread.sleep(50)
        }
        return activeBootNotification()
    }

    private fun assertNotificationPosted(message: String): Notification {
        val notification = waitForBootNotification()
        assertNotNull(message, notification)
        assertEquals(
            context.getString(R.string.wake_boot_notification_title),
            notification!!.extras.getString(Notification.EXTRA_TITLE)
        )
        assertEquals(
            context.getString(R.string.wake_boot_notification_text),
            notification.extras.getString(Notification.EXTRA_TEXT)
        )
        assertNotNull(notification.contentIntent)
        assertTrue(notification.flags and Notification.FLAG_AUTO_CANCEL != 0)
        return notification
    }

    private fun assertNothingStarted(recording: RecordingContext) {
        assertTrue(recording.wakeStarts().isEmpty())
        assertTrue(recording.wakeBootActivities().isEmpty())
        assertNull(waitForNoBootNotification())
    }

    private fun enableWake() {
        prefs.incognito = false
        prefs.wakeWord = "Orhun"
        prefs.wakeWordEnabled = true
    }

    @Test
    fun bootUsesForegroundActivityUpToAndroid12WithOverlay() {
        enableWake()
        setOverlayAllowed(true)

        for (sdkInt in listOf(30, 31, 32)) {
            val recording = restart(sdkInt)

            assertEquals("Android $sdkInt", 1, recording.wakeBootActivities().size)
            assertTrue(recording.wakeStarts().isEmpty())
            assertNull(waitForNoBootNotification())
        }
    }

    @Test
    fun android13AndNewerPostNotificationInsteadOfStarting() {
        enableWake()
        setOverlayAllowed(true)

        for (sdkInt in listOf(33, 34)) {
            WakeWordBootNotifier.cancel(context)
            val recording = restart(sdkInt)

            assertTrue(recording.wakeStarts().isEmpty())
            assertTrue(recording.wakeBootActivities().isEmpty())
            assertNotificationPosted("Android $sdkInt doit afficher la notification")
        }
    }

    @Test
    fun bootWithoutOverlayPostsNotificationInsteadOfStartingService() {
        enableWake()

        for (sdkInt in listOf(30, 32, 33, 34)) {
            WakeWordBootNotifier.cancel(context)
            val recording = restart(sdkInt)

            assertTrue(recording.wakeStarts().isEmpty())
            assertTrue(recording.wakeBootActivities().isEmpty())
            assertNotificationPosted("Android $sdkInt sans overlay doit afficher la notification")
        }
    }

    @Test
    fun packageReplacedUsesForegroundActivityUpToAndroid12WithOverlay() {
        enableWake()
        setOverlayAllowed(true)

        val recording = receive(Intent.ACTION_MY_PACKAGE_REPLACED, sdkInt = 32)

        assertEquals(1, recording.wakeBootActivities().size)
        assertTrue(recording.wakeStarts().isEmpty())
        assertNull(activeBootNotification())
    }

    @Test
    fun packageReplacedPostsNotificationOnAndroid13AndNewer() {
        enableWake()

        for (sdkInt in listOf(33, 34)) {
            WakeWordBootNotifier.cancel(context)
            val recording = receive(Intent.ACTION_MY_PACKAGE_REPLACED, sdkInt = sdkInt)

            assertTrue(recording.wakeStarts().isEmpty())
            assertTrue(recording.wakeBootActivities().isEmpty())
            assertNotificationPosted("Android $sdkInt doit afficher la notification")
        }
    }

    @Test
    fun tappingBootNotificationOpensWakeWordBootActivity() {
        enableWake()
        restart(33)
        val notification = assertNotificationPosted("Notification Android 13 attendue")
        // En vrai, SystemUI envoie l'intent de la notification. Le test l'envoie lui-même :
        // la permission d'affichage par-dessus (déjà requise par Orhun) autorise ce départ.
        setOverlayAllowed(true)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // Prefs réelles sans modèle : l'activité se ferme sans lancer de service.
        val monitor = Instrumentation.ActivityMonitor(WakeWordBootActivity::class.java.name, null, false)
        instrumentation.addMonitor(monitor)
        try {
            notification.contentIntent.send()
            val activity = monitor.waitForActivityWithTimeout(5000)
            assertNotNull("Le toucher doit ouvrir WakeWordBootActivity", activity)
        } finally {
            instrumentation.removeMonitor(monitor)
        }
        assertNull(waitForNoBootNotification())
    }

    @Test
    fun noWakeStartOrNotificationWhenDisabledBlankOrIncognito() {
        for (sdkInt in listOf(33, 34)) {
            enableWake()
            prefs.wakeWordEnabled = false
            assertNothingStarted(restart(sdkInt))

            enableWake()
            prefs.wakeWord = "   "
            assertNothingStarted(restart(sdkInt))

            enableWake()
            prefs.incognito = true
            assertNothingStarted(restart(sdkInt))
        }
    }

    @Test
    fun noWakeStartOrNotificationWithoutModelOrMicPermission() {
        for (sdkInt in listOf(33, 34)) {
            enableWake()
            assertNothingStarted(restart(sdkInt, installModel = false))
            assertNothingStarted(restart(sdkInt, micGranted = false))
        }
    }

    @Test
    fun otherActionDoesNotStartWakeWordOrNotify() {
        enableWake()
        for (sdkInt in listOf(33, 34)) {
            assertNothingStarted(receive("com.harputoglu.orhun.action.OTHER", sdkInt = sdkInt))
        }
    }

    @Test
    fun bootOnReceiveUsesNotificationWhenOverlayNotAllowed() {
        enableWake()
        val recording = recording(installModel = true, micGranted = true)
        BootReceiver().onReceive(recording, Intent(Intent.ACTION_BOOT_COMPLETED))

        assertTrue(recording.wakeStarts().isEmpty())
        assertTrue(recording.wakeBootActivities().isEmpty())
        assertNotificationPosted("La notification doit remplacer le démarrage direct")
    }
}
