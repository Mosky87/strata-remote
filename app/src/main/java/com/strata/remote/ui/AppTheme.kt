package com.strata.remote.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Light/dark theme handling. The choice lives in a small app-wide singleton so
 * both screens can reach it without plumbing, and it survives restarts.
 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

object ThemePreference {
    private const val PREFS = "theme_prefs"
    private const val KEY_MODE = "mode"

    // Snapshot state: reading `mode` in a composable subscribes it to changes.
    private val _mode = mutableStateOf(ThemeMode.SYSTEM)
    val mode: ThemeMode get() = _mode.value

    private var prefs: android.content.SharedPreferences? = null

    /** Call once from Activity creation, before any composable runs. */
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        val saved = p.getString(KEY_MODE, null)
        _mode.value = saved?.let { name -> runCatching { ThemeMode.valueOf(name) }.getOrNull() }
            ?: ThemeMode.SYSTEM
    }

    fun set(mode: ThemeMode) {
        _mode.value = mode
        prefs?.edit()?.putString(KEY_MODE, mode.name)?.apply()
    }
}

/**
 * Wraps the app in a Material 3 theme that follows the stored preference:
 * SYSTEM tracks the device setting, LIGHT/DARK force one. On Android 12+ the
 * palette is the user's wallpaper-derived Material You one when available.
 */
@Composable
fun StrataRemoteTheme(content: @Composable () -> Unit) {
    val mode = ThemePreference.mode
    val context = LocalContext.current
    val dark = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = when {
        dark && android.os.Build.VERSION.SDK_INT >= 31 -> dynamicDarkColorScheme(context)
        !dark && android.os.Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}

/**
 * The moon/sun button that opens the theme picker. Drop it into any top bar;
 * the current mode is shown as a small emoji so the state is visible at a glance.
 */
@Composable
fun ThemeButton() {
    val mode = ThemePreference.mode
    var open by remember { mutableStateOf(false) }
    val emoji = when (mode) {
        ThemeMode.SYSTEM -> "🌗"
        ThemeMode.LIGHT -> "☀️"
        ThemeMode.DARK -> "🌙"
    }
    IconButton(onClick = { open = true }) {
        Text(emoji, style = MaterialTheme.typography.titleMedium)
    }
    if (open) {
        ThemePickerDialog(onDismiss = { open = false })
    }
}

@Composable
private fun ThemePickerDialog(onDismiss: () -> Unit) {
    val mode = ThemePreference.mode
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Chiudi") }
        },
        title = { Text("Tema") },
        text = {
            Column {
                ThemeOption(
                    label = "Segue il dispositivo",
                    hint = "Si adatta a chiaro/scuro di sistema",
                    selected = mode == ThemeMode.SYSTEM,
                    onSelect = { ThemePreference.set(ThemeMode.SYSTEM); onDismiss() },
                )
                ThemeOption(
                    label = "Chiaro",
                    hint = "Sempre sfondo chiaro",
                    selected = mode == ThemeMode.LIGHT,
                    onSelect = { ThemePreference.set(ThemeMode.LIGHT); onDismiss() },
                )
                ThemeOption(
                    label = "Scuro",
                    hint = "Sempre sfondo scuro",
                    selected = mode == ThemeMode.DARK,
                    onSelect = { ThemePreference.set(ThemeMode.DARK); onDismiss() },
                )
            }
        },
    )
}

@Composable
private fun ThemeOption(label: String, hint: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Column {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}