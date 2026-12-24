package com.strata.remote.data

import android.content.Context

/**
 * Nicknames for models, shown at the top of the chat instead of the raw
 * model id. Keyed by model id in SharedPreferences: one nickname per model,
 * survives restarts. An empty/blank nickname removes it.
 */
object ModelAliases {
    private const val PREFS = "model_aliases"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun get(context: Context, modelId: String): String? =
        prefs(context).getString(modelId, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun set(context: Context, modelId: String, alias: String) {
        val editor = prefs(context).edit()
        val trimmed = alias.trim()
        if (trimmed.isEmpty()) editor.remove(modelId) else editor.putString(modelId, trimmed)
        editor.apply()
    }
}