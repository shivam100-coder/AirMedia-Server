package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

data class NetworkInfo(
    val isConnectedToLocalNetwork: Boolean = false,
    val isWifi: Boolean = false,
    val ipv4Address: String? = null,
    val interfaceName: String? = null
)

class NetworkMonitor(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _networkInfo = MutableStateFlow(readCurrentNetworkInfo())
    val networkInfo: StateFlow<NetworkInfo> = _networkInfo.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { refresh() }
        override fun onLost(network: Network) { refresh() }
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) { refresh() }
        override fun onLinkPropertiesChanged(network: Network, linkProperties: android.net.LinkProperties) { refresh() }
    }

    private var registered = false

    fun startMonitoring() {
        if (registered) return
        try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            connectivityManager.registerNetworkCallback(request, networkCallback)
            registered = true
        } catch (_: SecurityException) {
            // Fallback to on-demand reads
        } catch (_: Exception) {
            // Ignore registration failures on older OEM builds
        }
        refresh()
    }

    fun stopMonitoring() {
        if (!registered) return
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
        } finally {
            registered = false
        }
    }

    fun refresh(): NetworkInfo {
        val info = readCurrentNetworkInfo()
        _networkInfo.value = info
        return info
    }

    private fun readCurrentNetworkInfo(): NetworkInfo {
        var hasWifi = false
        var hasEthernet = false
        var wifiIpFromLink: String? = null

        try {
            val activeNetwork = connectivityManager.activeNetwork
            val caps = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
            if (caps != null) {
                hasWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                hasEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                if (hasWifi || hasEthernet) {
                    val props = connectivityManager.getLinkProperties(activeNetwork)
                    wifiIpFromLink = props?.linkAddresses
                        ?.mapNotNull { it.address as? Inet4Address }
                        ?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                        ?.hostAddress
                }
            }
        } catch (_: Exception) {
            // Fallback below inspects NetworkInterface list directly
        }

        if (wifiIpFromLink != null) {
            return NetworkInfo(
                isConnectedToLocalNetwork = true,
                isWifi = hasWifi,
                ipv4Address = wifiIpFromLink,
                interfaceName = if (hasWifi) "Wi-Fi" else "Ethernet"
            )
        }

        val candidates = mutableListOf<Triple<Int, String, String>>() // priority, name, ip
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return NetworkInfo()
            for (iface in Collections.list(interfaces)) {
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val name = iface.name.lowercase()
                if (name.startsWith("rmnet") || name.startsWith("ccmni") ||
                    name.startsWith("tun") || name.startsWith("ppp") ||
                    name.startsWith("tap") || name.startsWith("dummy")
                ) {
                    continue
                }
                val priority = when {
                    name.startsWith("wlan") -> 1
                    name.startsWith("ap") || name.startsWith("softap") -> 2
                    name.startsWith("eth") || name.startsWith("en") -> 3
                    name.startsWith("swlan") -> 4
                    else -> 5
                }
                for (addr in Collections.list(iface.inetAddresses)) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (isPrivateLanIp(ip)) {
                            candidates.add(Triple(priority, iface.name, ip))
                        }
                    }
                }
            }
        } catch (_: Exception) {
            return NetworkInfo()
        }

        val best = candidates.minByOrNull { it.first }
        return if (best != null) {
            NetworkInfo(
                isConnectedToLocalNetwork = true,
                isWifi = best.first <= 2 || best.first == 4,
                ipv4Address = best.third,
                interfaceName = best.second
            )
        } else {
            NetworkInfo(
                isConnectedToLocalNetwork = false,
                isWifi = hasWifi,
                ipv4Address = null,
                interfaceName = null
            )
        }
    }

    private fun isPrivateLanIp(ip: String): Boolean {
        val parts = ip.split(".").mapNotNull { it.toIntOrNull() }
        if (parts.size != 4) return false
        return when {
            parts[0] == 10 -> true
            parts[0] == 192 && parts[1] == 168 -> true
            parts[0] == 172 && parts[1] in 16..31 -> true
            else -> false
        }
    }
}
