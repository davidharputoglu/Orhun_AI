package com.harputoglu.orhun.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ui.HomeActivity
import com.harputoglu.orhun.ui.VoiceInputActivity

/** Outils partagés par les trois widgets d'écran d'accueil. */
internal object WidgetsCommon {
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun openHome(context: Context, tab: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, HomeActivity::class.java).apply {
            putExtra(HomeActivity.EXTRA_TAB, tab)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(context, requestCode, intent, FLAGS)
    }

    fun openVoice(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, VoiceInputActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return PendingIntent.getActivity(context, requestCode, intent, FLAGS)
    }

    /** Ouvre le point d'entrée de l'application (robot flottant ou onboarding). */
    fun openLauncher(context: Context, requestCode: Int): PendingIntent {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(context, HomeActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, requestCode, intent, FLAGS)
    }
}

/** Widget 1x1 : le robot, appui pour lancer Orhun. */
class OrhunWidgetSmall : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_small)
            views.setOnClickPendingIntent(R.id.widget_small_image, WidgetsCommon.openLauncher(context, 11))
            appWidgetManager.updateAppWidget(id, views)
        }
    }
}

/** Widget 2x2 : titre, bouton Demander (onglet Assistant) et bouton Vocal. */
class OrhunWidgetMedium : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_medium)
            views.setOnClickPendingIntent(
                R.id.widget_medium_ask,
                WidgetsCommon.openHome(context, HomeActivity.TAB_AI, 21)
            )
            views.setOnClickPendingIntent(
                R.id.widget_medium_voice,
                WidgetsCommon.openVoice(context, 22)
            )
            appWidgetManager.updateAppWidget(id, views)
        }
    }
}

/** Widget 4x2 : Notes, Assistant, Vocal et Paramètres. */
class OrhunWidgetWide : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_wide)
            views.setOnClickPendingIntent(
                R.id.widget_wide_notes,
                WidgetsCommon.openHome(context, HomeActivity.TAB_NOTES, 31)
            )
            views.setOnClickPendingIntent(
                R.id.widget_wide_ai,
                WidgetsCommon.openHome(context, HomeActivity.TAB_AI, 32)
            )
            views.setOnClickPendingIntent(
                R.id.widget_wide_voice,
                WidgetsCommon.openVoice(context, 33)
            )
            views.setOnClickPendingIntent(
                R.id.widget_wide_settings,
                WidgetsCommon.openHome(context, HomeActivity.TAB_SETTINGS, 34)
            )
            appWidgetManager.updateAppWidget(id, views)
        }
    }
}
