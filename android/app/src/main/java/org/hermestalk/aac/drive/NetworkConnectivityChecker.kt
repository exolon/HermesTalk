package org.hermestalk.aac.drive

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Lightweight connectivity check used strictly to gate automatic Wi-Fi-only Google Drive
 * metadata update checks. Always fails closed to `false` when network state is unavailable.
 */
interface NetworkConnectivityChecker {
    fun isOnline(): Boolean
    fun isUnmeteredWifi(): Boolean

    companion object {
        val AlwaysWifi: NetworkConnectivityChecker = object : NetworkConnectivityChecker {
            override fun isOnline(): Boolean = true
            override fun isUnmeteredWifi(): Boolean = true
        }

        val Offline: NetworkConnectivityChecker = object : NetworkConnectivityChecker {
            override fun isOnline(): Boolean = false
            override fun isUnmeteredWifi(): Boolean = false
        }
    }
}

class AndroidNetworkConnectivityChecker(
    context: Context
) : NetworkConnectivityChecker {

    private val connectivityManager: ConnectivityManager? =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    override fun isOnline(): Boolean = runCatching {
        val caps = activeCapabilities() ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(false)

    override fun isUnmeteredWifi(): Boolean = runCatching {
        val caps = activeCapabilities() ?: return false
        val online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        online &&
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(false)

    private fun activeCapabilities(): NetworkCapabilities? {
        val cm = connectivityManager ?: return null
        val activeNetwork = cm.activeNetwork ?: return null
        return cm.getNetworkCapabilities(activeNetwork)
    }
}
