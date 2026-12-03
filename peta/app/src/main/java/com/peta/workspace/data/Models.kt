package com.peta.workspace.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class Role { USER, ASSISTANT, SYSTEM }

data class Attachment(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val mimeType: String,
    val path: String,
    val size: Long = 0
) {
    fun toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("mimeType", mimeType)
        put("path", path); put("size", size)
    }
    companion object {
        fun fromJson(o: JSONObject) = Attachment(
            o.optString("id", UUID.randomUUID().toString()),
            o.optString("name"), o.optString("mimeType"),
            o.optString("path"), o.optLong("size")
        )
    }
}

data class Message(
    val id: String = UUID.randomUUID().toString(),
    val role: Role,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
    val modelTag: String = "",
    val attachments: List<Attachment> = emptyList(),
    val toolCalls: List<ToolActivity> = emptyList(),
    val liked: Boolean? = null,
    val bookmarked: Boolean = false,
    val webSource: String? = null
) {
    fun toJson() = JSONObject().apply {
        put("id", id); put("role", role.name); put("text", text)
        put("createdAt", createdAt); put("modelTag", modelTag)
        put("attachments", JSONArray(attachments.map { it.toJson() }))
        put("toolCalls", JSONArray(toolCalls.map { it.toJson() }))
        put("liked", liked ?: JSONObject.NULL); put("bookmarked", bookmarked)
        put("webSource", webSource ?: JSONObject.NULL)
    }
    companion object {
        fun fromJson(o: JSONObject): Message {
            val at = o.optJSONArray("attachments")
            val tc = o.optJSONArray("toolCalls")
            return Message(
                id = o.optString("id", UUID.randomUUID().toString()),
                role = runCatching { Role.valueOf(o.optString("role", "USER")) }.getOrDefault(Role.USER),
                text = o.optString("text"),
                createdAt = o.optLong("createdAt"),
                modelTag = o.optString("modelTag"),
                attachments = if (at == null) emptyList() else List(at.length()) { Attachment.fromJson(at.getJSONObject(it)) },
                toolCalls = if (tc == null) emptyList() else List(tc.length()) { ToolActivity.fromJson(tc.getJSONObject(it)) },
                liked = if (o.has("liked") && !o.isNull("liked")) o.optBoolean("liked") else null,
                bookmarked = o.optBoolean("bookmarked"),
                webSource = if (o.has("webSource") && !o.isNull("webSource")) o.optString("webSource") else null
            )
        }
    }
}

data class ToolActivity(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val summary: String,
    val output: String = "",
    val running: Boolean = false,
    val error: Boolean = false,
    val durationMs: Long = 0,
    val step: Int = 0
) {
    fun toJson() = JSONObject().apply {
        put("step", step)
        put("id", id); put("name", name); put("summary", summary)
        put("output", output.take(8000)); put("error", error); put("durationMs", durationMs)
    }
    companion object {
        fun fromJson(o: JSONObject) = ToolActivity(
            o.optString("id", UUID.randomUUID().toString()), o.optString("name"),
            o.optString("summary"), o.optString("output"), false,
            o.optBoolean("error"), o.optLong("durationMs"), o.optInt("step")
        )
    }
}

