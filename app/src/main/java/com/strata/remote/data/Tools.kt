package com.strata.remote.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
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

    /**
     * The folder tools are only advertised while a folder is connected: a model
     * that sees them without one would just burn a round on the "no folder" error.
     */
    fun specs(withFolder: Boolean = FolderGateway.connected): List<ToolSpec> =
        all.filter { !it.folderOnly || withFolder }.map { it.spec }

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

    private val listFolderTool = LocalTool(
        folderOnly = true,
        spec = ToolSpec(
            function = FunctionSpec(
                name = "list_folder",
                description = "List the files and folders inside the folder the user connected on this phone. " +
                    "path is a slash-separated relative path inside that folder (empty or \".\" for the root).",
                parameters = buildJsonObject {
                    put("type", "object")
                    put("properties", buildJsonObject {
                        putJsonObject("path") { put("type", "string") }
                    })
                },
            )
        ),
        execute = { arguments ->
            val path = Json.parseToJsonElement(arguments).jsonObject["path"]?.jsonPrimitive?.content.orEmpty()
            FolderGateway.list(path)
        },
    )

    private val readFileTool = LocalTool(
        folderOnly = true,
        spec = ToolSpec(
            function = FunctionSpec(
                name = "read_file",
                description = "Read one text file from the folder the user connected on this phone. " +
                    "path is a slash-separated relative path as listed by list_folder. " +
                    "Returns the content, truncated if the file is large.",
                parameters = buildJsonObject {
                    put("type", "object")
                    put("properties", buildJsonObject {
                        putJsonObject("path") {
                            put("type", "string")
                        }
                    })
                    putJsonArray("required") { add(JsonPrimitive("path")) }
                },
            )
        ),
        execute = { arguments ->
            val path = Json.parseToJsonElement(arguments).jsonObject["path"]?.jsonPrimitive?.content ?: ""
            FolderGateway.read(path)
        },
    )

    // Declared after the tools: Kotlin initializes properties in order.
    private val all = listOf(timeTool, addTool, listFolderTool, readFileTool)
}

private data class LocalTool(
    val spec: ToolSpec,
    val execute: (String) -> String,
    /** Only advertised while a folder is connected. */
    val folderOnly: Boolean = false,
)

/**
 * The SAF folder the user linked for browsing ("link a folder"): tools read it
 * through the tree URI, never through raw file paths, and every path the model
 * asks for is resolved inside that tree (no ".." escapes, no absolute paths).
 * The URI survives restarts via a persistable permission.
 */
object FolderGateway {

    private const val PREFS = "folder_prefs"
    private const val KEY_URI = "tree_uri"
    private const val MAX_LIST_ENTRIES = 200
    private const val MAX_DEPTH = 6
    private const val MAX_READ_BYTES = 64 * 1024

    private var resolver: android.content.ContentResolver? = null
    private var prefs: android.content.SharedPreferences? = null

    var treeUri: Uri? = null
        private set

    val connected: Boolean get() = treeUri != null

    /** Call once from the app (MainActivity); restores the saved folder if any. */
    fun configure(context: Context) {
        val app = context.applicationContext
        resolver = app.contentResolver
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        treeUri = prefs?.getString(KEY_URI, null)?.let(Uri::parse)
    }

    fun connect(uri: Uri) {
        resolver ?: error("FolderGateway not configured")
        // Keep access across restarts; the system grants it because the user picked the folder.
        runCatching {
            resolver!!.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        treeUri = uri
        prefs?.edit()?.putString(KEY_URI, uri.toString())?.apply()
    }

    fun disconnect() {
        treeUri?.let { uri ->
            runCatching { resolver?.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        treeUri = null
        prefs?.edit()?.remove(KEY_URI)?.apply()
    }

    /** JSON list of entries at [relPath]: {"entries":[{"path":..,"type":"file|folder"}]} or {"error":..}. */
    fun list(relPath: String): String {
        val root = treeUri ?: return """{"error":"no folder connected on this phone"}"""
        return runCatching {
            val doc = resolve(root, relPath) ?: return """{"error":"path not found: $relPath"}"""
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(root, doc)
            val entries = buildJsonArray {
                resolver!!.query(childrenUri, null, null, null, null)?.use { c ->
                    val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    var count = 0
                    while (c.moveToNext() && count < MAX_LIST_ENTRIES) {
                        val name = c.getString(nameIdx) ?: continue
                        val mime = c.getString(mimeIdx)
                        val type = if (mime == DocumentsContract.Document.MIME_TYPE_DIR) "folder" else "file"
                        add(buildJsonObject {
                            put("path", join(relPath, name))
                            put("type", type)
                            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) put("children_hint", "use list_folder")
                        })
                        count++
                    }
                }
            }
            buildJsonObject {
                put("path", normalize(relPath))
                put("entries", entries)
                put("truncated", false)
            }.toString()
        }.getOrElse { """{"error":"${it.message ?: "folder not readable"}"}""" }
    }

    /** JSON read of one text file: {"content":..,"truncated":bool} or {"error":..}. */
    fun read(relPath: String): String {
        val root = treeUri ?: return """{"error":"no folder connected on this phone"}"""
        if (relPath.contains("..") || relPath.startsWith("/")) {
            return """{"error":"path must be relative and stay inside the connected folder"}"""
        }
        return runCatching {
            val doc = resolve(root, relPath) ?: return """{"error":"path not found: $relPath"}"""
            val docUri = DocumentsContract.buildDocumentUriUsingTree(root, doc)
            val bytes = resolver!!.openInputStream(docUri)?.use { it.readBytes() }
                ?: return """{"error":"file not readable"}"""
            val truncated = bytes.size > MAX_READ_BYTES
            val slice = if (truncated) bytes.copyOf(MAX_READ_BYTES) else bytes
            val text = String(slice, Charsets.UTF_8)
            // Reject binaries: if the decode produced a lot of replacement chars it is not text.
            val suspicious = text.count { it == '\uFFFD' }
            if (suspicious > 16 || text.any { it == '\u0000' }) {
                return """{"error":"file is not text: $relPath"}"""
            }
            buildJsonObject {
                put("path", normalize(relPath))
                put("content", text)
                put("truncated", truncated)
            }.toString()
        }.getOrElse { """{"error":"${it.message ?: "file not readable"}"}""" }
    }

    /** Resolve a relative path to a document id, walking segment by segment (never escapes the root). */
    private fun resolve(root: Uri, relPath: String): String? {
        val segments = relPath.split('/').filter { it.isNotEmpty() && it != "." }
        if (segments.any { it == ".." }) return null
        var currentId: String? = null // null = the tree root
        for (segment in segments) {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(root, currentId)
            var found: String? = null
            resolver!!.query(childrenUri, null, null, null, null)?.use { c ->
                val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                while (c.moveToNext() && found == null) {
                    if (c.getString(nameIdx) == segment) found = c.getString(idIdx)
                }
            }
            if (found == null) return null
            currentId = found
        }
        return currentId ?: DocumentsContract.getDocumentId(root)
    }

    private fun join(base: String, name: String): String =
        if (base.isEmpty() || base == ".") name else "${normalize(base)}/$name"

    private fun normalize(path: String): String =
        path.split('/').filter { it.isNotEmpty() && it != "." }.joinToString("/")
}