package com.dnsagent.app.data

/**
 * Network transport profile managed independently by the app.
 */
enum class NetworkType(val label: String) {
    WIFI("Wi-Fi"),
    MOBILE("Rede Móvel"),
    OTHER("Outra Rede"),
    OFFLINE("Sem Conexão")
}

/**
 * Categories of DNS resolvers used for filtering and agent scoring.
 */
enum class DnsCategory(val label: String) {
    GENERAL("Geral"),
    PRIVACY("Privacidade"),
    ADBLOCK("Bloqueio de Anúncios"),
    SECURITY("Segurança"),
    FAMILY("Família"),
    CUSTOM("Personalizado"),
    ISP("Operadora / Atual")
}

/**
 * User-selected optimization goal for the autonomous DNS agent.
 */
enum class AgentGoal(val label: String, val subtitle: String) {
    BALANCED("Equilibrado", "Velocidade, estabilidade e confiabilidade"),
    SPEED("Velocidade / Jogos", "Menor latência e jitter mínimo"),
    PRIVACY("Privacidade", "No-log, DNSSEC e criptografia DoH/DoT"),
    ADBLOCK("Bloqueio de Anúncios", "Filtra trackers, anúncios e banners"),
    FAMILY("Proteção Familiar", "Bloqueia conteúdo adulto e malware")
}

/**
 * How the app applies the DNS configuration on the Android device.
 */
enum class DnsProtocolMode(val label: String, val description: String) {
    UDP("UDP Padrão (Porta 53)", "Menor overhead e máxima compatibilidade"),
    DOH("DNS-over-HTTPS (DoH)", "Consultas criptografadas via HTTPS (porta 443)")
}

/**
 * Definition of a DNS server entry (built-in, discovered from current link, or user-defined).
 */
data class DnsServer(
    val id: String,
    val name: String,
    val primaryIp: String,
    val secondaryIp: String = "",
    val dotHostname: String? = null,
    val dohUrl: String? = null,
    val category: DnsCategory = DnsCategory.GENERAL,
    val provider: String = "",
    val description: String = "",
    val supportsDnssec: Boolean = true,
    val noLogs: Boolean = false,
    val blocksAds: Boolean = false,
    val blocksMalware: Boolean = false,
    val blocksAdult: Boolean = false,
    val isCustom: Boolean = false,
    val isDiscoveredIsp: Boolean = false
) {
    val supportsDoh: Boolean get() = !dohUrl.isNullOrBlank()
    val supportsDot: Boolean get() = !dotHostname.isNullOrBlank()
}

/**
 * Result of benchmarking a single DNS server with real DNS queries.
 */
data class DnsProbeResult(
    val server: DnsServer,
    val minLatencyMs: Double,
    val medianLatencyMs: Double,
    val avgLatencyMs: Double,
    val jitterMs: Double,
    val successRate: Double, // 0.0..1.0
    val samplesMs: List<Double>,
    val testedQueries: Int,
    val failedQueries: Int,
    val usedProtocol: String,
    val score: Double = 0.0,
    val verdict: String = "",
    val testedAtEpochMs: Long = System.currentTimeMillis(),
    val hijackSuspected: Boolean = false,
    val dnsValid: Boolean = true
) {
    val lossPercent: Int get() = ((1.0 - successRate).coerceIn(0.0, 1.0) * 100.0).toInt()
    val isReachable: Boolean get() = successRate > 0.0 && samplesMs.isNotEmpty()
}

enum class AgentLogLevel {
    INFO, ACTION, SUCCESS, WARNING
}

data class AgentLogEntry(
    val id: Long,
    val timestampMs: Long,
    val level: AgentLogLevel,
    val message: String
)

enum class AgentPhase(val label: String) {
    IDLE("Pronto para analisar"),
    DIAGNOSING("Diagnosticando rede..."),
    SCREENING("Triagem rápida dos servidores..."),
    DEEP_TESTING("Testes aprofundados dos finalistas..."),
    ANALYZING("Calculando ranking inteligente..."),
    APPLYING("Aplicando melhor DNS..."),
    COMPLETED("Análise concluída"),
    ERROR("Erro na análise")
}

data class AgentReport(
    val networkType: NetworkType,
    val goal: AgentGoal,
    val recommended: DnsProbeResult,
    val runnerUp: DnsProbeResult?,
    val ispBaseline: DnsProbeResult?,
    val ranking: List<DnsProbeResult>,
    val summary: String,
    val improvementPercent: Int?,
    val generatedAtEpochMs: Long = System.currentTimeMillis()
)

data class NetworkSnapshot(
    val type: NetworkType = NetworkType.OFFLINE,
    val networkLabel: String = "Sem conexão",
    val systemDnsServers: List<String> = emptyList(),
    val isValidated: Boolean = false
)

data class AppPreferences(
    val wifiDnsId: String = "cloudflare",
    val mobileDnsId: String = "cloudflare",
    val useSameDnsForBoth: Boolean = false,
    val protocolMode: DnsProtocolMode = DnsProtocolMode.UDP,
    val agentGoal: AgentGoal = AgentGoal.BALANCED,
    val autoApplyBest: Boolean = true,
    val autoOptimizeOnNetworkChange: Boolean = true,
    val periodicOptimizationEnabled: Boolean = false,
    val periodicIntervalHours: Int = 6,
    val failoverEnabled: Boolean = true,
    val customServers: List<DnsServer> = emptyList(),
    val vpnDesiredActive: Boolean = false,
    val previousWifiDnsId: String? = null,
    val previousMobileDnsId: String? = null
) {
    fun dnsIdFor(networkType: NetworkType): String {
        return when {
            useSameDnsForBoth -> wifiDnsId
            networkType == NetworkType.MOBILE -> mobileDnsId
            else -> wifiDnsId
        }
    }
}

data class AgentChatMessage(
    val id: Long,
    val fromAgent: Boolean,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis()
)