data class Chat(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New chat",
    val projectId: String? = null,
    val modelId: String = "",
    val webPresetId: String? = null,
    val webTabId: String? = null,
    val directWebTabId: String? = null,
    val agentMode: Boolean = false,
    val mode: ChatMode = ChatMode.API,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<Message> = emptyList()
) {
    fun toJson() = JSONObject().apply {
        put("id", id); put("title", title); put("projectId", projectId ?: JSONObject.NULL)
        put("modelId", modelId); put("webPresetId", webPresetId ?: JSONObject.NULL)
        put("webTabId", webTabId ?: JSONObject.NULL)
        put("directWebTabId", directWebTabId ?: JSONObject.NULL)
        put("agentMode", agentMode)
        put("mode", mode.name); put("createdAt", createdAt); put("updatedAt", updatedAt)
        put("messages", JSONArray(messages.map { it.toJson() }))
    }
    companion object {
        fun fromJson(o: JSONObject): Chat {
            val arr = o.optJSONArray("messages")
            return Chat(
                id = o.optString("id", UUID.randomUUID().toString()),
                title = o.optString("title", "New chat"),
                projectId = if (o.has("projectId") && !o.isNull("projectId")) o.optString("projectId") else null,
                modelId = o.optString("modelId"),
                webPresetId = if (o.has("webPresetId") && !o.isNull("webPresetId")) o.optString("webPresetId") else null,
                webTabId = if (o.has("webTabId") && !o.isNull("webTabId")) o.optString("webTabId") else null,
                directWebTabId = if (o.has("directWebTabId") && !o.isNull("directWebTabId")) o.optString("directWebTabId") else null,
                agentMode = o.optBoolean("agentMode", false),
                mode = runCatching { ChatMode.valueOf(o.optString("mode", "API")) }.getOrDefault(ChatMode.API),
                createdAt = o.optLong("createdAt"), updatedAt = o.optLong("updatedAt"),
                messages = if (arr == null) emptyList() else List(arr.length()) { Message.fromJson(arr.getJSONObject(it)) }
            )
        }
    }
}

enum class ChatMode { API, WEB, LOCAL }

data class Project(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val folderPath: String,
    val instructions: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val color: Long = 0xFFFFFFFF
) {
    fun toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("folderPath", folderPath)
        put("instructions", instructions); put("createdAt", createdAt); put("color", color)
    }
    companion object {
        fun fromJson(o: JSONObject) = Project(
            o.optString("id", UUID.randomUUID().toString()), o.optString("name"),
            o.optString("folderPath"), o.optString("instructions"),
            o.optLong("createdAt"), o.optLong("color", 0xFFFFFFFF)
        )
    }
}

data class ScheduledTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val prompt: String,
    val runAtMs: Long,
    val repeatMinutes: Int = 0,
    val chatId: String? = null,
    val modelId: String = "",
    val enabled: Boolean = true,
    val maxLoops: Int = 1
) {
    fun toJson() = JSONObject().apply {
        put("id", id); put("title", title); put("prompt", prompt); put("runAtMs", runAtMs)
        put("repeatMinutes", repeatMinutes); put("chatId", chatId ?: JSONObject.NULL)
        put("modelId", modelId); put("enabled", enabled); put("maxLoops", maxLoops)
    }
    companion object {
        fun fromJson(o: JSONObject) = ScheduledTask(
            o.optString("id", UUID.randomUUID().toString()), o.optString("title"),
            o.optString("prompt"), o.optLong("runAtMs"), o.optInt("repeatMinutes"),
            if (o.has("chatId") && !o.isNull("chatId")) o.optString("chatId") else null,
            o.optString("modelId"), o.optBoolean("enabled", true), o.optInt("maxLoops", 1)
        )
    }
}

data class InboxItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val body: String,
    val createdAt: Long = System.currentTimeMillis(),
    val read: Boolean = false,
    val kind: String = "info",
    val actionLabel: String? = null,
    val actionData: String? = null
) {
    fun toJson() = JSONObject().apply {
        put("id", id); put("title", title); put("body", body); put("createdAt", createdAt)
        put("read", read); put("kind", kind)
        put("actionLabel", actionLabel ?: JSONObject.NULL)
        put("actionData", actionData ?: JSONObject.NULL)
    }
    companion object {
        fun fromJson(o: JSONObject) = InboxItem(
            o.optString("id", UUID.randomUUID().toString()), o.optString("title"),
            o.optString("body"), o.optLong("createdAt"), o.optBoolean("read"), o.optString("kind", "info"),
            if (o.has("actionLabel") && !o.isNull("actionLabel")) o.optString("actionLabel") else null,
            if (o.has("actionData") && !o.isNull("actionData")) o.optString("actionData") else null
        )
    }
}
