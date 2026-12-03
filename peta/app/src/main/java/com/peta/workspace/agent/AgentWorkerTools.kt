package com.peta.workspace.agent

import android.content.Context
import com.peta.workspace.ai.ToolCallSpec
import com.peta.workspace.ai.ToolSchema
import com.peta.workspace.web.WebAiBridge
import com.peta.workspace.files.AgentFolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Agent-mode tools; access is limited to the user-selected SAF tree. */
object AgentWorkerTools {
    private fun schema(name: String, description: String, properties: Map<String, String>, required: List<String> = properties.keys.toList()) =
        ToolSchema(name, description, JSONObject().put("type", "object")
            .put("properties", JSONObject().apply { properties.forEach { (key, text) -> put(key, JSONObject().put("type", "string").put("description", text)) } })
            .put("required", JSONArray(required)))

    fun schemas() = listOf(
        schema("list_workers", "List API and Web AI workers available in this chat.", emptyMap()),
        schema("send_to_worker", "Send a focused task to an API or Web worker; Gemini/DeepSeek API is preferred if configured. Use explicit 'Gemini API', 'DeepSeek API' or a web tab ID.", mapOf("name" to "Worker name or ID", "message" to "Task to send")),
        schema("list_web_ais", "List this chat's worker names, IDs and readiness. Use IDs if names are ambiguous.", emptyMap()),
        schema("new_chat", "Start a new worker conversation. The user must approve this action.", mapOf("name" to "Worker name or ID from list_web_ais")),
        schema("send_to_web_ai", "Send a focused task to a worker and wait for its actual reply. Follow up as needed.", mapOf("name" to "Worker name or ID", "message" to "Message to send")),
        schema("snapshot", "Read a compact, untrusted inventory of page controls; no input values. Requires approval.", mapOf("name" to "Web worker name or ID")),
        schema("health_check", "Check basic Web worker readiness; not proof of login or successful sending.", mapOf("name" to "Web worker name or ID")),
        schema("read_last_reply", "Read the latest worker reply.", mapOf("name" to "Worker name or ID")),
        schema("list_files", "List files only within the selected folder.", mapOf("path" to "Relative folder path; empty means root")),
        schema("read_file", "Read a text file inside the selected folder. Sensitive paths are blocked.", mapOf("path" to "Relative file path")),
        schema("delete_file", "Delete one file within the selected folder; always requires approval.", mapOf("path" to "Relative file path")),
        schema("write_file", "Create or overwrite a text file inside the selected folder.", mapOf("path" to "Relative path", "content" to "Text content")),
        schema("save_image", "Save PNG, JPEG or WebP image data into the selected folder.", mapOf("path" to "Relative image filename", "data" to "Base64 encoded image")),
        schema("send_file_to_web_ai", "Offer a chosen-folder file to the worker's file chooser. User approval and manual completion in the worker tab are required; a message is not sent.", mapOf("name" to "Worker name or ID", "path" to "Relative file path", "message" to "Optional message"), listOf("name", "path")),
        schema("save_web_ai_output", "Save the last text reply from a worker in the selected folder.", mapOf("name" to "Worker name or ID", "path" to "Relative destination path"))
    )

    private fun result(ok: Boolean, text: String): String = JSONObject().put("ok", ok).put(if (ok) "result" else "error", text).toString()

