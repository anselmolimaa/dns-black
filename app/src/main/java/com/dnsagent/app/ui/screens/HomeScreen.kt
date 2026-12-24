package com.dnsagent.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dnsagent.app.data.AgentPhase
import com.dnsagent.app.data.AppPreferences
import com.dnsagent.app.data.DnsCatalog
import com.dnsagent.app.data.DnsServer
import com.dnsagent.app.data.NetworkSnapshot
import com.dnsagent.app.data.NetworkType
import com.dnsagent.app.ui.components.MetricBadge
import com.dnsagent.app.ui.components.SectionHeader
import com.dnsagent.app.ui.components.StatusDot
import com.dnsagent.app.ui.components.TagPill
import com.dnsagent.app.ui.components.latencyColor
import com.dnsagent.app.ui.theme.AccentAmber
import com.dnsagent.app.ui.theme.AccentCyan
import com.dnsagent.app.ui.theme.AccentEmerald
import com.dnsagent.app.ui.theme.AccentRed
import com.dnsagent.app.ui.theme.BgDark
import com.dnsagent.app.ui.theme.BorderSubtle
import com.dnsagent.app.ui.theme.SurfaceDark
import com.dnsagent.app.ui.theme.SurfaceElevated
import com.dnsagent.app.ui.theme.TextMuted
import com.dnsagent.app.ui.theme.TextPrimary
import com.dnsagent.app.ui.theme.TextSecondary
import com.dnsagent.app.vpn.VpnStatus
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    prefs: AppPreferences,
    network: NetworkSnapshot,
    vpnStatus: VpnStatus,
    agentPhase: AgentPhase,
    onToggleVpn: () -> Unit,
    onRunAgentNow: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenAgent: () -> Unit
) {
    val wifiServer = DnsCatalog.findById(prefs.wifiDnsId, prefs.customServers)
    val mobileServer = DnsCatalog.findById(
        if (prefs.useSameDnsForBoth) prefs.wifiDnsId else prefs.mobileDnsId,
        prefs.customServers
    )
    val activeProfileServer = when (network.type) {
        NetworkType.MOBILE -> mobileServer
        else -> wifiServer
    }
    val isAgentBusy = agentPhase in setOf(
        AgentPhase.DIAGNOSING,
        AgentPhase.SCREENING,
        AgentPhase.DEEP_TESTING,
        AgentPhase.ANALYZING,
        AgentPhase.APPLYING
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "DNS Black",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                    Text(
                        text = network.networkLabel,
                        fontSize = 13.sp,
                        color = TextSecondary
                    )
                }
                TagPill(
                    text = if (vpnStatus.isRunning) "PROTEGIDO" else "DESATIVADO",
                    color = if (vpnStatus.isRunning) AccentEmerald else TextSecondary
                )
            }
        }

        // Main power button card
        item {
            PowerHeroCard(
                isRunning = vpnStatus.isRunning,
                activeServer = vpnStatus.activeServer ?: activeProfileServer,
                networkType = network.type,
                protocolLabel = if (vpnStatus.isRunning) vpnStatus.protocolLabel else prefs.protocolMode.label,
                failoverTriggered = vpnStatus.failoverTriggered,
                lastError = vpnStatus.lastError,
                onToggle = onToggleVpn
            )
        }

        // Quick Agent CTA
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAgent),
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AccentCyan.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isAgentBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = AccentCyan
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = AccentCyan
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isAgentBusy) agentPhase.label else "Agente de Otimização DNS",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Objetivo: ${prefs.agentGoal.label} • Testa servidores reais e aplica o vencedor",
                            fontSize = 12.sp,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onRunAgentNow,
                        enabled = !isAgentBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentCyan,
                            contentColor = Color(0xFF041C2B)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (isAgentBusy) "..." else "Buscar",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Separate Wi-Fi & Mobile DNS profiles
        item {
            SectionHeader(
                title = "Perfis por rede",
                actionText = "Trocar DNS",
                onAction = onOpenServers
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NetworkProfileCard(
                    title = "Wi-Fi",
                    icon = Icons.Rounded.Wifi,
                    server = wifiServer,
                    isActiveNow = network.type == NetworkType.WIFI,
                    accent = AccentEmerald,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenServers
                )
                NetworkProfileCard(
                    title = "Rede Móvel",
                    icon = Icons.Rounded.CellTower,
                    server = mobileServer,
                    isActiveNow = network.type == NetworkType.MOBILE,
                    accent = AccentCyan,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenServers
                )
            }
        }

        // ISP detected DNS info
        if (network.systemDnsServers.isNotEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "DNS original da rede atual",
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                        Text(
                            text = network.systemDnsServers.take(2).joinToString(" • "),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        // Live tunnel metrics
        item {
            SectionHeader(title = "Monitoramento em tempo real")
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricBadge(
                    label = "Consultas",
                    value = vpnStatus.totalQueries.toString(),
                    accent = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                MetricBadge(
                    label = "Latência média",
                    value = if (vpnStatus.avgLatencyMs > 0.0) {
                        "${vpnStatus.avgLatencyMs.roundToInt()} ms"
                    } else "—",
                    accent = if (vpnStatus.avgLatencyMs > 0.0) {
                        latencyColor(vpnStatus.avgLatencyMs)
                    } else TextSecondary,
                    modifier = Modifier.weight(1f)
                )
                MetricBadge(
                    label = "Falhas",
                    value = vpnStatus.failedQueries.toString(),
                    accent = if (vpnStatus.failedQueries > 0) AccentAmber else AccentEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Recent DNS query feed
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Últimas consultas DNS",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    if (vpnStatus.recentQueries.isEmpty()) {
                        Text(
                            text = "Ative o DNS Black acima para ver as consultas de Wi-Fi e dados móveis roteadas em tempo real.",
                            fontSize = 12.sp,
                            color = TextMuted
                        )
                    } else {
                        vpnStatus.recentQueries.take(6).forEach { ev ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    StatusDot(
                                        active = ev.success,
                                        color = if (ev.success) AccentEmerald else AccentRed,
                                        sizeDp = 6
                                    )
                                    Text(
                                        text = ev.domain,
                                        fontSize = 12.sp,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${ev.latencyMs} ms • ${ev.protocol}",
                                    fontSize = 11.sp,
                                    color = if (ev.success) TextSecondary else AccentRed
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun PowerHeroCard(
    isRunning: Boolean,
    activeServer: DnsServer?,
    networkType: NetworkType,
    protocolLabel: String,
    failoverTriggered: Boolean,
    lastError: String?,
    onToggle: () -> Unit
) {
    val ringColor by animateColorAsState(
        targetValue = if (isRunning) AccentEmerald else BorderSubtle,
        label = "ringColor"
    )
    val infinite = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infinite.animateFloat(
        initialValue = 1f,
        targetValue = if (isRunning) 1.07f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, if (isRunning) AccentEmerald.copy(alpha = 0.4f) else BorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            if (isRunning) AccentEmerald.copy(alpha = 0.12f) else SurfaceElevated.copy(alpha = 0.4f),
                            SurfaceDark
                        )
                    )
                )
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(ringColor.copy(alpha = if (isRunning) 0.16f else 0.08f))
                )
                Surface(
                    modifier = Modifier
                        .size(96.dp)
                        .clickable(onClick = onToggle),
                    shape = CircleShape,
                    color = if (isRunning) AccentEmerald else SurfaceElevated,
                    border = BorderStroke(2.dp, ringColor)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = "Ativar ou desativar DNS",
                            tint = if (isRunning) Color(0xFF04221B) else TextPrimary,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (isRunning) {
                        "DNS Ativo em ${networkType.label}"
                    } else {
                        "Toque para ativar seu DNS"
                    },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = activeServer?.let { "${it.name} (${it.primaryIp}) • $protocolLabel" }
                        ?: "Nenhum servidor selecionado",
                    fontSize = 13.sp,
                    color = if (isRunning) AccentEmerald else TextSecondary
                )
            }

            if (failoverTriggered) {
                TagPill(
                    text = "Failover automático acionado pelo Agente",
                    color = AccentAmber
                )
            }
            if (!lastError.isNullOrBlank()) {
                TagPill(text = lastError, color = AccentRed)
            }
        }
    }
}

@Composable
private fun NetworkProfileCard(
    title: String,
    icon: ImageVector,
    server: DnsServer?,
    isActiveNow: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceDark,
        border = BorderStroke(
            width = if (isActiveNow) 1.5.dp else 1.dp,
            color = if (isActiveNow) accent else BorderSubtle
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                if (isActiveNow) {
                    TagPill(text = "EM USO", color = accent)
                }
            }
            Text(text = title, fontSize = 12.sp, color = TextSecondary)
            Text(
                text = server?.name ?: "Cloudflare",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = server?.primaryIp ?: "1.1.1.1",
                fontSize = 12.sp,
                color = TextMuted
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (server?.blocksAds == true) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = AccentEmerald, modifier = Modifier.size(14.dp))
                }
                if (server?.supportsDoh == true) {
                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}
