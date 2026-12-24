package com.strata.remote.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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

@Serializable
data class ChatMessage(
    val role: String,
    val content: String? = null,
    /** Set on role = "tool" messages: which call this result answers. */
    @SerialName("tool_call_id") val toolCallId: String? = null,
    /** Set on the assistant message that asked for tool calls. */
    @SerialName("tool_calls") val toolCalls: List<ToolCall>? = null,
)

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

/** One bubble in the conversation. Doubles as the persistence format (ConversationStore). */
@Serializable
data class UiMessage(
    val role: String, // "user" | "assistant" | "tool"
    val text: String,
)