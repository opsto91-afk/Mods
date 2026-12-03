package com.peta.workspace.web

import android.webkit.WebView
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/** WebViews belong to the activity and remain mounted while chat is open. */
object WebAiBridge {
    private val views = ConcurrentHashMap<String, WebView>()
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val lastSend = ConcurrentHashMap<String, Pair<String, Long>>()
    private data class PendingUpload(val uri: Uri, val expectedHost: String, val delivered: CompletableDeferred<Boolean>)
    private val pendingUploads = ConcurrentHashMap<String, PendingUpload>()

    /** Called only by the worker WebChromeClient, on the main thread. */
    fun handleFileChooser(tabId: String, view: WebView?, callback: ValueCallback<Array<Uri>>?, params: WebChromeClient.FileChooserParams?): Boolean {
        val pending = pendingUploads.remove(tabId) ?: return false
        val host = view?.url?.let { Uri.parse(it) }
        val safe = view === views[tabId] && host?.scheme.equals("https", true) && host?.host.equals(pending.expectedHost, true) && params?.mode == WebChromeClient.FileChooserParams.MODE_OPEN && callback != null
        callback?.onReceiveValue(if (safe) arrayOf(pending.uri) else null)
        pending.delivered.complete(safe)
        return true
    }

    fun register(tabId: String, webView: WebView) { views[tabId] = webView }
    fun unregister(tabId: String, webView: WebView? = null) {
        if (webView == null) views.remove(tabId) else views.remove(tabId, webView)
    }
    fun isOpen(tabId: String) = views.containsKey(tabId)
    fun retainOnly(ids: Set<String>) { views.keys.retainAll(ids) }