    suspend fun execute(c: Context, chatId: String, call: ToolCallSpec): String {
        if (call.name in setOf("list_files", "read_file", "write_file", "save_image", "delete_file")) {
            return withContext(Dispatchers.IO) { try {
                val path = call.args.optString("path")
                val value = when (call.name) {
                    "list_files" -> AgentFolder.list(c, path).joinToString("\n").ifBlank { "(empty folder)" }
                    "read_file" -> AgentFolder.read(c, path)
                    "delete_file" -> AgentFolder.delete(c, path)
                    "write_file" -> AgentFolder.write(c, path, call.args.getString("content").toByteArray(Charsets.UTF_8))
                    else -> {
                        require(path.lowercase().endsWith(".png") || path.lowercase().endsWith(".jpg") || path.lowercase().endsWith(".jpeg") || path.lowercase().endsWith(".webp")) { "Only PNG, JPEG and WebP are supported" }
                        val data = call.args.getString("data")
                        require(data.length <= 14_000_000) { "Image too large" }
                        val bytes = android.util.Base64.decode(data, android.util.Base64.DEFAULT)
                        val mime = when { path.endsWith(".png", true) -> "image/png"; path.endsWith(".webp", true) -> "image/webp"; else -> "image/jpeg" }
                        AgentFolder.write(c, path, bytes, mime)
                    }
                }
                result(true, value)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { result(false, e.message ?: "Folder operation failed") } }
        }
        val tabs = PetaTools.availableWebTabs(c, chatId)
        if (call.name == "list_workers") {
            val entries = JSONArray()
            for (name in ApiWorkers.list(c)) entries.put(JSONObject().put("name", name).put("type", "api").put("status", "key configured; not tested"))
            for (tab in tabs) entries.put(JSONObject().put("id", tab.id).put("name", tab.title).put("type", "web").put("status", WebAiBridge.status(tab.id)))
            return JSONObject().put("ok", true).put("workers", entries).toString()
        }
        if (call.name == "list_web_ais") {
            val entries = JSONArray()
            for (tab in tabs) entries.put(JSONObject().put("id", tab.id).put("name", tab.title).put("status", WebAiBridge.status(tab.id)))
            return JSONObject().put("ok", true).put("workers", entries).toString()
        }
        val name = call.args.optString("name").trim()
        val preferred = when {
            name.equals("Gemini", true) && "Gemini API" in ApiWorkers.list(c) -> "Gemini API"
            name.equals("DeepSeek", true) && "DeepSeek API" in ApiWorkers.list(c) -> "DeepSeek API"
            else -> name
        }
        if (ApiWorkers.supports(preferred) && call.name in setOf("send_to_worker", "new_chat", "read_last_reply")) {
            return try { when (call.name) {
                "send_to_worker" -> ApiWorkers.send(c, chatId, preferred, call.args.optString("message"))
                "new_chat" -> ApiWorkers.reset(chatId, preferred)
                else -> ApiWorkers.last(chatId, preferred)
            } } catch (e: CancellationException) { throw e } catch (e: Exception) {
                if (e.message.orEmpty().contains("429")) result(false, "API worker rate limited; try another worker later.")
                else result(false, "API worker request failed; check provider settings and network.")
            }
        }
        val webName = if (name.endsWith(" Web", true)) name.dropLast(4) else name
        val matches = tabs.filter { it.id == webName || it.title.equals(webName, ignoreCase = true) }
        if (matches.size != 1) return result(false, if (matches.isEmpty()) "Worker not found. Call list_web_ais." else "Worker name is ambiguous. Use its ID.")
        val tab = matches.single()
        val value = when (call.name) {
            "new_chat" -> WebAiBridge.newChat(tab.id)
            "send_to_worker", "send_to_web_ai" -> {
                val message = call.args.optString("message")
                if (message.isBlank()) return result(false, "Message is empty.")
                WebAiBridge.ask(tab.id, message, AgentSettings.load(c).timeoutSeconds * 1000L, android.net.Uri.parse(tab.url).host.orEmpty())
            }
            "read_last_reply" -> WebAiBridge.readPage(tab.id)
            "snapshot" -> WebAiBridge.scanPage(tab.id, android.net.Uri.parse(tab.url).host.orEmpty())
            "health_check" -> "WARN: " + WebAiBridge.status(tab.id) + "; login, send and attachment are not verified."
            "send_file_to_web_ai" -> {
                try { WebAiBridge.sendFile(tab.id, withContext(Dispatchers.IO) { AgentFolder.fileUri(c, call.args.getString("path")) }, call.args.optString("message"), AgentSettings.load(c).timeoutSeconds * 1000L, android.net.Uri.parse(tab.url).host.orEmpty()) }
                catch (e: CancellationException) { throw e } catch (e: Exception) { "ERROR: ${e.message}" }
            }
            "save_web_ai_output" -> {
                val answer = WebAiBridge.readPage(tab.id)
                if (answer.startsWith("ERROR")) answer else try { "Saved: " + withContext(Dispatchers.IO) { AgentFolder.write(c, call.args.getString("path"), answer.toByteArray(Charsets.UTF_8)) } }
                catch (e: Exception) { "ERROR: ${e.message}" }
            }
            else -> return result(false, "Unknown tool")
        }
        if (value.startsWith("ERROR") && call.name in setOf("send_to_worker", "send_to_web_ai", "new_chat", "send_file_to_web_ai", "snapshot"))
            return JSONObject().put("ok", false).put("needs_user", true).put("error", value).toString()
        if (call.name == "send_file_to_web_ai" && !value.startsWith("ERROR"))
            return JSONObject().put("ok", true).put("pending", true).put("result", value).toString()
        return result(!value.startsWith("ERROR"), value)
    }
}
