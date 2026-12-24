package com.dnsagent.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "dns_agent_prefs")

/**
 * Persistent preferences repository backed by Jetpack DataStore.
 */
class PreferencesRepository(private val context: Context) {

    private object Keys {
        val WIFI_DNS_ID = stringPreferencesKey("wifi_dns_id")
        val MOBILE_DNS_ID = stringPreferencesKey("mobile_dns_id")
        val PREV_WIFI_DNS_ID = stringPreferencesKey("prev_wifi_dns_id")
        val PREV_MOBILE_DNS_ID = stringPreferencesKey("prev_mobile_dns_id")
        val USE_SAME_FOR_BOTH = booleanPreferencesKey("use_same_for_both")
        val PROTOCOL_MODE = stringPreferencesKey("protocol_mode")
        val AGENT_GOAL = stringPreferencesKey("agent_goal")
        val AUTO_APPLY_BEST = booleanPreferencesKey("auto_apply_best")
        val AUTO_OPTIMIZE_ON_CHANGE = booleanPreferencesKey("auto_optimize_on_change")
        val PERIODIC_ENABLED = booleanPreferencesKey("periodic_enabled")
        val PERIODIC_HOURS = intPreferencesKey("periodic_hours")
        val FAILOVER_ENABLED = booleanPreferencesKey("failover_enabled")
        val CUSTOM_SERVERS_JSON = stringPreferencesKey("custom_servers_json")
        val VPN_DESIRED_ACTIVE = booleanPreferencesKey("vpn_desired_active")
    }

