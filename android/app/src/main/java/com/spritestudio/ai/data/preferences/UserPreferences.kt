package com.spritestudio.ai.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "sprite_studio_settings")

class UserPreferences(private val context: Context) {
    private val backendUrlKey = stringPreferencesKey("backend_base_url")

    val backendBaseUrl: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[backendUrlKey] ?: "http://10.0.2.2:8000/"
    }

    suspend fun setBackendBaseUrl(value: String) {
        val normalized = value.trim().let { if (it.endsWith("/")) it else "$it/" }
        context.dataStore.edit { it[backendUrlKey] = normalized }
    }
}
