package com.dnsagent.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dnsagent.app.DnsAgentApplication
import com.dnsagent.app.agent.DnsAgentEngine
import com.dnsagent.app.agent.DnsAgentWorker
import com.dnsagent.app.data.AgentChatMessage
import com.dnsagent.app.data.AgentGoal
import com.dnsagent.app.data.AgentLogEntry
import com.dnsagent.app.data.AgentPhase
import com.dnsagent.app.data.AgentReport
import com.dnsagent.app.data.AppPreferences
import com.dnsagent.app.data.DnsCatalog
import com.dnsagent.app.data.DnsProtocolMode
import com.dnsagent.app.data.DnsServer
import com.dnsagent.app.data.NetworkSnapshot
import com.dnsagent.app.data.NetworkType
import com.dnsagent.app.dns.PrivateDnsHelper
import com.dnsagent.app.vpn.DnsVpnService
import com.dnsagent.app.vpn.VpnRuntimeState
import com.dnsagent.app.vpn.VpnStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DnsAgentApplication
    private val repo = app.preferencesRepository
    private val networkMonitor = app.networkMonitor
    private val agentEngine = DnsAgentEngine()

    val preferences: StateFlow<AppPreferences> = repo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppPreferences()
    )

    val network: StateFlow<NetworkSnapshot> = networkMonitor.snapshot

    val vpnStatus: StateFlow<VpnStatus> = VpnRuntimeState.status

    val agentPhase: StateFlow<AgentPhase> = agentEngine.phase
    val agentProgress: StateFlow<Float> = agentEngine.progress
    val agentLogs: StateFlow<List<AgentLogEntry>> = agentEngine.logs
    val latestReport: StateFlow<AgentReport?> = agentEngine.latestReport
    val wifiReport: StateFlow<AgentReport?> = agentEngine.wifiReport
    val mobileReport: StateFlow<AgentReport?> = agentEngine.mobileReport

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _privateDnsStatus = MutableStateFlow(PrivateDnsHelper.getCurrentPrivateDns(application))
    val privateDnsStatus: StateFlow<Pair<String, String?>> = _privateDnsStatus.asStateFlow()

    private val _hasSecureSettings = MutableStateFlow(PrivateDnsHelper.hasWriteSecureSettings(application))
    val hasSecureSettings: StateFlow<Boolean> = _hasSecureSettings.asStateFlow()

    private val chatSeq = AtomicLong(1)
    private val _chatMessages = MutableStateFlow(
        listOf(
            AgentChatMessage(
                id = chatSeq.getAndIncrement(),
                fromAgent = true,
                text = "Olá! Sou seu Agente DNS. Posso testar servidores reais na sua rede Wi-Fi ou móvel, " +
                    "escolher o mais rápido para jogos, ativar bloqueio de anúncios ou maximizar sua privacidade. " +
                    "Toque em uma ação rápida ou me diga o que precisa!"
            )
        )
    )
    val chatMessages: StateFlow<List<AgentChatMessage>> = _chatMessages.asStateFlow()

    private var lastObservedNetwork: NetworkType? = null

    init {
        viewModelScope.launch {
            networkMonitor.snapshot
                .distinctUntilChangedBy { it.type }
                .collect { snap ->
                    val prev = lastObservedNetwork
                    lastObservedNetwork = snap.type
                    val prefs = preferences.value
                    if (prev != null &&
                        prev != snap.type &&
                        snap.type in setOf(NetworkType.WIFI, NetworkType.MOBILE) &&
                        prefs.autoOptimizeOnNetworkChange &&
                        agentEngine.phase.value !in setOf(
                            AgentPhase.DIAGNOSING,
                            AgentPhase.SCREENING,
                            AgentPhase.DEEP_TESTING,
                            AgentPhase.ANALYZING
                        )
                    ) {
                        runAgentScan(goalOverride = prefs.agentGoal, targetBoth = prefs.useSameDnsForBoth)
                    }
                }
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showMessage(msg: String) {
        _toastMessage.value = msg
    }

    fun refreshSystemStatus() {
        networkMonitor.refresh()
        _privateDnsStatus.value = PrivateDnsHelper.getCurrentPrivateDns(app)
        _hasSecureSettings.value = PrivateDnsHelper.hasWriteSecureSettings(app)
    }

    fun applyServerToWifi(server: DnsServer) {
        viewModelScope.launch {
            repo.setWifiDns(server.id)
            if (vpnStatus.value.isRunning) DnsVpnService.notifyReloadConfig(app)
            _toastMessage.value = "Wi-Fi atualizado para ${server.name} (${server.primaryIp})"
        }
    }

    fun applyServerToMobile(server: DnsServer) {
        viewModelScope.launch {
            repo.setMobileDns(server.id)
            if (vpnStatus.value.isRunning) DnsVpnService.notifyReloadConfig(app)
            _toastMessage.value = "Rede móvel atualizada para ${server.name} (${server.primaryIp})"
        }
    }

    fun applyServerToBoth(server: DnsServer) {
        viewModelScope.launch {
            repo.setDnsForBoth(server.id)
            if (vpnStatus.value.isRunning) DnsVpnService.notifyReloadConfig(app)
            _toastMessage.value = "Wi-Fi e rede móvel atualizados para ${server.name}"
        }
    }

    fun setUseSameForBoth(enabled: Boolean) {
        viewModelScope.launch {
            repo.setUseSameForBoth(enabled)
            if (vpnStatus.value.isRunning) DnsVpnService.notifyReloadConfig(app)
        }
    }

    fun setProtocolMode(mode: DnsProtocolMode) {
        viewModelScope.launch {
            repo.setProtocolMode(mode)
            if (vpnStatus.value.isRunning) DnsVpnService.notifyReloadConfig(app)
            _toastMessage.value = "Protocolo definido: ${mode.label}"
        }
    }

    fun setAgentGoal(goal: AgentGoal) {
        viewModelScope.launch {
            repo.setAgentGoal(goal)
        }
    }

    fun setAutoApplyBest(enabled: Boolean) {
        viewModelScope.launch { repo.setAutoApplyBest(enabled) }
    }

    fun setAutoOptimizeOnNetworkChange(enabled: Boolean) {
        viewModelScope.launch { repo.setAutoOptimizeOnNetworkChange(enabled) }
    }

    fun setFailoverEnabled(enabled: Boolean) {
        viewModelScope.launch { repo.setFailoverEnabled(enabled) }
    }

    fun setPeriodicOptimization(enabled: Boolean, hours: Int) {
        viewModelScope.launch {
            repo.setPeriodicOptimization(enabled, hours)
            DnsAgentWorker.schedule(app, enabled, hours)
            _toastMessage.value = if (enabled) {
                "Agente agendado a cada ${hours}h"
            } else {
                "Varredura periódica desativada"
            }
        }
    }

    fun addCustomServer(
        name: String,
        primaryIp: String,
        secondaryIp: String,
        dotHostname: String,
        dohUrl: String,
        blocksAds: Boolean,
        blocksMalware: Boolean,
        blocksAdult: Boolean,
        noLogs: Boolean
    ): Boolean {
        if (name.isBlank() || !DnsCatalog.isValidIpv4(primaryIp)) {
            _toastMessage.value = "Informe um nome e um IPv4 primário válido."
            return false
        }
        if (secondaryIp.isNotBlank() && !DnsCatalog.isValidIpv4(secondaryIp)) {
            _toastMessage.value = "IPv4 secundário inválido."
            return false
        }
        val server = DnsServer(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            primaryIp = primaryIp.trim(),
            secondaryIp = secondaryIp.trim(),
            dotHostname = dotHostname.trim().ifBlank { null },
            dohUrl = dohUrl.trim().ifBlank { null },
            category = com.dnsagent.app.data.DnsCategory.CUSTOM,
            provider = "Personalizado",
            description = "Servidor adicionado pelo usuário",
            noLogs = noLogs,
            blocksAds = blocksAds,
            blocksMalware = blocksMalware,
            blocksAdult = blocksAdult,
            isCustom = true
        )
        viewModelScope.launch {
            repo.addCustomServer(server)
            _toastMessage.value = "Servidor ${server.name} adicionado!"
        }
        return true
    }

    fun removeCustomServer(serverId: String) {
        viewModelScope.launch {
            repo.removeCustomServer(serverId)
            _toastMessage.value = "Servidor personalizado removido."
        }
    }

    fun startVpn() {
        DnsVpnService.start(app)
    }

    fun stopVpn() {
        DnsVpnService.stop(app)
    }

    fun applyPrivateDnsForServer(server: DnsServer) {
        val host = server.dotHostname
        if (host.isNullOrBlank()) {
            _toastMessage.value = "${server.name} não possui hostname DoT configurado."
            return
        }
        val result = PrivateDnsHelper.applyPrivateDnsHostname(app, host)
        result.onSuccess {
            _privateDnsStatus.value = PrivateDnsHelper.getCurrentPrivateDns(app)
            _toastMessage.value = "DNS Privado (DoT) do Android ajustado para $host"
        }.onFailure { err ->
            _toastMessage.value = err.message ?: "Não foi possível alterar DNS Privado."
        }
    }

    fun resetPrivateDns() {
        PrivateDnsHelper.resetPrivateDnsToAutomatic(app)
            .onSuccess {
                _privateDnsStatus.value = PrivateDnsHelper.getCurrentPrivateDns(app)
                _toastMessage.value = "DNS Privado do Android voltou ao modo automático."
            }
            .onFailure { err ->
                _toastMessage.value = err.message ?: "Erro ao redefinir DNS Privado."
            }
    }

    fun runAgentScan(
        goalOverride: AgentGoal? = null,
        targetBoth: Boolean? = null,
        notifyInChat: Boolean = false
    ) {
        viewModelScope.launch {
            val prefs = repo.current()
            val goal = goalOverride ?: prefs.agentGoal
            if (goalOverride != null && goalOverride != prefs.agentGoal) {
                repo.setAgentGoal(goalOverride)
            }

            networkMonitor.refresh()
            val snapshot = networkMonitor.snapshot.value
            val report = agentEngine.runOptimization(
                network = snapshot,
                goal = goal,
                protocolMode = prefs.protocolMode,
                customServers = prefs.customServers,
                currentActiveServerId = prefs.dnsIdFor(snapshot.type)
            )

            if (report == null) {
                val msg = "Não consegui concluir a análise agora. Verifique sua conexão com a internet."
                _toastMessage.value = msg
                if (notifyInChat) appendChat(fromAgent = true, text = msg)
                return@launch
            }

            val applyBoth = targetBoth ?: prefs.useSameDnsForBoth
            val winner = report.recommended.server
            if (prefs.autoApplyBest && !winner.isDiscoveredIsp) {
                when {
                    applyBoth -> repo.setDnsForBoth(winner.id)
                    snapshot.type == NetworkType.MOBILE -> repo.setMobileDns(winner.id)
                    else -> repo.setWifiDns(winner.id)
                }
                if (vpnStatus.value.isRunning) {
                    DnsVpnService.notifyReloadConfig(app)
                }
                _toastMessage.value =
                    "Agente aplicou ${winner.name} (${report.recommended.medianLatencyMs.roundToInt()} ms)"
            }

            if (notifyInChat) {
                val autoSuffix = if (prefs.autoApplyBest && !winner.isDiscoveredIsp) {
                    "\n\nJá apliquei ${winner.name} no perfil de ${if (applyBoth) "Wi-Fi e Rede Móvel" else snapshot.type.label}."
                } else ""
                appendChat(fromAgent = true, text = report.summary + autoSuffix)
            }
        }
    }

    fun sendChatCommand(rawInput: String) {
        val text = rawInput.trim()
        if (text.isEmpty()) return
        appendChat(fromAgent = false, text = text)

        val lower = text.lowercase()
        when {
            lower.contains("jogo") || lower.contains("ping") || lower.contains("rápid") || lower.contains("rapid") || lower.contains("veloc") -> {
                appendChat(true, "Entendido! Iniciando varredura focada em menor latência e jitter para jogos...")
                runAgentScan(goalOverride = AgentGoal.SPEED, notifyInChat = true)
            }
            lower.contains("anúncio") || lower.contains("anuncio") || lower.contains("ad") || lower.contains("propaganda") || lower.contains("tracker") -> {
                appendChat(true, "Certo! Vou procurar o DNS mais rápido com bloqueio de anúncios e rastreadores...")
                runAgentScan(goalOverride = AgentGoal.ADBLOCK, notifyInChat = true)
            }
            lower.contains("privac") || lower.contains("segur") || lower.contains("doh") || lower.contains("criptograf") -> {
                appendChat(true, "Buscando o melhor servidor DNS focado em privacidade, no-log e DNSSEC...")
                runAgentScan(goalOverride = AgentGoal.PRIVACY, notifyInChat = true)
            }
            lower.contains("famíl") || lower.contains("famil") || lower.contains("criança") || lower.contains("adulto") -> {
                appendChat(true, "Iniciando análise com foco em proteção familiar e bloqueio de conteúdo adulto...")
                runAgentScan(goalOverride = AgentGoal.FAMILY, notifyInChat = true)
            }
            lower.contains("ambos") || lower.contains("todos") || lower.contains("wi-fi e") -> {
                appendChat(true, "Analisando agora para aplicar o vencedor tanto no Wi-Fi quanto na rede móvel...")
                runAgentScan(targetBoth = true, notifyInChat = true)
            }
            lower.contains("volt") || lower.contains("anterior") || lower.contains("desfaz") || lower.contains("rollback") -> {
                viewModelScope.launch {
                    val netType = network.value.type
                    val restoredId = repo.rollbackDns(netType)
                    if (restoredId != null) {
                        val server = DnsCatalog.findById(restoredId, preferences.value.customServers)
                        if (vpnStatus.value.isRunning) DnsVpnService.notifyReloadConfig(app)
                        appendChat(
                            true,
                            "Restaurei o DNS anterior para ${netType.label}: ${server?.name ?: restoredId} (${server?.primaryIp ?: ""})."
                        )
                    } else {
                        appendChat(true, "Ainda não há um DNS anterior salvo para ${netType.label}.")
                    }
                }
            }
            lower.contains("status") || lower.contains("diagn") || lower.contains("atual") || lower.contains("compar") -> {
                val snap = network.value
                val prefs = preferences.value
                val wifi = DnsCatalog.findById(prefs.wifiDnsId, prefs.customServers)
                val mobile = DnsCatalog.findById(prefs.mobileDnsId, prefs.customServers)
                val vpn = vpnStatus.value
                val isp = snap.systemDnsServers.joinToString(", ").ifBlank { "não detectado" }
                appendChat(
                    true,
                    "Diagnóstico atual:\n" +
                        "• Rede ativa: ${snap.networkLabel}\n" +
                        "• DNS automático da rede: $isp\n" +
                        "• Perfil Wi-Fi: ${wifi?.name} (${wifi?.primaryIp})\n" +
                        "• Perfil Móvel: ${mobile?.name} (${mobile?.primaryIp})\n" +
                        "• Túnel DNS: ${if (vpn.isRunning) "Ativo (${vpn.totalQueries} consultas, média ${vpn.avgLatencyMs.roundToInt()} ms)" else "Inativo"}\n" +
                        "• Objetivo do agente: ${prefs.agentGoal.label}"
                )
            }
            else -> {
                appendChat(
                    true,
                    "Vou executar uma análise equilibrada na rede ${network.value.type.label} para encontrar o melhor DNS agora!"
                )
                runAgentScan(goalOverride = AgentGoal.BALANCED, notifyInChat = true)
            }
        }
    }

    private fun appendChat(fromAgent: Boolean, text: String) {
        val msg = AgentChatMessage(
            id = chatSeq.getAndIncrement(),
            fromAgent = fromAgent,
            text = text
        )
        _chatMessages.value = (_chatMessages.value + msg).takeLast(30)
    }
}
