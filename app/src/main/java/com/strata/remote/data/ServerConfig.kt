package com.strata.remote.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Where the Strata server lives, and how to authenticate to it.
 *
 * Mirrors what `strata launch` prints: a base URL (http://host:port) and, when the
 * server was started with `--access lan`, an API key. The store is encrypted at rest:
 * values are sealed with an AES256-GCM master key held in the Android Keystore
 * (androidx.security:security-crypto), so a rooted device or a backup pull does not
 * hand over the API key.
 */
data class ServerConfig(
    val baseUrl: String,
    val apiKey: String?,
) {
    val displayUrl: String get() = baseUrl.removePrefix("http://").removePrefix("https://")
}

class ServerConfigStore(context: Context) {

    private val prefs = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse {
        // Corrupt or unreachable keystore state: drop the file and start clean
        // rather than crashing the connect screen.
        context.deleteSharedPreferences(PREFS_NAME)
        EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun load(): ServerConfig? {
        val url = prefs.getString(KEY_URL, null) ?: return null
        if (url.isBlank()) return null
        return ServerConfig(url.trim(), prefs.getString(KEY_API_KEY, null)?.takeIf { it.isNotBlank() })
    }

    fun save(config: ServerConfig) {
        prefs.edit()
            .putString(KEY_URL, config.baseUrl.trim())
            .putString(KEY_API_KEY, config.apiKey?.trim())
            .apply()
    }

    fun clear() = prefs.edit().clear().apply()

    /**
     * Recently used server URLs, newest first (max 5), stored newline-separated.
     * Strata does not advertise mDNS/Bonjour, so this list is the practical
     * replacement for automatic LAN discovery.
     */
    fun recent(): List<String> =
        prefs.getString(KEY_RECENT, "")?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()

    fun addRecent(baseUrl: String) {
        val trimmed = baseUrl.trim()
        if (trimmed.isEmpty()) return
        val list = (listOf(trimmed) + recent().filter { it != trimmed }).take(5)
        prefs.edit().putString(KEY_RECENT, list.joinToString("\n")).apply()
    }

    private companion object {
        const val PREFS_NAME = "strata_server"
        const val KEY_URL = "base_url"
        const val KEY_API_KEY = "api_key"
        const val KEY_RECENT = "recent_servers"
    }
}