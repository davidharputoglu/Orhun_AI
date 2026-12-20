package com.harputoglu.orhun.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Agenda : ajout d'un rendez-vous via l'application calendrier, lecture des événements du jour. */
object CalendarHelper {

    /** Ouvre le formulaire d'ajout d'événement (aucune permission requise). */
    fun createEvent(
        context: Context,
        title: String,
        beginMillis: Long,
        endMillis: Long,
        location: String = ""
    ): Boolean {
        val intent = Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .apply {
                putExtra(CalendarContract.Events.TITLE, title)
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMillis)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
                if (location.isNotBlank()) putExtra(CalendarContract.Events.EVENT_LOCATION, location)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** Événements d'aujourd'hui : couples (titre, heure « HH:mm »). Vide si la permission manque. */
    suspend fun todayEvents(context: Context): List<Pair<String, String>> {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList()
        return withContext(Dispatchers.IO) {
            val result = ArrayList<Pair<String, String>>()
            runCatching {
                val start = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val end = start + 24L * 60L * 60L * 1000L
                val projection = arrayOf(
                    CalendarContract.Events.TITLE,
                    CalendarContract.Events.DTSTART
                )
                val selection = "${CalendarContract.Events.DTSTART} >= ? AND " +
                    "${CalendarContract.Events.DTSTART} < ? AND ${CalendarContract.Events.DELETED} = 0"
                val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
                context.contentResolver.query(
                    CalendarContract.Events.CONTENT_URI,
                    projection,
                    selection,
                    arrayOf(start.toString(), end.toString()),
                    "${CalendarContract.Events.DTSTART} ASC"
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val title = cursor.getString(0) ?: ""
                        val dt = cursor.getLong(1)
                        result.add(title to formatter.format(Date(dt)))
                    }
                }
            }
            result
        }
    }
}
