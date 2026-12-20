package com.harputoglu.orhun.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.harputoglu.orhun.data.local.prefs.UserPreferences

/**
 * Ouvre WhatsApp ou l'application SMS sur la conversation d'un numéro avec le message pré-rempli.
 * L'utilisateur garde toujours le dernier geste (appui sur Envoyer), comme le demande Android.
 */
object MessageSender {

    fun appLabel(app: String): String =
        if (app == UserPreferences.APP_WHATSAPP) "WhatsApp" else "SMS"

    fun open(context: Context, app: String, number: String, message: String): Boolean {
        val cleanNumber = number.trim()
        if (cleanNumber.isEmpty()) return false
        return try {
            val intent = if (app == UserPreferences.APP_WHATSAPP) {
                val digits = cleanNumber.filter { it.isDigit() }
                if (digits.isEmpty()) return false
                val query = if (message.isBlank()) "" else "?text=${Uri.encode(message)}"
                Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits$query"))
            } else {
                Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(cleanNumber)}")).apply {
                    if (message.isNotBlank()) putExtra("sms_body", message)
                }
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }
}
