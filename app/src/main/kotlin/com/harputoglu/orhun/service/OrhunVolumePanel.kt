package com.harputoglu.orhun.service

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.AppLocale
import com.harputoglu.orhun.util.SystemController
import com.harputoglu.orhun.util.VolumePanelMath
import com.harputoglu.orhun.util.VolumePanelMedia
import com.harputoglu.orhun.util.VolumePanelStream

/**
 * Panneau de volume propre à Orhun. Il remplace le panneau du téléphone quand une
 * commande de volume d'Orhun est exécutée, quand on règle le curseur, avec les boutons
 * physiques (option) ou avec un appui long sur le robot.
 * Il règle le média, la sonnerie et les notifications, les appels et l'alarme.
 * Sans la permission d'affichage par-dessus les autres applications, il ne s'affiche
 * pas et l'appelant garde le panneau du téléphone.
 */
object OrhunVolumePanel {
    private const val HIDE_DELAY_MS = 4_000L
    private const val MEDIA_REFRESH_MS = 1_200L
    private const val ACCENT = "#FF00BFA5"
    private const val SURFACE_SELECTED_TEXT = "#FF10171C"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: View? = null
    private var hideRunnable: Runnable? = null
    private var mediaRefreshRunnable: Runnable? = null
    private var currentHideDelayMs = HIDE_DELAY_MS
    private val lastAudibleVolumes = mutableMapOf<VolumePanelStream, Int>()

