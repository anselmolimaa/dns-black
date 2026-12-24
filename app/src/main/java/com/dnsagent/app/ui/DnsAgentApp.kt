package com.dnsagent.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dnsagent.app.data.DnsCatalog
import com.dnsagent.app.ui.screens.AgentScreen
import com.dnsagent.app.ui.screens.HomeScreen
import com.dnsagent.app.ui.screens.ServersScreen
import com.dnsagent.app.ui.screens.SettingsScreen
import com.dnsagent.app.ui.theme.AccentEmerald
import com.dnsagent.app.ui.theme.BgDark
import com.dnsagent.app.ui.theme.BorderSubtle
import com.dnsagent.app.ui.theme.SurfaceDark
import com.dnsagent.app.ui.theme.TextMuted
import com.dnsagent.app.ui.theme.TextPrimary

private enum class AppTab(val label: String, val icon: ImageVector) {
    HOME("Início", Icons.Rounded.Home),
    AGENT("Agente", Icons.Rounded.AutoAwesome),
    SERVERS("Servidores", Icons.Rounded.Dns),
    SETTINGS("Ajustes", Icons.Rounded.Settings)
}

@Composable
fun DnsAgentApp(
    viewModel: MainViewModel,
    onRequestStartVpn: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val network by viewModel.network.collectAsStateWithLifecycle()
    val vpnStatus by viewModel.vpnStatus.collectAsStateWithLifecycle()
    val agentPhase by viewModel.agentPhase.collectAsStateWithLifecycle()
    val agentProgress by viewModel.agentProgress.collectAsStateWithLifecycle()
    val agentLogs by viewModel.agentLogs.collectAsStateWithLifecycle()
    val latestReport by viewModel.latestReport.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val privateDnsStatus by viewModel.privateDnsStatus.collectAsStateWithLifecycle()
    val hasSecureSettings by viewModel.hasSecureSettings.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    Scaffold(
        containerColor = BgDark,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Column {
                HorizontalDivider(thickness = 0.5.dp, color = BorderSubtle.copy(alpha = 0.7f))
                NavigationBar(
                    containerColor = SurfaceDark,
                    tonalElevation = 0.dp
                ) {
                    AppTab.entries.forEach { tab ->
                        val selected = tab == currentTab
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (tab != currentTab) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentTab = tab
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = {
                                Text(
                                    text = tab.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = TextPrimary,
                                selectedTextColor = TextPrimary,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted,
                                indicatorColor = AccentEmerald.copy(alpha = 0.16f)
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Minimalist Material 3 tab transition: Fade Through + subtle directional slide
            AnimatedContent(
                targetState = currentTab,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val offsetFraction = { width: Int -> (width * 0.045f).toInt() }
                    val enter = fadeIn(
                        animationSpec = tween(
                            durationMillis = 220,
                            delayMillis = 55,
                            easing = FastOutSlowInEasing
                        )
                    ) + scaleIn(
                        initialScale = 0.985f,
                        animationSpec = tween(
                            durationMillis = 220,
                            delayMillis = 55,
                            easing = FastOutSlowInEasing
                        )
                    ) + slideInHorizontally(
                        animationSpec = tween(
                            durationMillis = 220,
                            delayMillis = 55,
                            easing = FastOutSlowInEasing
                        ),
                        initialOffsetX = { w -> if (forward) offsetFraction(w) else -offsetFraction(w) }
                    )
                    val exit = fadeOut(
                        animationSpec = tween(
                            durationMillis = 110,
                            easing = FastOutLinearInEasing
                        )
                    ) + slideOutHorizontally(
                        animationSpec = tween(
                            durationMillis = 110,
                            easing = FastOutLinearInEasing
                        ),
                        targetOffsetX = { w -> if (forward) -offsetFraction(w) else offsetFraction(w) }
                    )
                    enter togetherWith exit
                },
                label = "DnsBlackTabTransition"
            ) { tab ->
                when (tab) {
                    AppTab.HOME -> HomeScreen(
                        prefs = prefs,
                        network = network,
                        vpnStatus = vpnStatus,
                        agentPhase = agentPhase,
                        onToggleVpn = {
                            if (vpnStatus.isRunning) viewModel.stopVpn()
                            else onRequestStartVpn()
                        },
                        onRunAgentNow = {
                            currentTab = AppTab.AGENT
                            viewModel.runAgentScan()
                        },
                        onOpenServers = { currentTab = AppTab.SERVERS },
                        onOpenAgent = { currentTab = AppTab.AGENT }
                    )
                    AppTab.AGENT -> AgentScreen(
                        goal = prefs.agentGoal,
                        network = network,
                        phase = agentPhase,
                        progress = agentProgress,
                        logs = agentLogs,
                        report = latestReport,
                        chatMessages = chatMessages,
                        onSelectGoal = viewModel::setAgentGoal,
                        onRunScan = { viewModel.runAgentScan() },
                        onApplyWifi = viewModel::applyServerToWifi,
                        onApplyMobile = viewModel::applyServerToMobile,
                        onApplyBoth = viewModel::applyServerToBoth,
                        onSendChat = viewModel::sendChatCommand
                    )
                    AppTab.SERVERS -> ServersScreen(
                        prefs = prefs,
                        onApplyWifi = viewModel::applyServerToWifi,
                        onApplyMobile = viewModel::applyServerToMobile,
                        onApplyBoth = viewModel::applyServerToBoth,
                        onAddCustom = viewModel::addCustomServer,
                        onDeleteCustom = viewModel::removeCustomServer
                    )
                    AppTab.SETTINGS -> SettingsScreen(
                        prefs = prefs,
                        privateDnsStatus = privateDnsStatus,
                        hasSecureSettings = hasSecureSettings,
                        onSetProtocol = viewModel::setProtocolMode,
                        onSetUseSameForBoth = viewModel::setUseSameForBoth,
                        onSetAutoApply = viewModel::setAutoApplyBest,
                        onSetAutoOptimizeOnChange = viewModel::setAutoOptimizeOnNetworkChange,
                        onSetFailover = viewModel::setFailoverEnabled,
                        onSetPeriodic = viewModel::setPeriodicOptimization,
                        onApplySystemPrivateDns = {
                            DnsCatalog.findById(prefs.wifiDnsId, prefs.customServers)?.let {
                                viewModel.applyPrivateDnsForServer(it)
                            }
                        },
                        onResetSystemPrivateDns = viewModel::resetPrivateDns,
                        onNotify = viewModel::showMessage
                    )
                }
            }
        }
    }
}
