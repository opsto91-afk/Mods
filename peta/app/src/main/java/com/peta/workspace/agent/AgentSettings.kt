package com.peta.workspace.agent

import android.content.Context

enum class AgentPermission(val label: String) { STEP("Step by step"), ASK("Ask every time"), SMART("Smart"), ALL("Allow all") }

data class AgentConfig(val maxSteps: Int = 50, val tokenBudget: Int = 50_000, val timeoutSeconds: Int = 90, val permission: AgentPermission = AgentPermission.SMART)

object AgentSettings {
    private fun prefs(c: Context) = c.getSharedPreferences("agent_settings", Context.MODE_PRIVATE)
    fun load(c: Context): AgentConfig {
        val p = prefs(c)
        return AgentConfig(p.getInt("steps", 50).coerceIn(0, 1000), p.getInt("tokens", 50_000).coerceIn(1000, 2_000_000), p.getInt("timeout", 90).coerceIn(10, 600), runCatching { AgentPermission.valueOf(p.getString("permission", "SMART")!!) }.getOrDefault(AgentPermission.SMART))
    }
    fun save(c: Context, config: AgentConfig) {
        prefs(c).edit().putInt("steps", config.maxSteps.coerceIn(0, 1000)).putInt("tokens", config.tokenBudget.coerceIn(1000, 2_000_000)).putInt("timeout", config.timeoutSeconds.coerceIn(10, 600)).putString("permission", config.permission.name).apply()
    }
    fun alwaysAllowed(c: Context, tool: String) = tool != "delete_file" && prefs(c).getBoolean("allow_$tool", false)
    fun setAlwaysAllowed(c: Context, tool: String) { if (tool != "delete_file") prefs(c).edit().putBoolean("allow_$tool", true).apply() }
}
