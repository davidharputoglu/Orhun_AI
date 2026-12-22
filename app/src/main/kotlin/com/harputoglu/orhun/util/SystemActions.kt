package com.harputoglu.orhun.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import java.io.File

object SystemActions {

    fun makeCall(context: Context, phoneNumber: String) {
        val canCall = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        val intent = Intent(
            if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL,
            Uri.parse("tel:${Uri.encode(phoneNumber)}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    /** Appelle via l'application préférée (téléphone, WhatsApp, Telegram ou Signal). */
    fun callVia(context: Context, app: String, phoneNumber: String): Boolean =
        MessageSender.openCall(context, app, phoneNumber)

    fun sendSms(context: Context, phoneNumber: String, message: String): Boolean =
        MessageSender.open(context, PreferredApps.SMS, phoneNumber, message)

    /** Ouvre une conversation dans l'application choisie (SMS, WhatsApp, Telegram, etc.). */
    fun sendMessageVia(context: Context, app: String, target: String, message: String): Boolean =
        MessageSender.open(context, app, target, message)

    /** Envoie un fichier local via l'application de fichiers choisie. */
    fun sendFileVia(context: Context, app: String, target: String?, file: File, mime: String? = null): Boolean =
        FileSharing.shareFile(context, file, mime, PreferredApps.normalizeFileApp(app), target)

    /** Partage un document choisi (URI) via l'application de fichiers choisie. */
    fun shareUriVia(context: Context, app: String, uri: Uri, mime: String? = null, title: String? = null): Boolean =
        FileSharing.shareContentUri(context, uri, mime, PreferredApps.normalizeFileApp(app), title)

    fun openApplication(context: Context, packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        intent?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(it)
        }
    }

    /** Ouvre l'application e-mail sur le composeur avec destinataire, objet et message. */
    fun composeEmail(context: Context, to: String, subject: String, body: String): Boolean {
        val uri = Uri.parse(AppIntents.mailtoUri(to, subject, body))
        val sendTo = Intent(Intent.ACTION_SENDTO, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(sendTo) }.isSuccess) return true
        // Repli : partage e-mail générique (Gmail et autres applications compatibles).
        val fallback = Intent(Intent.ACTION_SEND).apply {
            type = "message/rfc822"
            if (to.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(fallback) }.isSuccess
    }

    /** Ouvre l'itinéraire vers [destination] dans Google Maps ou une application compatible. */
    fun openNavigation(context: Context, destination: String): Boolean {
        if (destination.isBlank()) return false
        val pkg = "com.google.android.apps.maps"
        val mapsInstalled = runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
        if (mapsInstalled) {
            val gm = Intent(Intent.ACTION_VIEW, Uri.parse(AppIntents.mapsNavigationUri(destination))).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(gm) }.isSuccess) return true
        }
        val geo = Intent(Intent.ACTION_VIEW, Uri.parse(AppIntents.mapsGeoUri(destination))).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(geo) }.isSuccess
    }

    fun openUrl(context: Context, url: String): Boolean {
        val clean = url.trim()
        if (clean.isEmpty()) return false
        val full = if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "https://$clean"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(full)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** Ouvre une recherche Google dans le navigateur (aucune requête réseau dans Orhun). */
    fun openBrowserSearch(context: Context, query: String): Boolean {
        if (query.isBlank()) return false
        return openUrl(context, AppIntents.browserSearchUrl(query))
    }

    /** Ouvre le navigateur sur la page d'accueil Google. */
    fun openBrowser(context: Context): Boolean = openUrl(context, "https://www.google.com")
}
