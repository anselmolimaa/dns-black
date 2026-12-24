package com.dnsagent.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address

/**
 * Observes the physical underlying network (ignoring our own VPN interface) to accurately
 * distinguish Wi-Fi vs Mobile data and read the ISP/router DNS servers for benchmarking.
 */
class NetworkMonitor(context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _snapshot = MutableStateFlow(readCurrentPhysicalNetwork())
    val snapshot: StateFlow<NetworkSnapshot> = _snapshot.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refresh()
        override fun onLost(network: Network) = refresh()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refresh()
        override fun onLinkPropertiesChanged(
            network: Network,
            linkProperties: android.net.LinkProperties
        ) = refresh()
    }

    @Volatile
    private var registered = false

    fun start() {
        if (registered) return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        runCatching {
            connectivityManager.registerNetworkCallback(request, callback)
            registered = true
        }
        refresh()
    }

    fun stop() {
        if (!registered) return
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        registered = false
    }

    fun refresh() {
        _snapshot.value = readCurrentPhysicalNetwork()
    }

    /**
     * Finds the best non-VPN physical network (preferring Wi-Fi when both are present).
     */
    @Suppress("DEPRECATION")
    fun readCurrentPhysicalNetwork(): NetworkSnapshot {
        val candidates = runCatching { connectivityManager.allNetworks }.getOrDefault(emptyArray())
        var bestWifi: NetworkSnapshot? = null
        var bestMobile: NetworkSnapshot? = null
        var bestOther: NetworkSnapshot? = null

        for (net in candidates) {
            val caps = connectivityManager.getNetworkCapabilities(net) ?: continue
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue

            val link = connectivityManager.getLinkProperties(net)
            val dnsList = link?.dnsServers
                ?.filterIsInstance<Inet4Address>()
                ?.mapNotNull { it.hostAddress }
                ?.filterNot { it.startsWith("10.254.") }
                ?.distinct()
                ?: emptyList()
            val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                    bestWifi = NetworkSnapshot(
                        type = NetworkType.WIFI,
                        networkLabel = if (validated) "Wi-Fi Conectado" else "Wi-Fi (verificando)",
                        systemDnsServers = dnsList,
                        isValidated = validated
                    )
                }
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> {
                    bestMobile = NetworkSnapshot(
                        type = NetworkType.MOBILE,
                        networkLabel = if (validated) "Dados Móveis (4G/5G)" else "Rede Móvel",
                        systemDnsServers = dnsList,
                        isValidated = validated
                    )
                }
                else -> {
                    bestOther = NetworkSnapshot(
                        type = NetworkType.OTHER,
                        networkLabel = "Ethernet / Outra Rede",
                        systemDnsServers = dnsList,
                        isValidated = validated
                    )
                }
            }
        }

        return bestWifi ?: bestMobile ?: bestOther ?: NetworkSnapshot(
            type = NetworkType.OFFLINE,
            networkLabel = "Sem conexão à internet"
        )
    }
}
