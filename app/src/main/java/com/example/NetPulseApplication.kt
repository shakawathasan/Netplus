package com.example

import android.app.Application
import com.example.alerts.AlertNotifier
import com.example.data.local.NetPulseDatabase
import com.example.data.preferences.SettingsDataStore
import com.example.data.repository.NetPulseRepository

class NetPulseApplication : Application() {
    val database: NetPulseDatabase by lazy { NetPulseDatabase.getInstance(this) }
    val repository: NetPulseRepository by lazy { NetPulseRepository(database) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(this) }

    override fun onCreate() {
        super.onCreate()
        AlertNotifier.createChannel(this)
    }
}
