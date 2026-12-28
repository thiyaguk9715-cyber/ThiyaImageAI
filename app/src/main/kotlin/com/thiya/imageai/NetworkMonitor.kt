package com.thiya.imageai

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper

/**
 * Lightweight network reachability monitor using ConnectivityManager callbacks.
 * Emits updates on the main thread while registered and cleans up on stop/destroy.
 */
class NetworkMonitor(
    context: Context,
) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeCallback: ConnectivityManager.NetworkCallback? = null

    fun isOnline(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val hasSupportedTransport =
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)
        return hasInternet && hasSupportedTransport
    }

    fun register(onChanged: (Boolean) -> Unit) {
        if (activeCallback != null) return

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                mainHandler.post { onChanged(isOnline()) }
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                mainHandler.post { onChanged(isOnline()) }
            }

            override fun onLost(network: Network) {
                mainHandler.post { onChanged(isOnline()) }
            }

            override fun onUnavailable() {
                mainHandler.post { onChanged(false) }
            }
        }

        activeCallback = callback
        runCatching {
            connectivityManager.registerDefaultNetworkCallback(callback)
        }.onFailure {
            activeCallback = null
        }
    }

    fun unregister() {
        val callback = activeCallback ?: return
        activeCallback = null
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
    }
}
