package com.ravi7mech.yify.stream

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Tracks whether the current network is unmetered (Wi-Fi / Ethernet), for "Wi-Fi only" downloads. */
class NetworkMonitor(context: Context) {

    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val _unmetered = MutableStateFlow(isUnmetered(connectivity.getNetworkCapabilities(connectivity.activeNetwork)))
    val unmetered: StateFlow<Boolean> = _unmetered.asStateFlow()

    init {
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                _unmetered.value = isUnmetered(caps)
            }

            override fun onLost(network: Network) {
                _unmetered.value = false
            }
        })
    }

    private fun isUnmetered(caps: NetworkCapabilities?) =
        caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
}
