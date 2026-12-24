package com.strata.remote.data

import java.net.URI
import java.net.URLDecoder

/**
 * Parsing for host-generated connection QR codes.
 *
 * Accepted payloads (the Strata host should emit these):
 *  - "http://192.168.1.10:8080"            -> URL + port, no key
 *  - "http://192.168.1.10:8080/?key=AB…"  -> URL + port + API key
 *    (the key parameter is read as "key", "apiKey" or "api_key", case-insensitive)
 *  - "192.168.1.10:8080"                  -> plain host:port, plain HTTP
 *  - a "https://" URL is kept as https (tunnel/tls servers).
 *
 * Everything else is rejected: the scanner tells the user instead of
 * connecting to a wrong address.
 */
object QrPayload {
    private val PLAIN_HOST_PORT = Regex("""^[^:/\s?#]+:\d{1,5}$""")

    data class Parsed(val baseUrl: String, val apiKey: String?)

    fun parse(raw: String): Parsed? {
        val text = raw.trim()
        return when {
            text.startsWith("http://") || text.startsWith("https://") -> parseUrl(text)
            PLAIN_HOST_PORT.matches(text) -> Parsed("http://$text", null)
            else -> null
        }
    }

    private fun parseUrl(text: String): Parsed? {
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        val host = uri.host ?: return null
        val scheme = uri.scheme
        val port = uri.port
        val baseUrl = if (port != -1) "$scheme://$host:$port" else "$scheme://$host"
        return Parsed(baseUrl, extractKey(uri.query))
    }

    private fun extractKey(query: String?): String? {
        if (query.isNullOrEmpty()) return null
        for (pair in query.split("&")) {
            val name = pair.substringBefore("=")
            val value = pair.substringAfter("=", "")
            if (value.isNotEmpty() && name.lowercase() in setOf("key", "apikey", "api_key")) {
                return runCatching { URLDecoder.decode(value, "UTF-8") }.getOrNull()
            }
        }
        return null
    }
}