package com.dnsagent.app.agent

import com.dnsagent.app.data.AgentGoal
import com.dnsagent.app.data.AgentLogEntry
import com.dnsagent.app.data.AgentLogLevel
import com.dnsagent.app.data.AgentPhase
import com.dnsagent.app.data.AgentReport
import com.dnsagent.app.data.DnsCatalog
import com.dnsagent.app.data.DnsCategory
import com.dnsagent.app.data.DnsProbeResult
import com.dnsagent.app.data.DnsProtocolMode
import com.dnsagent.app.data.DnsServer
import com.dnsagent.app.data.NetworkSnapshot
import com.dnsagent.app.data.NetworkType
import com.dnsagent.app.dns.DnsPacketCodec
import com.dnsagent.app.dns.DnsProbeClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.DatagramSocket
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Autonomous DNS Discovery & Optimization Agent.
 *
 * Workflow:
 * 1. Diagnoses the physical network (Wi-Fi / Mobile) and discovers the ISP baseline DNS.
 * 2. Runs a fast parallel screening pass across the curated catalog + user custom servers.
 * 3. Deep-benchmarks the finalists across multiple domains to compute median latency, jitter,
 *    success rate, and basic NXDOMAIN hijack detection.
 * 4. Scores every candidate using goal-aware weights (Balanced, Speed, Privacy, AdBlock, Family).
 * 5. Produces an explainable Portuguese report ready to auto-apply to Wi-Fi and/or Mobile.
 */
