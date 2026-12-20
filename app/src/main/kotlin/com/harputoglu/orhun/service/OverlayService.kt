package com.harputoglu.orhun.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.data.local.entity.ChatEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.HomeActivity
import com.harputoglu.orhun.ui.VoiceInputActivity
import com.harputoglu.orhun.ui.overlay.RobotOverlay
import com.harputoglu.orhun.ui.overlay.RobotState
import com.harputoglu.orhun.ui.theme.OrhunTheme
import com.harputoglu.orhun.util.LocalCommandParser
import com.harputoglu.orhun.util.SystemController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OverlayService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    companion object {
        const val ACTION_QUICK_INPUT = "com.harputoglu.orhun.QUICK_INPUT"
        const val EXTRA_TEXT = "TEXT"
        private const val NOTIFICATION_ID = 1
        private const val CHANNEL_ID = "orhun_overlay_channel"

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: UserPreferences
    private var composeView: ComposeView? = null
    private lateinit var params: WindowManager.LayoutParams
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        RobotState.loadFrom(prefs)
        composeView?.postDelayed({ clampPanel() }, 120)
    }

    private val quickInputReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_QUICK_INPUT) {
                val text = intent.getStringExtra(EXTRA_TEXT).orEmpty().trim()
                if (text.isNotEmpty()) {
                    openInput(prefilled = text)
                    submitText(text)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        savedStateRegistryController.performRestore(null)

        prefs = UserPreferences(this)
        RobotState.loadFrom(prefs)
        RobotState.reset()

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startForeground(NOTIFICATION_ID, createNotification())
        showOverlay()

        prefs.prefs.registerOnSharedPreferenceChangeListener(prefsListener)
        ContextCompat.registerReceiver(
            this,
            quickInputReceiver,
            IntentFilter(ACTION_QUICK_INPUT),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private fun buildParams(): WindowManager.LayoutParams {
        val bounds = windowManager.currentWindowMetrics.bounds
        val robotPx = (RobotState.sizeDp * resources.displayMetrics.density).toInt()
        val defaultX = (bounds.width() - robotPx - (12 * resources.displayMetrics.density).toInt()).coerceAtLeast(0)
        val defaultY = bounds.height() / 3
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.robotX.takeIf { it >= 0 }?.coerceIn(0, bounds.width()) ?: defaultX
            y = prefs.robotY.takeIf { it >= 0 }?.coerceIn(0, bounds.height()) ?: defaultY
        }
    }

    private fun showOverlay() {
        params = buildParams()

        val view = ComposeView(this).apply {
            setContent {
                OrhunTheme(dynamicColor = false) {
                    RobotOverlay(
                        onDrag = { dx, dy -> moveBy(dx, dy) },
                        onDragEnd = { onDragEnd() },
                        onTapRobot = { openInput() },
                        onDoubleTapRobot = {
                            closePanels()
                            openSettings()
                        },
                        onLongPressRobot = { openMenu() },
                        onSend = { text -> submitText(text) },
                        onMic = { launchVoiceInput() },
                        onClosePanels = { closePanels() },
                        onCycleSize = { cycleSize() },
                        onOpenSettings = {
                            closePanels()
                            openSettings()
                        },
                        onChooseImage = {
                            closePanels()
                            openSettings(openImagePicker = true)
                        },
                        onHideRobot = {
                            closePanels()
                            stopSelf()
                        }
                    )
                }
            }
        }

        view.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                closePanels()
            }
            false
        }

        view.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                if (RobotState.inputOpen || RobotState.menuOpen) {
                    closePanels()
                    true
                } else {
                    false
                }
            } else {
                false
            }
        }

        view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (RobotState.inputOpen || RobotState.menuOpen) {
                clampPanel()
            }
        }

        composeView = view
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        windowManager.addView(view, params)
    }

    private fun screenBounds() = windowManager.currentWindowMetrics.bounds

    private fun moveBy(dx: Float, dy: Float) {
        val view = composeView ?: return
        val bounds = screenBounds()
        val width = view.width
        val height = view.height
        val maxX = (bounds.width() - width).coerceAtLeast(0)
        val maxY = (bounds.height() - height).coerceAtLeast(0)
        params.x = (params.x + dx.toInt()).coerceIn(0, maxX)
        params.y = (params.y + dy.toInt()).coerceIn(0, maxY)
        windowManager.updateViewLayout(view, params)
    }

    private fun onDragEnd() {
        if (prefs.robotSnapToEdge) {
            snapToEdge()
        }
        savePosition()
    }

    private fun snapToEdge() {
        val view = composeView ?: return
        val width = view.width
        if (width == 0) return
        val bounds = screenBounds()
        val zone = (48 * resources.displayMetrics.density).toInt()
        val target = when {
            params.x <= zone -> 0
            params.x + width >= bounds.width() - zone ->
                (bounds.width() - width).coerceAtLeast(0)
            else -> params.x
        }
        if (target != params.x) {
            params.x = target
            windowManager.updateViewLayout(view, params)
        }
    }

    private fun clampPanel() {
        val view = composeView ?: return
        if (!RobotState.inputOpen && !RobotState.menuOpen) return
        val bounds = screenBounds()
        val width = view.width
        val height = view.height
        if (width == 0 || height == 0) return
        val newX = params.x.coerceIn(0, (bounds.width() - width).coerceAtLeast(0))
        val newY = params.y.coerceIn(0, (bounds.height() - height).coerceAtLeast(0))
        if (newX != params.x || newY != params.y) {
            params.x = newX
            params.y = newY
            windowManager.updateViewLayout(view, params)
        }
    }

    private fun savePosition() {
        prefs.robotX = params.x
        prefs.robotY = params.y
    }

    private fun setFocusable(focusable: Boolean) {
        val view = composeView ?: return
        params.flags = if (focusable) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        params.softInputMode = if (focusable) {
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        } else {
            WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
        }
        windowManager.updateViewLayout(view, params)
    }

    private fun openInput(prefilled: String? = null) {
        RobotState.menuOpen = false
        RobotState.inputOpen = true
        RobotState.statusMessage = null
        if (prefilled != null) {
            RobotState.inputText = prefilled
        }
        setFocusable(true)
        composeView?.postDelayed({ clampPanel() }, 120)
    }

    private fun openMenu() {
        RobotState.inputOpen = false
        RobotState.menuOpen = true
        RobotState.statusMessage = null
        setFocusable(false)
        composeView?.postDelayed({ clampPanel() }, 120)
    }

    private fun closePanels() {
        if (!RobotState.inputOpen && !RobotState.menuOpen) return
        if (RobotState.inputOpen && !RobotState.menuOpen) {
            savePosition()
        }
        RobotState.closePanels()
        RobotState.statusMessage = null
        setFocusable(false)
    }

    private fun submitText(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        RobotState.inputText = ""
        RobotState.statusMessage = null
        val local = LocalCommandParser.parse(text)
        if (local != null) {
            scope.launch {
                val reply = withContext(Dispatchers.IO) {
                    val answer = SystemController.execute(
                        this@OverlayService, local,
                        getString(R.string.cmd_opened), getString(R.string.cmd_open_failed),
                        getString(R.string.cmd_volume_up), getString(R.string.cmd_volume_down),
                        getString(R.string.cmd_media_ok), getString(R.string.cmd_media_failed),
                        getString(R.string.cmd_nav_ok), getString(R.string.cmd_nav_failed)
                    )
                    runCatching {
                        val dao = OrhunApp.database.chatDao()
                        dao.insertChat(ChatEntity(sender = "user", message = text))
                        dao.insertChat(ChatEntity(sender = "orhun", message = answer))
                    }
                    answer
                }
                RobotState.statusMessage = reply
                composeView?.postDelayed({ clampPanel() }, 120)
            }
            return
        }
        val handler = Handler(Looper.getMainLooper())
        scope.launch {
            val chatDao = OrhunApp.database.chatDao()
            val model = withContext(Dispatchers.IO) {
                runCatching { LlmEngine.installedModel(this@OverlayService) }.getOrNull()
            }
            if (model == null) {
                val answer = getString(R.string.ai_not_installed)
                withContext(Dispatchers.IO) {
                    runCatching {
                        chatDao.insertChat(ChatEntity(sender = "user", message = text))
                        chatDao.insertChat(ChatEntity(sender = "orhun", message = answer))
                    }
                }
                RobotState.statusMessage = answer
                composeView?.postDelayed({ clampPanel() }, 120)
                return@launch
            }
            RobotState.statusMessage = getString(R.string.ai_thinking)
            composeView?.postDelayed({ clampPanel() }, 120)
            var generatedText = false
            val answer = try {
                val history = withContext(Dispatchers.IO) {
                    chatDao.insertChat(ChatEntity(sender = "user", message = text))
                    val previous = chatDao.getAllChats().first()
                        .sortedWith(compareBy({ it.timestamp }, { it.id }))
                        .filter { it.sender == "user" || it.sender == "orhun" }
                        .takeLast(8)
                        .map { ChatTurn(if (it.sender == "user") "user" else "assistant", it.message) }
                    previous + ChatTurn("user", text)
                }
                val sb = StringBuilder()
                val result = withContext(Dispatchers.IO) {
                    LlmEngine.generate(this@OverlayService, history) { piece ->
                        sb.append(piece)
                        handler.post {
                            RobotState.statusMessage = sb.toString()
                            composeView?.postDelayed({ clampPanel() }, 120)
                        }
                    }
                }
                generatedText = result.text.isNotBlank()
                when {
                    result.text.isNotBlank() -> result.text
                    result.cancelled -> getString(R.string.ai_cancelled)
                    result.errorCode == -2 -> getString(R.string.ai_error_context)
                    else -> getString(R.string.ai_error_generic)
                }
            } catch (e: Exception) {
                getString(R.string.ai_error_generic)
            }
            withContext(Dispatchers.IO) {
                runCatching { chatDao.insertChat(ChatEntity(sender = "orhun", message = answer)) }
            }
            if (generatedText && prefs.speakReplies) {
                speakText(answer)
            }
            RobotState.statusMessage = answer
            composeView?.postDelayed({ clampPanel() }, 120)
        }
    }

    private fun speakText(text: String) {
        val speech = runCatching {
            SpeechService(this, prefs.uiLanguage, prefs.voiceRate, prefs.voicePitch)
        }.getOrNull() ?: return
        speech.speak(text)
        Handler(Looper.getMainLooper()).postDelayed(
            { speech.shutdown() },
            (15_000 + text.length * 80L).coerceAtMost(180_000L)
        )
    }

    private fun launchVoiceInput() {
        val intent = Intent(this, VoiceInputActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun openSettings(openImagePicker: Boolean = false) {
        val intent = Intent(this, HomeActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(HomeActivity.EXTRA_TAB, HomeActivity.TAB_SETTINGS)
            if (openImagePicker) {
                putExtra(HomeActivity.EXTRA_OPEN_IMAGE_PICKER, true)
            }
        }
        startActivity(intent)
    }

    private fun cycleSize() {
        val next = when (prefs.robotSize) {
            UserPreferences.ROBOT_SMALL -> UserPreferences.ROBOT_MEDIUM
            UserPreferences.ROBOT_MEDIUM -> UserPreferences.ROBOT_LARGE
            else -> UserPreferences.ROBOT_SMALL
        }
        prefs.robotSize = next
        RobotState.loadFrom(prefs)
        RobotState.closePanels()
        setFocusable(false)
        savePosition()
        composeView?.postDelayed({ clampPanel() }, 120)
    }

    private fun createNotification(): Notification {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.overlay_channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)

        val settingsIntent = Intent(this, HomeActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(HomeActivity.EXTRA_TAB, HomeActivity.TAB_SETTINGS)
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setSmallIcon(R.drawable.ic_stat_orhun)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .build()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        composeView?.postDelayed({ clampPanel() }, 120)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        runCatching { savePosition() }
        runCatching { prefs.prefs.unregisterOnSharedPreferenceChangeListener(prefsListener) }
        runCatching { unregisterReceiver(quickInputReceiver) }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        composeView?.let { runCatching { windowManager.removeView(it) } }
        composeView = null
        scope.cancel()
        store.clear()
    }
}
