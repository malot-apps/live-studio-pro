package com.example.broadcast

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.model.NetworkHealth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Real Android ConnectivityManager monitor reporting live transport, metered status,
 * and estimated upstream/downstream link bandwidth.
 */
class NetworkMonitor(context: Context) {

    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _networkHealth = MutableStateFlow(readCurrentHealth())
    val networkHealth: StateFlow<NetworkHealth> = _networkHealth.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _networkHealth.value = readCurrentHealth()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _networkHealth.value = parseCapabilities(networkCapabilities)
        }

        override fun onLost(network: Network) {
            _networkHealth.value = NetworkHealth(
                isConnected = false,
                transportLabel = "Offline",
            )
        }
    }

    private var registered = false

    fun start() {
        if (registered) return
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            registered = true
            _networkHealth.value = readCurrentHealth()
        }
    }

    fun stop() {
        if (!registered) return
        runCatching { cm.unregisterNetworkCallback(callback) }
        registered = false
    }

    private fun readCurrentHealth(): NetworkHealth {
        val active = cm.activeNetwork ?: return NetworkHealth(isConnected = false, transportLabel = "Offline")
        val caps = cm.getNetworkCapabilities(active) ?: return NetworkHealth(isConnected = false, transportLabel = "Offline")
        return parseCapabilities(caps)
    }

    private fun parseCapabilities(caps: NetworkCapabilities): NetworkHealth {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            hasInternet -> "Connected"
            else -> "Offline"
        }
        val metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        return NetworkHealth(
            isConnected = hasInternet,
            transportLabel = transport,
            isMetered = metered,
            upstreamKbps = caps.linkUpstreamBandwidthKbps.coerceAtLeast(0),
            downstreamKbps = caps.linkDownstreamBandwidthKbps.coerceAtLeast(0),
        )
    }
}
