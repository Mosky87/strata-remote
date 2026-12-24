package com.strata.remote.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tools the phone executes locally, advertised to the server with every request.
 * The server's OpenAI-compatible API supports function calling; this is the client
 * side of it (AGENTS.md: `strata connect <app> --check` sends "one prompt and one
 * tool call the way that app does" — this mirrors that pattern).
 *
 * Two example tools ship with the skeleton: reading the clock and adding numbers.
 * Adding a real tool = one LocalTool entry; keep execute() total (never throw:
 * the error string goes back to the model as the tool result).
 */
object LocalTools {

    val specs: List<ToolSpec> get() = all.map { it.spec }

    fun execute(name: String, argumentsJson: String): String {
        val tool = all.firstOrNull { it.spec.function.name == name }
            ?: return """{"error":"tool sconosciuto: $name"}"""
        return runCatching { tool.execute(argumentsJson) }
            .getOrElse { """{"error":"${it.message}"}""" }
    }

    private val timeTool = LocalTool(
        spec = ToolSpec(
            function = FunctionSpec(
                name = "get_current_time",
                description = "Return the current date and time on this phone.",
                parameters = buildJsonObject {
                    put("type", "object")
                    put("properties", buildJsonObject {})
                },
            )
        ),
        execute = {
            val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.ROOT)
            """{"time":"${format.format(Date())}"}"""
        },
    )

    private val addTool = LocalTool(
        spec = ToolSpec(
            function = FunctionSpec(
                name = "add",
                description = "Add two numbers.",
                parameters = buildJsonObject {
                    put("type", "object")
                    put("properties", buildJsonObject {
                        putJsonObject("a") { put("type", "number") }
                        putJsonObject("b") { put("type", "number") }
                    })
                    putJsonArray("required") {
                        add(JsonPrimitive("a"))
                        add(JsonPrimitive("b"))
                    }
                },
            )
        ),
        execute = { arguments ->
            val args = Json.parseToJsonElement(arguments).jsonObject
            val a = args["a"]?.jsonPrimitive?.double ?: 0.0
            val b = args["b"]?.jsonPrimitive?.double ?: 0.0
            """{"result":${a + b}}"""
        },
    )

    // Declared after the tools: Kotlin initializes properties in order.
    private val all = listOf(timeTool, addTool)
}

private data class LocalTool(
    val spec: ToolSpec,
    val execute: (String) -> String,
)