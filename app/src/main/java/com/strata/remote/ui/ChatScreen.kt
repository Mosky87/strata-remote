package com.strata.remote.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.strata.remote.data.UiMessage
import com.strata.remote.service.KeepAliveService

/**
 * Screen 2: the chat. Mirrors the desktop app's core loop: send a prompt, watch the
 * answer stream in token by token, stop mid-generation if needed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    modelId: String,
    serverLabel: String,
    viewModel: ChatViewModel,
    onDisconnect: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val context = LocalContext.current

    // Keep-alive: while an answer streams, run the foreground service so Android
    // does not freeze the app (and cut the SSE connection) when it goes background.
    LaunchedEffect(viewModel.streaming) {
        val intent = Intent(context, KeepAliveService::class.java)
        if (viewModel.streaming) ContextCompat.startForegroundService(context, intent)
        else context.stopService(intent)
    }

    // Follow the stream: scroll to the bottom whenever new text arrives.
    LaunchedEffect(viewModel.messages.size, viewModel.messages.lastOrNull()?.text?.length) {
        if (viewModel.messages.isNotEmpty()) listState.animateScrollToItem(viewModel.messages.lastIndex)
    }

    Scaffold(
        topBar = {
            // Material3's TopAppBar has no subtitle slot: stack model + server.
            TopAppBar(
                title = {
                    Column {
                        Text(modelId)
                        Text(serverLabel, style = MaterialTheme.typography.labelSmall)
                    }
                },
                actions = {
                    TextButton(onClick = { viewModel.clearChat() }) { Text("Pulisci") }
                    TextButton(onClick = onDisconnect) { Text("Disconnetti") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(viewModel.messages) { message ->
                    MessageBubble(message)
                }
            }

            viewModel.error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Scrivi un messaggio…") },
                    maxLines = 4,
                    modifier = Modifier.weight(1f),
                )
                if (viewModel.streaming) {
                    Button(onClick = { viewModel.stop() }) { Text("Stop") }
                } else {
                    Button(
                        onClick = {
                            viewModel.send(draft)
                            draft = ""
                        },
                        enabled = draft.isNotBlank(),
                    ) { Text("Invia") }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(message: UiMessage) {
    // Tool activity is metadata, not conversation: render it as a small line.
    if (message.role == "tool") {
        Text(
            message.text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        )
        return
    }
    val isUser = message.role == "user"
    Card(
        modifier = Modifier.fillMaxWidth().then(
            if (isUser) Modifier.padding(start = 48.dp) else Modifier.padding(end = 48.dp)
        ),
        colors = if (isUser) {
            androidx.compose.material3.CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        } else {
            androidx.compose.material3.CardDefaults.cardColors()
        },
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                if (isUser) "Tu" else "Strata",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // A trailing cursor while the answer is still streaming in.
            Text(
                message.text + if (!isUser && message.text.isNotEmpty()) " ▌" else "",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}