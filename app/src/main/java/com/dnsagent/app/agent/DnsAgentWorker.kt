package com.dnsagent.app.agent

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType as WorkNetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dnsagent.app.data.NetworkMonitor
import com.dnsagent.app.data.NetworkType
import com.dnsagent.app.data.PreferencesRepository
import com.dnsagent.app.vpn.DnsVpnService
import java.util.concurrent.TimeUnit

/**
 * Background worker that periodically lets the DNS agent re-evaluate the current network
 * and auto-switch to the best resolver when enabled in Settings.
 */
class DnsAgentWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = PreferencesRepository(applicationContext)
        val prefs = repo.current()
        if (!prefs.periodicOptimizationEnabled) return Result.success()

        val monitor = NetworkMonitor(applicationContext)
        val snapshot = monitor.readCurrentPhysicalNetwork()
        if (snapshot.type == NetworkType.OFFLINE) return Result.retry()

        val engine = DnsAgentEngine()
        val report = engine.runOptimization(
            network = snapshot,
            goal = prefs.agentGoal,
            protocolMode = prefs.protocolMode,
            customServers = prefs.customServers,
            currentActiveServerId = prefs.dnsIdFor(snapshot.type)
        ) ?: return Result.retry()

        if (prefs.autoApplyBest && !report.recommended.server.isDiscoveredIsp) {
            val bestId = report.recommended.server.id
            when {
                prefs.useSameDnsForBoth -> repo.setDnsForBoth(bestId)
                snapshot.type == NetworkType.MOBILE -> repo.setMobileDns(bestId)
                else -> repo.setWifiDns(bestId)
            }
            if (prefs.vpnDesiredActive) {
                DnsVpnService.notifyReloadConfig(applicationContext)
            }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "dns_agent_periodic_optimization"

        fun schedule(context: Context, enabled: Boolean, intervalHours: Int) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(WorkNetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<DnsAgentWorker>(
                intervalHours.coerceIn(1, 24).toLong(),
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
