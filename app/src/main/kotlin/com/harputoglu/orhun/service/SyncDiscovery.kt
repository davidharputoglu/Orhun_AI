package com.harputoglu.orhun.service

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Découverte des appareils Orhun sur le réseau local (mDNS / DNS-SD, service `_orhun._tcp`).
 * Ne transmet aucun jeton : l'appairage reste manuel avec le même jeton sur les deux appareils.
 */
object SyncDiscovery {
    data class FoundDevice(val name: String, val host: String, val port: Int)

    private const val SERVICE_TYPE = "_orhun._tcp."

    private val _devices = MutableStateFlow<List<FoundDevice>>(emptyList())
    val devices: StateFlow<List<FoundDevice>> = _devices

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching

    private var manager: NsdManager? = null
    private var listener: NsdManager.DiscoveryListener? = null
    private val pending = ArrayDeque<NsdServiceInfo>()
    private var resolving = false

    fun start(context: Context) {
        // Incognito : pas de synchronisation, donc pas de recherche sur le réseau.
        if (UserPreferences(context.applicationContext).incognito) return
        val nsd = context.applicationContext
            .getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        stop()
        manager = nsd
        _devices.value = emptyList()
        val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _searching.value = true
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                val type = serviceInfo.serviceType ?: return
                if (!type.startsWith("_orhun._tcp")) return
                if (serviceInfo.serviceName?.startsWith("Orhun_") != true) return
                synchronized(this@SyncDiscovery) { pending.addLast(serviceInfo) }
                resolveNext()
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val name = serviceInfo.serviceName ?: return
                _devices.value = _devices.value.filterNot { it.name == name }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                _searching.value = false
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _searching.value = false
                stop()
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                _searching.value = false
            }
        }
        listener = discovery
        try {
            nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discovery)
            _searching.value = true
        } catch (e: Exception) {
            _searching.value = false
            listener = null
            manager = null
        }
    }

    fun stop() {
        val nsd = manager
        val active = listener
        listener = null
        manager = null
        synchronized(this) {
            pending.clear()
            resolving = false
        }
        _searching.value = false
        if (nsd != null && active != null) {
            runCatching { nsd.stopServiceDiscovery(active) }
        }
    }

    private fun resolveNext() {
        val nsd = manager ?: return
        val info = synchronized(this) {
            if (resolving || pending.isEmpty()) return
            resolving = true
            pending.removeFirst()
        }
        try {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    done()
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    val host = serviceInfo.host?.hostAddress
                    val name = serviceInfo.serviceName
                    val port = serviceInfo.port
                    if (!host.isNullOrBlank() && !name.isNullOrBlank() && port > 0) {
                        val device = FoundDevice(name, host, port)
                        _devices.value = _devices.value.filterNot { it.name == name } + device
                    }
                    done()
                }

                private fun done() {
                    synchronized(this@SyncDiscovery) { resolving = false }
                    resolveNext()
                }
            })
        } catch (e: Exception) {
            synchronized(this) { resolving = false }
        }
    }
}
