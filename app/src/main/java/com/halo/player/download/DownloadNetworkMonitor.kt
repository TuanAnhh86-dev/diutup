package com.halo.player.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

data class NetworkConnectivityState(
    val hasInternet: Boolean = false,
    val hasWifi: Boolean = false
) {
    fun isEligible(wifiOnly: Boolean): Boolean {
        return if (wifiOnly) hasWifi else hasInternet
    }
}

/**
 * Observes live Wi-Fi and general Internet availability via [ConnectivityManager]
 * so active download sessions pause gracefully on disconnect and auto-resume
 * whenever Wi-Fi/network recovers while the app remains in recents.
 */
@Singleton
class DownloadNetworkMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val connectivityManager: ConnectivityManager
        get() = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val registered = AtomicBoolean(false)
    private val _state = MutableStateFlow(readCurrentState())
    val state: StateFlow<NetworkConnectivityState> = _state.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refresh()
        }

        override fun onLost(network: Network) {
            refresh()
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            refresh()
        }

        override fun onUnavailable() {
            refresh()
        }
    }

    fun startMonitoring() {
        refresh()
        if (registered.compareAndSet(false, true)) {
            val ok = runCatching {
                connectivityManager.registerDefaultNetworkCallback(callback)
            }.isSuccess
            if (!ok) {
                registered.set(false)
            }
        }
    }

    fun stopMonitoring() {
        if (registered.compareAndSet(true, false)) {
            runCatching {
                connectivityManager.unregisterNetworkCallback(callback)
            }
        }
    }

    fun refresh(): NetworkConnectivityState {
        val current = readCurrentState()
        _state.value = current
        return current
    }

    fun isEligibleNow(wifiOnly: Boolean): Boolean {
        return refresh().isEligible(wifiOnly)
    }

    suspend fun awaitEligibleNetwork(wifiOnlyFlow: StateFlow<Boolean>) {
        if (isEligibleNow(wifiOnlyFlow.value)) return
        combine(state, wifiOnlyFlow) { net, wifiOnly ->
            net.isEligible(wifiOnly)
        }.first { it }
    }

    @Suppress("DEPRECATION")
    private fun readCurrentState(): NetworkConnectivityState {
        val cm = connectivityManager
        val activeNetwork = cm.activeNetwork
        val activeCaps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        if (activeCaps != null && activeCaps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return NetworkConnectivityState(
                hasInternet = true,
                hasWifi = activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            )
        }

        // Check all currently attached networks in case default network handover is settling
        val allNetworks = runCatching { cm.allNetworks }.getOrNull().orEmpty()
        var foundInternet = false
        var foundWifi = false
        for (net in allNetworks) {
            val caps = cm.getNetworkCapabilities(net) ?: continue
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                foundInternet = true
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    foundWifi = true
                }
            }
        }
        return NetworkConnectivityState(hasInternet = foundInternet, hasWifi = foundWifi)
    }
}
