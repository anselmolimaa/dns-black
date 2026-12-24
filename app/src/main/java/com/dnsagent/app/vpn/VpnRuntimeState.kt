package com.dnsagent.app.vpn

import com.dnsagent.app.data.DnsServer
import com.dnsagent.app.data.NetworkType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DnsQueryEvent(
    val domain: String,
    val serverName: String,
    val latencyMs: Long,
    val success: Boolean,
    val protocol: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class VpnStatus(
    val isRunning: Boolean = false,
    val activeNetwork: NetworkType = NetworkType.OFFLINE,
    val activeServer: DnsServer? = null,
    val protocolLabel: String = "UDP/53",
    val totalQueries: Long = 0,
    val failedQueries: Long = 0,
    val avgLatencyMs: Double = 0.0,
    val lastError: String? = null,
    val failoverTriggered: Boolean = false,
    val recentQueries: List<DnsQueryEvent> = emptyList()
)

/**
 * Process-wide observable state bridging DnsVpnService and the Jetpack Compose UI.
 */
object VpnRuntimeState {
    private val _status = MutableStateFlow(VpnStatus())
    val status: StateFlow<VpnStatus> = _status.asStateFlow()

    fun update(transform: (VpnStatus) -> VpnStatus) {
        _status.value = transform(_status.value)
    }

    fun recordQuery(event: DnsQueryEvent) {
        _status.value = _status.value.let { cur ->
            val newTotal = cur.totalQueries + 1
            val newFailed = cur.failedQueries + if (event.success) 0 else 1
            val newAvg = if (event.success) {
                val successCount = (newTotal - newFailed).coerceAtLeast(1)
                if (successCount <= 1) event.latencyMs.toDouble()
                else cur.avgLatencyMs * 0.85 + event.latencyMs * 0.15
            } else {
                cur.avgLatencyMs
            }
            cur.copy(
                totalQueries = newTotal,
                failedQueries = newFailed,
                avgLatencyMs = newAvg,
                recentQueries = (listOf(event) + cur.recentQueries).take(18)
            )
        }
    }

    fun reset() {
        _status.value = VpnStatus()
    }
}
