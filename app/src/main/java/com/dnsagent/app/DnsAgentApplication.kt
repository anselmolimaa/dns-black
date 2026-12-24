package com.dnsagent.app

import android.app.Application
import com.dnsagent.app.data.NetworkMonitor
import com.dnsagent.app.data.PreferencesRepository

class DnsAgentApplication : Application() {
    lateinit var preferencesRepository: PreferencesRepository
        private set
    lateinit var networkMonitor: NetworkMonitor
        private set

    override fun onCreate() {
        super.onCreate()
        preferencesRepository = PreferencesRepository(this)
        networkMonitor = NetworkMonitor(this)
        networkMonitor.start()
    }
}
