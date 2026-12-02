package com.peta.workspace.connectors

import android.content.Context
import com.peta.workspace.ai.ToolCallSpec
import com.peta.workspace.ai.ToolSchema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Agent tools for connected API-key connectors (GitHub, Notion, Stripe, Canva, Slack).
 * Schemas are only offered when the connector is connected.
 */
object ConnectorTools {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun schemas(c: Context): List<ToolSchema> {
        val out = mutableListOf<ToolSchema>()
        if (ConnectorStore.isConnected(c, "github")) {
            out += ToolSchema("github_repos", "List your GitHub repositories.", obj(mapOf("per_page" to int("How many, default 20"))))
            out += ToolSchema("github_read_file", "Read a file from a GitHub repo.", obj(mapOf(
                "repo" to str("owner/repo"), "path" to str("File path in repo"), "ref" to str("Branch or commit, default main")
            ), required = listOf("repo", "path")))
            out += ToolSchema("github_issues", "List issues in a GitHub repo.", obj(mapOf(
                "repo" to str("owner/repo"), "state" to str("open or closed, default open")
            ), required = listOf("repo")))
        }
        if (ConnectorStore.isConnected(c, "notion")) {
            out += ToolSchema("notion_search", "Search Notion pages and databases.", obj(mapOf("query" to str("Search text"))))
            out += ToolSchema("notion_read", "Read a Notion page content by ID.", obj(mapOf("page_id" to str("Page ID")), required = listOf("page_id")))
        }
        if (ConnectorStore.isConnected(c, "stripe")) {
            out += ToolSchema("stripe_customers", "List Stripe customers.", obj(mapOf("limit" to int("How many, default 10"))))
            out += ToolSchema("stripe_charges", "List recent Stripe charges.", obj(mapOf("limit" to int("How many, default 10"))))
        }
        if (ConnectorStore.isConnected(c, "canva")) {
            out += ToolSchema("canva_designs", "List Canva designs.", obj(mapOf("limit" to int("How many, default 10"))))
        }
        if (ConnectorStore.isConnected(c, "slack")) {
            out += ToolSchema("slack_channels", "List Slack channels.", obj(emptyMap()))
            out += ToolSchema("slack_history", "Read recent messages from a Slack channel.", obj(mapOf(
                "channel" to str("Channel ID"), "limit" to int("How many, default 20")
            ), required = listOf("channel")))
        }
        return out
    }

    fun summarize(name: String, args: JSONObject): String = when (name) {
        "github_repos" -> "GitHub: list repos"
        "github_read_file" -> "GitHub: read ${args.optString("path")} in ${args.optString("repo")}"
        "github_issues" -> "GitHub: issues in ${args.optString("repo")}"
        "notion_search" -> "Notion: search ${args.optString("query")}"
        "notion_read" -> "Notion: read page"
        "stripe_customers" -> "Stripe: customers"
        "stripe_charges" -> "Stripe: charges"
        "canva_designs" -> "Canva: designs"
        "slack_channels" -> "Slack: channels"
        "slack_history" -> "Slack: channel history"
        else -> name
    }

