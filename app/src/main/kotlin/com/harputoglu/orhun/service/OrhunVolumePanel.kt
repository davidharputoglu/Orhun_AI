package com.harputoglu.orhun.service

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.AppLocale
import com.harputoglu.orhun.util.SystemController
import com.harputoglu.orhun.util.VolumePanelMath

/**
 * Panneau de volume propre à Orhun. Il remplace le panneau du téléphone quand une
 * commande de volume d'Orhun est exécutée, ou quand on règle le curseur du panneau.
 * Il ne règle que le volume multimédia. Sans la permission d'affichage par-dessus les
 * autres applications, il ne s'affiche pas et l'appelant garde le panneau du téléphone.
 */
object OrhunVolumePanel {
    private const val HIDE_DELAY_MS = 4_000L
    private const val ACCENT = "#00BFA5"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: View? = null
    private var hideRunnable: Runnable? = null
    private var lastAudible = -1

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

    private fun showOnMain(context: Context) {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        hideCurrent()

        val localized = runCatching { AppLocale.wrap(context) }.getOrDefault(context)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        var volume = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
        if (volume > 0) lastAudible = volume

        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()
        val accent = ColorStateList.valueOf(Color.parseColor(ACCENT))
        val track = ColorStateList.valueOf(Color.parseColor("#33FFFFFF"))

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
                    setColor(Color.parseColor("#22FFFFFF"))
                    cornerRadius = dp(14).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                    marginStart = dp(6)
                    marginEnd = dp(6)
                }
                setOnClickListener { onClick() }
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
                setColor(Color.parseColor("#22FFFFFF"))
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
            this.max = max
            progress = volume
            progressTintList = accent
            progressBackgroundTintList = track
            thumbTintList = accent
            splitTrack = false
            contentDescription = localized.getString(R.string.volume_panel_title)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        lateinit var muteButton: TextView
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
            volume = value.coerceIn(0, max)
            runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0) }
            if (volume > 0) lastAudible = volume
            if (slider.progress != volume) slider.progress = volume
            updateLabels()
            resetHideTimer()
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

        val down = button("−", localized.getString(R.string.volume_panel_down)) {
            setVolume(VolumePanelMath.step(volume, max, -1))
        }
        muteButton = button(localized.getString(R.string.volume_panel_mute), null) {
            val (newVolume, newLast) = VolumePanelMath.toggleMute(volume, max, lastAudible)
            lastAudible = newLast
            setVolume(newVolume)
        }
        val up = button("+", localized.getString(R.string.volume_panel_up)) {
            setVolume(VolumePanelMath.step(volume, max, 1))
        }
        val playButton = button(localized.getString(R.string.volume_panel_play), null) {
            SystemController.mediaPlay()
            resetHideTimer()
        }
        val pauseButton = button(localized.getString(R.string.volume_panel_pause), null) {
            SystemController.mediaPause()
            resetHideTimer()
        }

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
            addView(playButton)
            addView(pauseButton)
        }
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F214171C"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
            addView(header, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            addView(
                sliderRow,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(6)
                }
            )
            addView(
                buttonsRow,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(12)
                }
            )
            addView(
                mediaRow,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(6)
                }
            )
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_DOWN) resetHideTimer()
                false
            }
        }
        updateLabels()

        val screenWidth = wm.currentWindowMetrics.bounds.width()
        val panelWidth = (screenWidth - dp(24)).coerceAtMost(dp(340)).coerceAtLeast(dp(220))
        val params = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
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
        resetHideTimer()
    }

    private fun resetHideTimer() {
        hideRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable { hideCurrent() }
        hideRunnable = runnable
        mainHandler.postDelayed(runnable, HIDE_DELAY_MS)
    }

    private fun hideCurrent() {
        hideRunnable?.let { mainHandler.removeCallbacks(it) }
        hideRunnable = null
        val view = currentView ?: return
        currentView = null
        runCatching {
            val wm = view.context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            wm?.removeView(view)
        }
    }
}
