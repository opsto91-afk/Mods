package com.peta.workspace.ai

import org.json.JSONObject

/** Parse complete JSON actions. The engine must reject names outside its live registry. */
object JsonActionParser {
    fun parse(text: String, allowed: Set<String>): ToolCallSpec? {
        val trimmed = text.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
        return runCatching {
            val obj = JSONObject(trimmed)
            val name = obj.optString("tool")
            if (name !in allowed && !name.matches(Regex("[A-Za-z_][A-Za-z0-9_]{0,63}"))) return null
            val args = obj.optJSONObject("args") ?: return null
            if (obj.length() != 2) return null
            ToolCallSpec(name = name, args = args)
        }.getOrNull()
    }
}
