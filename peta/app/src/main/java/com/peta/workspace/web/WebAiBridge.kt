package com.peta.workspace.web

import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Two-way bridge between the API chat agent and open Web AI tabs.
 * The Web AI screen registers its WebView here; agent tools then inject
 * JavaScript to type a prompt, press send, wait for the answer and read it back.
 */
object WebAiBridge {
    private val views = ConcurrentHashMap<String, WebView>()

    fun register(tabId: String, webView: WebView) {
        views[tabId] = webView
    }

    fun unregister(tabId: String) {
        views.remove(tabId)
    }

    fun isOpen(tabId: String): Boolean = views.containsKey(tabId)

    fun retainOnly(ids: Set<String>) {
        views.keys.retainAll(ids)
    }

    private suspend fun eval(webView: WebView, js: String): String = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            webView.post {
                webView.evaluateJavascript(js) { result ->
                    if (cont.isActive) cont.resume(result ?: "")
                }
            }
        }
    }

    private val SNAPSHOT_JS = """
        (function(){
          var selectors = '[data-message-author-role="assistant"], [data-testid="assistant-message"], model-response, .model-response-text, [data-is-streaming], [class*="assistant-message"]';
          var els = document.querySelectorAll(selectors);
          var texts = Array.from(els).map(function(e){return (e.innerText || '').trim();}).filter(Boolean);
          var stop = !!document.querySelector('button[aria-label*="Stop" i], button[data-testid*="stop" i]');
          var body = (document.body ? document.body.innerText : '').trim();
          return JSON.stringify({ stop: stop, all: texts.join('\n---\n').slice(-16000), tail: body.slice(-8000) });
        })()
    """.trimIndent()

    private fun sendJs(prompt: String): String {
        val quoted = JSONObject.quote(prompt)
        return """
        (function(){
          var prompt = $quoted;
          var input = document.querySelector('textarea:not([disabled])')
            || document.querySelector('[contenteditable="true"]')
            || document.querySelector('input[type="text"]:not([disabled])');
          if(!input) return 'NO_INPUT';
          input.focus();
          if(input.isContentEditable){
            document.execCommand('selectAll', false, null);
            document.execCommand('insertText', false, prompt);
          } else {
            var proto = input.tagName === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
            var desc = Object.getOwnPropertyDescriptor(proto, 'value');
            if(desc && desc.set) desc.set.call(input, prompt); else input.value = prompt;
            input.dispatchEvent(new Event('input', {bubbles:true}));
            input.dispatchEvent(new Event('change', {bubbles:true}));
          }
          var btn = document.querySelector('button[type="submit"]:not([disabled])')
            || document.querySelector('button[aria-label*="Send" i]:not([disabled])')
            || document.querySelector('button[data-testid="send-button"]:not([disabled])');
          if(btn){ btn.click(); return 'SENT'; }
          input.dispatchEvent(new KeyboardEvent('keydown', {key:'Enter', code:'Enter', keyCode:13, which:13, bubbles:true}));
          return 'ENTER';
        })()
        """.trimIndent()
    }

    private fun parseSnapshot(raw: String): Triple<Boolean, String, String> {
        return runCatching {
            val decoded = JSONArray("[$raw]").getString(0)
            val o = JSONObject(decoded)
            Triple(o.optBoolean("stop"), o.optString("all"), o.optString("tail"))
        }.getOrDefault(Triple(false, "", ""))
    }

    /** Read the current visible page text of an open tab. */
    suspend fun readPage(tabId: String): String {
        val wv = views[tabId] ?: return "ERROR: Web AI tab is not open. Open the Web AI tab first and log in."
        val (_, _, tail) = parseSnapshot(eval(wv, SNAPSHOT_JS))
        return tail.ifBlank { "ERROR: could not read page" }
    }

    /**
     * Send [prompt] into the Web AI tab, wait for the answer to finish
     * streaming, and return the answer text.
     */
    suspend fun ask(tabId: String, prompt: String, timeoutMs: Long = 120_000): String {
        val wv = views[tabId]
            ?: return "ERROR: Web AI tab is not open. Open the Web AI tab first and log in, then ask again."
        val before = parseSnapshot(eval(wv, SNAPSHOT_JS)).second
        val status = eval(wv, sendJs(prompt)).trim().trim('"')
        if (status == "NO_INPUT") {
            return "ERROR: no message box found on this page. The tab may not be logged in or may show a captcha. Open the tab and check."
        }
        val deadline = System.currentTimeMillis() + timeoutMs
        var lastAll = ""
        var stableCount = 0
        var sawChange = false
        var completed = false
        while (System.currentTimeMillis() < deadline) {
            delay(2000)
            val (stop, all, tail) = parseSnapshot(eval(wv, SNAPSHOT_JS))
            val lower = tail.lowercase()
            if (listOf("captcha", "verify you are human", "rate limit", "usage limit", "too many requests").any { lower.contains(it) })
                return "ERROR: Web AI needs attention (captcha or limit). Open the tab or switch provider."
            val current = all
            if (current.isNotBlank() && current != before) sawChange = true
            if (sawChange && current == lastAll) {
                stableCount++
                if (stableCount >= 2 && !stop) { completed = true; break }
            } else {
                stableCount = 0
            }
            lastAll = current
        }
        val answer = lastAll.trim()
        return when {
            !completed || answer.isBlank() -> "ERROR: could not reliably detect an answer before timeout. Check the tab or switch provider."
            answer == before -> "ERROR: the Web AI did not answer. Check the tab for login or captcha."
            else -> answer.removePrefix(before).removePrefix("\n---\n").trim().take(16_000)
        }
    }
}
