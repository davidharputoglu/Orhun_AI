package com.harputoglu.orhun.util

import android.Manifest
import android.content.ContentValues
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

/** Événement d'agenda du jour (identifiant, titre, horaires et libellé « HH:mm »). */
data class CalendarEventInfo(
    val id: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val timeLabel: String
)

/** Agenda : ajout, lecture des événements du jour, modification et suppression. */
object CalendarHelper {

    private fun hasPermission(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun canRead(context: Context): Boolean = hasPermission(context, Manifest.permission.READ_CALENDAR)

    fun canWrite(context: Context): Boolean = hasPermission(context, Manifest.permission.WRITE_CALENDAR)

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
    suspend fun todayEvents(context: Context): List<Pair<String, String>> =
        todayEventsDetailed(context).map { it.title to it.timeLabel }

    /** Événements d'aujourd'hui avec leur identifiant et leurs horaires complets. */
    suspend fun todayEventsDetailed(context: Context): List<CalendarEventInfo> {
        if (!canRead(context)) return emptyList()
        return withContext(Dispatchers.IO) {
            val result = ArrayList<CalendarEventInfo>()
            runCatching {
                val start = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val end = start + 24L * 60L * 60L * 1000L
                val projection = arrayOf(
                    CalendarContract.Events._ID,
                    CalendarContract.Events.TITLE,
                    CalendarContract.Events.DTSTART,
                    CalendarContract.Events.DTEND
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
                        val id = cursor.getLong(0)
                        val title = cursor.getString(1) ?: ""
                        val dtStart = cursor.getLong(2)
                        val rawEnd = if (cursor.isNull(3)) 0L else cursor.getLong(3)
                        val dtEnd = if (rawEnd > dtStart) rawEnd else dtStart + 3_600_000L
                        result.add(
                            CalendarEventInfo(
                                id = id,
                                title = title,
                                startMillis = dtStart,
                                endMillis = dtEnd,
                                timeLabel = formatter.format(Date(dtStart))
                            )
                        )
                    }
                }
            }
            result
        }
    }

    /**
     * Modifie un événement existant (titre et horaires).
     * Nécessite la permission WRITE_CALENDAR ; retourne false si l'événement est en lecture seule.
     */
    suspend fun updateEvent(
        context: Context,
        eventId: Long,
        title: String,
        beginMillis: Long,
        endMillis: Long
    ): Boolean {
        if (!canWrite(context)) return false
        if (eventId <= 0L || endMillis <= beginMillis) return false
        return withContext(Dispatchers.IO) {
            runCatching {
                val values = ContentValues().apply {
                    put(CalendarContract.Events.TITLE, title.trim())
                    put(CalendarContract.Events.DTSTART, beginMillis)
                    put(CalendarContract.Events.DTEND, endMillis)
                }
                val rows = context.contentResolver.update(
                    CalendarContract.Events.CONTENT_URI,
                    values,
                    "${CalendarContract.Events._ID} = ?",
                    arrayOf(eventId.toString())
                )
                rows > 0
            }.getOrDefault(false)
        }
    }

    /** Supprime un événement existant. Nécessite WRITE_CALENDAR. */
    suspend fun deleteEvent(context: Context, eventId: Long): Boolean {
        if (!canWrite(context)) return false
        if (eventId <= 0L) return false
        return withContext(Dispatchers.IO) {
            runCatching {
                val rows = context.contentResolver.delete(
                    CalendarContract.Events.CONTENT_URI,
                    "${CalendarContract.Events._ID} = ?",
                    arrayOf(eventId.toString())
                )
                rows > 0
            }.getOrDefault(false)
        }
    }
}