    suspend fun execute(c: Context, call: ToolCallSpec): String? = withContext(Dispatchers.IO) {
        val a = call.args
        runCatching {
            when (call.name) {
                "github_repos" -> {
                    val token = ConnectorStore.token(c, "github")
                    val per = a.optInt("per_page", 20).coerceIn(1, 100)
                    val body = get("https://api.github.com/user/repos?per_page=$per&sort=updated", token, "token")
                    val arr = JSONArray(body)
                    buildString {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            appendLine("- ${o.optString("full_name")} (${o.optString("visibility")})")
                            appendLine("  ${o.optString("description").ifBlank { "no description" }}")
                            appendLine("  ${o.optString("html_url")}")
                        }
                    }.ifBlank { "(no repos)" }
                }
                "github_read_file" -> {
                    val token = ConnectorStore.token(c, "github")
                    val repo = a.getString("repo")
                    val path = a.getString("path")
                    val ref = a.optString("ref", "main")
                    val body = get("https://api.github.com/repos/$repo/contents/$path?ref=$ref", token, "token")
                    val o = JSONObject(body)
                    val content = o.optString("content").replace(Regex("\\s"), "")
                    val decoded = runCatching { String(android.util.Base64.decode(content, android.util.Base64.DEFAULT)) }.getOrDefault("(binary file)")
                    decoded.take(20_000)
                }
                "github_issues" -> {
                    val token = ConnectorStore.token(c, "github")
                    val repo = a.getString("repo")
                    val state = a.optString("state", "open")
                    val body = get("https://api.github.com/repos/$repo/issues?state=$state&per_page=20", token, "token")
                    val arr = JSONArray(body)
                    buildString {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            if (o.has("pull_request")) continue
                            appendLine("- #${o.optInt("number")} ${o.optString("title")} [${o.optString("state")}]")
                            appendLine("  ${o.optString("html_url")}")
                        }
                    }.ifBlank { "(no issues)" }
                }
                "notion_search" -> {
                    val token = ConnectorStore.token(c, "notion")
                    val payload = JSONObject().apply { put("query", a.optString("query")); put("page_size", 10) }
                    val body = post("https://api.notion.com/v1/search", token, payload.toString())
                    val arr = JSONObject(body).optJSONArray("results") ?: JSONArray()
                    buildString {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            val title = o.optJSONObject("properties")?.let { props ->
                                props.keys().asSequence().firstNotNullOfOrNull { k ->
                                    props.optJSONObject(k)?.optJSONArray("title")?.let { t ->
                                        if (t.length() > 0) t.getJSONObject(0).optString("plain_text") else null
                                    }
                                }
                            }.orEmpty()
                            appendLine("- ${title.ifBlank { o.optString("id") }} (${o.optString("object")})")
                            appendLine("  ${o.optString("id")}")
                        }
                    }.ifBlank { "(no results)" }
                }
                "notion_read" -> {
                    val token = ConnectorStore.token(c, "notion")
                    val pageId = a.getString("page_id")
                    val body = get("https://api.notion.com/v1/blocks/$pageId/children?page_size=50", token, "notion")
                    val arr = JSONObject(body).optJSONArray("results") ?: JSONArray()
                    buildString {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            val type = o.optString("type")
                            val rich = o.optJSONObject(type)?.optJSONArray("rich_text")
                            if (rich != null) {
                                for (j in 0 until rich.length()) appendLine(rich.getJSONObject(j).optString("plain_text"))
                            }
                        }
                    }.ifBlank { "(empty page)" }
                }
                "stripe_customers" -> {
                    val token = ConnectorStore.token(c, "stripe")
                    val limit = a.optInt("limit", 10).coerceIn(1, 100)
                    val body = get("https://api.stripe.com/v1/customers?limit=$limit", token, "stripe")
                    val arr = JSONObject(body).optJSONArray("data") ?: JSONArray()
                    buildString {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            appendLine("- ${o.optString("name").ifBlank { o.optString("email") }} · ${o.optString("email")} · ${o.optString("id")}")
                        }
                    }.ifBlank { "(no customers)" }
                }
                "stripe_charges" -> {
                    val token = ConnectorStore.token(c, "stripe")
                    val limit = a.optInt("limit", 10).coerceIn(1, 100)
                    val body = get("https://api.stripe.com/v1/charges?limit=$limit", token, "stripe")
                    val arr = JSONObject(body).optJSONArray("data") ?: JSONArray()
                    buildString {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            appendLine("- ${o.optString("id")} · ${o.optDouble("amount") / 100.0} ${o.optString("currency")} · ${o.optString("status")} · ${o.optString("created")}")
                        }
                    }.ifBlank { "(no charges)" }
                }
                "canva_designs" -> {
                    val token = ConnectorStore.token(c, "canva")
                    val limit = a.optInt("limit", 10).coerceIn(1, 50)
                    val body = get("https://api.canva.com/rest/v1/designs?limit=$limit", token, "canva")
                    val arr = JSONObject(body).optJSONArray("items") ?: JSONArray()
                    buildString {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            appendLine("- ${o.optString("title").ifBlank { o.optString("id") }} · ${o.optString("design_type")}")
                        }
                    }.ifBlank { "(no designs)" }
                }
                "slack_channels" -> {
                    val token = ConnectorStore.token(c, "slack")
                    val body = get("https://slack.com/api/conversations.list?types=public_channel,private_channel&limit=100", token, "slack")
                    val arr = JSONObject(body).optJSONArray("channels") ?: JSONArray()
                    buildString {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            appendLine("- #${o.optString("name")} · ${o.optString("id")} · ${o.optInt("num_members")} members")
                        }
                    }.ifBlank { "(no channels)" }
                }
                "slack_history" -> {
                    val token = ConnectorStore.token(c, "slack")
                    val channel = a.getString("channel")
                    val limit = a.optInt("limit", 20).coerceIn(1, 100)
                    val body = get("https://slack.com/api/conversations.history?channel=$channel&limit=$limit", token, "slack")
                    val arr = JSONObject(body).optJSONArray("messages") ?: JSONArray()
                    buildString {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            appendLine("${o.optString("ts")}: ${o.optString("text").take(500)}")
                        }
                    }.ifBlank { "(no messages)" }
                }
                else -> return@withContext null
            }
        }.getOrElse { "ERROR: ${it.message ?: it.javaClass.simpleName}" }
    }

    private fun get(url: String, token: String, kind: String): String {
        val rb = Request.Builder().url(url).get()
        when (kind) {
            "token" -> rb.header("Authorization", "Bearer $token").header("Accept", "application/vnd.github+json")
            "notion" -> rb.header("Authorization", "Bearer $token").header("Notion-Version", "2022-06-28")
            "stripe" -> rb.header("Authorization", "Bearer $token")
            "canva" -> rb.header("Authorization", "Bearer $token")
            "slack" -> rb.header("Authorization", "Bearer $token")
        }
        http.newCall(rb.build()).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) error("HTTP ${r.code}: ${body.take(300)}")
            return body
        }
    }

    private fun post(url: String, token: String, json: String): String {
        val rb = Request.Builder().url(url)
            .post(json.toRequestBody("application/json".toMediaType()))
            .header("Authorization", "Bearer $token")
            .header("Notion-Version", "2022-06-28")
        http.newCall(rb.build()).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) error("HTTP ${r.code}: ${body.take(300)}")
            return body
        }
    }

    private fun str(d: String) = JSONObject().put("type", "string").put("description", d)
    private fun int(d: String) = JSONObject().put("type", "integer").put("description", d)
    private fun obj(props: Map<String, JSONObject>, required: List<String> = emptyList()) = JSONObject().apply {
        put("type", "object")
        put("properties", JSONObject().apply { props.forEach { (k, v) -> put(k, v) } })
        if (required.isNotEmpty()) put("required", JSONArray(required))
    }
}
