package com.harputoglu.orhun.service

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.harputoglu.orhun.data.local.prefs.UserPreferences

/**
 * Overlay discret de notifications sur Android TV : petite carte en haut à droite
 * affichée pendant 4 secondes, sans bouton et sans vol de focus. Actif uniquement en
 * mode TV, si l'option est activée et hors incognito.
 */
object TvNotificationOverlay {
    private const val PREFS = "orhun_tv_notif"
    private const val KEY_ENABLED = "enabled"
    private const val SHOW_MS = 4_000L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: View? = null
    private var hideRunnable: Runnable? = null

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun isTelevision(context: Context): Boolean = runCatching {
        val ui = context.getSystemService(Context.UI_MODE_SERVICE) as? android.app.UiModeManager
        ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    }.getOrDefault(false)

    /** Affiche la carte si l'appareil est une TV, l'option active et l'overlay autorisé. */
    fun maybeShow(context: Context, info: NotifInfo) {
        val app = context.applicationContext
        if (!isTelevision(app) || !isEnabled(app)) return
        if (UserPreferences(app).incognito) return
        if (!Settings.canDrawOverlays(app)) return
        val title = info.title.trim().ifBlank { info.appLabel }
        val text = info.text.trim().replace(Regex("\\s+"), " ").take(140)
        if (title.isBlank() && text.isBlank()) return
        mainHandler.post { showOnMain(app, info.appLabel, title, text) }
    }

    private fun showOnMain(context: Context, appLabel: String, title: String, text: String) {
        runCatching {
            hideCurrent()
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
            val density = context.resources.displayMetrics.density
            fun dp(value: Int): Int = (value * density).toInt()

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(12), dp(18), dp(12))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#E6121418"))
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), Color.parseColor("#55FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(dp(360), LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            val header = TextView(context).apply {
                this.text = if (appLabel.isNotBlank() && appLabel != title) "$appLabel · $title" else title
                setTextColor(Color.parseColor("#B8C4D6"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val body = TextView(context).apply {
                this.text = if (text.isNotBlank()) text else title
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            card.addView(header)
            card.addView(body)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                x = dp(28)
                y = dp(28)
            }
            wm.addView(card, params)
            currentView = card
            val runnable = Runnable { hideCurrent() }
            hideRunnable = runnable
            mainHandler.postDelayed(runnable, SHOW_MS)
        }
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
