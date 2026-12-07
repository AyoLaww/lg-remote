package com.lgremote.data.storage

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lgremote.domain.ControlMode
import com.lgremote.domain.QuickApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore("lg_remote_settings")

class SettingsRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    val haptics = settingBoolean("haptics", true)
    val volumeKeys = settingBoolean("volume_keys", true)
    val keepScreenOn = settingBoolean("keep_screen_on", false)
    val autoConnect = settingBoolean("auto_connect", true)
    val naturalScroll = settingBoolean("natural_scroll", true)
    val sensitivity = context.dataStore.data.map { it[floatPreferencesKey("sensitivity")] ?: 1f }
    val lastMode: Flow<ControlMode> = context.dataStore.data.map {
        runCatching { ControlMode.valueOf(it[stringPreferencesKey("last_mode")] ?: "REMOTE") }
            .getOrElse { ControlMode.REMOTE }
    }

    val quickApps: Flow<List<QuickApp>> = context.dataStore.data.map { prefs ->
        val raw = prefs[stringPreferencesKey("quick_apps")]
        if (raw.isNullOrBlank()) listOf(
            QuickApp("youtube.leanback.v4", "YouTube"),
            QuickApp("netflix", "Netflix"),
            QuickApp("amazon", "Prime Video")
        ) else runCatching { json.decodeFromString<List<QuickApp>>(raw) }.getOrDefault(emptyList())
    }

    private fun settingBoolean(key: String, default: Boolean): Flow<Boolean> =
        context.dataStore.data.map { it[booleanPreferencesKey(key)] ?: default }

    suspend fun setBoolean(key: String, value: Boolean) =
        context.dataStore.edit { it[booleanPreferencesKey(key)] = value }
    suspend fun setFloat(key: String, value: Float) =
        context.dataStore.edit { it[floatPreferencesKey(key)] = value }
    suspend fun setLastMode(mode: ControlMode) =
        context.dataStore.edit { it[stringPreferencesKey("last_mode")] = mode.name }
    suspend fun setQuickApps(apps: List<QuickApp>) =
        context.dataStore.edit { it[stringPreferencesKey("quick_apps")] = json.encodeToString(apps) }
}
