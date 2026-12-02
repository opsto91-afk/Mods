package com.peta.workspace.mcp

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object McpStore {
    private const val PREFS = "peta_mcp"

    fun serverUrl(c: Context): String = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString("server_url", "") ?: ""

    fun setServerUrl(c: Context, url: String) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putString("server_url", url.trim()).apply()

    fun token(c: Context): String = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString("token", "") ?: ""

    fun setToken(c: Context, token: String) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putString("token", token.trim()).apply()

    data class Server(val name: String, val url: String, val token: String) {
        val safeName: String get() = name.replace(Regex("[^A-Za-z0-9_]"), "_").ifBlank { "server" }
    }

    /** Default MCP server (if URL set) plus all custom MCP connectors. */
    fun allServers(c: Context): List<Server> {
        val out = mutableListOf<Server>()
        val defaultUrl = serverUrl(c)
        if (defaultUrl.isNotBlank()) out += Server("default", defaultUrl, token(c))
        com.peta.workspace.connectors.ConnectorStore.customMcp(c).forEach {
            if (it.url.isNotBlank()) out += Server(it.name, it.url, it.token)
        }
        return out
    }
}

/**
 * Minimal MCP Streamable HTTP JSON-RPC client.
 * Supports initialize, tools/list and tools/call against any MCP server URL.
 */
class McpClient(private val baseUrl: String, private val token: String = "") {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS).build()
    private var sessionId: String? = null
    private var nextId = 1

    private suspend fun rpc(method: String, params: JSONObject = JSONObject()): JSONObject = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0"); put("id", nextId++); put("method", method); put("params", params)
        }
        val req = Request.Builder().url(baseUrl)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .header("Accept", "application/json, text/event-stream")
            .header("MCP-Protocol-Version", "2025-03-26")
            .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
            .apply { sessionId?.let { header("Mcp-Session-Id", it) } }
            .build()
        client.newCall(req).execute().use { r ->
            sessionId = r.header("Mcp-Session-Id") ?: sessionId
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) error("MCP HTTP ${r.code}: ${text.take(200)}")
            val json = if (text.trimStart().startsWith("{")) text
            else text.lineSequence().firstOrNull { it.startsWith("data:") }?.removePrefix("data:")?.trim() ?: "{}"
            val obj = JSONObject(json)
            if (obj.has("error")) error(obj.getJSONObject("error").optString("message", "MCP error"))
            obj.optJSONObject("result") ?: JSONObject()
        }
    }

    suspend fun initialize(): JSONObject = rpc(
        "initialize",
        JSONObject().apply {
            put("protocolVersion", "2025-03-26")
            put("capabilities", JSONObject())
            put("clientInfo", JSONObject().put("name", "TSRK").put("version", "1.0"))
        }
    )

    suspend fun listTools(): List<McpTool> {
        val result = rpc("tools/list")
        val arr = result.optJSONArray("tools") ?: JSONArray()
        return List(arr.length()) {
            val o = arr.getJSONObject(it)
            McpTool(
                name = o.optString("name"),
                description = o.optString("description"),
                schema = o.optJSONObject("inputSchema") ?: JSONObject()
            )
        }
    }

    suspend fun callTool(name: String, arguments: JSONObject): String {
        val result = rpc("tools/call", JSONObject().apply {
            put("name", name); put("arguments", arguments)
        })
        val content = result.optJSONArray("content") ?: return result.toString()
        return buildString {
            for (i in 0 until content.length()) {
                val part = content.getJSONObject(i)
                when (part.optString("type")) {
                    "text" -> appendLine(part.optString("text"))
                    else -> appendLine(part.toString())
                }
            }
        }.trim().ifBlank { result.toString() }
    }
}

data class McpTool(val name: String, val description: String, val schema: JSONObject)