class DnsAgentEngine(
    private val socketProtector: ((DatagramSocket) -> Unit)? = null
) {

    private val _phase = MutableStateFlow(AgentPhase.IDLE)
    val phase: StateFlow<AgentPhase> = _phase.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private val _logs = MutableStateFlow<List<AgentLogEntry>>(emptyList())
    val logs: StateFlow<List<AgentLogEntry>> = _logs.asStateFlow()

    private val _latestReport = MutableStateFlow<AgentReport?>(null)
    val latestReport: StateFlow<AgentReport?> = _latestReport.asStateFlow()

    private val _wifiReport = MutableStateFlow<AgentReport?>(null)
    val wifiReport: StateFlow<AgentReport?> = _wifiReport.asStateFlow()

    private val _mobileReport = MutableStateFlow<AgentReport?>(null)
    val mobileReport: StateFlow<AgentReport?> = _mobileReport.asStateFlow()

    private val logSeq = AtomicLong(1)

    companion object {
        private val SCREENING_DOMAIN = "google.com"
        private val DEEP_TEST_DOMAINS = listOf(
            "google.com",
            "cloudflare.com",
            "uol.com.br",
            "youtube.com",
            "github.com"
        )

        /**
         * Pure scoring function (0..100) tailored to the selected [goal].
         * Exposed internally so unit tests can verify ranking behavior deterministically.
         */
        fun calculateScore(result: DnsProbeResult, goal: AgentGoal): Double {
            if (!result.isReachable) return 0.0

            val latency = result.medianLatencyMs.coerceAtLeast(1.0)
            // 5ms -> ~100, 25ms -> ~83, 60ms -> ~58, 120ms -> ~30, 250ms -> ~8
            val latencyScore = (100.0 * kotlin.math.exp(-latency / 95.0)).coerceIn(0.0, 100.0)
            val jitterScore = (100.0 - result.jitterMs * 2.5).coerceIn(0.0, 100.0)
            val reliabilityScore = (result.successRate * 100.0).coerceIn(0.0, 100.0)

            val s = result.server
            val privacyBonus = buildList {
                if (s.noLogs) add(45.0)
                if (s.supportsDnssec) add(20.0)
                if (s.supportsDoh) add(20.0)
                if (s.supportsDot) add(15.0)
            }.sum().coerceIn(0.0, 100.0)

            val securityBonus = buildList {
                if (s.blocksMalware) add(55.0)
                if (s.supportsDnssec) add(25.0)
                if (s.noLogs) add(20.0)
            }.sum().coerceIn(0.0, 100.0)

            val adblockBonus = when {
                s.blocksAds && s.blocksMalware -> 100.0
                s.blocksAds -> 85.0
                s.blocksMalware -> 35.0
                else -> 5.0
            }

            val familyBonus = when {
                s.blocksAdult && s.blocksMalware -> 100.0
                s.blocksAdult -> 85.0
                s.blocksMalware -> 40.0
                else -> 0.0
            }

            var raw = when (goal) {
                AgentGoal.BALANCED -> {
                    latencyScore * 0.45 + reliabilityScore * 0.25 + jitterScore * 0.12 +
                        privacyBonus * 0.10 + securityBonus * 0.08
                }
                AgentGoal.SPEED -> {
                    latencyScore * 0.62 + jitterScore * 0.20 + reliabilityScore * 0.18
                }
                AgentGoal.PRIVACY -> {
                    privacyBonus * 0.45 + latencyScore * 0.22 + reliabilityScore * 0.18 +
                        securityBonus * 0.10 + jitterScore * 0.05
                }
                AgentGoal.ADBLOCK -> {
                    adblockBonus * 0.48 + latencyScore * 0.24 + reliabilityScore * 0.18 +
                        privacyBonus * 0.10
                }
                AgentGoal.FAMILY -> {
                    familyBonus * 0.52 + latencyScore * 0.20 + reliabilityScore * 0.18 +
                        securityBonus * 0.10
                }
            }

            // Penalize suspected DNS hijacking heavily
            if (result.hijackSuspected) {
                raw *= 0.45
            }

            return raw.coerceIn(0.0, 100.0)
        }

        fun buildVerdict(result: DnsProbeResult, goal: AgentGoal): String {
            if (!result.isReachable) return "Sem resposta nesta rede"
            if (result.hijackSuspected) return "Possível redirecionamento DNS detectado"
            val parts = mutableListOf<String>()
            when {
                result.medianLatencyMs <= 20 -> parts.add("ultrarrápido")
                result.medianLatencyMs <= 45 -> parts.add("muito rápido")
                result.medianLatencyMs <= 80 -> parts.add("bom tempo de resposta")
                else -> parts.add("latência elevada")
            }
            if (result.lossPercent == 0 && result.jitterMs <= 6) {
                parts.add("estável")
            } else if (result.lossPercent > 0) {
                parts.add("${result.lossPercent}% de perda")
            }
            if (goal == AgentGoal.ADBLOCK && result.server.blocksAds) {
                parts.add("filtra anúncios")
            } else if (goal == AgentGoal.FAMILY && result.server.blocksAdult) {
                parts.add("filtro familiar ativo")
            } else if (goal == AgentGoal.PRIVACY && result.server.noLogs) {
                parts.add("no-log")
            }
            return parts.joinToString(" • ").replaceFirstChar { it.uppercase() }
        }
    }

    private fun log(level: AgentLogLevel, message: String) {
        val entry = AgentLogEntry(
            id = logSeq.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            level = level,
            message = message
        )
        _logs.value = (_logs.value + entry).takeLast(80)
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    suspend fun runOptimization(
        network: NetworkSnapshot,
        goal: AgentGoal,
        protocolMode: DnsProtocolMode,
        customServers: List<DnsServer>,
        currentActiveServerId: String? = null
    ): AgentReport? = withContext(Dispatchers.IO) {
        try {
            _logs.value = emptyList()
            _phase.value = AgentPhase.DIAGNOSING
            _progress.value = 0.08f

            log(
                AgentLogLevel.INFO,
                "Iniciando análise na rede ${network.type.label} com foco em \"${goal.label}\"."
            )

            val ispIp = network.systemDnsServers.firstOrNull { DnsCatalog.isValidIpv4(it) }
            val ispServer = ispIp?.let { ip ->
                val alreadyInCatalog = DnsCatalog.allServers(customServers).any { it.primaryIp == ip }
                if (alreadyInCatalog) {
                    null
                } else {
                    DnsServer(
                        id = "isp_current",
                        name = "DNS da Operadora",
                        primaryIp = ip,
                        secondaryIp = network.systemDnsServers.getOrNull(1) ?: "",
                        category = DnsCategory.ISP,
                        provider = "Roteador / Operadora",
                        description = "DNS fornecido automaticamente pela rede atual.",
                        supportsDnssec = false,
                        noLogs = false,
                        isDiscoveredIsp = true
                    )
                }
            }

            if (ispIp != null) {
                log(AgentLogLevel.INFO, "DNS automático da rede detectado: $ispIp.")
            } else {
                log(AgentLogLevel.WARNING, "Não foi possível ler o DNS automático da rede atual.")
            }

            val allCandidates = buildList {
                addAll(DnsCatalog.allServers(customServers))
                if (ispServer != null) add(ispServer)
            }

            // Phase 2: Fast screening pass
            _phase.value = AgentPhase.SCREENING
            _progress.value = 0.22f
            log(
                AgentLogLevel.ACTION,
                "Testando ${allCandidates.size} servidores candidatos via ${if (protocolMode == DnsProtocolMode.DOH) "DoH/UDP" else "UDP/53"}..."
            )

            val semaphore = Semaphore(6)
            val screeningResults = coroutineScope {
                allCandidates.map { server ->
                    async {
                        semaphore.withPermit {
                            val probe = DnsProbeClient.probeOnce(
                                server = server,
                                domain = SCREENING_DOMAIN,
                                protocolMode = protocolMode,
                                timeoutMs = 1500,
                                socketProtector = socketProtector
                            )
                            server to probe
                        }
                    }
                }.awaitAll()
            }

            val reachable = screeningResults.filter { it.second.success }
            log(
                AgentLogLevel.INFO,
                "${reachable.size} de ${allCandidates.size} servidores responderam na triagem rápida."
            )

            if (reachable.isEmpty()) {
                _phase.value = AgentPhase.ERROR
                _progress.value = 1f
                log(
                    AgentLogLevel.WARNING,
                    "Nenhum servidor DNS respondeu. Verifique se o dispositivo está com acesso à internet."
                )
                return@withContext null
            }

            // Select top finalists aligned with the user's goal, plus ISP baseline and current server
            val finalists = mutableSetOf<DnsServer>()
            val sortedByLatency = reachable.sortedBy { it.second.latencyMs }

            sortedByLatency.take(6).forEach { finalists.add(it.first) }
            when (goal) {
                AgentGoal.ADBLOCK -> reachable
                    .filter { it.first.blocksAds }
                    .sortedBy { it.second.latencyMs }
                    .take(4)
                    .forEach { finalists.add(it.first) }
                AgentGoal.FAMILY -> reachable
                    .filter { it.first.blocksAdult }
                    .sortedBy { it.second.latencyMs }
                    .take(4)
                    .forEach { finalists.add(it.first) }
                AgentGoal.PRIVACY -> reachable
                    .filter { it.first.noLogs }
                    .sortedBy { it.second.latencyMs }
                    .take(4)
                    .forEach { finalists.add(it.first) }
                else -> Unit
            }
            if (ispServer != null && reachable.any { it.first.id == ispServer.id }) {
                finalists.add(ispServer)
            }
            if (currentActiveServerId != null) {
                reachable.firstOrNull { it.first.id == currentActiveServerId }?.first?.let {
                    finalists.add(it)
                }
            }

            val finalistList = finalists.toList()
            _phase.value = AgentPhase.DEEP_TESTING
            _progress.value = 0.48f
            log(
                AgentLogLevel.ACTION,
                "Executando bateria aprofundada em ${finalistList.size} finalistas (${DEEP_TEST_DOMAINS.size} domínios reais cada)..."
            )

            val deepResults = mutableListOf<DnsProbeResult>()
            var completed = 0
            for (server in finalistList) {
                val res = deepBenchmarkServer(server, protocolMode)
                deepResults.add(res)
                completed++
                _progress.value = 0.48f + 0.34f * (completed.toFloat() / finalistList.size.coerceAtLeast(1))
                if (res.isReachable) {
                    val flag = if (res.hijackSuspected) " [alerta hijack]" else ""
                    log(
                        AgentLogLevel.INFO,
                        "${server.name}: ${res.medianLatencyMs.roundToInt()} ms (jitter ${res.jitterMs.roundToInt()} ms, perda ${res.lossPercent}%)$flag"
                    )
                } else {
                    log(AgentLogLevel.WARNING, "${server.name}: falhou na bateria aprofundada.")
                }
            }

            // Phase 4: Score & explain
            _phase.value = AgentPhase.ANALYZING
            _progress.value = 0.90f

            val scored = deepResults.map { res ->
                val s = calculateScore(res, goal)
                val scoredRes = res.copy(score = s)
                scoredRes.copy(verdict = buildVerdict(scoredRes, goal))
            }.sortedByDescending { it.score }

            val recommended = scored.firstOrNull { !it.server.isDiscoveredIsp && it.isReachable }
                ?: scored.firstOrNull { it.isReachable }
                ?: run {
                    _phase.value = AgentPhase.ERROR
                    _progress.value = 1f
                    return@withContext null
                }

            val runnerUp = scored.firstOrNull { it.server.id != recommended.server.id && !it.server.isDiscoveredIsp }
            val ispBaseline = scored.firstOrNull { it.server.isDiscoveredIsp }

            val improvementPct = if (ispBaseline != null && ispBaseline.isReachable && ispBaseline.medianLatencyMs > 1.0) {
                (((ispBaseline.medianLatencyMs - recommended.medianLatencyMs) / ispBaseline.medianLatencyMs) * 100.0)
                    .roundToInt()
            } else {
                null
            }

            val summary = buildNaturalSummary(
                network = network,
                goal = goal,
                recommended = recommended,
                runnerUp = runnerUp,
                ispBaseline = ispBaseline,
                improvementPct = improvementPct
            )

            val report = AgentReport(
                networkType = network.type,
                goal = goal,
                recommended = recommended,
                runnerUp = runnerUp,
                ispBaseline = ispBaseline,
                ranking = scored,
                summary = summary,
                improvementPercent = improvementPct
            )

            _latestReport.value = report
            when (network.type) {
                NetworkType.WIFI -> _wifiReport.value = report
                NetworkType.MOBILE -> _mobileReport.value = report
                else -> Unit
            }

            _progress.value = 1f
            _phase.value = AgentPhase.COMPLETED
            log(
                AgentLogLevel.SUCCESS,
                "Recomendação: ${recommended.server.name} (${recommended.server.primaryIp}) • Score ${recommended.score.roundToInt()}/100."
            )
            report
        } catch (e: Throwable) {
            _phase.value = AgentPhase.ERROR
            _progress.value = 1f
            log(AgentLogLevel.WARNING, "Falha durante a otimização: ${e.message ?: e.javaClass.simpleName}")
            null
        }
    }

    private suspend fun deepBenchmarkServer(
        server: DnsServer,
        protocolMode: DnsProtocolMode
    ): DnsProbeResult {
        val samples = mutableListOf<Double>()
        var failures = 0
        val effectiveProtocol =
            if (protocolMode == DnsProtocolMode.DOH && server.supportsDoh) DnsProtocolMode.DOH
            else DnsProtocolMode.UDP

        for (domain in DEEP_TEST_DOMAINS) {
            val probe = DnsProbeClient.probeOnce(
                server = server,
                domain = domain,
                protocolMode = effectiveProtocol,
                timeoutMs = 1900,
                socketProtector = socketProtector
            )
            if (probe.success) {
                samples.add(probe.latencyMs)
            } else {
                failures++
            }
        }

        // Lightweight NXDOMAIN hijack check on UDP resolvers
        var hijackSuspected = false
        if (samples.isNotEmpty()) {
            val fakeDomain = "probe-${Random.nextInt(10000, 99999)}.dnsagent.invalid"
            val hijackProbe = DnsProbeClient.probeOnce(
                server = server,
                domain = fakeDomain,
                protocolMode = effectiveProtocol,
                timeoutMs = 1400,
                socketProtector = socketProtector
            )
            if (hijackProbe.rcode == DnsPacketCodec.RCODE_NOERROR && hijackProbe.hasAnswer) {
                hijackSuspected = true
            }
        }

        val total = DEEP_TEST_DOMAINS.size
        val successRate = samples.size.toDouble() / total.toDouble()
        return if (samples.isEmpty()) {
            DnsProbeResult(
                server = server,
                minLatencyMs = 0.0,
                medianLatencyMs = Double.MAX_VALUE,
                avgLatencyMs = Double.MAX_VALUE,
                jitterMs = 0.0,
                successRate = 0.0,
                samplesMs = emptyList(),
                testedQueries = total,
                failedQueries = failures,
                usedProtocol = if (effectiveProtocol == DnsProtocolMode.DOH) "DoH" else "UDP/53",
                dnsValid = false
            )
        } else {
            DnsProbeResult(
                server = server,
                minLatencyMs = samples.minOrNull() ?: 0.0,
                medianLatencyMs = DnsProbeClient.median(samples),
                avgLatencyMs = samples.average(),
                jitterMs = DnsProbeClient.jitter(samples),
                successRate = successRate,
                samplesMs = samples.toList(),
                testedQueries = total,
                failedQueries = failures,
                usedProtocol = if (effectiveProtocol == DnsProtocolMode.DOH) "DoH" else "UDP/53",
                hijackSuspected = hijackSuspected,
                dnsValid = !hijackSuspected
            )
        }
    }

    private fun buildNaturalSummary(
        network: NetworkSnapshot,
        goal: AgentGoal,
        recommended: DnsProbeResult,
        runnerUp: DnsProbeResult?,
        ispBaseline: DnsProbeResult?,
        improvementPct: Int?
    ): String {
        val sb = StringBuilder()
        sb.append(
            "Para ${network.type.label} com foco em ${goal.label}, escolhi ${recommended.server.name} " +
                "(${recommended.server.primaryIp}) com pontuação ${recommended.score.roundToInt()}/100, " +
                "latência mediana de ${recommended.medianLatencyMs.roundToInt()} ms e jitter de ${recommended.jitterMs.roundToInt()} ms."
        )
        if (ispBaseline != null && ispBaseline.isReachable && improvementPct != null) {
            if (improvementPct > 5) {
                sb.append(
                    " Isso representa cerca de $improvementPct% mais velocidade que o DNS da operadora " +
                        "(${ispBaseline.medianLatencyMs.roundToInt()} ms)."
                )
            } else if (improvementPct < -5) {
                sb.append(
                    " O DNS da operadora (${ispBaseline.medianLatencyMs.roundToInt()} ms) teve menor latência bruta, " +
                        "mas ${recommended.server.name} venceu nos critérios de ${goal.label.lowercase()} e confiabilidade."
                )
            } else {
                sb.append(" Latência equivalente ao DNS da operadora, com maior confiabilidade e recursos extras.")
            }
        }
        if (runnerUp != null && runnerUp.isReachable) {
            sb.append(
                " 2ª opção: ${runnerUp.server.name} (${runnerUp.medianLatencyMs.roundToInt()} ms, " +
                    "score ${runnerUp.score.roundToInt()})."
            )
        }
        return sb.toString()
    }
}
