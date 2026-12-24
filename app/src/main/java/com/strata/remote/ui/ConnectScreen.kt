package com.strata.remote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.strata.remote.data.ModelInfo
import com.strata.remote.data.QrPayload
import com.strata.remote.data.ServerConfig
import com.strata.remote.data.ServerConfigStore
import com.strata.remote.data.StrataClient
import kotlinx.coroutines.launch

/**
 * Screen 1: point the app at a Strata server.
 *
 * "Connect" validates by calling GET /v1/models — the same endpoint the desktop app
 * and coding agents use — and lists the models the server is serving, with their
 * load state (loaded/unloaded). Strata does not advertise mDNS, so recently used
 * servers are offered as one-tap chips instead of automatic discovery.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConnectScreen(
    store: ServerConfigStore,
    onConnected: (config: ServerConfig, modelId: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val saved = remember { store.load() }

    var url by remember { mutableStateOf(saved?.baseUrl ?: "") }
    var apiKey by remember { mutableStateOf(saved?.apiKey ?: "") }
    var models by remember { mutableStateOf<List<ModelInfo>>(emptyList()) }
    var selectedModel by remember { mutableStateOf<String?>(null) }
    var connecting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var recent by remember { mutableStateOf(store.recent()) }
    var scanning by remember { mutableStateOf(false) }

    // Defined before the LaunchedEffect below: local functions are not hoisted.
    fun connect(config: ServerConfig) {
        scope.launch {
            connecting = true
            error = null
            try {
                val client = StrataClient(config)
                val list = client.listModels()
                models = list.data
                selectedModel = list.data.firstOrNull()?.id
                if (models.isEmpty()) error = "Il server risponde ma non serve nessun modello."
                store.addRecent(config.baseUrl)
                recent = store.recent()
            } catch (e: Exception) {
                error = e.message ?: "Impossibile contattare il server"
                models = emptyList()
            } finally {
                connecting = false
            }
        }
    }

    // If a server was saved before, try to reconnect automatically.
    LaunchedEffect(Unit) {
        if (saved != null) connect(saved)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Strata Remote",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f),
            )
            // Theme picker available before connecting too.
            ThemeButton()
        }
        Text(
            "Collegati a un server Strata in LAN (strata launch --access lan) " +
                "o via tunnel (tailscale/cloudflare).",
            style = MaterialTheme.typography.bodyMedium,
        )

        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("Indirizzo del server") },
            placeholder = { Text("http://192.168.1.10:8080") },
            singleLine = true,
            trailingIcon = {
                // Host-generated QR with ip+port (+ optional key): scan and go.
                TextButton(onClick = { scanning = true }) { Text("QR") }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text("API key (opzionale)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        if (recent.isNotEmpty()) {
            Text("Server recenti:", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.forEach { recentUrl ->
                    AssistChip(
                        onClick = { url = recentUrl },
                        label = { Text(recentUrl.removePrefix("http://").removePrefix("https://")) },
                    )
                }
            }
        }

        Button(
            onClick = {
                val config = ServerConfig(url, apiKey)
                store.save(config)
                connect(config)
            },
            enabled = url.isNotBlank() && !connecting,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (connecting) "Connessione…" else "Connetti")
        }

        if (connecting) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator()
            }
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        // QR scanner overlay: fills the screen, fills nothing else.
        if (scanning) {
            Dialog(
                onDismissRequest = { scanning = false },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                QrScannerScreen(
                    onQr = { raw ->
                        val parsed = QrPayload.parse(raw)
                        if (parsed != null) {
                            url = parsed.baseUrl
                            // Only overwrite the key field when the QR carries one.
                            parsed.apiKey?.let { apiKey = it }
                            error = null
                        } else {
                            error = "QR non riconosciuto: atteso un URL tipo http://ip:porta (con ?key=... per l'API key)."
                        }
                        scanning = false
                    },
                    onClose = { scanning = false },
                )
            }
        }

        if (models.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Modelli serviti:", style = MaterialTheme.typography.titleSmall)
                TextButton(
                    onClick = { connect(ServerConfig(url, apiKey)) },
                    enabled = !connecting,
                ) { Text("Aggiorna") }
            }

            ExposedDropdownMenuBox(expanded = menuOpen, onExpandedChange = { menuOpen = it }) {
                OutlinedTextField(
                    value = selectedModel ?: "",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Modello") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuOpen) },
                    modifier = Modifier.fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    models.forEach { model ->
                        DropdownMenuItem(
                            text = {
                                val state = model.status?.value
                                Text(model.id + (state?.let { " ($it)" } ?: ""))
                            },
                            onClick = {
                                selectedModel = model.id
                                menuOpen = false
                            },
                        )
                    }
                }
            }

            // The server loads a model on the first request (see /v1/models status
            // in terminal/serve); say so instead of looking broken.
            val selected = models.firstOrNull { it.id == selectedModel }
            if (selected?.status?.value == "unloaded") {
                Text(
                    "Il modello è scaricato in RAM: il primo messaggio attenderà il caricamento.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Button(
                onClick = {
                    val model = selectedModel ?: return@Button
                    onConnected(ServerConfig(url, apiKey), model)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Apri la chat")
            }
        }
    }
}