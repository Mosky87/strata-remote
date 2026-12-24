package com.strata.remote.ui

import android.content.Intent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mikepenz.markdown.m3.Markdown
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
                    ThemeButton()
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
                itemsIndexed(viewModel.messages) { index, message ->
                    // Only the newest assistant bubble is "live": it gets the
                    // markdown cursor/typing indicator while the stream runs.
                    val live = viewModel.streaming &&
                        index == viewModel.messages.lastIndex &&
                        message.role == "assistant"
                    MessageBubble(message, streaming = live)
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
private fun MessageBubble(message: UiMessage, streaming: Boolean) {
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
            // Assistant answers get more room: markdown (lists, code blocks,
            // tables) needs the width; user messages keep the chat bubble look.
            if (isUser) Modifier.padding(start = 40.dp) else Modifier.padding(end = 12.dp)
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
            if (isUser) {
                Text(message.text, style = MaterialTheme.typography.bodyMedium)
            } else {
                // Assistant answers render as markdown: headings, bold, italic,
                // lists, code blocks, links and emoji, styled with the app theme.
                Markdown(
                    message.text,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
                if (streaming) {
                    Spacer(Modifier.height(6.dp))
                    TypingIndicator(
                        label = if (message.text.isBlank()) "Strata sta pensando…" else null,
                    )
                }
            }
        }
    }
}

/**
 * Three dots pulsing one after another, the classic "someone is typing" feel.
 * Shows a text label when there is nothing on screen yet (first-token wait),
 * and just the dots once the answer is streaming.
 */
@Composable
private fun TypingIndicator(label: String?) {
    val transition = rememberInfiniteTransition(label = "typing")
    val pulse = List(3) { i ->
        transition.animateFloat(
            initialValue = 0.2f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 500, delayMillis = i * 160),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dot-$i",
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        pulse.forEach { alpha ->
            Box(
                Modifier
                    .size(7.dp)
                    .alpha(alpha.value)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}