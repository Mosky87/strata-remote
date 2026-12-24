package com.strata.remote.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.strata.remote.data.Attachment
import com.strata.remote.data.ChatMessage
import com.strata.remote.data.ChatRequest
import com.strata.remote.data.ConversationStore
import com.strata.remote.data.FolderGateway
import com.strata.remote.data.LocalTools
import com.strata.remote.data.StrataClient
import com.strata.remote.data.ToolCall
import com.strata.remote.data.ToolCallFunction
import com.strata.remote.data.UiMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChatViewModel(
    private val client: StrataClient,
    val modelId: String,
    private val store: ConversationStore,
    private val conversationId: String,
) : ViewModel() {

    val messages = mutableStateListOf<UiMessage>()
    var streaming by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /**
     * The API-side history, kept separate from the display list: it carries the
     * tool_call_id linkage the server needs. The display list only stores what the
     * user should see, so a saved conversation reopens cleanly even though the tool
     * linkage does not survive an app restart.
     */
    private val history = mutableListOf<ChatMessage>()
    private var streamJob: Job? = null

    /** Restore is async: sending stays blocked until the saved chat is back. */
    private var loaded = false

    init {
        viewModelScope.launch {
            try {
                store.load(conversationId)?.let { saved ->
                    messages.addAll(saved)
                    // Restored history is text-only: attachments (photo bytes,
                    // inlined files) re-display in the bubble but are not resent.
                    saved.filter { it.role == "user" || it.role == "assistant" }
                        .forEach { history.add(ChatMessage.text(it.role, it.text)) }
                }
            } finally {
                loaded = true
            }
        }
    }

    fun send(text: String, attachments: List<Attachment> = emptyList()) {
        val prompt = text.trim()
        if ((prompt.isEmpty() && attachments.isEmpty()) || streaming || !loaded) return
        error = null
        messages.add(UiMessage("user", prompt, attachments = attachments.ifEmpty { null }))
        history.add(buildUserMessage(prompt, attachments))
        runTurn()
    }

    /**
     * The wire shape of one user turn:
     * - text files are inlined as fenced blocks in the prompt text (no server
     *   support needed, the model just reads them as part of the message);
     * - photos become image_url parts (OpenAI multimodal array): needs a
     *   vision-capable model on the server, otherwise the server's error
     *   surfaces in the chat.
     */
    private fun buildUserMessage(prompt: String, attachments: List<Attachment>): ChatMessage {
        val textFiles = attachments.filter { it.kind == "text" }
        val images = attachments.filter { it.kind == "image" }
        val inlined = buildString {
            append(prompt)
            textFiles.forEach { file ->
                if (isNotEmpty()) append("\n\n")
                append("[Attachment: ").append(file.name).append("]\n")
                append(file.data)
            }
        }
        return if (images.isEmpty()) {
            ChatMessage.text("user", inlined)
        } else {
            ChatMessage.vision("user", inlined, images.map { it.data })
        }
    }

    /**
     * One user turn may need several model round-trips: answer with tool calls ->
     * execute them locally -> send the results back -> answer again. MAX_TOOL_ROUNDS
     * caps that loop so a confused model cannot spin forever.
     */
    private fun runTurn() {
        streamJob = viewModelScope.launch {
            streaming = true
            try {
                var round = 0
                while (round < MAX_TOOL_ROUNDS) {
                    round++
                    messages.add(UiMessage("assistant", ""))
                    val text = StringBuilder()
                    val pending = linkedMapOf<Int, PendingToolCall>()

                    client.streamChat(
                        ChatRequest(
                            model = modelId,
                            messages = history.toList(),
                            // Folder tools appear only while a folder is linked.
                            tools = LocalTools.specs(),
                        )
                    ).collect { chunk ->
                        val choice = chunk.choices.firstOrNull() ?: return@collect
                        choice.delta.content?.let { piece ->
                            text.append(piece)
                            updateLastAssistant(text.toString())
                        }
                        choice.delta.toolCalls.forEach { delta ->
                            val call = pending.getOrPut(delta.index) { PendingToolCall() }
                            delta.id?.let { if (call.id.isEmpty()) call.id = it }
                            delta.function?.name?.let { if (call.name.isEmpty()) call.name = it }
                            delta.function?.arguments?.let { call.arguments.append(it) }
                        }
                    }

                    if (pending.isEmpty()) {
                        // Plain answer: done.
                        updateLastAssistant(text.toString())
                        history.add(ChatMessage.text("assistant", text.toString()))
                        break
                    }

                    // The model asked for tools: record the turn, run them, feed back.
                    val calls = pending.values.map {
                        ToolCall(
                            id = it.id,
                            function = ToolCallFunction(name = it.name, arguments = it.arguments.toString()),
                        )
                    }
                    history.add(
                        ChatMessage(
                            role = "assistant",
                            content = text.toString().takeIf { it.isNotEmpty() }
                                ?.let { kotlinx.serialization.json.JsonPrimitive(it) },
                            toolCalls = calls,
                        )
                    )
                    updateLastAssistant(
                        text.toString().ifEmpty { "Uso ${calls.size} tool…" }
                    )

                    calls.forEach { call ->
                        val result = withContext(Dispatchers.Default) {
                            LocalTools.execute(call.function.name, call.function.arguments)
                        }
                        messages.add(UiMessage("tool", "🔧 ${call.function.name} → $result"))
                        history.add(
                            ChatMessage.text("tool", result).copy(toolCallId = call.id)
                        )
                    }
                    // Loop: ask the model again, now with the tool results in history.
                }
            } catch (e: CancellationException) {
                // User pressed Stop: keep whatever arrived so far.
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Richiesta fallita"
                val last = messages.lastOrNull()
                if (last != null && last.role == "assistant" && last.text.isEmpty()) {
                    messages.removeAt(messages.lastIndex)
                }
            } finally {
                streaming = false
                persist()
            }
        }
    }

    fun stop() {
        streamJob?.cancel()
        streaming = false
    }

    fun clearChat() {
        stop()
        messages.clear()
        history.clear()
        viewModelScope.launch { store.delete(conversationId) }
    }

    private fun updateLastAssistant(text: String) {
        val last = messages.lastOrNull()
        if (last != null && last.role == "assistant") {
            messages[messages.lastIndex] = last.copy(text = text)
        }
    }

    private suspend fun persist() {
        store.save(conversationId, modelId, messages.toList())
    }

    /** Accumulates one streamed tool call until its chunks are complete. */
    private class PendingToolCall {
        var id: String = ""
        var name: String = ""
        val arguments = StringBuilder()
    }

    private companion object {
        const val MAX_TOOL_ROUNDS = 5
    }
}