    /**
     * Vrai si Orhun remplace le panneau du téléphone : option activée dans les
     * paramètres et permission d'affichage par-dessus les autres applications.
     */
    fun canShow(context: Context): Boolean {
        val app = context.applicationContext
        val overlay = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)
        val enabled = runCatching { UserPreferences(app).orhunVolumePanelEnabled }.getOrDefault(true)
        return VolumePanelMath.useOrhunPanel(enabled, overlay)
    }

    /**
     * Affiche le panneau au volume multimédia courant. Retourne false si la permission
     * d'affichage par-dessus les autres applications manque.
     */
    fun show(context: Context): Boolean {
        val app = context.applicationContext
        if (!canShow(app)) return false
        mainHandler.post { showOnMain(app) }
        return true
    }

    /** Types AudioManager réglés par chaque catégorie du panneau. */
    private fun audioTypes(stream: VolumePanelStream): List<Int> = when (stream) {
        VolumePanelStream.MEDIA -> listOf(AudioManager.STREAM_MUSIC)
        VolumePanelStream.RING_NOTIFICATIONS ->
            listOf(AudioManager.STREAM_RING, AudioManager.STREAM_NOTIFICATION)
        VolumePanelStream.CALL -> listOf(AudioManager.STREAM_VOICE_CALL)
        VolumePanelStream.ALARM -> listOf(AudioManager.STREAM_ALARM)
    }

    private fun labelRes(stream: VolumePanelStream): Int = when (stream) {
        VolumePanelStream.MEDIA -> R.string.volume_stream_media
        VolumePanelStream.RING_NOTIFICATIONS -> R.string.volume_stream_ring
        VolumePanelStream.CALL -> R.string.volume_stream_call
        VolumePanelStream.ALARM -> R.string.volume_stream_alarm
    }

    private fun showOnMain(context: Context) {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        hideCurrent()

        val localized = runCatching { AppLocale.wrap(context) }.getOrDefault(context)
        val prefs = runCatching { UserPreferences(context) }.getOrNull()
        val hideDelayMs = (prefs?.orhunVolumePanelTimeoutSec ?: VolumePanelMath.TIMEOUT_DEFAULT_SEC) * 1000L
        val panelPosition = VolumePanelMath.normalizePosition(prefs?.orhunVolumePanelPosition)
        val panelScale = prefs?.orhunVolumePanelScale ?: VolumePanelMath.SCALE_DEFAULT
        val buttonStep = prefs?.orhunVolumePanelStep ?: VolumePanelMath.STEP_DEFAULT
        currentHideDelayMs = hideDelayMs

        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()
        val accent = ColorStateList.valueOf(Color.parseColor(ACCENT))
        val track = ColorStateList.valueOf(Color.parseColor("#33FFFFFF"))
        val accentColor = Color.parseColor(ACCENT)
        val selectedTextColor = Color.parseColor(SURFACE_SELECTED_TEXT)
        val chipColor = Color.parseColor("#22FFFFFF")

        fun button(text: String, description: String?, onClick: () -> Unit): TextView =
            TextView(context).apply {
                this.text = text
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                contentDescription = description ?: text
                background = GradientDrawable().apply {
                    setColor(chipColor)
                    cornerRadius = dp(14).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                    marginStart = dp(6)
                    marginEnd = dp(6)
                }
                setOnClickListener { onClick() }
            }

        fun chip(text: String, onClick: () -> Unit): TextView =
            TextView(context).apply {
                this.text = text
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(dp(10), dp(5), dp(10), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    dp(34)
                ).apply {
                    marginStart = dp(3)
                    marginEnd = dp(3)
                }
                setOnClickListener { onClick() }
            }

        fun styleChip(view: TextView, selected: Boolean) {
            view.background = GradientDrawable().apply {
                setColor(if (selected) accentColor else chipColor)
                cornerRadius = dp(14).toFloat()
            }
            view.setTextColor(if (selected) selectedTextColor else Color.WHITE)
        }

        fun chipRow(): LinearLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        fun scrollRow(row: View): HorizontalScrollView = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F214171C"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_DOWN) resetHideTimer()
                false
            }
        }

        val title = TextView(context).apply {
            text = localized.getString(R.string.volume_panel_title)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
        }
        val close = TextView(context).apply {
            text = "×"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            contentDescription = localized.getString(R.string.volume_panel_close)
            background = GradientDrawable().apply {
                setColor(chipColor)
                cornerRadius = dp(16).toFloat()
            }
            setOnClickListener { hideCurrent() }
        }

        val percentLabel = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
        }
        val slider = SeekBar(context).apply {
            max = 1
            progress = 0
            progressTintList = accent
            progressBackgroundTintList = track
            thumbTintList = accent
            splitTrack = false
            contentDescription = localized.getString(R.string.volume_panel_title)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        var activeStream = VolumePanelStream.MEDIA
        var max = 1
        var volume = 0
        var mediaInfo: MediaSnapshot? = null

        lateinit var muteButton: TextView
        lateinit var playPauseButton: TextView
        lateinit var mediaTitle: TextView

        fun updateLabels() {
            percentLabel.text = localized.getString(
                R.string.volume_panel_percent,
                VolumePanelMath.percent(volume, max)
            )
            muteButton.text = if (VolumePanelMath.isMuted(volume)) {
                localized.getString(R.string.volume_panel_unmute)
            } else {
                localized.getString(R.string.volume_panel_mute)
            }
        }

        fun setVolume(value: Int) {
            val requested = value.coerceIn(0, max)
            val types = audioTypes(activeStream)
            for (type in types) {
                val typeMax = am.getStreamMaxVolume(type).coerceAtLeast(1)
                val typeMin = runCatching { am.getStreamMinVolume(type) }.getOrDefault(0)
                runCatching { am.setStreamVolume(type, requested.coerceIn(typeMin, typeMax), 0) }
            }
            // Relit la valeur réelle : certains sons (alarme, appels) ont un minimum > 0.
            volume = runCatching { am.getStreamVolume(types.first()) }.getOrDefault(requested).coerceIn(0, max)
            if (volume > 0) lastAudibleVolumes[activeStream] = volume
            if (slider.progress != volume) slider.progress = volume
            updateLabels()
            resetHideTimer()
        }

        val streamChips = mutableMapOf<VolumePanelStream, TextView>()
        fun loadStream(stream: VolumePanelStream) {
            activeStream = stream
            val primary = audioTypes(stream).first()
            max = am.getStreamMaxVolume(primary).coerceAtLeast(1)
            volume = am.getStreamVolume(primary).coerceIn(0, max)
            if (volume > 0) lastAudibleVolumes[stream] = volume
            slider.max = max
            slider.progress = volume
            for ((item, view) in streamChips) styleChip(view, item == activeStream)
            updateLabels()
            resetHideTimer()
        }

        val streamRow = chipRow()
        for (stream in VolumePanelStream.entries) {
            val view = chip(localized.getString(labelRes(stream))) { loadStream(stream) }
            streamChips[stream] = view
            streamRow.addView(view)
        }

        fun renderMedia(info: MediaSnapshot?) {
            mediaTitle.text = VolumePanelMedia.displayTitle(
                info?.title.orEmpty(),
                info?.artist.orEmpty(),
                localized.getString(R.string.volume_panel_no_media)
            )
            playPauseButton.text = if (info?.isPlaying == true) {
                localized.getString(R.string.volume_panel_pause)
            } else {
                localized.getString(R.string.volume_panel_play)
            }
        }

        fun refreshMedia() {
            mediaInfo = SystemController.mediaInfo()
            renderMedia(mediaInfo)
        }

        fun hasDndAccess(): Boolean =
            runCatching { nm?.isNotificationPolicyAccessGranted == true }.getOrDefault(false)

        fun openDndAccess() {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }

        fun toast(resId: Int) {
            runCatching {
                Toast.makeText(context.applicationContext, localized.getString(resId), Toast.LENGTH_SHORT).show()
            }
        }

        fun setRingerMode(mode: Int, messageRes: Int) {
            resetHideTimer()
            if (!hasDndAccess()) {
                toast(R.string.volume_panel_dnd_access)
                openDndAccess()
                return
            }
            val ok = runCatching {
                am.ringerMode = mode
                true
            }.getOrDefault(false)
            if (ok) {
                toast(messageRes)
                loadStream(activeStream)
            }
        }

        fun toggleDnd() {
            resetHideTimer()
            if (!hasDndAccess()) {
                toast(R.string.volume_panel_dnd_access)
                openDndAccess()
                return
            }
            val manager = nm ?: return
            val dndActive = runCatching {
                manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE
            }.getOrDefault(false)
            val target = if (dndActive) {
                NotificationManager.INTERRUPTION_FILTER_ALL
            } else {
                NotificationManager.INTERRUPTION_FILTER_NONE
            }
            val ok = runCatching {
                manager.setInterruptionFilter(target)
                true
            }.getOrDefault(false)
            if (ok) {
                toast(if (dndActive) R.string.volume_panel_dnd_off else R.string.volume_panel_dnd_on)
            }
        }

        val down = button("−", localized.getString(R.string.volume_panel_down)) {
            setVolume(VolumePanelMath.step(volume, max, -buttonStep))
        }
        muteButton = button(localized.getString(R.string.volume_panel_mute), null) {
            val last = lastAudibleVolumes[activeStream] ?: -1
            val (newVolume, newLast) = VolumePanelMath.toggleMute(volume, max, last)
            lastAudibleVolumes[activeStream] = newLast
            setVolume(newVolume)
        }
        val up = button("+", localized.getString(R.string.volume_panel_up)) {
            setVolume(VolumePanelMath.step(volume, max, buttonStep))
        }
        val previousButton = button("⏮", localized.getString(R.string.volume_panel_previous)) {
            SystemController.mediaPrevious()
            resetHideTimer()
            mainHandler.postDelayed({ if (currentView === root) refreshMedia() }, 700L)
        }
        playPauseButton = button(
            localized.getString(R.string.volume_panel_play),
            localized.getString(R.string.volume_panel_play)
        ) {
            val current = mediaInfo
            if (current != null) {
                val playing = current.isPlaying
                mediaInfo = current.copy(isPlaying = !playing)
                renderMedia(mediaInfo)
                if (playing) SystemController.mediaPause() else SystemController.mediaPlay()
            }
            resetHideTimer()
        }
        val nextButton = button("⏭", localized.getString(R.string.volume_panel_next)) {
            SystemController.mediaNext()
            resetHideTimer()
            mainHandler.postDelayed({ if (currentView === root) refreshMedia() }, 700L)
        }
        mediaTitle = TextView(context).apply {
            setTextColor(Color.parseColor("#CCFFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                setVolume(progress)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                resetHideTimer()
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                resetHideTimer()
            }
        })

        val silentChip = chip(localized.getString(R.string.volume_panel_silent)) {
            setRingerMode(AudioManager.RINGER_MODE_SILENT, R.string.volume_panel_silent_on)
        }
        val vibrateChip = chip(localized.getString(R.string.volume_panel_vibrate)) {
            setRingerMode(AudioManager.RINGER_MODE_VIBRATE, R.string.volume_panel_vibrate_on)
        }
        val dndChip = chip(localized.getString(R.string.volume_panel_dnd)) { toggleDnd() }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(close, LinearLayout.LayoutParams(dp(32), dp(32)))
        }
        val sliderRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(slider)
            addView(percentLabel, LinearLayout.LayoutParams(dp(56), LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        val buttonsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(down)
            addView(muteButton)
            addView(up)
        }
        val mediaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(previousButton)
            addView(playPauseButton)
            addView(nextButton)
        }
        val quickRow = chipRow().apply {
            addView(silentChip)
            addView(vibrateChip)
            addView(dndChip)
        }

        root.addView(header, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        root.addView(
            scrollRow(streamRow),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        )
        root.addView(
            sliderRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            }
        )
        root.addView(
            buttonsRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        )
        root.addView(
            mediaTitle,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        )
        root.addView(
            mediaRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(2)
            }
        )
        root.addView(
            scrollRow(quickRow),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        )
        loadStream(activeStream)
        refreshMedia()

        val screenWidth = wm.currentWindowMetrics.bounds.width()
        val maxWidth = (screenWidth - dp(24)).coerceAtLeast(dp(160))
        val baseWidth = maxWidth.coerceAtMost(dp(340)).coerceAtLeast(dp(200))
        val panelWidth = VolumePanelMath.panelWidth(baseWidth, panelScale, dp(200), maxWidth)
        val params = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = if (panelPosition == VolumePanelMath.POSITION_TOP) {
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            } else {
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            }
            y = dp(72)
        }
        val added = runCatching { wm.addView(root, params) }.isSuccess
        if (!added) {
            runCatching {
                am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_SAME,
                    AudioManager.FLAG_SHOW_UI
                )
            }
            return
        }
        currentView = root
        // Garde le titre et l'état lecture/pause à jour pendant que le panneau est visible.
        val refreshRun = object : Runnable {
            override fun run() {
                if (currentView !== root) return
                refreshMedia()
                mainHandler.postDelayed(this, MEDIA_REFRESH_MS)
            }
        }
        mediaRefreshRunnable = refreshRun
        mainHandler.postDelayed(refreshRun, MEDIA_REFRESH_MS)
        resetHideTimer()
    }

    private fun resetHideTimer() {
        hideRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable { hideCurrent() }
        hideRunnable = runnable
        mainHandler.postDelayed(runnable, currentHideDelayMs)
    }

    private fun hideCurrent() {
        hideRunnable?.let { mainHandler.removeCallbacks(it) }
        hideRunnable = null
        mediaRefreshRunnable?.let { mainHandler.removeCallbacks(it) }
        mediaRefreshRunnable = null
        val view = currentView ?: return
        currentView = null
        runCatching {
            val wm = view.context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            wm?.removeView(view)
        }
    }
}
