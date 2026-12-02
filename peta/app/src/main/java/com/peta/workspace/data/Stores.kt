package com.peta.workspace.data

import android.content.Context
import com.peta.workspace.core.PetaPaths
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private fun readArray(file: File): JSONArray =
    if (file.isFile) runCatching { JSONArray(file.readText()) }.getOrDefault(JSONArray()) else JSONArray()

private fun writeArray(file: File, arr: JSONArray) {
    file.parentFile?.mkdirs()
    file.writeText(arr.toString())
}

object ChatStore {
    private fun dir(c: Context) = PetaPaths.chatsDir(c)
    fun list(c: Context): List<Chat> = dir(c).listFiles().orEmpty()
        .filter { it.extension == "json" }
        .mapNotNull { runCatching { Chat.fromJson(JSONObject(it.readText())) }.getOrNull() }
        .sortedByDescending { it.updatedAt }

    fun get(c: Context, id: String): Chat? =
        runCatching { Chat.fromJson(JSONObject(File(dir(c), "$id.json").readText())) }.getOrNull()

    fun save(c: Context, chat: Chat): Chat {
        val updated = chat.copy(updatedAt = System.currentTimeMillis())
        File(dir(c), "${chat.id}.json").writeText(updated.toJson().toString())
        return updated
    }

    fun delete(c: Context, id: String) { File(dir(c), "$id.json").delete() }

    fun newChat(c: Context, mode: ChatMode = ChatMode.API, modelId: String = "", projectId: String? = null, webPresetId: String? = null): Chat {
        val chat = Chat(mode = mode, modelId = modelId, projectId = projectId, webPresetId = webPresetId)
        return save(c, chat)
    }

    fun rename(c: Context, id: String, title: String) {
        get(c, id)?.let { save(c, it.copy(title = title)) }
    }
}

object ProjectStore {
    private fun file(c: Context) = File(PetaPaths.appRoot(c), "projects.json")
    fun list(c: Context): List<Project> {
        val arr = readArray(file(c))
        return List(arr.length()) { Project.fromJson(arr.getJSONObject(it)) }.sortedByDescending { it.createdAt }
    }
    fun saveAll(c: Context, items: List<Project>) = writeArray(file(c), JSONArray(items.map { it.toJson() }))
    fun add(c: Context, p: Project) = saveAll(c, list(c) + p)
    fun update(c: Context, p: Project) = saveAll(c, list(c).map { if (it.id == p.id) p else it })
    fun delete(c: Context, id: String) = saveAll(c, list(c).filterNot { it.id == id })
}

object ScheduleStore {
    private fun file(c: Context) = File(PetaPaths.appRoot(c), "schedules.json")
    fun list(c: Context): List<ScheduledTask> {
        val arr = readArray(file(c))
        return List(arr.length()) { ScheduledTask.fromJson(arr.getJSONObject(it)) }.sortedBy { it.runAtMs }
    }
    fun saveAll(c: Context, items: List<ScheduledTask>) = writeArray(file(c), JSONArray(items.map { it.toJson() }))
    fun add(c: Context, t: ScheduledTask) = saveAll(c, list(c) + t)
    fun delete(c: Context, id: String) = saveAll(c, list(c).filterNot { it.id == id })
    fun update(c: Context, t: ScheduledTask) = saveAll(c, list(c).map { if (it.id == t.id) t else it })
}

object InboxStore {
    private fun file(c: Context) = File(PetaPaths.appRoot(c), "inbox.json")
    fun list(c: Context): List<InboxItem> {
        val arr = readArray(file(c))
        return List(arr.length()) { InboxItem.fromJson(arr.getJSONObject(it)) }.sortedByDescending { it.createdAt }
    }
    fun saveAll(c: Context, items: List<InboxItem>) = writeArray(file(c), JSONArray(items.map { it.toJson() }))
    fun add(c: Context, i: InboxItem) = saveAll(c, listOf(i) + list(c))
    fun markRead(c: Context, id: String) = saveAll(c, list(c).map { if (it.id == id) it.copy(read = true) else it })
    fun unreadCount(c: Context) = list(c).count { !it.read }
}

object SettingsStore {
    private const val PREFS = "peta_settings"
    private fun p(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var onboardingDone: Boolean
        get() = false
        set(_) {}

    fun isOnboarded(c: Context) = p(c).getBoolean("onboarded", false)
    fun setOnboarded(c: Context, v: Boolean) = p(c).edit().putBoolean("onboarded", v).apply()

    fun managerModelId(c: Context) = p(c).getString("manager_model", "") ?: ""
    fun setManagerModel(c: Context, id: String) = p(c).edit().putString("manager_model", id).apply()

    fun themeMode(c: Context) = p(c).getString("theme", "dark") ?: "dark"
    fun setTheme(c: Context, v: String) = p(c).edit().putString("theme", v).apply()

    fun sendWithEnter(c: Context) = p(c).getBoolean("enter_send", false)
    fun setSendWithEnter(c: Context, v: Boolean) = p(c).edit().putBoolean("enter_send", v).apply()

    fun haptics(c: Context) = p(c).getBoolean("haptics", true)
    fun setHaptics(c: Context, v: Boolean) = p(c).edit().putBoolean("haptics", v).apply()

    fun agentMaxSteps(c: Context) = p(c).getInt("max_steps", 15)
    fun setAgentMaxSteps(c: Context, v: Int) = p(c).edit().putInt("max_steps", v.coerceIn(1, 60)).apply()

    fun agentAutoApprove(c: Context) = p(c).getBoolean("auto_approve", false)
    fun setAgentAutoApprove(c: Context, v: Boolean) = p(c).edit().putBoolean("auto_approve", v).apply()

    fun keepScreenOn(c: Context) = p(c).getBoolean("keep_on", false)
    fun setKeepScreenOn(c: Context, v: Boolean) = p(c).edit().putBoolean("keep_on", v).apply()

    fun bgAutomation(c: Context) = p(c).getBoolean("bg_automation", true)
    fun setBgAutomation(c: Context, v: Boolean) = p(c).edit().putBoolean("bg_automation", v).apply()

    fun userLanguage(c: Context) = p(c).getString("language", "auto") ?: "auto"
    fun setUserLanguage(c: Context, v: String) = p(c).edit().putString("language", v).apply()

    fun customInstructions(c: Context) = p(c).getString("custom_instructions", "") ?: ""
    fun setCustomInstructions(c: Context, v: String) = p(c).edit().putString("custom_instructions", v).apply()
}
