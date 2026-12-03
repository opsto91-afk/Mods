package com.peta.workspace.agent

import android.content.Context
import com.peta.workspace.ai.ToolCallSpec
import com.peta.workspace.ai.ToolSchema
import com.peta.workspace.web.WebAiBridge
import org.json.JSONArray
import org.json.JSONObject

/** Phase 1 registry: only explicit web-worker actions; folder/upload tools come later. */
object AgentWorkerTools {
    private fun schema(name: String, description: String, properties: Map<String, String>, required: List<String> = properties.keys.toList()) =
        ToolSchema(name, description, JSONObject().put("type", "object")
            .put("properties", JSONObject().apply { properties.forEach { (key, text) -> put(key, JSONObject().put("type", "string").put("description", text)) } })
            .put("required", JSONArray(required)))

    fun schemas() = listOf(
        schema("list_web_ais", "List this chat's worker names, IDs and readiness. Use IDs if names are ambiguous.", emptyMap()),
        schema("new_chat", "Start a new worker conversation. The user must approve this action.", mapOf("name" to "Worker name or ID from list_web_ais")),
        schema("send_to_web_ai", "Send a focused task to a worker and wait for its actual reply. Follow up as needed.", mapOf("name" to "Worker name or ID", "message" to "Message to send")),
        schema("read_last_reply", "Read the latest worker reply.", mapOf("name" to "Worker name or ID"))
    )

    private fun result(ok: Boolean, text: String): String = JSONObject().put("ok", ok).put(if (ok) "result" else "error", text).toString()

    suspend fun execute(c: Context, chatId: String, call: ToolCallSpec): String {
        val tabs = PetaTools.availableWebTabs(c, chatId)
        if (call.name == "list_web_ais") {
            val entries = JSONArray()
            for (tab in tabs) entries.put(JSONObject().put("id", tab.id).put("name", tab.title).put("status", WebAiBridge.status(tab.id)))
            return JSONObject().put("ok", true).put("workers", entries).toString()
        }
        val name = call.args.optString("name").trim()
        val matches = tabs.filter { it.id == name || it.title.equals(name, ignoreCase = true) }
        if (matches.size != 1) return result(false, if (matches.isEmpty()) "Worker not found. Call list_web_ais." else "Worker name is ambiguous. Use its ID.")
        val tab = matches.single()
        val value = when (call.name) {
            "new_chat" -> WebAiBridge.newChat(tab.id)
            "send_to_web_ai" -> {
                val message = call.args.optString("message")
                if (message.isBlank()) return result(false, "Message is empty.")
                WebAiBridge.ask(tab.id, message)
            }
            "read_last_reply" -> WebAiBridge.readPage(tab.id)
            else -> return result(false, "Unknown tool")
        }
        return result(!value.startsWith("ERROR"), value)
    }
}