    val preferencesFlow: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        AppPreferences(
            wifiDnsId = prefs[Keys.WIFI_DNS_ID] ?: "cloudflare",
            mobileDnsId = prefs[Keys.MOBILE_DNS_ID] ?: "cloudflare",
            useSameDnsForBoth = prefs[Keys.USE_SAME_FOR_BOTH] ?: false,
            protocolMode = prefs[Keys.PROTOCOL_MODE]?.let {
                runCatching { DnsProtocolMode.valueOf(it) }.getOrNull()
            } ?: DnsProtocolMode.UDP,
            agentGoal = prefs[Keys.AGENT_GOAL]?.let {
                runCatching { AgentGoal.valueOf(it) }.getOrNull()
            } ?: AgentGoal.BALANCED,
            autoApplyBest = prefs[Keys.AUTO_APPLY_BEST] ?: true,
            autoOptimizeOnNetworkChange = prefs[Keys.AUTO_OPTIMIZE_ON_CHANGE] ?: true,
            periodicOptimizationEnabled = prefs[Keys.PERIODIC_ENABLED] ?: false,
            periodicIntervalHours = prefs[Keys.PERIODIC_HOURS] ?: 6,
            failoverEnabled = prefs[Keys.FAILOVER_ENABLED] ?: true,
            customServers = decodeCustomServers(prefs[Keys.CUSTOM_SERVERS_JSON]),
            vpnDesiredActive = prefs[Keys.VPN_DESIRED_ACTIVE] ?: false,
            previousWifiDnsId = prefs[Keys.PREV_WIFI_DNS_ID],
            previousMobileDnsId = prefs[Keys.PREV_MOBILE_DNS_ID]
        )
    }

    suspend fun current(): AppPreferences = preferencesFlow.first()

    suspend fun setWifiDns(serverId: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.WIFI_DNS_ID]
            if (current != null && current != serverId) {
                prefs[Keys.PREV_WIFI_DNS_ID] = current
            }
            prefs[Keys.WIFI_DNS_ID] = serverId
        }
    }

    suspend fun setMobileDns(serverId: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.MOBILE_DNS_ID]
            if (current != null && current != serverId) {
                prefs[Keys.PREV_MOBILE_DNS_ID] = current
            }
            prefs[Keys.MOBILE_DNS_ID] = serverId
        }
    }

    suspend fun setDnsForBoth(serverId: String) {
        context.dataStore.edit { prefs ->
            val prevWifi = prefs[Keys.WIFI_DNS_ID]
            val prevMobile = prefs[Keys.MOBILE_DNS_ID]
            if (prevWifi != null && prevWifi != serverId) prefs[Keys.PREV_WIFI_DNS_ID] = prevWifi
            if (prevMobile != null && prevMobile != serverId) prefs[Keys.PREV_MOBILE_DNS_ID] = prevMobile
            prefs[Keys.WIFI_DNS_ID] = serverId
            prefs[Keys.MOBILE_DNS_ID] = serverId
        }
    }

    suspend fun setUseSameForBoth(enabled: Boolean) {
        context.dataStore.edit { it[Keys.USE_SAME_FOR_BOTH] = enabled }
    }

    suspend fun setProtocolMode(mode: DnsProtocolMode) {
        context.dataStore.edit { it[Keys.PROTOCOL_MODE] = mode.name }
    }

    suspend fun setAgentGoal(goal: AgentGoal) {
        context.dataStore.edit { it[Keys.AGENT_GOAL] = goal.name }
    }

    suspend fun setAutoApplyBest(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_APPLY_BEST] = enabled }
    }

    suspend fun setAutoOptimizeOnNetworkChange(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_OPTIMIZE_ON_CHANGE] = enabled }
    }

    suspend fun setPeriodicOptimization(enabled: Boolean, hours: Int) {
        context.dataStore.edit {
            it[Keys.PERIODIC_ENABLED] = enabled
            it[Keys.PERIODIC_HOURS] = hours.coerceIn(1, 24)
        }
    }

    suspend fun setFailoverEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FAILOVER_ENABLED] = enabled }
    }

    suspend fun setVpnDesiredActive(active: Boolean) {
        context.dataStore.edit { it[Keys.VPN_DESIRED_ACTIVE] = active }
    }

    suspend fun addCustomServer(server: DnsServer) {
        context.dataStore.edit { prefs ->
            val list = decodeCustomServers(prefs[Keys.CUSTOM_SERVERS_JSON]).toMutableList()
            list.removeAll { it.id == server.id }
            list.add(server)
            prefs[Keys.CUSTOM_SERVERS_JSON] = encodeCustomServers(list)
        }
    }

    suspend fun removeCustomServer(serverId: String) {
        context.dataStore.edit { prefs ->
            val list = decodeCustomServers(prefs[Keys.CUSTOM_SERVERS_JSON]).filterNot { it.id == serverId }
            prefs[Keys.CUSTOM_SERVERS_JSON] = encodeCustomServers(list)
            if (prefs[Keys.WIFI_DNS_ID] == serverId) prefs[Keys.WIFI_DNS_ID] = "cloudflare"
            if (prefs[Keys.MOBILE_DNS_ID] == serverId) prefs[Keys.MOBILE_DNS_ID] = "cloudflare"
        }
    }

    suspend fun rollbackDns(networkType: NetworkType): String? {
        var restored: String? = null
        context.dataStore.edit { prefs ->
            if (networkType == NetworkType.MOBILE) {
                val prev = prefs[Keys.PREV_MOBILE_DNS_ID]
                if (!prev.isNullOrBlank()) {
                    val cur = prefs[Keys.MOBILE_DNS_ID]
                    prefs[Keys.MOBILE_DNS_ID] = prev
                    if (cur != null) prefs[Keys.PREV_MOBILE_DNS_ID] = cur
                    restored = prev
                }
            } else {
                val prev = prefs[Keys.PREV_WIFI_DNS_ID]
                if (!prev.isNullOrBlank()) {
                    val cur = prefs[Keys.WIFI_DNS_ID]
                    prefs[Keys.WIFI_DNS_ID] = prev
                    if (cur != null) prefs[Keys.PREV_WIFI_DNS_ID] = cur
                    restored = prev
                }
            }
        }
        return restored
    }

    private fun encodeCustomServers(servers: List<DnsServer>): String {
        val arr = JSONArray()
        for (s in servers) {
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("primaryIp", s.primaryIp)
                    put("secondaryIp", s.secondaryIp)
                    put("dotHostname", s.dotHostname ?: "")
                    put("dohUrl", s.dohUrl ?: "")
                    put("blocksAds", s.blocksAds)
                    put("blocksMalware", s.blocksMalware)
                    put("blocksAdult", s.blocksAdult)
                    put("noLogs", s.noLogs)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeCustomServers(raw: String?): List<DnsServer> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        DnsServer(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            primaryIp = obj.getString("primaryIp"),
                            secondaryIp = obj.optString("secondaryIp", ""),
                            dotHostname = obj.optString("dotHostname", "").ifBlank { null },
                            dohUrl = obj.optString("dohUrl", "").ifBlank { null },
                            category = DnsCategory.CUSTOM,
                            provider = "Personalizado",
                            description = "Servidor adicionado pelo usuário",
                            supportsDnssec = true,
                            noLogs = obj.optBoolean("noLogs", false),
                            blocksAds = obj.optBoolean("blocksAds", false),
                            blocksMalware = obj.optBoolean("blocksMalware", false),
                            blocksAdult = obj.optBoolean("blocksAdult", false),
                            isCustom = true
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
