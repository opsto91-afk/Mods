package com.peta.workspace.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ApiProtocol { GEMINI_NATIVE, ANTHROPIC_NATIVE, OPENAI_COMPAT }

enum class ToolCallMode(val label: String) {
    NATIVE_AUTO("Native tools + auto fallback"),
    PROMPT_XML("Prompt XML tools")
}

enum class ReasoningEffort(val label: String, val prompt: String) {
    LOW("Fast", "Think briefly and answer directly."),
    MEDIUM("Balanced", "Think step by step, then answer clearly."),
    HIGH("Deep", "Think carefully, verify your reasoning, then answer."),
    MAX("Maximum", "Use deep reasoning. Check assumptions, edge cases and alternatives before answering.")
}

data class AiProviderPreset(
    val id: String,
    val name: String,
    val badge: String,
    val protocol: ApiProtocol,
    val baseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val isLocal: Boolean = false,
    val keyHint: String = "API key",
    val logoKey: String = id
)

val BUILTIN_PROVIDERS: List<AiProviderPreset> = listOf(
    AiProviderPreset("local_builtin", "Local GGUF", "On-device", ApiProtocol.OPENAI_COMPAT, "", "local-model", emptyList(), true, "No key needed"),
    AiProviderPreset("openrouter", "OpenRouter", "All models", ApiProtocol.OPENAI_COMPAT, "https://openrouter.ai/api/v1", "google/gemini-2.5-flash",
        listOf("google/gemini-2.5-flash", "google/gemini-2.5-pro", "anthropic/claude-sonnet-4", "openai/gpt-4.1", "deepseek/deepseek-chat-v3-0324", "qwen/qwen3-coder", "moonshotai/kimi-k2", "z-ai/glm-4.5", "x-ai/grok-3-mini")),
    AiProviderPreset("gemini", "Gemini", "Google", ApiProtocol.GEMINI_NATIVE, "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-flash",
        listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.5-flash-lite", "gemini-2.0-flash"), keyHint = "AIza..."),
    AiProviderPreset("openai", "OpenAI", "GPT", ApiProtocol.OPENAI_COMPAT, "https://api.openai.com/v1", "gpt-4.1",
        listOf("gpt-4.1", "gpt-4.1-mini", "gpt-4o", "gpt-4o-mini", "o4-mini", "o3"), keyHint = "sk-..."),
    AiProviderPreset("anthropic", "Claude", "Anthropic", ApiProtocol.ANTHROPIC_NATIVE, "https://api.anthropic.com/v1", "claude-sonnet-4-20250514",
        listOf("claude-sonnet-4-20250514", "claude-opus-4-20250514", "claude-3-7-sonnet-latest", "claude-3-5-haiku-latest"), keyHint = "sk-ant-..."),
    AiProviderPreset("deepseek", "DeepSeek", "Low cost", ApiProtocol.OPENAI_COMPAT, "https://api.deepseek.com/v1", "deepseek-chat",
        listOf("deepseek-chat", "deepseek-reasoner"), keyHint = "sk-..."),
    AiProviderPreset("xai", "Grok", "xAI", ApiProtocol.OPENAI_COMPAT, "https://api.x.ai/v1", "grok-3-mini",
        listOf("grok-3", "grok-3-mini", "grok-4"), keyHint = "xai-..."),
    AiProviderPreset("groq", "Groq", "Fast", ApiProtocol.OPENAI_COMPAT, "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile",
        listOf("llama-3.3-70b-versatile", "moonshotai/kimi-k2-instruct", "qwen/qwen3-32b"), keyHint = "gsk_..."),
    AiProviderPreset("qwen", "Qwen", "Alibaba", ApiProtocol.OPENAI_COMPAT, "https://dashscope-intl.aliyuncs.com/compatible-mode/v1", "qwen-plus",
        listOf("qwen-plus", "qwen-max", "qwen-turbo", "qwen3-coder-plus"), keyHint = "DashScope key"),
    AiProviderPreset("kimi", "Kimi", "Moonshot", ApiProtocol.OPENAI_COMPAT, "https://api.moonshot.ai/v1", "kimi-k2-0711-preview",
        listOf("kimi-k2-0711-preview", "moonshot-v1-8k", "moonshot-v1-32k", "moonshot-v1-128k"), keyHint = "Moonshot key"),
    AiProviderPreset("glm", "GLM", "Zhipu", ApiProtocol.OPENAI_COMPAT, "https://open.bigmodel.cn/api/paas/v4", "glm-4.5",
        listOf("glm-4.5", "glm-4.5-air", "glm-4-plus"), keyHint = "Zhipu key"),
    AiProviderPreset("mistral", "Mistral", "Codestral", ApiProtocol.OPENAI_COMPAT, "https://api.mistral.ai/v1", "mistral-large-latest",
        listOf("mistral-large-latest", "codestral-latest", "devstral-small-latest"), keyHint = "Mistral key"),
    AiProviderPreset("local_llamacpp", "llama.cpp", "Local server", ApiProtocol.OPENAI_COMPAT, "http://127.0.0.1:8080/v1", "local-model",
        listOf("local-model"), true, "Optional"),
    AiProviderPreset("local_ollama", "Ollama", "Local / LAN", ApiProtocol.OPENAI_COMPAT, "http://127.0.0.1:11434/v1", "qwen2.5-coder:7b",
        listOf("qwen2.5-coder:7b", "qwen3:8b", "llama3.1:8b", "deepseek-r1:8b"), true, "Optional"),
    AiProviderPreset("local_lmstudio", "LM Studio", "Local / LAN", ApiProtocol.OPENAI_COMPAT, "http://127.0.0.1:1234/v1", "local-model",
        listOf("local-model"), true, "Optional"),
    AiProviderPreset("custom_openai", "Custom API", "OpenAI compatible", ApiProtocol.OPENAI_COMPAT, "https://api.openai.com/v1", "gpt-4o-mini",
        emptyList(), false, "Bearer key (optional)")
)

data class ActiveAiSettings(
    val providerId: String = "openrouter",
    val protocol: ApiProtocol = ApiProtocol.OPENAI_COMPAT,
    val baseUrl: String = "https://openrouter.ai/api/v1",
    val apiKey: String = "",
    val model: String = "google/gemini-2.5-flash",
    val toolCallMode: ToolCallMode = ToolCallMode.NATIVE_AUTO,
    val maxAgentSteps: Int = 15,
    val temperature: Float = 0.3f,
    val autoStopMcAfterLoop: Boolean = false,
    val customPrompt: String = "",
    val effort: ReasoningEffort = ReasoningEffort.MEDIUM
) {
    val preset: AiProviderPreset
        get() = BUILTIN_PROVIDERS.firstOrNull { it.id == providerId }
            ?: BUILTIN_PROVIDERS.first { it.id == "custom_openai" }
}

object AiSettingsStore {
    private const val PREFS = "peta_ai_settings"

    fun load(context: Context): ActiveAiSettings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val pid = p.getString("active_provider", "openrouter") ?: "openrouter"
        return loadForProvider(context, pid)
    }

    fun loadForProvider(context: Context, pid: String): ActiveAiSettings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val preset = BUILTIN_PROVIDERS.firstOrNull { it.id == pid } ?: BUILTIN_PROVIDERS[1]
        val baseUrl = p.getString("url_$pid", preset.baseUrl)?.ifBlank { preset.baseUrl } ?: preset.baseUrl
        val key = SecureApiKeys.migrate(context, pid)
        val model = p.getString("model_$pid", preset.defaultModel)?.ifBlank { preset.defaultModel } ?: preset.defaultModel
        val tcMode = runCatching { ToolCallMode.valueOf(p.getString("tool_mode_$pid", "NATIVE_AUTO") ?: "NATIVE_AUTO") }
            .getOrDefault(ToolCallMode.NATIVE_AUTO)
        val effort = runCatching { ReasoningEffort.valueOf(p.getString("effort_$pid", "MEDIUM") ?: "MEDIUM") }
            .getOrDefault(ReasoningEffort.MEDIUM)
        return ActiveAiSettings(
            providerId = preset.id, protocol = preset.protocol,
            baseUrl = baseUrl.trim().trimEnd('/'), apiKey = key.trim(), model = model.trim(),
            toolCallMode = tcMode,
            maxAgentSteps = p.getInt("max_steps", 15).coerceIn(1, 60),
            temperature = p.getFloat("temperature", 0.3f).coerceIn(0f, 2f),
            customPrompt = p.getString("custom_prompt", "") ?: "",
            effort = effort
        )
    }

    fun save(context: Context, s: ActiveAiSettings) {
        val pid = s.providerId
        SecureApiKeys.put(context, pid, s.apiKey.trim())
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("active_provider", pid)
            .putString("url_$pid", s.baseUrl.trim().trimEnd('/'))
            .remove("key_$pid")
            .putString("model_$pid", s.model.trim())
            .putString("tool_mode_$pid", s.toolCallMode.name)
            .putString("effort_$pid", s.effort.name)
            .putInt("max_steps", s.maxAgentSteps.coerceIn(1, 60))
            .putFloat("temperature", s.temperature.coerceIn(0f, 2f))
            .putString("custom_prompt", s.customPrompt)
            .apply()
    }

    fun selectProvider(context: Context, providerId: String): ActiveAiSettings {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("active_provider", providerId).apply()
        return load(context)
    }

    fun hasKeySaved(context: Context, providerId: String): Boolean = SecureApiKeys.migrate(context, providerId).isNotBlank()

    fun configuredProviders(context: Context): List<AiProviderPreset> = BUILTIN_PROVIDERS.filter { p ->
        p.isLocal || p.id == "custom_openai" || hasKeySaved(context, p.id)
    }
}

data class ToolSchema(val name: String, val description: String, val parametersJson: JSONObject)

sealed class AgentTurnItem {
    data class User(val text: String) : AgentTurnItem()
    data class Assistant(val text: String, val toolCalls: List<ToolCallSpec> = emptyList(), val rawGeminiParts: JSONArray? = null) : AgentTurnItem()
    data class ToolResult(val callId: String, val toolName: String, val output: String) : AgentTurnItem()
}

data class ModelResponse(val text: String, val toolCalls: List<ToolCallSpec>, val rawGeminiParts: JSONArray? = null, val totalTokens: Long? = null)

data class ToolCallSpec(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val args: JSONObject,
    val thoughtSignature: String? = null
)
