package com.dnsagent.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dnsagent.app.data.AppPreferences
import com.dnsagent.app.data.DnsCatalog
import com.dnsagent.app.data.DnsProtocolMode
import com.dnsagent.app.dns.PrivateDnsHelper
import com.dnsagent.app.ui.components.SectionHeader
import com.dnsagent.app.ui.components.TagPill
import com.dnsagent.app.ui.theme.AccentAmber
import com.dnsagent.app.ui.theme.AccentCyan
import com.dnsagent.app.ui.theme.AccentEmerald
import com.dnsagent.app.ui.theme.BgDark
import com.dnsagent.app.ui.theme.BorderSubtle
import com.dnsagent.app.ui.theme.SurfaceDark
import com.dnsagent.app.ui.theme.SurfaceElevated
import com.dnsagent.app.ui.theme.TextMuted
import com.dnsagent.app.ui.theme.TextPrimary
import com.dnsagent.app.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    prefs: AppPreferences,
    privateDnsStatus: Pair<String, String?>,
    hasSecureSettings: Boolean,
    onSetProtocol: (DnsProtocolMode) -> Unit,
    onSetUseSameForBoth: (Boolean) -> Unit,
    onSetAutoApply: (Boolean) -> Unit,
    onSetAutoOptimizeOnChange: (Boolean) -> Unit,
    onSetFailover: (Boolean) -> Unit,
    onSetPeriodic: (Boolean, Int) -> Unit,
    onApplySystemPrivateDns: () -> Unit,
    onResetSystemPrivateDns: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val wifiServer = DnsCatalog.findById(prefs.wifiDnsId, prefs.customServers)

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
                    text = "Ajustes",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
                Text(
                    text = "Configure o protocolo, automações do agente e modo DNS Privado.",
                    fontSize = 13.sp,
                    color = TextSecondary
                )
            }
        }

        // Protocol Mode
        item {
            SectionHeader(title = "Protocolo de consulta")
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DnsProtocolMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = prefs.protocolMode == mode,
                                onClick = { onSetProtocol(mode) },
                                colors = RadioButtonDefaults.colors(selectedColor = AccentEmerald)
                            )
                            Column {
                                Text(mode.label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(mode.description, color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // Automation
        item {
            SectionHeader(title = "Automação do Agente")
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToggleRow(
                        title = "Usar o mesmo DNS em Wi-Fi e Móvel",
                        subtitle = "Quando desativado, cada rede mantém seu próprio perfil.",
                        checked = prefs.useSameDnsForBoth,
                        onCheckedChange = onSetUseSameForBoth
                    )
                    ToggleRow(
                        title = "Aplicar melhor DNS automaticamente",
                        subtitle = "Após cada análise do agente, o vencedor é aplicado imediatamente.",
                        checked = prefs.autoApplyBest,
                        onCheckedChange = onSetAutoApply
                    )
                    ToggleRow(
                        title = "Reotimizar ao trocar de rede",
                        subtitle = "Dispara o agente automaticamente ao alternar entre Wi-Fi e 4G/5G.",
                        checked = prefs.autoOptimizeOnNetworkChange,
                        onCheckedChange = onSetAutoOptimizeOnChange
                    )
                    ToggleRow(
                        title = "Failover automático de emergência",
                        subtitle = "Se o servidor cair 3 vezes seguidas, alterna para backup seguro.",
                        checked = prefs.failoverEnabled,
                        onCheckedChange = onSetFailover
                    )
                    ToggleRow(
                        title = "Varredura periódica em segundo plano",
                        subtitle = "Mantém o melhor DNS atualizado via WorkManager.",
                        checked = prefs.periodicOptimizationEnabled,
                        onCheckedChange = { onSetPeriodic(it, prefs.periodicIntervalHours) }
                    )

                    if (prefs.periodicOptimizationEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 3, 6, 12, 24).forEach { hrs ->
                                FilterChip(
                                    selected = prefs.periodicIntervalHours == hrs,
                                    onClick = { onSetPeriodic(true, hrs) },
                                    label = { Text("${hrs}h", fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AccentEmerald.copy(alpha = 0.2f),
                                        selectedLabelColor = AccentEmerald
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // System Private DNS (DoT) helper
        item {
            SectionHeader(title = "DNS Privado do Android (DoT)")
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Modo nativo sem VPN",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        TagPill(
                            text = if (hasSecureSettings) "ADB LIBERADO" else "OPCIONAL",
                            color = if (hasSecureSettings) AccentEmerald else AccentAmber
                        )
                    }

                    Text(
                        text = "Estado atual do sistema: ${privateDnsStatus.first}" +
                            (privateDnsStatus.second?.let { " ($it)" } ?: ""),
                        fontSize = 12.sp,
                        color = TextSecondary
                    )

                    val dotHost = wifiServer?.dotHostname ?: "1dot1dot1dot1.cloudflare-dns.com"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Hostname DoT sugerido: $dotHost",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = AccentCyan,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    if (!hasSecureSettings) {
                        Text(
                            text = "Para que o app grave o DNS Privado direto no Android (sem VPN), execute uma vez via ADB:",
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SurfaceElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = PrivateDnsHelper.ADB_GRANT_COMMAND,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = TextPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                copyToClipboard(context, "Hostname DoT", dotHost)
                                onNotify("Hostname DoT copiado!")
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Copiar Host", fontSize = 12.sp, color = TextPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Abrir Ajustes", fontSize = 12.sp, color = AccentCyan)
                        }
                    }

                    if (hasSecureSettings) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onApplySystemPrivateDns,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentEmerald,
                                    contentColor = Color(0xFF04221B)
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Aplicar DoT", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onResetSystemPrivateDns,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Automático", fontSize = 12.sp, color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, color = TextSecondary, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF04221B),
                checkedTrackColor = AccentEmerald
            )
        )
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
