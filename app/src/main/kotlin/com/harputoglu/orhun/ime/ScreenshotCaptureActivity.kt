package com.harputoglu.orhun.ime

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.content.pm.ServiceInfo
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.harputoglu.orhun.R
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pont entre l'activité de capture d'écran et le clavier : le résultat est livré
 * directement si le clavier est encore lié, sinon il reste en attente pour le prochain champ.
 */
object ScreenshotBridge {
    @Volatile
    var listener: ((Uri?, String) -> Unit)? = null

    @Volatile
    private var pending: Pair<Uri?, String>? = null

    fun deliver(uri: Uri?, path: String) {
        val current = listener
        if (current != null) {
            listener = null
            current(uri, path)
        } else {
            pending = uri to path
        }
    }

    fun consumePending(): Pair<Uri?, String>? {
        val value = pending
        pending = null
        return value
    }
}

/**
 * Activité transparente qui demande l'autorisation MediaProjection puis démarre
 * le service de capture. Aucune interface visible n'est affichée par Orhun.
 */
class ScreenshotCaptureActivity : ComponentActivity() {

    private var launched = false

    private val launcher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            runCatching {
                val service = Intent(this, ScreenshotProjectionService::class.java).apply {
                    putExtra(ScreenshotProjectionService.EXTRA_RESULT_CODE, result.resultCode)
                    putExtra(ScreenshotProjectionService.EXTRA_DATA, result.data)
                }
                ContextCompat.startForegroundService(this, service)
            }.onFailure {
                ScreenshotBridge.deliver(null, "")
            }
        } else {
            ScreenshotBridge.deliver(null, "")
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null && launched) {
            finish()
            return
        }
        launched = true
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (manager == null) {
            ScreenshotBridge.deliver(null, "")
            finish()
            return
        }
        runCatching { launcher.launch(manager.createScreenCaptureIntent()) }.onFailure {
            ScreenshotBridge.deliver(null, "")
            finish()
        }
    }
}

/**
 * Service au premier plan de type mediaProjection (obligatoire sur Android 14+).
 * Capture une image de l'écran, l'enregistre en PNG dans filesDir/screenshots,
 * puis transmet le fichier au clavier. En cas d'échec, transmet un chemin vide.
 */
class ScreenshotProjectionService : Service() {

    private val main = Handler(Looper.getMainLooper())
    private val done = AtomicBoolean(false)
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var thread: HandlerThread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        @Suppress("DEPRECATION")
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_DATA)
        }
        if (resultCode != Activity.RESULT_OK || data == null) {
            finishCapture(null, "")
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, getString(R.string.ime_capture_channel), NotificationManager.IMPORTANCE_LOW)
                )
            }
            val notification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_orhun)
                .setContentTitle(getString(R.string.ime_capture_working))
                .setSilent(true)
                .build()
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0
            )
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            val mp = manager?.getMediaProjection(resultCode, data)
            if (mp == null) {
                finishCapture(null, "")
                stopSelf()
                return START_NOT_STICKY
            }
            projection = mp
            capture(mp)
        } catch (e: Exception) {
            finishCapture(null, "")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun capture(mp: MediaProjection) {
        val bounds = runCatching {
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).currentWindowMetrics.bounds
        }.getOrNull()
        val metrics = resources.displayMetrics
        val width = (bounds?.width() ?: metrics.widthPixels).coerceAtLeast(1)
        val height = (bounds?.height() ?: metrics.heightPixels).coerceAtLeast(1)
        val density = metrics.densityDpi.coerceAtLeast(1)
        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader = imageReader
        val handlerThread = HandlerThread("orhun-screenshot").apply { start() }
        thread = handlerThread
        val bg = Handler(handlerThread.looper)

        imageReader.setOnImageAvailableListener({ ir ->
            val image = runCatching { ir.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                if (!done.compareAndSet(false, true)) return@setOnImageAvailableListener
                val plane = image.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride.coerceAtLeast(1)
                val rowStride = plane.rowStride
                val paddedWidth = width + (rowStride - pixelStride * width) / pixelStride
                val raw = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
                raw.copyPixelsFromBuffer(buffer)
                val bitmap = if (paddedWidth == width) raw else Bitmap.createBitmap(raw, 0, 0, width, height)
                val file = savePng(bitmap)
                if (paddedWidth != width) raw.recycle()
                bitmap.recycle()
                if (file == null) {
                    finishCapture(null, "")
                } else {
                    val uri = runCatching {
                        FileProvider.getUriForFile(this, "$packageName.files", file)
                    }.getOrNull()
                    finishCapture(uri, file.absolutePath)
                }
            } catch (e: Exception) {
                finishCapture(null, "")
            } finally {
                runCatching { image.close() }
                cleanup()
                stopSelf()
            }
        }, bg)

        val display = mp.createVirtualDisplay(
            "OrhunScreenshot",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader.surface,
            null,
            bg
        )
        if (display == null) {
            finishCapture(null, "")
            cleanup()
            stopSelf()
            return
        }
        main.postDelayed({
            if (done.compareAndSet(false, true)) {
                finishCapture(null, "")
                cleanup()
                stopSelf()
            }
        }, 5000L)
    }

    private fun savePng(bitmap: Bitmap): File? = runCatching {
        val dir = File(filesDir, "screenshots").apply { mkdirs() }
        val file = File(dir, "orhun_capture_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        file
    }.getOrNull()

    private fun finishCapture(uri: Uri?, path: String) {
        main.post { ScreenshotBridge.deliver(uri, path) }
    }

    private fun cleanup() {
        runCatching { reader?.close() }
        reader = null
        runCatching { projection?.stop() }
        projection = null
        runCatching { thread?.quitSafely() }
        thread = null
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_RESULT_CODE = "screenshot_result_code"
        const val EXTRA_DATA = "screenshot_data"
        private const val CHANNEL_ID = "orhun_screenshot"
        private const val NOTIFICATION_ID = 4512
    }
}
