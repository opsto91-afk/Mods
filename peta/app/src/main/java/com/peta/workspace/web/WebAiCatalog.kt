package com.peta.workspace.web

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class WebAiPreset(
    val id: String,
    val name: String,
    val url: String,
    val initials: String,
    val color: Long,
    val custom: Boolean = false,
    val note: String = ""
) {
    fun toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("url", url); put("initials", initials)
        put("color", color); put("custom", custom); put("note", note)
    }
    companion object {
        fun fromJson(o: JSONObject) = WebAiPreset(
            o.optString("id", UUID.randomUUID().toString()), o.optString("name"),
            o.optString("url"), o.optString("initials", "AI"), o.optLong("color", 0xFF888888),
            o.optBoolean("custom"), o.optString("note")
        )
    }
}

object WebAiCatalog {
    val builtIn = listOf(
        WebAiPreset("claude", "Claude", "https://claude.ai/new", "C", 0xFFD97757),
        WebAiPreset("chatgpt", "ChatGPT", "https://chatgpt.com", "G", 0xFF10A37F),
        WebAiPreset("gemini", "Gemini", "https://gemini.google.com/app", "G", 0xFF4C8DFF),
        WebAiPreset("grok", "Grok", "https://grok.com", "X", 0xFFE7E7E7),
        WebAiPreset("deepseek", "DeepSeek", "https://chat.deepseek.com", "D", 0xFF4D6BFE),
        WebAiPreset("qwen", "Qwen", "https://chat.qwen.ai", "Q", 0xFF6B5CE7),
        WebAiPreset("meta", "Meta AI", "https://www.meta.ai", "M", 0xFF0082FB),
        WebAiPreset("arena", "Arena AI", "https://arena.ai", "A", 0xFFB6F09C),
        WebAiPreset("sarvam", "Sarvam AI", "https://indus.sarvam.ai/", "S", 0xFFE85D75),
        WebAiPreset("venice", "Venice AI", "https://venice.ai/chat", "V", 0xFF8B5CF6),
        WebAiPreset("mistral", "Le Chat", "https://chat.mistral.ai/chat", "M", 0xFFFF7000),
        WebAiPreset("perplexity", "Perplexity", "https://www.perplexity.ai", "P", 0xFF20B8CD),
        WebAiPreset("copilot", "Copilot", "https://copilot.microsoft.com", "C", 0xFF7C5CFF),
        WebAiPreset("poe", "Poe", "https://poe.com", "P", 0xFF5B5BD6),
        WebAiPreset("kimi", "Kimi", "https://www.kimi.com", "K", 0xFF2E7CF6),
        WebAiPreset("glm", "Z.ai / GLM", "https://chat.z.ai", "Z", 0xFF2F6BFF)
    )

    private fun file(c: Context) = File(com.peta.workspace.core.PetaPaths.appRoot(c), "web_ai_custom.json")

    fun custom(c: Context): List<WebAiPreset> {
        val f = file(c)
        if (!f.isFile) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            List(arr.length()) { WebAiPreset.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    fun saveCustom(c: Context, list: List<WebAiPreset>) {
        file(c).writeText(JSONArray(list.map { it.toJson() }).toString())
    }

    fun all(c: Context) = builtIn + custom(c)

    fun byId(c: Context, id: String?) = all(c).firstOrNull { it.id == id }

    fun addCustom(c: Context, name: String, url: String): WebAiPreset {
        val cleanUrl = if (url.startsWith("http")) url else "https://$url"
        val initials = name.trim().take(1).uppercase().ifBlank { "AI" }
        val palette = listOf(0xFF4F8CFFL, 0xFF22C55EL, 0xFFF59E0BL, 0xFFEF4444L, 0xFFA855F7L, 0xFF06B6D4L)
        val preset = WebAiPreset(
            id = "custom_" + UUID.randomUUID().toString().take(8),
            name = name.trim().ifBlank { "Custom AI" },
            url = cleanUrl,
            initials = initials,
            color = palette[(custom(c).size) % palette.size],
            custom = true
        )
        saveCustom(c, custom(c) + preset)
        return preset
    }

    fun removeCustom(c: Context, id: String) = saveCustom(c, custom(c).filterNot { it.id == id })
}

/** A named Web AI workspace tab. Multiple of these can be open at once. */
data class WebTab(
    val id: String = UUID.randomUUID().toString(),
    val presetId: String,
    val title: String,
    val url: String,
    val createdAt: Long = System.currentTimeMillis(),
    val pinned: Boolean = false,
    val chatId: String? = null,
    val lastUrl: String? = null,
    // A single HTTPS hostname explicitly approved for this tab, or its original host.
    val approvedHost: String? = null
) {
    val automationHost: String get() = if (approvedHost == null) HttpsHostPolicy.host(url).orEmpty()
        else HttpsHostPolicy.host("https://$approvedHost").orEmpty().takeIf { it == approvedHost.lowercase() }.orEmpty()
}

object WebTabStore {
    private fun file(c: Context) = File(com.peta.workspace.core.PetaPaths.appRoot(c), "web_tabs.json")

    fun list(c: Context): List<WebTab> {
        val f = file(c)
        if (!f.isFile) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            List(arr.length()) {
                val o = arr.getJSONObject(it)
                WebTab(
                    o.optString("id", UUID.randomUUID().toString()),
                    o.optString("presetId"), o.optString("title"), o.optString("url"),
                    o.optLong("createdAt"), o.optBoolean("pinned"),
                    if (o.isNull("chatId")) null else o.optString("chatId").ifBlank { null },
                    if (o.isNull("lastUrl")) null else o.optString("lastUrl").ifBlank { null },
                    if (o.isNull("approvedHost")) null else o.optString("approvedHost").ifBlank { null }
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(c: Context, tabs: List<WebTab>) {
        file(c).writeText(JSONArray(tabs.map { t ->
            JSONObject().apply {
                put("id", t.id); put("presetId", t.presetId); put("title", t.title)
                put("url", t.url); put("createdAt", t.createdAt); put("pinned", t.pinned); put("chatId", t.chatId ?: JSONObject.NULL); put("lastUrl", t.lastUrl ?: JSONObject.NULL); put("approvedHost", t.approvedHost ?: JSONObject.NULL)
            }
        }).toString())
    }
}
