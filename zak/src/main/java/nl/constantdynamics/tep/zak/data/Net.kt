package nl.constantdynamics.tep.zak.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/** Whether the phone is on wifi, or more precisely: on a network without a data limit (photos only go then). */
object Net {
    fun unmetered(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /** Calls [onChange] whenever the default network changes; returns the function that stops watching. */
    fun watch(ctx: Context, onChange: (unmetered: Boolean) -> Unit): () -> Unit {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return {}
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                onChange(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
            }

            override fun onLost(network: Network) {
                onChange(unmetered(ctx))
            }
        }
        try {
            cm.registerDefaultNetworkCallback(cb)
        } catch (e: Exception) {
            return {}
        }
        return { runCatching { cm.unregisterNetworkCallback(cb) } }
    }
}
