package com.strata.remote.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mikepenz.markdown.m3.Markdown
import com.strata.remote.data.Attachment
import com.strata.remote.data.Attachments
import com.strata.remote.data.FolderGateway
import com.strata.remote.data.ModelAliases
import com.strata.remote.data.UiMessage
import com.strata.remote.service.KeepAliveService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    // Attachments waiting to be sent: photos and text files picked this session.
    val pending = remember { mutableStateListOf<Attachment>() }
    var attachError by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var folderLinked by remember { mutableStateOf(FolderGateway.connected) }
    val scope = rememberCoroutineScope()

    fun absorb(results: List<Attachments.Result>) {
        results.forEach { r ->
            when (r) {
                is Attachments.Result.Ok -> pending.add(r.attachment)
                is Attachments.Result.Fail -> attachError = "${r.name}: ${r.reason}"
            }
        }
    }

    // Photos: system picker (no storage permission needed), downscaled on a worker.
    val pickImages = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(Attachments.MAX_IMAGES)
    ) { uris ->
        scope.launch {
            val results = withContext(Dispatchers.IO) { uris.map { Attachments.readImage(context, it) } }
            absorb(results)
        }
    }
    // Any file: only text-like ones survive (the reader rejects the rest with a reason).
    val pickFiles = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        scope.launch {
            val results = withContext(Dispatchers.IO) { uris.map { Attachments.readTextFile(context, it) } }
            absorb(results)
        }
    }
    // Folder link: SAF tree, persisted so it survives restarts; the model reads it
    // through list_folder/read_file tools.
    val pickFolder = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            FolderGateway.connect(uri)
            folderLinked = true
        }
    }

    // Model nickname: shown at the top of the chat instead of the raw id.
    var alias by remember(modelId) { mutableStateOf(ModelAliases.get(context, modelId)) }
    var aliasDialog by remember { mutableStateOf(false) }
    var aliasDraft by remember { mutableStateOf("") }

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
                        Text(alias ?: modelId)
                        Text(serverLabel, style = MaterialTheme.typography.labelSmall)
                    }
                },
                actions = {
                    TextButton(onClick = {
                        aliasDraft = alias ?: ""
                        aliasDialog = true
                    }) { Text("✎") }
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

            (viewModel.error ?: attachError)?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            // Pending attachments + the linked folder: one scrollable chip row.
            if (pending.isNotEmpty() || folderLinked) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    pending.forEach { attachment ->
                        AssistChip(
                            onClick = { pending.remove(attachment) },
                            label = {
                                Text(if (attachment.kind == "image") "🖼 ${attachment.name}" else "📄 ${attachment.name}")
                            },
                        )
                    }
                    if (folderLinked) {
                        AssistChip(
                            onClick = {
                                FolderGateway.disconnect()
                                folderLinked = false
                            },
                            label = { Text("📁 cartella collegata — tocca per scollegare") },
                        )
                    }
                }
            }

            // imePadding: the input row rides above the keyboard (edge-to-edge
            // windows ignore adjustResize), so the text stays visible while typing.
            Row(
                modifier = Modifier.fillMaxWidth().imePadding().padding(12.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box {
                    TextButton(onClick = { menuOpen = true }, enabled = !viewModel.streaming) {
                        Text("+")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Foto…") },
                            onClick = {
                                menuOpen = false
                                pickImages.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("File…") },
                            onClick = {
                                menuOpen = false
                                pickFiles.launch(arrayOf("*/*"))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (folderLinked) "Cartella (già collegata)" else "Cartella…") },
                            enabled = !folderLinked,
                            onClick = {
                                menuOpen = false
                                pickFolder.launch(null)
                            },
                        )
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        if (attachError != null) attachError = null
                    },
                    placeholder = { Text("Scrivi un messaggio…") },
                    maxLines = 4,
                    modifier = Modifier.weight(1f),
                )
                if (viewModel.streaming) {
                    Button(onClick = { viewModel.stop() }) { Text("Stop") }
                } else {
                    Button(
                        onClick = {
                            viewModel.send(draft, pending.toList())
                            draft = ""
                            pending.clear()
                        },
                        enabled = draft.isNotBlank() || pending.isNotEmpty(),
                    ) { Text("Invia") }
                }
            }
        }
    }

    if (aliasDialog) {
        AlertDialog(
            onDismissRequest = { aliasDialog = false },
            title = { Text("Soprannome del modello") },
            text = {
                Column {
                    Text(
                        "Un nome breve al posto di \"$modelId\" in cima alla chat.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = aliasDraft,
                        onValueChange = { aliasDraft = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    ModelAliases.set(context, modelId, aliasDraft)
                    alias = ModelAliases.get(context, modelId)
                    aliasDialog = false
                }) { Text("Salva") }
            },
            dismissButton = {
                Row {
                    if (alias != null) {
                        TextButton(onClick = {
                            ModelAliases.set(context, modelId, "")
                            alias = null
                            aliasDialog = false
                        }) { Text("Rimuovi") }
                    }
                    TextButton(onClick = { aliasDialog = false }) { Text("Annulla") }
                }
            },
        )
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
                if (message.text.isNotBlank()) {
                    Text(message.text, style = MaterialTheme.typography.bodyMedium)
                }
                message.attachments?.forEach { attachment ->
                    if (attachment.kind == "image") {
                        AttachedImage(attachment.data)
                    } else {
                        Surface(
                            modifier = Modifier.padding(top = 6.dp),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                "📄 ${attachment.name}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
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
 * Thumbnail of an attached photo: decodes the data: URL on a worker thread.
 * No image-loading library: attachments are small (downscaled at pick time)
 * and the list is short, so a hand-rolled decode is enough.
 */
@Composable
private fun AttachedImage(dataUrl: String) {
    var bitmap by remember(dataUrl) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(dataUrl) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = Base64.decode(
                    dataUrl.substringAfter("base64,", dataUrl),
                    Base64.DEFAULT,
                )
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
    }
    bitmap?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = "immagine allegata",
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .padding(top = 6.dp)
                .fillMaxWidth()
                .heightIn(max = 220.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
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