package com.peta.workspace.ai

import org.json.JSONObject

/** Strictly accepts a complete JSON action from the model, and only registered tools. */
object JsonActionParser {
    fun parse(text: String, allowed: Set<String>): ToolCallSpec? {
        val trimmed = text.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
        return runCatching {
            val obj = JSONObject(trimmed)
            val name = obj.optString("tool")
            if (name !in allowed) return null
            val args = obj.optJSONObject("args") ?: return null
            if (obj.length() != 2) return null
            ToolCallSpec(name = name, args = args)
        }.getOrNull()
    }
}
