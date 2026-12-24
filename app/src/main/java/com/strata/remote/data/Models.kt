package com.strata.remote.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Wire types for the Strata server's OpenAI-compatible API (terminal/serve/server.py). */

@Serializable
data class ModelList(
    val data: List<ModelInfo> = emptyList(),
)

@Serializable
data class ModelInfo(
    val id: String,
    // `object` is a Kotlin keyword: backticks needed for the wire field name.
    val `object`: String = "model",
    /** The server reports loading state here (e.g. "unloaded", "loaded"); the skeleton ignores it. */
    val status: ServerStatus? = null,
)

@Serializable
data class ServerStatus(
    val value: String? = null,
)

/**
 * One API message. [content] is a JsonElement because the OpenAI shape allows
 * either a plain string or an array of parts ({"type":"text"} / {"type":"image_url"}):
 * user messages with photos need the array, everything else stays a string.
 * Build them with the [text] and [vision] factories below instead of by hand.
 */
@Serializable
data class ChatMessage(
    val role: String,
    val content: JsonElement? = null,
    /** Set on role = "tool" messages: which call this result answers. */
    @SerialName("tool_call_id") val toolCallId: String? = null,
    /** Set on the assistant message that asked for tool calls. */
    @SerialName("tool_calls") val toolCalls: List<ToolCall>? = null,
) {
    companion object {
        /** Plain text content: the usual case (assistant answers, tool results, text-only user turns). */
        fun text(role: String, text: String?): ChatMessage =
            ChatMessage(role = role, content = text?.let { JsonPrimitive(it) })

        /**
         * Multimodal user turn: one text part plus one image_url part per photo
         * (data: URLs). Requires a vision-capable model on the server; if the
         * server rejects it, the HTTP error surfaces as the chat error line.
         */
        fun vision(role: String, text: String, imageDataUrls: List<String>): ChatMessage {
            val parts = mutableListOf<JsonElement>()
            parts.add(buildJsonObject {
                put("type", "text")
                put("text", text)
            })
            imageDataUrls.forEach { url ->
                parts.add(buildJsonObject {
                    put("type", "image_url")
                    putJsonObject("image_url") { put("url", url) }
                })
            }
            return ChatMessage(role = role, content = JsonArray(parts))
        }
    }
}

@Serializable
data class ChatRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val stream: Boolean = true,
    @SerialName("max_tokens") val maxTokens: Int? = null,
    val temperature: Double? = null,
    val tools: List<ToolSpec>? = null,
)

/** One SSE chunk of /v1/chat/completions. Only the fields this app needs are declared. */
@Serializable
data class ChatChunk(
    val choices: List<ChunkChoice> = emptyList(),
)

@Serializable
data class ChunkChoice(
    val delta: ChunkDelta = ChunkDelta(),
    @SerialName("finish_reason") val finishReason: String? = null,
)

@Serializable
data class ChunkDelta(
    val content: String? = null,
    /** Tool calls arrive spread over several chunks, keyed by [ToolCallDelta.index]. */
    @SerialName("tool_calls") val toolCalls: List<ToolCallDelta> = emptyList(),
)

@Serializable
data class ToolCallDelta(
    val index: Int = 0,
    val id: String? = null,
    val type: String? = null,
    val function: FunctionCallDelta? = null,
)

@Serializable
data class FunctionCallDelta(
    val name: String? = null,
    /** JSON arguments, delivered in pieces across chunks. */
    val arguments: String? = null,
)

@Serializable
data class ToolCall(
    val id: String,
    val type: String = "function",
    val function: ToolCallFunction,
)

@Serializable
data class ToolCallFunction(
    val name: String,
    val arguments: String,
)

/** Tool advertisement sent with the request (OpenAI function-calling shape). */
@Serializable
data class ToolSpec(
    val type: String = "function",
    val function: FunctionSpec,
)

@Serializable
data class FunctionSpec(
    val name: String,
    val description: String,
    val parameters: kotlinx.serialization.json.JsonObject,
)

/**
 * One attachment the user added to a message: a photo ("image", data = data: URL)
 * or a text file ("text", data = the file content, inlined into the prompt).
 * Kept inside UiMessage so bubbles render it and Room can persist it.
 */
@Serializable
data class Attachment(
    val kind: String, // "image" | "text"
    val name: String,
    val data: String,
)

/** One bubble in the conversation. Doubles as the persistence format (ConversationStore). */
@Serializable
data class UiMessage(
    val role: String, // "user" | "assistant" | "tool"
    val text: String,
    /** Photos/text files attached to this bubble; null for plain messages. */
    val attachments: List<Attachment>? = null,
)