package com.harputoglu.orhun.cast

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.CastActivity
import kotlinx.coroutines.runBlocking

/** Maintient le serveur HTTP local actif pendant la diffusion d'un fichier. */
class CastService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Thread {
                runBlocking { CastManager.stop(applicationContext) }
                stopSelf()
            }.start()
            return START_NOT_STICKY
        }
        if (UserPreferences(applicationContext).incognito || !CastMediaServer.isServing()) {
            stopSelf()
            return START_NOT_STICKY
        }
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.cast_notification_channel),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val started = runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(intent?.getStringExtra(EXTRA_TITLE).orEmpty()),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                } else {
                    0
                }
            )
        }.isSuccess
        if (!started) {
            CastMediaServer.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        CastMediaServer.stop()
        super.onDestroy()
    }

    private fun buildNotification(title: String) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_orhun)
        .setContentTitle(getString(R.string.cast_notification_title))
        .setContentText(getString(R.string.cast_notification_text, title.ifBlank { "Média" }))
        .setOngoing(true)
        .setSilent(true)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, CastActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .addAction(
            0,
            getString(R.string.cast_notification_stop),
            PendingIntent.getService(
                this,
                1,
                Intent(this, CastService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    companion object {
        const val CHANNEL_ID = "orhun_cast"
        private const val NOTIFICATION_ID = 4218
        private const val EXTRA_TITLE = "title"
        private const val ACTION_STOP = "com.harputoglu.orhun.action.STOP_CAST"

        fun start(context: Context, title: String) {
            runCatching {
                val intent = Intent(context, CastService::class.java).putExtra(EXTRA_TITLE, title)
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            CastMediaServer.stop()
            runCatching { context.stopService(Intent(context, CastService::class.java)) }
        }
    }
}
