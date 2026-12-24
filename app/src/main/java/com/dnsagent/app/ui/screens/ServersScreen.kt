package com.dnsagent.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dnsagent.app.data.AppPreferences
import com.dnsagent.app.data.DnsCatalog
import com.dnsagent.app.data.DnsCategory
import com.dnsagent.app.data.DnsServer
import com.dnsagent.app.ui.components.TagPill
import com.dnsagent.app.ui.theme.AccentAmber
import com.dnsagent.app.ui.theme.AccentCyan
import com.dnsagent.app.ui.theme.AccentEmerald
import com.dnsagent.app.ui.theme.AccentPurple
import com.dnsagent.app.ui.theme.AccentRed
import com.dnsagent.app.ui.theme.BgDark
import com.dnsagent.app.ui.theme.BorderSubtle
import com.dnsagent.app.ui.theme.SurfaceDark
import com.dnsagent.app.ui.theme.TextMuted
import com.dnsagent.app.ui.theme.TextPrimary
import com.dnsagent.app.ui.theme.TextSecondary

@Composable
fun ServersScreen(
    prefs: AppPreferences,
    onApplyWifi: (DnsServer) -> Unit,
    onApplyMobile: (DnsServer) -> Unit,
    onApplyBoth: (DnsServer) -> Unit,
    onAddCustom: (
        name: String,
        primaryIp: String,
        secondaryIp: String,
        dotHostname: String,
        dohUrl: String,
        blocksAds: Boolean,
        blocksMalware: Boolean,
        blocksAdult: Boolean,
        noLogs: Boolean
    ) -> Boolean,
    onDeleteCustom: (String) -> Unit
) {
    var selectedCategory by remember { mutableStateOf<DnsCategory?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val allServers = remember(prefs.customServers) { DnsCatalog.allServers(prefs.customServers) }
    val filtered = remember(allServers, selectedCategory) {
        if (selectedCategory == null) allServers
        else allServers.filter { it.category == selectedCategory }
    }

    Scaffold(
        containerColor = BgDark,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = AccentEmerald,
                contentColor = Color(0xFF04221B)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Adicionar DNS personalizado")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Servidores DNS",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Escolha servidores independentes para Wi-Fi e Rede Móvel.",
                        fontSize = 13.sp,
                        color = TextSecondary
                    )
                }
            }

            item {
                val filterItems = listOf<DnsCategory?>(
                    null,
                    DnsCategory.GENERAL,
                    DnsCategory.ADBLOCK,
                    DnsCategory.PRIVACY,
                    DnsCategory.SECURITY,
                    DnsCategory.FAMILY,
                    DnsCategory.CUSTOM
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filterItems.forEach { cat ->
                        val selected = selectedCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat?.label ?: "Todos", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentCyan.copy(alpha = 0.2f),
                                selectedLabelColor = AccentCyan,
                                containerColor = SurfaceDark,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
            }

            items(filtered, key = { it.id }) { server ->
                val isWifi = prefs.wifiDnsId == server.id
                val isMobile = (if (prefs.useSameDnsForBoth) prefs.wifiDnsId else prefs.mobileDnsId) == server.id
                ServerCard(
                    server = server,
                    isWifiSelected = isWifi,
                    isMobileSelected = isMobile,
                    onApplyWifi = { onApplyWifi(server) },
                    onApplyMobile = { onApplyMobile(server) },
                    onApplyBoth = { onApplyBoth(server) },
                    onDelete = if (server.isCustom) ({ onDeleteCustom(server.id) }) else null
                )
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showAddDialog) {
        AddCustomDnsDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, primary, secondary, dot, doh, ads, malware, adult, noLogs ->
                val ok = onAddCustom(name, primary, secondary, dot, doh, ads, malware, adult, noLogs)
                if (ok) showAddDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerCard(
    server: DnsServer,
    isWifiSelected: Boolean,
    isMobileSelected: Boolean,
    onApplyWifi: () -> Unit,
    onApplyMobile: () -> Unit,
    onApplyBoth: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val activeBorder = when {
        isWifiSelected || isMobileSelected -> AccentEmerald.copy(alpha = 0.5f)
        else -> BorderSubtle
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, activeBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = server.name,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = buildString {
                            append(server.primaryIp)
                            if (server.secondaryIp.isNotBlank()) append("  •  ${server.secondaryIp}")
                        },
                        fontSize = 12.sp,
                        color = AccentCyan
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isWifiSelected) TagPill("Wi-Fi", AccentEmerald)
                    if (isMobileSelected) TagPill("Móvel", AccentCyan)
                    if (onDelete != null) {
                        IconButton(onClick = onDelete, modifier = Modifier.padding(start = 2.dp)) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Remover",
                                tint = AccentRed
                            )
                        }
                    }
                }
            }

            if (server.description.isNotBlank()) {
                Text(text = server.description, fontSize = 12.sp, color = TextSecondary)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (server.supportsDoh) TagPill("DoH", AccentCyan)
                if (server.supportsDot) TagPill("DoT", AccentPurple)
                if (server.noLogs) TagPill("No-Log", AccentEmerald)
                if (server.blocksAds) TagPill("Bloq. Ads", AccentAmber)
                if (server.blocksMalware) TagPill("Anti-Malware", AccentEmerald)
                if (server.blocksAdult) TagPill("Família", AccentPurple)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onApplyWifi,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    Text(
                        text = if (isWifiSelected) "Wi-Fi ✓" else "Wi-Fi",
                        fontSize = 12.sp,
                        color = if (isWifiSelected) AccentEmerald else TextPrimary
                    )
                }
                OutlinedButton(
                    onClick = onApplyMobile,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    Text(
                        text = if (isMobileSelected) "Móvel ✓" else "Móvel",
                        fontSize = 12.sp,
                        color = if (isMobileSelected) AccentCyan else TextPrimary
                    )
                }
                Button(
                    onClick = onApplyBoth,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentEmerald.copy(alpha = 0.2f),
                        contentColor = AccentEmerald
                    ),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    Text("Ambos", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AddCustomDnsDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, Boolean, Boolean, Boolean, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var primaryIp by remember { mutableStateOf("") }
    var secondaryIp by remember { mutableStateOf("") }
    var dotHost by remember { mutableStateOf("") }
    var dohUrl by remember { mutableStateOf("") }
    var blocksAds by remember { mutableStateOf(false) }
    var blocksMalware by remember { mutableStateOf(false) }
    var blocksAdult by remember { mutableStateOf(false) }
    var noLogs by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("Adicionar DNS personalizado", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome (ex.: Meu NextDNS)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = primaryIp,
                    onValueChange = { primaryIp = it },
                    label = { Text("IPv4 primário *") },
                    placeholder = { Text("ex.: 45.90.28.0") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = secondaryIp,
                    onValueChange = { secondaryIp = it },
                    label = { Text("IPv4 secundário (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dotHost,
                    onValueChange = { dotHost = it },
                    label = { Text("Hostname DoT (opcional)") },
                    placeholder = { Text("ex.: xyz.dns.nextdns.io") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dohUrl,
                    onValueChange = { dohUrl = it },
                    label = { Text("URL DoH (opcional)") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = noLogs, onCheckedChange = { noLogs = it })
                    Text("No-log", color = TextSecondary, fontSize = 13.sp)
                    Checkbox(checked = blocksAds, onCheckedChange = { blocksAds = it })
                    Text("Bloq. Ads", color = TextSecondary, fontSize = 13.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = blocksMalware, onCheckedChange = { blocksMalware = it })
                    Text("Malware", color = TextSecondary, fontSize = 13.sp)
                    Checkbox(checked = blocksAdult, onCheckedChange = { blocksAdult = it })
                    Text("Família", color = TextSecondary, fontSize = 13.sp)
                }
                Text(
                    "O Agente também incluirá este servidor nas próximas varreduras.",
                    fontSize = 11.sp,
                    color = TextMuted
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(name, primaryIp, secondaryIp, dotHost, dohUrl, blocksAds, blocksMalware, blocksAdult, noLogs)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentEmerald,
                    contentColor = Color(0xFF04221B)
                )
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = TextSecondary)
            }
        }
    )
}
