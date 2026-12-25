package com.harputoglu.orhun.cast

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Découverte mDNS des appareils Chromecast et Android TV compatible Cast. */
object CastDiscovery {

    data class Device(val name: String, val host: String, val port: Int = 8009)

    private const val SERVICE_TYPE = "_googlecast._tcp."

    private val _devices = MutableStateFlow<List<Device>>(emptyList())
    val devices: StateFlow<List<Device>> = _devices

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching

    private var manager: NsdManager? = null
    private var listener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private val pending = ArrayDeque<NsdServiceInfo>()
    private var resolving = false

    @Synchronized
    fun start(context: Context) {
        val app = context.applicationContext
        val nsd = app.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        stop()
        manager = nsd
        _devices.value = emptyList()
        runCatching {
            val wifi = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("orhun-cast")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }
        val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _searching.value = true
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                val type = serviceInfo.serviceType ?: return
                if (!type.startsWith("_googlecast._tcp")) return
                synchronized(this@CastDiscovery) { pending.addLast(serviceInfo) }
                resolveNext()
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val host = serviceInfo.host?.hostAddress
                val name = serviceInfo.serviceName
                _devices.value = _devices.value.filterNot { device ->
                    (name != null && device.name == name) || (host != null && device.host == host)
                }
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
        runCatching {
            nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discovery)
            _searching.value = true
        }.onFailure {
            _searching.value = false
            listener = null
            manager = null
            releaseMulticast()
        }
    }

    @Synchronized
    fun stop() {
        val nsd = manager
        val active = listener
        listener = null
        manager = null
        synchronized(this@CastDiscovery) {
            pending.clear()
            resolving = false
        }
        _searching.value = false
        if (nsd != null && active != null) {
            runCatching { nsd.stopServiceDiscovery(active) }
        }
        releaseMulticast()
    }

    private fun releaseMulticast() {
        runCatching { multicastLock?.release() }
        multicastLock = null
    }

    private fun resolveNext() {
        val nsd = manager ?: return
        val info = synchronized(this@CastDiscovery) {
            if (resolving || pending.isEmpty()) return
            resolving = true
            pending.removeFirst()
        }
        runCatching {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    done()
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    val host = serviceInfo.host?.hostAddress
                    val name = serviceInfo.serviceName
                    val port = serviceInfo.port.takeIf { it > 0 } ?: 8009
                    if (!host.isNullOrBlank() && !name.isNullOrBlank()) {
                        val device = Device(name, host, port)
                        _devices.value = _devices.value.filterNot {
                            it.name == name || (it.host == host && it.port == port)
                        } + device
                    }
                    done()
                }

                private fun done() {
                    synchronized(this@CastDiscovery) { resolving = false }
                    resolveNext()
                }
            })
        }.onFailure {
            synchronized(this@CastDiscovery) { resolving = false }
        }
    }
}
