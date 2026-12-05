package com.orch.deepseek

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class UiMode { SPLASH, NEEDS_LOGIN, READY, CHAT }

data class Msg(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val streaming: Boolean = false
)

/** All UI state, owned by MainActivity so the JS bridge can write to it directly. */
object ChatStore {
    val messages = mutableStateListOf<Msg>()
    val logs = mutableStateListOf<String>()

    var streamingText by mutableStateOf("")
    var busy by mutableStateOf(false)
    var webReady by mutableStateOf(false)
    var mode by mutableStateOf(UiMode.SPLASH)
    var health by mutableStateOf("starting…")
    var lastError by mutableStateOf<String?>(null)
    var toast by mutableStateOf<String?>(null)
    var showWeb by mutableStateOf(true)       // true = the real site is on screen
    var logOpen by mutableStateOf(false)
    var pageLoads by mutableStateOf(0)

    private var nextId = 1L

    fun log(s: String) {
        val t = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        logs.add("$t  $s")
        if (logs.size > 300) logs.removeAt(0)
    }

    fun addUser(text: String) {
        messages.add(Msg(nextId++, true, text))
    }

    fun addAssistant(text: String) {
        messages.add(Msg(nextId++, false, text))
    }

    fun startStreaming() {
        streamingText = ""
        busy = true
    }

    fun updateStream(text: String) {
        streamingText = text
        busy = true
    }

    fun finishStream(text: String) {
        streamingText = ""
        busy = false
        if (text.isNotBlank()) addAssistant(text)
    }

    fun clearChat() {
        messages.clear()
        streamingText = ""
        busy = false
        lastError = null
    }

    /** New chat: keep the page, just wipe our bubbles and start a fresh thread on the site. */
    fun softNewChat() {
        clearChat()
        logs.clear()
        log("new chat")
    }
}
