package com.orch.deepseek

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class UiMode { SPLASH, NEEDS_LOGIN, CHAT }

/** What the WebView reported about the page. */
enum class WebState { LOADING, NOT_LOGGED_IN, READY, NOT_LOGGED_IN_OR_BROKEN }

data class Msg(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val streaming: Boolean = false,
    val time: Long = System.currentTimeMillis()
) {
    fun copyWith(text: String, streaming: Boolean) = copy(text = text, streaming = streaming)
}

/**
 * All UI state. Held by MainActivity (not a ViewModel) so the WebView bridge,
 * which lives in the Activity, can update it directly on the main thread.
 */
object ChatStore {
    val messages = mutableStateListOf<Msg>()
    var streamingText by mutableStateOf("")
    var busy by mutableStateOf(false)          // AI is answering
    var webReady by mutableStateOf(false)      // page has an input box
    var mode by mutableStateOf(UiMode.SPLASH)
    var health by mutableStateOf("starting…")
    var lastError by mutableStateOf<String?>(null)
    var toast by mutableStateOf<String?>(null)
    private var nextId = 1L

    fun addUser(text: String): Msg {
        val m = Msg(nextId++, true, text)
        messages.add(m)
        return m
    }

    fun addAssistant(text: String): Msg {
        val m = Msg(nextId++, false, text)
        messages.add(m)
        return m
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

    fun reset() {
        clearChat()
        webReady = false
        mode = UiMode.SPLASH
        health = "starting…"
    }
}
