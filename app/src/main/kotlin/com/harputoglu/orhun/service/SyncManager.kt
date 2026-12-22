package com.harputoglu.orhun.service

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Garde le serveur de synchronisation local actif quand l'utilisateur l'a activé.
 * Expose aussi un état observable pour l'écran Paramètres (serveur actif, dernier échange).
 */
object SyncManager {
    data class Status(
        val running: Boolean = false,
        val busy: Boolean = false,
        val lastMessage: String = "",
        val lastTotal: Int = 0,
        val updatedAt: Long = 0L
    )

    @Volatile
    private var service: SyncService? = null

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status

    fun start(context: Context) {
        if (service != null) return
        val app = context.applicationContext
        service = runCatching { SyncService(app) { } }.getOrNull()
        val running = service != null
        _status.value = _status.value.copy(running = running, updatedAt = System.currentTimeMillis())
    }

    fun stop() {
        runCatching { service?.stop() }
        service = null
        _status.value = _status.value.copy(running = false, busy = false, updatedAt = System.currentTimeMillis())
    }

    fun restart(context: Context) {
        stop()
        start(context)
    }

    fun isRunning(): Boolean = service != null

    fun markServerRunning(running: Boolean) {
        _status.value = _status.value.copy(running = running, updatedAt = System.currentTimeMillis())
    }

    fun setBusy(busy: Boolean) {
        _status.value = _status.value.copy(busy = busy, updatedAt = System.currentTimeMillis())
    }

    fun report(message: String, total: Int = 0) {
        _status.value = _status.value.copy(
            lastMessage = message,
            lastTotal = total,
            busy = false,
            updatedAt = System.currentTimeMillis()
        )
    }
}
