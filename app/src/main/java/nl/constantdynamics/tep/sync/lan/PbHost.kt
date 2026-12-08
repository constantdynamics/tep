package nl.constantdynamics.tep.sync.lan

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * Makes Tep findable for Power Booster in the home network while it is paired: the small server plus a network
 * service `_tep._tcp` (mDNS), so the phone needs no IP address.
 */
class PbHost(private val context: Context, handle: (String, String) -> Pair<Int, String>) {
    private val server = LanServer(handle)
    private var registration: NsdManager.RegistrationListener? = null

    @Synchronized
    fun update(on: Boolean) {
        if (on) start() else stop()
    }

    /**
     * Where the phone can reach Tep if it does not find it by itself, like "192.168.1.23:47474"; null while not
     * running or without a home-network address.
     */
    fun address(): String? {
        if (!server.running) return null
        val ip = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .sortedByDescending { it.name.startsWith("wlan") }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        }.getOrNull() ?: return null
        return "$ip:${server.port}"
    }

    private fun start() {
        if (server.running) return
        val port = runCatching { server.start() }.getOrNull() ?: return
        val nsd = context.getSystemService(NsdManager::class.java) ?: return
        val info = NsdServiceInfo().apply {
            serviceName = "Tep"
            serviceType = PbLan.SERVICE_TYPE
            this.port = port
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {}
            override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) {}
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) {}
        }
        if (runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, l) }.isSuccess) registration = l
    }

    private fun stop() {
        registration?.let { l -> runCatching { context.getSystemService(NsdManager::class.java)?.unregisterService(l) } }
        registration = null
        server.stop()
    }
}
