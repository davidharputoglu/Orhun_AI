package com.harputoglu.orhun.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import com.harputoglu.orhun.data.local.prefs.UserPreferences

/**
 * Ouvre l'application choisie sur la conversation d'un contact (SMS, WhatsApp, Telegram,
 * Messenger, Signal, Instagram) avec le message pré-rempli quand l'application l'accepte.
 * L'utilisateur garde le dernier geste (appui sur Envoyer), comme le demande Android.
 */
object MessageSender {

    fun appLabel(app: String): String = PreferredApps.appLabel(app)

    /** Vrai si l'application est installée (toujours vrai pour SMS et appels système). */
    fun isInstalled(context: Context, app: String): Boolean {
        val pkg = PreferredApps.packageFor(app) ?: return true
        return SystemController.isPackageInstalled(context, pkg) ||
            (app == PreferredApps.WHATSAPP && SystemController.isPackageInstalled(context, "com.whatsapp.w4b"))
    }

    private fun launchApp(context: Context, app: String): Boolean {
        val candidates = when (app) {
            PreferredApps.WHATSAPP -> listOf("com.whatsapp", "com.whatsapp.w4b")
            else -> listOfNotNull(PreferredApps.packageFor(app))
        }
        for (pkg in candidates) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: continue
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(launch) }.isSuccess) return true
        }
        return false
    }

    /**
     * Ouvre la conversation. Retourne true si une activité a été lancée.
     * [app] accepte les identifiants de [PreferredApps] (sms, whatsapp, telegram, messenger,
     * signal, instagram).
     */
    fun open(context: Context, app: String, number: String, message: String): Boolean {
        val target = number.trim()
        if (target.isEmpty()) return false
        val safeApp = PreferredApps.normalizeMessageApp(app)
        if (safeApp == PreferredApps.SMS) {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(target)}")).apply {
                if (message.isNotBlank()) putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
            return false
        }
        val uriString = PreferredApps.conversationUri(safeApp, target, message)
        if (uriString != null) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            // Si l'application est installée, ouvrir directement l'application (pas le navigateur).
            val pkg = PreferredApps.packageFor(safeApp)
            if (pkg != null && safeApp != PreferredApps.WHATSAPP && isInstalled(context, safeApp)) {
                intent.setPackage(pkg)
            } else if (safeApp == PreferredApps.WHATSAPP) {
                val wa = when {
                    SystemController.isPackageInstalled(context, "com.whatsapp") -> "com.whatsapp"
                    SystemController.isPackageInstalled(context, "com.whatsapp.w4b") -> "com.whatsapp.w4b"
                    else -> null
                }
                if (wa != null) intent.setPackage(wa)
            }
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
            // Repli sans paquet (navigateur pour wa.me, etc.).
            val generic = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(generic) }.isSuccess) return true
        }
        // Dernier repli : ouvrir l'application (utile pour Messenger/Instagram avec un numéro).
        return launchApp(context, safeApp)
    }

    /**
     * Ouvre un appel : composeur/appel téléphone pour PHONE, ou conversation/contact de
     * l'application choisie (WhatsApp, Telegram, Signal) pour appeler depuis celle-ci.
     * Retourne true si une activité a été lancée.
     */
    fun openCall(context: Context, app: String, number: String): Boolean {
        val target = number.trim()
        if (target.isEmpty()) return false
        val safeApp = PreferredApps.normalizeCallApp(app)
        if (safeApp == PreferredApps.PHONE) {
            val canCall = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
                PackageManager.PERMISSION_GRANTED
            val intent = Intent(
                if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL,
                Uri.parse("tel:${Uri.encode(target)}")
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
            // Repli composeur si ACTION_CALL échoue.
            val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(target)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching { context.startActivity(dial) }.isSuccess
        }
        val uriString = PreferredApps.callUri(safeApp, target)
        if (uriString != null) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val pkg = PreferredApps.packageFor(safeApp)
            if (pkg != null && isInstalled(context, safeApp)) intent.setPackage(pkg)
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
            val generic = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(generic) }.isSuccess) return true
        }
        return launchApp(context, safeApp)
    }

    /** Envoi automatique possible ? (application supportée + accessibilité + permission gérée par l'appelant) */
    fun canAutoSend(context: Context, app: String): Boolean =
        PreferredApps.supportsAutoSend(app) && isInstalled(context, app)

    /**
     * Décide si l'envoi automatique peut être tenté. Sinon, l'appelant doit afficher
     * la notification avec le message prêt à envoyer.
     */
    fun shouldAttemptAutoSend(
        app: String,
        installed: Boolean,
        accessibilityActive: Boolean,
        permission: String,
        incognito: Boolean,
        childRestricted: Boolean,
        targetReachable: Boolean
    ): Boolean = !incognito && !childRestricted && installed && accessibilityActive && targetReachable &&
        PreferredApps.supportsAutoSend(app) &&
        (permission == UserPreferences.PERMISSION_ALLOW || permission == UserPreferences.PERMISSION_ONCE)
}
