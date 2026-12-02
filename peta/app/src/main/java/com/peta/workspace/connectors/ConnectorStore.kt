package com.peta.workspace.connectors

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Stores connector tokens and custom MCP servers on-device. */
object ConnectorStore {
    private const val PREFS = "peta_connectors"

    private fun p(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun token(c: Context, id: String): String = p(c).getString("token_$id", "") ?: ""

    fun setToken(c: Context, id: String, token: String) {
        p(c).edit().putString("token_$id", token.trim()).apply()
    }

    fun isConnected(c: Context, id: String): Boolean = token(c, id).isNotBlank()

    fun connectedIds(c: Context): List<String> =
        ConnectorRegistry.all().filter { isConnected(c, it.id) }.map { it.id }

    // ---------- Custom MCP servers ----------
    data class CustomMcp(val name: String, val url: String, val token: String = "")

    fun customMcp(c: Context): List<CustomMcp> {
        val raw = p(c).getString("custom_mcp", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) {
                val o = arr.getJSONObject(it)
                CustomMcp(o.optString("name"), o.optString("url"), o.optString("token"))
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomMcp(c: Context, list: List<CustomMcp>) {
        val arr = JSONArray(list.map {
            JSONObject().apply { put("name", it.name); put("url", it.url); put("token", it.token) }
        })
        p(c).edit().putString("custom_mcp", arr.toString()).apply()
    }

    fun addCustomMcp(c: Context, name: String, url: String, token: String) {
        saveCustomMcp(c, customMcp(c) + CustomMcp(name.trim(), url.trim(), token.trim()))
    }

    fun removeCustomMcp(c: Context, name: String) {
        saveCustomMcp(c, customMcp(c).filterNot { it.name == name })
    }
}
