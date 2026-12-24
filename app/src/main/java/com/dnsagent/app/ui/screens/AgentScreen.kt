package com.dnsagent.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dnsagent.app.data.AgentChatMessage
import com.dnsagent.app.data.AgentGoal
import com.dnsagent.app.data.AgentLogEntry
import com.dnsagent.app.data.AgentLogLevel
import com.dnsagent.app.data.AgentPhase
import com.dnsagent.app.data.AgentReport
import com.dnsagent.app.data.DnsProbeResult
import com.dnsagent.app.data.DnsServer
import com.dnsagent.app.data.NetworkSnapshot
import com.dnsagent.app.ui.components.SectionHeader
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
import kotlin.math.roundToInt

@Composable
fun AgentScreen(
    goal: AgentGoal,
    network: NetworkSnapshot,
    phase: AgentPhase,
    progress: Float,
    logs: List<AgentLogEntry>,
    report: AgentReport?,
    chatMessages: List<AgentChatMessage>,
    onSelectGoal: (AgentGoal) -> Unit,
    onRunScan: () -> Unit,
    onApplyWifi: (DnsServer) -> Unit,
    onApplyMobile: (DnsServer) -> Unit,
    onApplyBoth: (DnsServer) -> Unit,
    onSendChat: (String) -> Unit
) {
    val isBusy = phase in setOf(
        AgentPhase.DIAGNOSING,
        AgentPhase.SCREENING,
        AgentPhase.DEEP_TESTING,
        AgentPhase.ANALYZING,
        AgentPhase.APPLYING
    )
    var chatInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Agente DNS Inteligente",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
                Text(
                    text = "Testa servidores reais na rede ${network.type.label}, compara com a operadora e recomenda o melhor.",
                    fontSize = 13.sp,
                    color = TextSecondary
                )
            }
        }

        // Goal selection chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Objetivo da busca",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AgentGoal.entries.forEach { item ->
                        val selected = item == goal
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectGoal(item) },
                            label = { Text(item.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentEmerald.copy(alpha = 0.2f),
                                selectedLabelColor = AccentEmerald,
                                containerColor = SurfaceDark,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
                Text(text = goal.subtitle, fontSize = 12.sp, color = TextMuted)
            }
        }

        // Scan trigger & progress bar
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onRunScan,
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentEmerald,
                            contentColor = Color(0xFF04221B)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isBusy) phase.label else "Procurar melhores DNS agora",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (isBusy || progress > 0f) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (phase == AgentPhase.ERROR) AccentRed else AccentEmerald,
                            trackColor = SurfaceElevated
                        )
                        Text(
                            text = phase.label,
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Agent recommendation card
        if (report != null) {
            item {
                RecommendationCard(
                    report = report,
                    onApplyWifi = { onApplyWifi(report.recommended.server) },
                    onApplyMobile = { onApplyMobile(report.recommended.server) },
                    onApplyBoth = { onApplyBoth(report.recommended.server) }
                )
            }

            item {
                SectionHeader(title = "Ranking detalhado (${report.ranking.size} avaliados)")
            }

            items(report.ranking.withIndex().toList(), key = { it.value.server.id }) { (idx, item) ->
                RankingRow(
                    position = idx + 1,
                    result = item,
                    onApplyWifi = { onApplyWifi(item.server) },
                    onApplyMobile = { onApplyMobile(item.server) }
                )
            }
        }

        // Live reasoning log
        if (logs.isNotEmpty()) {
            item {
                SectionHeader(title = "Raciocínio do Agente")
            }
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        logs.takeLast(14).forEach { entry ->
                            val dotColor = when (entry.level) {
                                AgentLogLevel.SUCCESS -> AccentEmerald
                                AgentLogLevel.ACTION -> AccentCyan
                                AgentLogLevel.WARNING -> AccentAmber
                                AgentLogLevel.INFO -> TextMuted
                            }
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(text = "●", color = dotColor, fontSize = 10.sp)
                                Text(
                                    text = entry.message,
                                    color = if (entry.level == AgentLogLevel.SUCCESS) TextPrimary else TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Interactive Agent Chat
        item {
            SectionHeader(title = "Conversar com o Agente")
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val quickPrompts = listOf(
                        "Mais rápido para jogos",
                        "Bloquear anúncios",
                        "Máxima privacidade",
                        "Diagnóstico atual",
                        "Voltar ao anterior"
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickPrompts.forEach { prompt ->
                            OutlinedButton(
                                onClick = { onSendChat(prompt) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, BorderSubtle),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(prompt, fontSize = 11.sp, color = AccentCyan)
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        chatMessages.takeLast(8).forEach { msg ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (msg.fromAgent) Arrangement.Start else Arrangement.End
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (msg.fromAgent) SurfaceElevated else AccentEmerald.copy(alpha = 0.22f),
                                    border = BorderStroke(
                                        0.5.dp,
                                        if (msg.fromAgent) BorderSubtle else AccentEmerald.copy(alpha = 0.45f)
                                    ),
                                    modifier = Modifier.fillMaxWidth(0.9f)
                                ) {
                                    Text(
                                        text = msg.text,
                                        fontSize = 12.sp,
                                        color = TextPrimary,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = chatInput,
                            onValueChange = { chatInput = it },
                            placeholder = { Text("Ex.: achar DNS rápido com bloqueio de ads", fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AccentCyan,
                                unfocusedBorderColor = BorderSubtle,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )
                        IconButton(
                            onClick = {
                                if (chatInput.isNotBlank()) {
                                    onSendChat(chatInput)
                                    chatInput = ""
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Enviar", tint = AccentCyan)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun RecommendationCard(
    report: AgentReport,
    onApplyWifi: () -> Unit,
    onApplyMobile: () -> Unit,
    onApplyBoth: () -> Unit
) {
    val rec = report.recommended
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = SurfaceDark,
        border = BorderStroke(1.5.dp, AccentEmerald.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TagPill(text = "MELHOR ESCOLHA (${report.networkType.label})", color = AccentEmerald)
                Text(
                    text = "Score ${rec.score.roundToInt()}/100",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = AccentEmerald
                )
            }
            Text(
                text = rec.server.name,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary
            )
            Text(
                text = "${rec.server.primaryIp} • ${rec.medianLatencyMs.roundToInt()} ms • jitter ${rec.jitterMs.roundToInt()} ms • ${rec.usedProtocol}",
                fontSize = 13.sp,
                color = AccentCyan
            )
            Text(
                text = report.summary,
                fontSize = 13.sp,
                color = TextSecondary,
                lineHeight = 18.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onApplyWifi,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    Text("Wi-Fi", fontSize = 12.sp, color = TextPrimary)
                }
                OutlinedButton(
                    onClick = onApplyMobile,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    Text("Móvel", fontSize = 12.sp, color = TextPrimary)
                }
                Button(
                    onClick = onApplyBoth,
                    modifier = Modifier.weight(1.2f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentEmerald,
                        contentColor = Color(0xFF04221B)
                    ),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    Text("Aplicar Ambos", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun RankingRow(
    position: Int,
    result: DnsProbeResult,
    onApplyWifi: () -> Unit,
    onApplyMobile: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, if (position == 1) AccentEmerald.copy(alpha = 0.4f) else BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "#$position",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (position == 1) AccentEmerald else TextMuted
                    )
                    Column {
                        Text(
                            text = result.server.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "${result.server.primaryIp} • ${result.verdict}",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (result.isReachable) "${result.medianLatencyMs.roundToInt()} ms" else "Offline",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (result.isReachable) latencyColor(result.medianLatencyMs) else AccentRed
                    )
                    Text(
                        text = "Score ${result.score.roundToInt()}",
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }
            }

            if (result.hijackSuspected) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = AccentAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Alerta: este servidor respondeu a um domínio inexistente (possível hijack).",
                        fontSize = 11.sp,
                        color = AccentAmber
                    )
                }
            }

            if (!result.server.isDiscoveredIsp && result.isReachable) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onApplyWifi,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Usar no Wi-Fi", fontSize = 11.sp, color = AccentEmerald)
                    }
                    OutlinedButton(
                        onClick = onApplyMobile,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Usar no Móvel", fontSize = 11.sp, color = AccentCyan)
                    }
                }
            }
        }
    }
}
