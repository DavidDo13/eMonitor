package com.example.webviewnoti.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// one DataStore instance per context
private val Context.dataStore by preferencesDataStore(name = "alarm_settings")

object Keys {
    val VOLTAGE_TH = doublePreferencesKey("voltage_th")
    val CURRENT_TH = doublePreferencesKey("current_th")
    val ENABLE_VOLT = booleanPreferencesKey("enable_voltage")
    val ENABLE_CURR = booleanPreferencesKey("enable_current")
    val NOTIFY_PARTIAL = booleanPreferencesKey("notify_partial_restore")
    val NOTIFY_FULL = booleanPreferencesKey("notify_full_restore")
}

data class AlarmConfig(
    val voltageTh: Double = 250.0,
    val currentTh: Double = 10.0,
    val enableVoltage: Boolean = true,
    val enableCurrent: Boolean = true,
    val notifyPartialRestore: Boolean = true,
    val notifyFullRestore: Boolean = true
)

class SettingsRepo(private val ctx: Context) {

    val flow: Flow<AlarmConfig> = ctx.dataStore.data.map { prefs ->
        AlarmConfig(
            voltageTh = prefs[Keys.VOLTAGE_TH] ?: 250.0,
            currentTh = prefs[Keys.CURRENT_TH] ?: 10.0,
            enableVoltage = prefs[Keys.ENABLE_VOLT] ?: true,
            enableCurrent = prefs[Keys.ENABLE_CURR] ?: true,
            notifyPartialRestore = prefs[Keys.NOTIFY_PARTIAL] ?: true,
            notifyFullRestore = prefs[Keys.NOTIFY_FULL] ?: true
        )
    }

    suspend fun save(cfg: AlarmConfig) {
        ctx.dataStore.edit { e ->
            e[Keys.VOLTAGE_TH] = cfg.voltageTh
            e[Keys.CURRENT_TH] = cfg.currentTh
            e[Keys.ENABLE_VOLT] = cfg.enableVoltage
            e[Keys.ENABLE_CURR] = cfg.enableCurrent
            e[Keys.NOTIFY_PARTIAL] = cfg.notifyPartialRestore
            e[Keys.NOTIFY_FULL] = cfg.notifyFullRestore
        }
    }
}
