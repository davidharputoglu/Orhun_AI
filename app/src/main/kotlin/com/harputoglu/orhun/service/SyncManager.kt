package com.harputoglu.orhun.service

import android.content.Context

/**
 * Garde le serveur de synchronisation local actif quand l'utilisateur l'a activé.
 * Les messages reçus sont vérifiés avec le jeton partagé (voir SyncProtocol).
 */
object SyncManager {
    @Volatile
    private var service: SyncService? = null

    fun start(context: Context) {
        if (service != null) return
        service = runCatching {
            SyncService(context.applicationContext) { }
        }.getOrNull()
    }

    fun stop() {
        runCatching { service?.stop() }
        service = null
    }

    fun restart(context: Context) {
        stop()
        start(context)
    }

    fun isRunning(): Boolean = service != null
}
