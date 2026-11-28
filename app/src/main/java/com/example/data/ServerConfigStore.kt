package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.serverDataStore by preferencesDataStore(name = "pocket_server_prefs")

class ServerConfigStore(private val context: Context) {

    private object Keys {
        val PORT = intPreferencesKey("server_port")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val ACCESS_PIN = stringPreferencesKey("access_pin")
        val WAKE_LOCK_ENABLED = booleanPreferencesKey("wake_lock_enabled")
        val AUTO_START_WIFI = booleanPreferencesKey("auto_start_wifi")
        val ACTIVE_DB = stringPreferencesKey("active_database")
        val AUTO_RAM_GUARD = booleanPreferencesKey("auto_ram_guard_enabled")
        val RAM_THRESHOLD_PCT = intPreferencesKey("ram_threshold_percent")
        val AGGRESSIVE_KILL = booleanPreferencesKey("aggressive_third_party_kill")
    }

    val configFlow: Flow<ServerConfig> = context.serverDataStore.data.map { prefs ->
        ServerConfig(
            port = prefs[Keys.PORT] ?: 8080,
            pinEnabled = prefs[Keys.PIN_ENABLED] ?: false,
            accessPin = prefs[Keys.ACCESS_PIN] ?: "1234",
            wakeLockEnabled = prefs[Keys.WAKE_LOCK_ENABLED] ?: true,
            autoStartOnWifi = prefs[Keys.AUTO_START_WIFI] ?: false,
            activeDatabase = prefs[Keys.ACTIVE_DB] ?: "main.db",
            autoRamGuardEnabled = prefs[Keys.AUTO_RAM_GUARD] ?: true,
            ramThresholdPercent = (prefs[Keys.RAM_THRESHOLD_PCT] ?: 75).coerceIn(55, 95),
            aggressiveThirdPartyKill = prefs[Keys.AGGRESSIVE_KILL] ?: true
        )
    }

    suspend fun getConfig(): ServerConfig = configFlow.first()

    suspend fun updatePort(port: Int) {
        val validPort = port.coerceIn(1024, 65535)
        context.serverDataStore.edit { it[Keys.PORT] = validPort }
    }

    suspend fun updatePinConfig(enabled: Boolean, pin: String) {
        context.serverDataStore.edit {
            it[Keys.PIN_ENABLED] = enabled
            if (pin.isNotBlank()) {
                it[Keys.ACCESS_PIN] = pin.trim().take(12)
            }
        }
    }

    suspend fun updateWakeLock(enabled: Boolean) {
        context.serverDataStore.edit { it[Keys.WAKE_LOCK_ENABLED] = enabled }
    }

    suspend fun updateAutoStartOnWifi(enabled: Boolean) {
        context.serverDataStore.edit { it[Keys.AUTO_START_WIFI] = enabled }
    }

    suspend fun updateActiveDatabase(dbName: String) {
        context.serverDataStore.edit { it[Keys.ACTIVE_DB] = dbName }
    }

    suspend fun updateAutoRamGuard(enabled: Boolean) {
        context.serverDataStore.edit { it[Keys.AUTO_RAM_GUARD] = enabled }
    }

    suspend fun updateRamThresholdPercent(threshold: Int) {
        context.serverDataStore.edit { it[Keys.RAM_THRESHOLD_PCT] = threshold.coerceIn(55, 95) }
    }

    suspend fun updateAggressiveThirdPartyKill(enabled: Boolean) {
        context.serverDataStore.edit { it[Keys.AGGRESSIVE_KILL] = enabled }
    }
}
