package com.strata.remote.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Minimal client for the Strata server (terminal/serve/server.py):
 *   GET  /v1/models            -> ModelList
 *   GET  /v1/health            -> liveness probe used by the "Connect" button
 *   POST /v1/chat/completions  -> SSE stream of ChatChunk while stream = true
 *
 * Auth: `Authorization: Bearer <key>` when the server was launched with an API key
 * (`--access lan` generates one; `strata launch --show-key` prints it).
 */
class StrataClient(private val config: ServerConfig) {

    // encodeDefaults = true is required: kotlinx.serialization skips fields equal to their
    // default otherwise. Without it, ToolSpec.type ("function") and ChatRequest.stream
    // (true) are never written, and the server rejects the tools with
    // "tools[0] has no name" (it only unwraps "function" when type == "function").
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // Generous timeouts: local models can take a while to load a model on first request.
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .build()

    suspend fun listModels(): ModelList = withContext(Dispatchers.IO) {
        val response = get("/v1/models")
        if (!response.isSuccessful) error("HTTP ${response.code}: ${response.body?.string()}")
        json.decodeFromString(ModelList.serializer(), response.body?.string().orEmpty())
    }

    suspend fun health(): Boolean = withContext(Dispatchers.IO) {
        runCatching { get("/v1/health").isSuccessful }.getOrDefault(false)
    }

    /**
     * Streams raw SSE chunks (content deltas and tool-call deltas alike); the
     * ViewModel assembles them. The returned Flow is cold and cancellable:
     * cancelling the collecting coroutine closes the HTTP connection, which is how the
     * "Stop" button in the chat works.
     *
     * channelFlow, not flow: the blocking OkHttp reads must run on Dispatchers.IO while
     * emissions come from that IO coroutine. A `flow {}` builder forbids that ("Flow
     * invariant is violated": collected on Main, emitted on IO); channelFlow is the
     * builder designed for emitting from another dispatcher/context.
     */
    fun streamChat(request: ChatRequest): Flow<ChatChunk> = channelFlow {
        val body = json
            .encodeToString(ChatRequest.serializer(), request.copy(stream = true))
            .toRequestBody("application/json".toMediaType())

        val httpRequest = Request.Builder()
            .url(config.baseUrl.trimEnd('/') + "/v1/chat/completions")
            .post(body)
            .authorize()
            .build()

        // Stop (cancelling the collector) must abort the blocking OkHttp call, not just
        // the coroutine waiting on it: cancel the call when this flow's job ends.
        val call = http.newCall(httpRequest)
        coroutineContext[Job]!!.invokeOnCompletion { call.cancel() }

        withContext(Dispatchers.IO) {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}: ${response.body?.string()}")
                }
                val source = response.body!!.source()
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val payload = line.removePrefix("data:").trim()
                    if (payload == "[DONE]") break
                    send(json.decodeFromString(ChatChunk.serializer(), payload))
                }
            }
        }
    }

    private fun get(path: String): okhttp3.Response =
        http.newCall(
            Request.Builder()
                .url(config.baseUrl.trimEnd('/') + path)
                .get()
                .authorize()
                .build()
        ).execute()

    private fun Request.Builder.authorize(): Request.Builder =
        apply { config.apiKey?.let { header("Authorization", "Bearer $it") } }
}