    private suspend fun eval(view: WebView, js: String): String = withTimeout(12_000) {
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                // Already on the main thread: View.post on a detached view can wait forever.
                view.evaluateJavascript(js) { if (cont.isActive) cont.resume(it ?: "null") }
            }
        }
    }

    // Prefer assistant-specific nodes. Never treat the whole page or the user's prompt as an answer.
    private val snapshotJs = """
        (function(){
          var body = document.body ? (document.body.innerText || '') : '';
          var url = location.href.toLowerCase();
          var login = !!document.querySelector('input[type=password]') || /\/(sign[_-]?in|login)([/?#]|${'$'})/.test(url);
          var blocked = /captcha|verify you are human|rate limit|usage limit|message limit|too many requests/i.test(body);
          var selector = '.ds-message .ds-markdown, [data-message-author-role="assistant"], [data-message-role="assistant"], [data-role="assistant"], [data-testid="assistant-message"], model-response, .model-response-text, [class*="assistant-message"], .font-claude-response';
          var nodes = Array.from(document.querySelectorAll(selector)).filter(function(e){
            return !e.closest('.ds-think-content, [data-testid="user-message"], [data-role="user"]') && !e.querySelector(selector);
          });
          var answers = nodes.map(function(e){return (e.innerText || '').trim();}).filter(Boolean);
          var stop = !!document.querySelector('button[aria-label*="stop" i], button[data-testid*="stop" i], [role="button"][aria-label*="stop" i], [data-is-streaming="true"]');
          return JSON.stringify({login:login, blocked:blocked, stop:stop, ready:!!document.querySelector('textarea:not([disabled]), [contenteditable="true"]'), answers:answers});
        })()
    """.trimIndent()

    private fun insertJs(prompt: String): String = """
        (function(){
          if (document.querySelector('input[type=password]') || /\/(sign[_-]?in|login)([/?#]|${'$'})/i.test(location.href)) return 'LOGIN';
          var input = document.querySelector('textarea:not([disabled])') || document.querySelector('[contenteditable="true"][role="textbox"]') || document.querySelector('[contenteditable="true"]');
          if (!input) return 'NO_INPUT';
          input.focus();
          var text = ${JSONObject.quote(prompt)};
          if (input.isContentEditable) {
            document.execCommand('selectAll', false, null);
            document.execCommand('insertText', false, text);
            input.dispatchEvent(new Event('input', {bubbles:true}));
          } else {
            var setter = Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value').set;
            setter.call(input, text);
            input.dispatchEvent(new Event('input', {bubbles:true}));
            input.dispatchEvent(new Event('change', {bubbles:true}));
          }
          return 'INSERTED';
        })()
    """.trimIndent()

    private val sendJs = """
        (function(){
          var input = document.querySelector('textarea:not([disabled])') || document.querySelector('[contenteditable="true"][role="textbox"]') || document.querySelector('[contenteditable="true"]');
          if (!input) return 'NO_INPUT';
          var button = document.querySelector('button[type="submit"]:not([disabled]), button[aria-label*="send" i]:not([disabled]), button[data-testid*="send" i]:not([disabled]), [role="button"].ds-button--primary.ds-button--circle:not(.ds-button--disabled)');
          if (button) { button.click(); return 'CLICKED'; }
          input.dispatchEvent(new KeyboardEvent('keydown', {key:'Enter', code:'Enter', keyCode:13, which:13, bubbles:true}));
          return 'ENTER';
        })()
    """.trimIndent()

    private data class Snapshot(val login: Boolean, val blocked: Boolean, val stop: Boolean, val ready: Boolean, val answers: List<String>)
    private fun snapshot(raw: String): Snapshot {
        val json = JSONObject(JSONArray("[$raw]").getString(0))
        val a = json.optJSONArray("answers") ?: JSONArray()
        return Snapshot(json.optBoolean("login"), json.optBoolean("blocked"), json.optBoolean("stop"), json.optBoolean("ready"), List(a.length()) { a.optString(it) })
    }
    private fun decode(raw: String): String = JSONArray("[$raw]").optString(0)
    private fun problem(s: Snapshot): String? = when {
        s.login -> "ERROR: Sign in to this Web AI tab first."
        s.blocked -> "ERROR: Web AI needs attention (captcha or usage limit). Open the tab or switch provider."
        else -> null
    }

    suspend fun status(tabId: String): String {
        val view = views[tabId] ?: return "not loaded"
        return try {
            val state = snapshot(eval(view, snapshotJs))
            when { state.login -> "login required"; state.blocked -> "blocked or limited"; state.ready -> "input available (login not verified)"; else -> "not ready" }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) { "not responding" }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { "unavailable" }
    }

    suspend fun newChat(tabId: String): String {
        val view = views[tabId] ?: return "ERROR: Worker not loaded."
        return locks.getOrPut(tabId) { Mutex() }.withLock {
            try {
                val state = snapshot(eval(view, snapshotJs))
                problem(state)?.let { return@withLock it }
                val result = decode(eval(view, """(function(){
                    var b = document.querySelector('button[aria-label*="new chat" i], a[aria-label*="new chat" i], [data-testid="new-chat-button"]');
                    if (!b) return 'NOT_FOUND'; b.click(); return 'STARTED';
                })()"""))
                if (result == "STARTED") { lastSend.remove(tabId); "New chat requested; check page readiness before sending." } else "ERROR: New chat control not found. Open a new chat manually."
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) { "ERROR: Worker not responding." }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { "ERROR: New chat failed." }
        }
    }

    suspend fun scanPage(tabId: String, expectedHost: String): String {
        val view = views[tabId] ?: return "ERROR: Worker not loaded."
        if (expectedHost.isBlank()) return "ERROR: Worker host unavailable."
        return try {
            val raw = decode(eval(view, guardHost(PageReaderEngine.scanJs, expectedHost)))
            if (raw == "ORIGIN_CHANGED") "ERROR: Worker navigated away from its approved HTTPS host." else org.json.JSONObject(raw).toString()
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { "ERROR: Page scan failed." }
    }

    suspend fun readPage(tabId: String): String {
        val view = views[tabId] ?: return "ERROR: Web AI tab is not loaded. Open it first."
        return try {
            val s = snapshot(eval(view, snapshotJs))
            problem(s) ?: s.answers.lastOrNull() ?: "ERROR: No assistant answer found."
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { "ERROR: Could not read Web AI: ${e.message}" }
    }

    suspend fun sendFile(tabId: String, uri: Uri, message: String, timeoutMs: Long = 90_000, expectedHost: String): String {
        val view = views[tabId] ?: return "ERROR: Worker not loaded."
        if (expectedHost.isBlank()) return "ERROR: Worker host unavailable."
        val result = locks.getOrPut(tabId) { Mutex() }.withLock {
            try {
                val current = withContext(Dispatchers.Main) { view.url?.let { Uri.parse(it) } }
                if (!current?.scheme.equals("https", true) || !current?.host.equals(expectedHost, true)) return@withLock "ERROR: Worker has navigated away from its approved HTTPS host."
                problem(snapshot(eval(view, snapshotJs)))?.let { return@withLock it }
                val pending = PendingUpload(uri, expectedHost, CompletableDeferred())
                if (pendingUploads.putIfAbsent(tabId, pending) != null) return@withLock "ERROR: Another upload is already pending."
                try {
                    val status = decode(eval(view, """(function(){
                        var input = document.querySelector('input[type=file]');
                        if (!input) return 'NO_INPUT'; input.click(); return 'OPENED';
                    })()"""))
                    if (status != "OPENED") return@withLock "ERROR: File upload control not found."
                    val delivered = withTimeoutOrNull(8_000) { pending.delivered.await() } ?: false
                    if (!delivered) return@withLock "ERROR: File chooser did not accept this file; upload is not confirmed."
                    "ATTACHED"
                } finally { pendingUploads.remove(tabId, pending) }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { "ERROR: File attachment failed: ${e.message}" }
        }
        if (result != "ATTACHED") return result
        if (message.isBlank()) return "File handed to the website. Upload completion is not verified; check the tab before sending."
        // Site upload processing is asynchronous and cannot be verified generically.
        return "File handed to the website, but upload completion and message delivery are not verified. Open the worker tab to finish sending the message."
    }

    private fun guardHost(js: String, host: String?): String = if (host == null) js else
        "(function(){if(location.protocol !== 'https:' || location.hostname.toLowerCase() !== ${JSONObject.quote(host.lowercase())}) return 'ORIGIN_CHANGED'; return $js;})()"

    suspend fun ask(tabId: String, prompt: String, timeoutMs: Long = 90_000, expectedHost: String? = null): String {
        val lock = locks.getOrPut(tabId) { Mutex() }
        return lock.withLock {
            val view = views[tabId] ?: return@withLock "ERROR: Web AI tab is not loaded. Open it first."
            try {
                val digest = java.security.MessageDigest.getInstance("SHA-256").digest(prompt.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
                val previous = lastSend[tabId]
                if (previous != null && previous.first == digest && android.os.SystemClock.elapsedRealtime() - previous.second < 10_000)
                    return@withLock "ERROR: Duplicate request suppressed; check the worker tab before retrying."
                val before = snapshot(eval(view, snapshotJs))
                problem(before)?.let { return@withLock it }
                when (decode(eval(view, guardHost(insertJs(prompt), expectedHost)))) {
                    "ORIGIN_CHANGED" -> return@withLock "ERROR: Worker has navigated away from its approved HTTPS host."
                    "LOGIN" -> return@withLock "ERROR: Sign in to this Web AI tab first."
                    "NO_INPUT" -> return@withLock "ERROR: Message box not found. Open the tab and check it."
                }
                delay(400) // Allow reactive frontends to enable the send control.
                // Record before clicking: cancellation after a JS click cannot unsend it.
                lastSend[tabId] = digest to android.os.SystemClock.elapsedRealtime()
                when (decode(eval(view, guardHost(sendJs, expectedHost)))) {
                    "ORIGIN_CHANGED" -> return@withLock "ERROR: Worker navigated away before sending."
                    "NO_INPUT" -> return@withLock "ERROR: Message box disappeared before sending."
                }
                val deadline = System.currentTimeMillis() + timeoutMs
                var last = ""
                var stable = 0
                while (System.currentTimeMillis() < deadline) {
                    delay(1500)
                    if (views[tabId] !== view) return@withLock "ERROR: Web AI tab was closed."
                    val state = snapshot(eval(view, snapshotJs))
                    problem(state)?.let { return@withLock it }
                    val answer = state.answers.lastOrNull().orEmpty()
                    val changed = answer.isNotBlank() && (state.answers.size > before.answers.size || answer != before.answers.lastOrNull().orEmpty())
                    if (changed && answer == last && !state.stop) stable++ else stable = 0
                    last = answer
                    if (stable >= 4) return@withLock answer.take(16_000)
                }
                "ERROR: No complete answer detected. Check the Web AI tab; the message may already have been sent."
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                "ERROR: Web AI stopped responding. Open the tab and try again."
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { "ERROR: Web AI could not be read: ${e.message}" }
        }
    }
}
