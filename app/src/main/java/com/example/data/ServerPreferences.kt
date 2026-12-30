package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ServerConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.airMediaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "airmedia_preferences"
)

class ServerPreferences(private val context: Context) {

    private object Keys {
        val PORT = intPreferencesKey("server_port")
        val AUTO_START = booleanPreferencesKey("auto_start_on_launch")
        val TOKEN_EXPIRY_HOURS = intPreferencesKey("token_expiry_hours")
        val ALLOWED_CORS_ORIGINS = stringPreferencesKey("allowed_cors_origins")
        val ALLOW_GITHUB_PAGES = booleanPreferencesKey("allow_github_pages")
        val DOCUMENT_FOLDER_URIS = stringSetPreferencesKey("document_folder_uris")
    }

    val configFlow: Flow<ServerConfig> = context.airMediaDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val savedPort = prefs[Keys.PORT] ?: ServerConfig.DEFAULT_PORT
            ServerConfig(
                port = savedPort.coerceIn(ServerConfig.MIN_PORT, ServerConfig.MAX_PORT),
                autoStartOnLaunch = prefs[Keys.AUTO_START] ?: false,
                tokenExpiryHours = prefs[Keys.TOKEN_EXPIRY_HOURS] ?: 24,
                allowedCorsOrigins = prefs[Keys.ALLOWED_CORS_ORIGINS] ?: "",
                allowGitHubPagesWildcard = prefs[Keys.ALLOW_GITHUB_PAGES] ?: true,
                documentFolderUris = prefs[Keys.DOCUMENT_FOLDER_URIS] ?: emptySet()
            )
        }

    suspend fun updatePort(port: Int) {
        val safePort = port.coerceIn(ServerConfig.MIN_PORT, ServerConfig.MAX_PORT)
        context.airMediaDataStore.edit { it[Keys.PORT] = safePort }
    }

    suspend fun updateAutoStart(enabled: Boolean) {
        context.airMediaDataStore.edit { it[Keys.AUTO_START] = enabled }
    }

    suspend fun updateTokenExpiryHours(hours: Int) {
        val allowed = listOf(0, 6, 12, 24, 168)
        val safeHours = if (hours in allowed) hours else 24
        context.airMediaDataStore.edit { it[Keys.TOKEN_EXPIRY_HOURS] = safeHours }
    }

    suspend fun updateAllowedCorsOrigins(origins: String) {
        context.airMediaDataStore.edit { it[Keys.ALLOWED_CORS_ORIGINS] = origins.trim() }
    }

    suspend fun updateAllowGitHubPages(allowed: Boolean) {
        context.airMediaDataStore.edit { it[Keys.ALLOW_GITHUB_PAGES] = allowed }
    }

    suspend fun addDocumentFolderUri(uriString: String) {
        val cleaned = uriString.trim()
        if (cleaned.isEmpty()) return
        context.airMediaDataStore.edit { prefs ->
            val current = prefs[Keys.DOCUMENT_FOLDER_URIS] ?: emptySet()
            prefs[Keys.DOCUMENT_FOLDER_URIS] = current + cleaned
        }
    }

    suspend fun removeDocumentFolderUri(uriString: String) {
        context.airMediaDataStore.edit { prefs ->
            val current = prefs[Keys.DOCUMENT_FOLDER_URIS] ?: emptySet()
            prefs[Keys.DOCUMENT_FOLDER_URIS] = current - uriString
        }
    }
}
