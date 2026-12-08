package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

enum class NetworkTier(val label: String) {
    OFFLINE("Offline"),
    SLOW_OR_METERED("Slow / Metered"),
    FAST("Fast"),
}

/**
 * Lightweight runtime network quality inspector backed by [ConnectivityManager].
 * Uses install-time ACCESS_NETWORK_STATE permission (already declared in AndroidManifest.xml).
 */
object NetworkQualityMonitor {
    private const val SLOW_DOWNSTREAM_KBPS = 1_500

    fun currentTier(context: Context): NetworkTier {
        val cm = context.applicationContext
            .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkTier.FAST

        val activeNetwork = cm.activeNetwork ?: return NetworkTier.OFFLINE
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return NetworkTier.OFFLINE

        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) return NetworkTier.OFFLINE

        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        if (!isValidated && !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        ) {
            return NetworkTier.OFFLINE
        }

        val isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val downstreamKbps = caps.linkDownstreamBandwidthKbps
        val isSlowLink = downstreamKbps in 1 until SLOW_DOWNSTREAM_KBPS

        return if (isSlowLink || (isMetered && caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))) {
            NetworkTier.SLOW_OR_METERED
        } else {
            NetworkTier.FAST
        }
    }

    fun isOnline(context: Context): Boolean = currentTier(context) != NetworkTier.OFFLINE
}
