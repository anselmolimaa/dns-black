package com.dnsagent.app.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.dnsagent.app.MainActivity
import com.dnsagent.app.R
import com.dnsagent.app.data.DnsCatalog
import com.dnsagent.app.data.DnsProtocolMode
import com.dnsagent.app.data.DnsServer
import com.dnsagent.app.data.NetworkMonitor
import com.dnsagent.app.data.NetworkType
import com.dnsagent.app.data.PreferencesRepository
import com.dnsagent.app.dns.DnsPacketCodec
import com.dnsagent.app.dns.DnsProbeClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Local loopback VPN service that intercepts ONLY DNS packets sent to virtual resolver
 * 10.254.254.254/32, leaving all other traffic untouched for full speed and low battery usage.
 *
 * Automatically switches upstream DNS servers in real time when moving between Wi-Fi and Mobile.
 */
class DnsVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val forwardPool = Executors.newFixedThreadPool(8)

    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var networkMonitor: NetworkMonitor

    @Volatile
    private var vpnInterface: ParcelFileDescriptor? = null

    @Volatile
    private var running = false

    @Volatile
    private var currentServer: DnsServer = DnsCatalog.builtInServers.first()

    @Volatile
    private var currentProtocol: DnsProtocolMode = DnsProtocolMode.UDP

    @Volatile
    private var currentNetworkType: NetworkType = NetworkType.WIFI

    @Volatile
    private var failoverEnabled: Boolean = true

    private val consecutiveFailures = AtomicInteger(0)
    private val writeLock = Any()
    private var readerThread: Thread? = null

    override fun onCreate() {
        super.onCreate()
        prefsRepo = PreferencesRepository(applicationContext)
        networkMonitor = NetworkMonitor(applicationContext)
        networkMonitor.start()
        createNotificationChannel()
        observeConfigAndNetwork()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpn()
                return START_NOT_STICKY
            }
            ACTION_RELOAD -> {
                serviceScope.launch {
                    applyLatestConfig()
                    updateNotification()
                }
                return START_STICKY
            }
            else -> {
                startVpn()
                return START_STICKY
            }
        }
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn(stopSelf = false)
        networkMonitor.stop()
        forwardPool.shutdownNow()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun observeConfigAndNetwork() {
        serviceScope.launch {
            combine(
                prefsRepo.preferencesFlow,
                networkMonitor.snapshot
            ) { prefs, snapshot -> prefs to snapshot }
                .collect { (prefs, snapshot) ->
                    failoverEnabled = prefs.failoverEnabled
                    currentProtocol = prefs.protocolMode
                    currentNetworkType = snapshot.type

                    val desiredId = prefs.dnsIdFor(snapshot.type)
                    val resolved = DnsCatalog.findById(desiredId, prefs.customServers)
                        ?: DnsCatalog.builtInServers.first()
                    currentServer = resolved
                    consecutiveFailures.set(0)

                    if (running) {
                        VpnRuntimeState.update {
                            it.copy(
                                isRunning = true,
                                activeNetwork = snapshot.type,
                                activeServer = resolved,
                                protocolLabel = protocolLabelFor(resolved, prefs.protocolMode),
                                failoverTriggered = false,
                                lastError = null
                            )
                        }
                        updateNotification()
                    }
                }
        }
    }

    private suspend fun applyLatestConfig() {
        val prefs = prefsRepo.current()
        val snapshot = networkMonitor.readCurrentPhysicalNetwork()
        failoverEnabled = prefs.failoverEnabled
        currentProtocol = prefs.protocolMode
        currentNetworkType = snapshot.type
        val resolved = DnsCatalog.findById(prefs.dnsIdFor(snapshot.type), prefs.customServers)
            ?: DnsCatalog.builtInServers.first()
        currentServer = resolved
        consecutiveFailures.set(0)
        VpnRuntimeState.update {
            it.copy(
                activeNetwork = snapshot.type,
                activeServer = resolved,
                protocolLabel = protocolLabelFor(resolved, prefs.protocolMode),
                failoverTriggered = false
            )
        }
    }

    private fun startVpn() {
        if (running) {
            serviceScope.launch { applyLatestConfig() }
            return
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        try {
            val builder = Builder()
                .setSession("DNS Black")
                .setMtu(1500)
                .addAddress(TUN_CLIENT_IP, 32)
                .addDnsServer(TUN_DNS_IP)
                // Only route the virtual DNS IP into the TUN interface; all normal traffic bypasses VPN.
                .addRoute(TUN_DNS_IP, 32)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }

            // Exclude our own app so DoH HTTPS calls never loop into the VPN.
            runCatching { builder.addDisallowedApplication(packageName) }

            val pfd = builder.establish() ?: run {
                VpnRuntimeState.update {
                    it.copy(isRunning = false, lastError = "Permissão de VPN recusada pelo sistema.")
                }
                stopSelf()
                return
            }

            vpnInterface = pfd
            running = true

            VpnRuntimeState.update {
                it.copy(
                    isRunning = true,
                    activeNetwork = currentNetworkType,
                    activeServer = currentServer,
                    protocolLabel = protocolLabelFor(currentServer, currentProtocol),
                    lastError = null
                )
            }

            serviceScope.launch { prefsRepo.setVpnDesiredActive(true) }

            readerThread = Thread({ readLoop(pfd) }, "DnsAgentVpnReader").apply {
                isDaemon = true
                start()
            }
        } catch (e: Throwable) {
            VpnRuntimeState.update {
                it.copy(isRunning = false, lastError = e.message ?: "Erro ao iniciar VPN local.")
            }
            stopSelf()
        }
    }

    private fun stopVpn(stopSelf: Boolean = true) {
        running = false
        try {
            vpnInterface?.close()
        } catch (_: Throwable) {
        }
        vpnInterface = null
        readerThread = null
        VpnRuntimeState.update { it.copy(isRunning = false) }
        serviceScope.launch { prefsRepo.setVpnDesiredActive(false) }
        if (stopSelf) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun readLoop(pfd: ParcelFileDescriptor) {
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val buffer = ByteArray(2048)

        while (running) {
            val length = try {
                input.read(buffer)
            } catch (_: Throwable) {
                break
            }
            if (length <= 0) continue

            val packet = TunnelPacketCodec.parseIpv4UdpPacket(buffer, length) ?: continue
            if (packet.dstPort != 53) continue

            val snapshotServer = currentServer
            val snapshotProtocol = currentProtocol

            forwardPool.execute {
                handleDnsPacket(packet, output, snapshotServer, snapshotProtocol)
            }
        }
    }

    private fun handleDnsPacket(
        packet: TunnelPacketCodec.UdpIpv4Packet,
        output: FileOutputStream,
        server: DnsServer,
        protocol: DnsProtocolMode
    ) {
        val domain = DnsPacketCodec.extractQueryDomain(packet.payload) ?: "?"
        val startNs = System.nanoTime()
        val useDoh = protocol == DnsProtocolMode.DOH && server.supportsDoh
        var usedProtocolLabel = if (useDoh) "DoH" else "UDP/53"

        var responsePayload: ByteArray? = if (useDoh) {
            DnsProbeClient.forwardRawDoh(server.dohUrl!!, packet.payload)
        } else {
            DnsProbeClient.forwardRawUdp(
                serverIp = server.primaryIp,
                rawQuery = packet.payload,
                socketProtector = { protect(it) }
            )
        }

        // Secondary IP fallback
        if (responsePayload == null && server.secondaryIp.isNotBlank() && DnsCatalog.isValidIpv4(server.secondaryIp)) {
            usedProtocolLabel = "UDP/53 (sec.)"
            responsePayload = DnsProbeClient.forwardRawUdp(
                serverIp = server.secondaryIp,
                rawQuery = packet.payload,
                socketProtector = { protect(it) }
            )
        }

        // Emergency agent failover if primary & secondary fail repeatedly
        if (responsePayload == null) {
            val fails = consecutiveFailures.incrementAndGet()
            if (failoverEnabled && fails >= 3) {
                val backupIp = if (server.primaryIp == "1.1.1.1") "8.8.8.8" else "1.1.1.1"
                usedProtocolLabel = "Failover ($backupIp)"
                responsePayload = DnsProbeClient.forwardRawUdp(
                    serverIp = backupIp,
                    rawQuery = packet.payload,
                    socketProtector = { protect(it) }
                )
                if (responsePayload != null) {
                    VpnRuntimeState.update { it.copy(failoverTriggered = true) }
                }
            }
        } else {
            consecutiveFailures.set(0)
        }

        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        val success = responsePayload != null
        val finalPayload = responsePayload ?: DnsPacketCodec.buildServFailResponse(packet.payload)

        if (finalPayload.isNotEmpty() && running) {
            val responsePacket = TunnelPacketCodec.buildIpv4UdpResponse(packet, finalPayload)
            synchronized(writeLock) {
                try {
                    output.write(responsePacket)
                    output.flush()
                } catch (_: Throwable) {
                }
            }
        }

        VpnRuntimeState.recordQuery(
            DnsQueryEvent(
                domain = domain,
                serverName = server.name,
                latencyMs = elapsedMs,
                success = success,
                protocol = usedProtocolLabel
            )
        )
    }

    private fun protocolLabelFor(server: DnsServer, mode: DnsProtocolMode): String =
        if (mode == DnsProtocolMode.DOH && server.supportsDoh) "DoH" else "UDP/53"

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.vpn_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.vpn_notification_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DnsVpnService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val text = "${currentNetworkType.label}: ${currentServer.name} (${currentServer.primaryIp}) • ${
            protocolLabelFor(currentServer, currentProtocol)
        }"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("DNS Black ativo")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Desativar", stopIntent)
            .build()
    }

    private fun updateNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    companion object {
        const val ACTION_START = "com.dnsagent.app.vpn.START"
        const val ACTION_STOP = "com.dnsagent.app.vpn.STOP"
        const val ACTION_RELOAD = "com.dnsagent.app.vpn.RELOAD"

        private const val CHANNEL_ID = "dns_agent_vpn_channel"
        private const val NOTIFICATION_ID = 1001
        private const val TUN_CLIENT_IP = "10.254.254.1"
        private const val TUN_DNS_IP = "10.254.254.254"

        fun start(context: Context) {
            val intent = Intent(context, DnsVpnService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, DnsVpnService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }

        fun notifyReloadConfig(context: Context) {
            val intent = Intent(context, DnsVpnService::class.java).apply { action = ACTION_RELOAD }
            context.startService(intent)
        }
    }
}
