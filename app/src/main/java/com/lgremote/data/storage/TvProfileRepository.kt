package com.lgremote.data.storage

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.lgremote.domain.TvProfile
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class TvProfileRepository(context: Context) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()
    private val prefs = EncryptedSharedPreferences.create(
        context,
        "lg_remote_profiles",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
    private val json = Json { ignoreUnknownKeys = true }

    fun active(): TvProfile? = prefs.getString("active_profile", null)?.let {
        runCatching { json.decodeFromString<TvProfile>(it) }.getOrNull()
    }

    fun save(profile: TvProfile) {
        prefs.edit().putString("active_profile", json.encodeToString(profile)).apply()
    }

    fun forget() {
        prefs.edit().remove("active_profile").apply()
    }
}
