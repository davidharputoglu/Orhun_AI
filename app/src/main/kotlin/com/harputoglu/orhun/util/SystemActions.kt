package com.harputoglu.orhun.util

import android.content.Context
import android.content.Intent
import android.net.Uri

object SystemActions {

    fun makeCall(context: Context, phoneNumber: String) {
        val intent = Intent(Intent.ACTION_CALL).apply {
            data = Uri.parse("tel:$phoneNumber")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun sendSms(context: Context, phoneNumber: String, message: String) {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:$phoneNumber")
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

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
