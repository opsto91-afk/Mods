package com.peta.workspace.agent

import android.content.Context
import com.peta.workspace.ai.ToolCallSpec
import com.peta.workspace.ai.ToolSchema
import com.peta.workspace.connectors.ConnectorTools
import com.peta.workspace.core.PetaPaths
import com.peta.workspace.data.ChatStore
import com.peta.workspace.data.InboxItem
import com.peta.workspace.data.InboxStore
import com.peta.workspace.data.ScheduledTask
import com.peta.workspace.data.ScheduleStore
import com.peta.workspace.files.WorkspaceFiles
import com.peta.workspace.mcp.McpClient
import com.peta.workspace.mcp.McpStore
import com.peta.workspace.terminal.ShellExecutor
import com.peta.workspace.web.WebAiBridge
import com.peta.workspace.web.WebTabStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object PetaTools {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun schemas(c: Context): List<ToolSchema> = listOf(
        ToolSchema("web_ai_tabs", "List Web AI tabs available to this chat. Status 'loaded' does not guarantee login.", obj(emptyMap())),
        ToolSchema("web_ai_ask", "Send a prompt to a Web AI tab available to this chat and return its actual response. Use web_ai_tabs to get its ID. Never claim success without a tool result.", obj(mapOf(
            "tab_id" to str("Web AI tab ID from web_ai_tabs"), "prompt" to str("Message to send")
        ), required = listOf("tab_id", "prompt"))),
        ToolSchema("web_ai_read", "Read the most recent assistant answer in a Web AI tab from this chat.", obj(mapOf("tab_id" to str("Web AI tab ID")), required = listOf("tab_id"))),
    ) + ConnectorTools.schemas(c) + listOf(
        ToolSchema("fs_list", "List files in a workspace folder.", obj(mapOf("path" to str("Folder path, empty for root")))),
        ToolSchema("fs_read", "Read a text file with line numbers.", obj(mapOf(
            "path" to str("File path"), "start_line" to int("First line, default 1"), "max_lines" to int("Max lines, default 250")
        ), required = listOf("path"))),
        ToolSchema("fs_search", "Search text inside a file.", obj(mapOf(
            "path" to str("File path"), "pattern" to str("Text to find")
        ), required = listOf("path", "pattern"))),
        ToolSchema("fs_write", "Create or overwrite a text file. Ask user before overwriting important files.", obj(mapOf(
            "path" to str("File path"), "content" to str("Full file content")
        ), required = listOf("path", "content"))),
        ToolSchema("fs_append", "Append text to a file.", obj(mapOf(
            "path" to str("File path"), "content" to str("Text to append")
        ), required = listOf("path", "content"))),
        ToolSchema("fs_mkdir", "Create a folder.", obj(mapOf("path" to str("Folder path")), required = listOf("path"))),
        ToolSchema("fs_delete", "Delete a file or folder. Confirm with user first.", obj(mapOf("path" to str("Path to delete")), required = listOf("path"))),
        ToolSchema("run_command", "Run a shell command in the workspace. Built-in Android shell, or full Termux if connected.", obj(mapOf(
            "command" to str("Command line"), "timeout_secs" to int("Timeout 2..300, default 30")
        ), required = listOf("command"))),
        ToolSchema("web_search", "Search the web and return result titles, URLs and snippets.", obj(mapOf(
            "query" to str("Search query")
        ), required = listOf("query"))),
        ToolSchema("web_fetch", "Fetch a web page and return readable text (truncated).", obj(mapOf(
            "url" to str("https URL")
        ), required = listOf("url"))),
        ToolSchema("http_download", "Download a file from https URL into workspace downloads.", obj(mapOf(
            "url" to str("https URL"), "filename" to str("Optional filename")
        ), required = listOf("url"))),
        ToolSchema("timer_set", "Schedule a task to run at a time. delay_minutes from now, or at_epoch_ms.", obj(mapOf(
            "title" to str("Short title"), "prompt" to str("What to do when it fires"),
            "delay_minutes" to int("Minutes from now"), "repeat_minutes" to int("0 = once, else repeat interval")
        ), required = listOf("title", "prompt"))),
        ToolSchema("notify_inbox", "Put a message in the app inbox for the user.", obj(mapOf(
            "title" to str("Title"), "body" to str("Message")
        ), required = listOf("title", "body"))),
        ToolSchema("workspace_info", "Get workspace path, storage and environment info.", obj(emptyMap())),
        ToolSchema("open_url", "Ask the app to open a URL for the user.", obj(mapOf("url" to str("URL to open")), required = listOf("url")))
    )

    fun summarize(name: String, args: JSONObject): String = when {
        name == "web_ai_ask" -> "Ask Web AI: ${args.optString("prompt").take(70)}"
        name == "web_ai_read" -> "Read Web AI tab"
        name.startsWith("mcp_") -> "MCP: ${name.removePrefix("mcp_")}"
        else -> ConnectorTools.summarize(name, args).takeIf { it != name } ?: when (name) {
        "fs_list" -> "List ${args.optString("path").ifBlank { "workspace" }}"
        "fs_read" -> "Read ${args.optString("path")}"
        "fs_search" -> "Search ${args.optString("pattern")} in ${args.optString("path")}"
        "fs_write" -> "Write ${args.optString("path")}"
        "fs_append" -> "Append ${args.optString("path")}"
        "fs_mkdir" -> "Create folder ${args.optString("path")}"
        "fs_delete" -> "Delete ${args.optString("path")}"
        "run_command" -> args.optString("command").take(90)
        "web_search" -> "Search: ${args.optString("query")}"
        "web_fetch" -> "Open ${args.optString("url").take(80)}"
        "http_download" -> "Download ${args.optString("url").take(80)}"
        "timer_set" -> "Timer: ${args.optString("title")}"
        "notify_inbox" -> "Notify: ${args.optString("title")}"
        "workspace_info" -> "Workspace info"
        "open_url" -> "Open ${args.optString("url").take(80)}"
        else -> name
        }
    }

    suspend fun execute(c: Context, call: ToolCallSpec, chatId: String? = null): String = withContext(Dispatchers.IO) {
        val a = call.args
        runCatching {
            ConnectorTools.execute(c, call)?.let { return@runCatching it }
            if (call.name.startsWith("mcp_")) return@runCatching mcpCall(c, call)
            when (call.name) {
                "web_ai_tabs" -> availableWebTabs(c, chatId).joinToString("\n") { tab ->
                    "${tab.id} · ${tab.title} · ${if (WebAiBridge.isOpen(tab.id)) "loaded (login not verified)" else "open tab first"}"
                }.ifBlank { "No Web AI tabs for this chat. Open Web AI and add a tab." }
                "web_ai_ask" -> {
                    val tabId = resolveWebTabId(c, chatId, a.optString("tab_id"))
                        ?: return@runCatching "ERROR: no Web AI tab assigned to this chat and no tab open. Open Web AI, log in, and assign a tab to this chat."
                    val tab = availableWebTabs(c, chatId).firstOrNull { it.id == tabId }
                        ?: return@runCatching "ERROR: Web AI tab is unavailable."
                    WebAiBridge.ask(tabId, a.getString("prompt"), expectedHost = tab.automationHost).also { result ->
                        if (result.startsWith("ERROR")) InboxStore.add(c, InboxItem(
                            title = "Web AI needs attention", body = "$result Try another provider.", kind = "web_ai"
                        ))
                    }
                }
                "web_ai_read" -> {
                    val tabId = resolveWebTabId(c, chatId, a.optString("tab_id"))
                        ?: return@runCatching "ERROR: Web AI tab is unavailable for this chat. Use web_ai_tabs."
                    val tab = availableWebTabs(c, chatId).firstOrNull { it.id == tabId }
                        ?: return@runCatching "ERROR: Web AI tab is unavailable."
                    WebAiBridge.readPage(tabId, tab.automationHost)
                }
                "fs_list" -> {
                    val items = WorkspaceFiles.list(c, a.optString("path"))
                    if (items.isEmpty()) "(empty)"
                    else items.joinToString("\n") { "${if (it.isDirectory) "[dir]" else "[file]"} ${it.relativePath}  ${it.formattedSize()}" }
                }
                "fs_read" -> WorkspaceFiles.readSlice(
                    c, a.getString("path"), a.optInt("start_line", 1), a.optInt("max_lines", 250)
                ).getOrThrow().let { "Lines ${it.startLine}-${it.endLine}/${it.totalLines}${if (it.truncated) " (truncated)" else ""}\n${it.content}" }
                "fs_search" -> WorkspaceFiles.searchInFile(c, a.getString("path"), a.getString("pattern")).getOrThrow()
                "fs_write" -> "Wrote ${WorkspaceFiles.writeText(c, a.getString("path"), a.getString("content")).getOrThrow().absolutePath}"
                "fs_append" -> "Appended ${WorkspaceFiles.writeText(c, a.getString("path"), a.getString("content"), true).getOrThrow().absolutePath}"
                "fs_mkdir" -> "Created ${WorkspaceFiles.createFolder(c, a.getString("path")).getOrThrow().absolutePath}"
                "fs_delete" -> "Deleted: ${WorkspaceFiles.delete(c, a.getString("path")).getOrThrow()}"
                "run_command" -> ShellExecutor.execute(c, a.getString("command"), timeoutSecs = a.optInt("timeout_secs", 30)).formattedOutput()
                "web_search" -> webSearch(a.getString("query"))
                "web_fetch" -> webFetch(a.getString("url"))
                "http_download" -> download(c, a.getString("url"), a.optString("filename"))
                "timer_set" -> {
                    val now = System.currentTimeMillis()
                    val at = if (a.has("at_epoch_ms")) a.optLong("at_epoch_ms") else now + a.optLong("delay_minutes", 1) * 60_000L
                    val task = ScheduledTask(
                        title = a.getString("title"), prompt = a.getString("prompt"),
                        runAtMs = at, repeatMinutes = a.optInt("repeat_minutes", 0)
                    )
                    ScheduleStore.add(c, task)
                    AgentScheduler.schedule(c, task)
                    "Timer set for ${java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.US).format(java.util.Date(at))}"
                }
                "notify_inbox" -> {
                    InboxStore.add(c, InboxItem(title = a.getString("title"), body = a.getString("body")))
                    "Added to inbox"
                }
                "workspace_info" -> {
                    val root = PetaPaths.defaultWorkspace(c)
                    "Workspace: ${root.absolutePath}\n" +
                        "Free: ${root.freeSpace / 1024 / 1024} MB\n" +
                        "Termux installed: ${ShellExecutor.isTermuxInstalled(c)}\n" +
                        "Termux bridge: ${if (ShellExecutor.pingTermuxBridge(c)) "online" else "offline"}"
                }
                "open_url" -> "OPEN_URL:${a.getString("url")}"
                else -> "Unknown tool ${call.name}"
            }
        }.getOrElse { "ERROR: ${it.message ?: it.javaClass.simpleName}" }
    }

    fun webSearch(query: String): String {
        val q = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder().url("https://html.duckduckgo.com/html/?q=$q")
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) TSRK/1.0").get().build()
        http.newCall(req).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) return "ERROR: search HTTP ${r.code}"
            val doc = org.jsoup.Jsoup.parse(body)
            val results = doc.select("a.result__a").take(8).mapNotNull { link ->
                val href = link.attr("href")
                val uri = android.net.Uri.parse(if (href.startsWith("//")) "https:$href" else href)
                val url = if (uri.host?.contains("duckduckgo.com") == true) uri.getQueryParameter("uddg") ?: href else uri.toString()
                if (!url.startsWith("http://") && !url.startsWith("https://")) null
                else "- ${link.text()}\n  $url"
            }
            return if (results.isEmpty()) "ERROR: Search returned no readable results; try again later or use another search provider." else results.joinToString("\n")
        }
    }

    fun webFetch(url: String): String {
        require(url.startsWith("http://") || url.startsWith("https://")) { "Only http/https URLs" }
        val req = Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) TSRK/1.0").get().build()
        http.newCall(req).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) return "ERROR: HTTP ${r.code}"
            val text = body
                .replace(Regex("(?is)<script.*?</script>"), " ")
                .replace(Regex("(?is)<style.*?</style>"), " ")
                .replace(Regex("(?s)<[^>]+>"), " ")
                .replace("&nbsp;", " ").replace("&amp;", "&")
                .replace(Regex("[ \t]+", ), " ")
                .replace(Regex("\n\\s*\n+"), "\n")
                .trim()
            return text.take(18_000)
        }
    }

    private fun download(c: Context, url: String, filename: String): String {
        require(url.startsWith("https://") || url.startsWith("http://")) { "Only http/https URLs" }
        val req = Request.Builder().url(url).header("User-Agent", "TSRK/1.0").get().build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return "ERROR: HTTP ${r.code}"
            val rawName = filename.ifBlank { url.substringBefore('?').substringAfterLast('/') }
                .ifBlank { "download-${System.currentTimeMillis()}" }
            val safe = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(100)
            val out = File(PetaPaths.downloadsDir(c), safe)
            r.body?.byteStream()?.use { input -> out.outputStream().use { input.copyTo(it) } }
            return "Saved ${out.absolutePath} (${out.length()} bytes)"
        }
    }

    fun availableWebTabs(c: Context, chatId: String?): List<com.peta.workspace.web.WebTab> {
        if (chatId == null) return emptyList()
        return WebTabStore.list(c).filter { it.chatId == chatId }
    }

    private fun resolveWebTabId(c: Context, chatId: String?, requested: String): String? {
        val tabs = availableWebTabs(c, chatId)
        val chosen = if (requested.isNotBlank()) tabs.firstOrNull { it.id == requested }
            else tabs.singleOrNull() ?: tabs.firstOrNull { it.id == ChatStore.get(c, chatId ?: "")?.webTabId }
        return chosen?.id?.takeIf { WebAiBridge.isOpen(it) }
    }

    private suspend fun mcpCall(c: Context, call: ToolCallSpec): String {
        val rest = call.name.removePrefix("mcp_")
        val server = McpStore.allServers(c).firstOrNull { rest.startsWith(it.safeName + "_") }
            ?: return "ERROR: MCP server not found for tool ${call.name}"
        val toolName = rest.removePrefix(server.safeName + "_")
        val client = McpClient(server.url, server.token)
        client.initialize()
        return client.callTool(toolName, call.args)
    }

    private fun str(d: String) = JSONObject().put("type", "string").put("description", d)
    private fun int(d: String) = JSONObject().put("type", "integer").put("description", d)
    private fun obj(props: Map<String, JSONObject>, required: List<String> = emptyList()) = JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply { props.forEach { (k, v) -> put(k, v) } })
        if (required.isNotEmpty()) put("required", JSONArray(required))
    }
}
