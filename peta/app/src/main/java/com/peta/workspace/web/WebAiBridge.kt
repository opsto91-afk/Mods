package com.peta.workspace.web

import android.webkit.WebView
import android.view.MotionEvent
import android.view.KeyEvent
import android.os.SystemClock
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
    private val unverifiedClick = ConcurrentHashMap<String, Pair<String, Long>>()
    private val lastScans = ConcurrentHashMap<String, JSONObject>()
    private val lastSend = ConcurrentHashMap<String, Pair<String, Long>>()
    private data class PendingUpload(val uri: Uri, val expectedHost: String, val delivered: CompletableDeferred<Boolean>)
    private val pendingUploads = ConcurrentHashMap<String, PendingUpload>()

    /** Called only by the worker WebChromeClient, on the main thread. */
    fun handleFileChooser(tabId: String, view: WebView?, callback: ValueCallback<Array<Uri>>?, params: WebChromeClient.FileChooserParams?): Boolean {
        val pending = pendingUploads.remove(tabId) ?: return false
        val host = view?.url?.let { Uri.parse(it) }
        val safe = view === views[tabId] && host != null && HttpsHostPolicy.allowed(host.toString(), pending.expectedHost) && params?.mode == WebChromeClient.FileChooserParams.MODE_OPEN && callback != null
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
          // Venice Agent and Classic: user bubbles can also be .assistant-content,
          // so require the .assistant ancestor; never infer replies from generic prose.
          if (location.hostname.toLowerCase() === 'venice.ai') selector += ', .assistant .prose';
          var nodes = Array.from(document.querySelectorAll(selector)).filter(function(e){
            return !e.closest('.ds-think-content, [data-testid="user-message"], [data-role="user"]') && !e.querySelector(selector);
          });
          var answers = nodes.map(function(e){return (e.innerText || '').trim();}).filter(Boolean);
          var stop = !!document.querySelector('button[aria-label*="stop" i], button[data-testid*="stop" i], [role="button"][aria-label*="stop" i], [data-is-streaming="true"]');
          if (location.hostname.toLowerCase() === 'venice.ai') stop = stop || !!document.querySelector('.assistant [aria-busy="true"], [class*="chakra-spinner"], .assistant-content [class*="loading"], .assistant-content [class*="thinking"]');
          return JSON.stringify({login:login, blocked:blocked, stop:stop, ready:!!document.querySelector('textarea:not([disabled]), [contenteditable="true"]'), answers:answers});
        })()
    """.trimIndent()

    private fun insertJs(prompt: String): String = """
        (function(){
          if (document.querySelector('input[type=password]') || /\/(sign[_-]?in|login)([/?#]|${'$'})/i.test(location.href)) return 'LOGIN';
          var input = document.querySelector('[data-testid="chat-input"][contenteditable="true"]') || document.querySelector('[data-testid="chat-input"] [contenteditable="true"]') || document.querySelector('textarea:not([disabled])') || document.querySelector('[contenteditable="true"][role="textbox"]') || document.querySelector('[contenteditable="true"]');
          if (!input) return 'NO_INPUT';
          var previous = input.isContentEditable ? (input.innerText || input.textContent || '') : input.value;
          if (previous && previous.trim()) return 'DRAFT_PRESENT';
          input.focus();
          var text = ${JSONObject.quote(prompt)};
          if (input.isContentEditable) {
            document.execCommand('selectAll', false, null);
            if (!document.execCommand('insertText', false, text)) return 'INPUT_FAILED';
            input.dispatchEvent(new Event('input', {bubbles:true}));
            if (!(input.innerText || input.textContent || '').includes(text)) return 'INPUT_FAILED';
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
          var input = document.querySelector('[data-testid="chat-input"][contenteditable="true"]') || document.querySelector('[data-testid="chat-input"] [contenteditable="true"]') || document.querySelector('textarea:not([disabled])') || document.querySelector('[contenteditable="true"][role="textbox"]') || document.querySelector('[contenteditable="true"]');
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

    /** Counts and state only: no conversation text, URLs, labels or DOM exported. */
    suspend fun replyDiagnostics(tabId: String, expectedHost: String): String {
        val view = views[tabId] ?: return "ERROR: Worker not loaded."
        if (expectedHost.isBlank()) return "ERROR: Worker host unavailable."
        return locks.getOrPut(tabId) { Mutex() }.withLock {
            try {
                val raw = eval(view, guardHost(snapshotJs, expectedHost))
                if (decode(raw) == "ORIGIN_CHANGED") return@withLock "ERROR: Worker navigated away from its approved host."
                val state = snapshot(raw)
                JSONObject().put("matched_answers", state.answers.size).put("busy", state.stop)
                    .put("input_present", state.ready).put("login_screen", state.login)
                    .put("blocked_indicator", state.blocked)
                    .put("note", "Counts only. Does not establish send or reply completion.").toString()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { "ERROR: Reply diagnostics unavailable." }
        }
    }

    suspend fun newChat(tabId: String, expectedHost: String? = null): String {
        val view = views[tabId] ?: return "ERROR: Worker not loaded."
        return locks.getOrPut(tabId) { Mutex() }.withLock {
            try {
                val stateRaw = eval(view, guardHost(snapshotJs, expectedHost))
                if (decode(stateRaw) == "ORIGIN_CHANGED") return@withLock "ERROR: Worker navigated away from its approved host."
                val state = snapshot(stateRaw)
                problem(state)?.let { return@withLock it }
                val result = decode(eval(view, guardHost("""(function(){
                    var b = document.querySelector('button[aria-label*="new chat" i], a[aria-label*="new chat" i], [data-testid="new-chat-button"]');
                    if (!b) return 'NOT_FOUND'; b.click(); return 'STARTED';
                })()""", expectedHost)))
                if (result == "ORIGIN_CHANGED") return@withLock "ERROR: Worker navigated away from its approved host."
                if (result == "STARTED") { lastSend.remove(tabId); "New chat requested; check page readiness before sending." } else "ERROR: New chat control not found. Open a new chat manually."
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) { "ERROR: Worker not responding." }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { "ERROR: New chat failed." }
        }
    }

    private suspend fun scanRaw(view: WebView, host: String): JSONObject {
        val raw = decode(eval(view, guardHost(PageReaderEngine.scanJs, host)))
        if (raw == "ORIGIN_CHANGED") error("origin_changed")
        return JSONObject(raw)
    }
    suspend fun scanPage(tabId: String, expectedHost: String): String {
        val view = views[tabId] ?: return "ERROR: Worker not loaded."
        if (expectedHost.isBlank()) return "ERROR: Worker host unavailable."
        return locks.getOrPut(tabId) { Mutex() }.withLock {
            try { scanRaw(view, expectedHost).also { lastScans[tabId] = it }.toString() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { "ERROR: Page scan failed or origin changed." }
        }
    }
    private fun actionError(code: String, message: String) = JSONObject().put("ok", false).put("error", JSONObject().put("code", code).put("message", message))
    private fun diff(before: JSONObject, after: JSONObject): JSONObject {
        fun map(o: JSONObject): Map<Int, String> {
            val a = o.optJSONArray("elements") ?: JSONArray()
            return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.associate { it.optInt("id") to it.toString() }
        }
        val old = map(before); val now = map(after)
        return JSONObject().put("added", JSONArray(now.keys.filter { it !in old }))
            .put("removed", JSONArray(old.keys.filter { it !in now }))
            .put("changed", JSONArray(now.keys.filter { it in old && now[it] != old[it] }))
            .put("text_changed", before.optString("text") != after.optString("text"))
    }

    /** Executes one action after a snapshot. A dispatched touch is not proof of a changed page. */
    suspend fun performAction(tabId: String, host: String, action: String, args: JSONObject): String {
        val view = views[tabId] ?: return actionError("needs_user", "Open the worker tab first.").toString()
        if (host.isBlank()) return actionError("bad_args", "Worker host is missing.").toString()
        return locks.getOrPut(tabId) { Mutex() }.withLock {
            try {
                val before = lastScans[tabId] ?: return@withLock actionError("ref_not_found", "Call snapshot first.").toString()
                // Element id is stable across scans in the same document. Do not let a
                // new snapshot token bypass the duplicate unverified click guard.
                val clickRef = args.optString("ref").substringAfterLast(":", args.optString("ref"))
                val previousClick = unverifiedClick[tabId]
                if (action == "click" && previousClick != null && previousClick.first == clickRef && SystemClock.elapsedRealtime() - previousClick.second < 10_000)
                    return@withLock actionError("needs_user", "An earlier click had no verified effect. Check the tab before retrying.").toString()
                val stateRaw = eval(view, guardHost(snapshotJs, host))
                if (decode(stateRaw) == "ORIGIN_CHANGED") return@withLock actionError("needs_user", "Site host changed. Open the Web tab and approve the current site before retrying.").toString()
                val state = snapshot(stateRaw)
                problem(state)?.let { return@withLock actionError("needs_user", it).toString() }
                var strategy = "js"
                when (action) {
                    "click", "type", "scroll", "select", "press" -> {
                        val op = when (action) { "click" -> "prepare_click"; "press" -> "prepare_key"; else -> action }
                        val raw = decode(eval(view, guardHost(PageReaderEngine.actionJs(op, args), host)))
                        if (raw == "ORIGIN_CHANGED") return@withLock actionError("needs_user", "Worker navigated to another host.").toString()
                        val result = JSONObject(raw)
                        if (!result.optBoolean("ok")) return@withLock result.toString()
                        if (action == "click") {
                            val rect = result.getJSONObject("data")
                            unverifiedClick[tabId] = clickRef to SystemClock.elapsedRealtime()
                            val accepted = withContext(Dispatchers.Main) {
                                val u = view.url?.let { Uri.parse(it) }
                                if (views[tabId] !== view || u == null || !HttpsHostPolicy.allowed(u.toString(), host) || view.width <= 0 || view.height <= 0) false
                                else {
                                    val x = (rect.optDouble("x") * view.width / rect.optDouble("width")).toFloat()
                                    val y = (rect.optDouble("y") * view.height / rect.optDouble("height")).toFloat()
                                    if (!x.isFinite() || !y.isFinite() || x < 0 || y < 0 || x >= view.width || y >= view.height) false
                                    else {
                                        val now = SystemClock.uptimeMillis()
                                        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0)
                                        val up = MotionEvent.obtain(now, now + 60, MotionEvent.ACTION_UP, x, y, 0)
                                        try { val ok = view.dispatchTouchEvent(down); view.dispatchTouchEvent(up); ok } finally { down.recycle(); up.recycle() }
                                    }
                                }
                            }
                            if (!accepted) return@withLock actionError("not_clickable", "Touch was not accepted; no fallback click was sent.").toString()
                            strategy = "MotionEvent"
                        }
                        if (action == "press" || (action == "type" && args.optBoolean("submit", false))) {
                            val key = if (action == "type") "Enter" else args.optString("key")
                            val code = when (key.lowercase()) { "enter" -> KeyEvent.KEYCODE_ENTER; "escape" -> KeyEvent.KEYCODE_ESCAPE; "tab" -> KeyEvent.KEYCODE_TAB; "arrowdown" -> KeyEvent.KEYCODE_DPAD_DOWN; "arrowup" -> KeyEvent.KEYCODE_DPAD_UP; "arrowleft" -> KeyEvent.KEYCODE_DPAD_LEFT; "arrowright" -> KeyEvent.KEYCODE_DPAD_RIGHT; else -> return@withLock actionError("bad_args", "Unsupported key.").toString() }
                            val sent = withContext(Dispatchers.Main) {
                                val u = view.url?.let { Uri.parse(it) }
                                if (views[tabId] !== view || u == null || !HttpsHostPolicy.allowed(u.toString(), host)) false else {
                                    view.requestFocus(); view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
                                }
                            }
                            if (!sent) return@withLock actionError("needs_user", "Key dispatch not confirmed.").toString()
                            strategy = if (action == "type") "native_setter+KeyEvent" else "KeyEvent"
                        }
                    }
                    "go_to" -> {
                        val url = Uri.parse(args.optString("url"))
                        if (url.scheme != "https" || !url.host.equals(host, true) || url.userInfo != null || (url.port != -1 && url.port != 443)) return@withLock actionError("needs_user", "Only HTTPS URLs on the worker's current host are allowed.").toString()
                        withContext(Dispatchers.Main) { view.loadUrl(url.toString()) }; strategy = "WebView.loadUrl"
                    }
                    "back" -> {
                        val available = withContext(Dispatchers.Main) { if (view.canGoBack()) { view.goBack(); true } else false }
                        if (!available) return@withLock actionError("bad_args", "No previous page.").toString()
                        strategy = "WebView.goBack"
                    }
                    else -> return@withLock actionError("bad_args", "Unsupported action.").toString()
                }
                delay(600) // A bounded settle interval; not a claim that a network page has finished loading.
                val after = try { scanRaw(view, host) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {
                    lastScans.remove(tabId)
                    return@withLock actionError("needs_user", "Action dispatched but the new page could not be inspected; check it before retrying.").toString()
                }
                lastScans[tabId] = after
                val changes = diff(before, after)
                if (action == "click" && (changes.optJSONArray("added")?.length() ?: 0) + (changes.optJSONArray("removed")?.length() ?: 0) + (changes.optJSONArray("changed")?.length() ?: 0) > 0) unverifiedClick.remove(tabId)
                JSONObject().put("ok", true).put("data", JSONObject().put("strategy", strategy).put("dispatched", true)
                    .put("effect_verified", action == "type" || action == "select").put("diff", changes).put("snapshot", after)).toString()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { actionError("needs_user", "Page action could not be completed; check the worker tab before retrying.").toString() }
        }
    }

    suspend fun waitFor(tabId: String, host: String, text: String, seconds: Int): String {
        val view = views[tabId] ?: return actionError("needs_user", "Open the worker tab first.").toString()
        if (text.isBlank()) return actionError("bad_args", "Text is required.").toString()
        return locks.getOrPut(tabId) { Mutex() }.withLock {
            try {
                val deadline = SystemClock.elapsedRealtime() + seconds.coerceIn(1, 10) * 1000L
                while (SystemClock.elapsedRealtime() < deadline) {
                    val page = scanRaw(view, host); lastScans[tabId] = page
                    if (page.optString("text").contains(text, true)) return@withLock JSONObject().put("ok", true).put("data", JSONObject().put("matched", true).put("snapshot", page)).toString()
                    delay(500)
                }
                actionError("timeout", "Text not observed before timeout.").toString()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { actionError("needs_user", "Page unavailable or origin changed.").toString() }
        }
    }

    suspend fun readPage(tabId: String, expectedHost: String? = null): String {
        val view = views[tabId] ?: return "ERROR: Web AI tab is not loaded. Open it first."
        return try {
            val raw = eval(view, guardHost(snapshotJs, expectedHost))
            if (decode(raw) == "ORIGIN_CHANGED") return "ERROR: Worker navigated away from its approved host."
            val s = snapshot(raw)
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
                if (current == null || !HttpsHostPolicy.allowed(current.toString(), expectedHost)) return@withLock "ERROR: Site differs from this tab's approved HTTPS host. Open the Web AI tab → menu → Approve current site. Nothing was sent in this attempt."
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
        "(function(){if(location.protocol !== 'https:' || location.username || location.password || (location.port && location.port !== '443') || location.hostname.toLowerCase() !== ${JSONObject.quote(host.lowercase())}) return 'ORIGIN_CHANGED'; return $js;})()"

    suspend fun ask(tabId: String, prompt: String, timeoutMs: Long = 90_000, expectedHost: String? = null): String {
        val lock = locks.getOrPut(tabId) { Mutex() }
        return lock.withLock {
            val view = views[tabId] ?: return@withLock "ERROR: Web AI tab is not loaded. Open it first."
            try {
                val digest = java.security.MessageDigest.getInstance("SHA-256").digest(prompt.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
                val previous = lastSend[tabId]
                if (previous != null && previous.first == digest && android.os.SystemClock.elapsedRealtime() - previous.second < 10_000)
                    return@withLock "ERROR: Duplicate request suppressed; check the worker tab before retrying."
                val beforeRaw = eval(view, guardHost(snapshotJs, expectedHost))
                if (decode(beforeRaw) == "ORIGIN_CHANGED") return@withLock "ERROR: Site differs from this tab's approved HTTPS host. Open the Web AI tab → menu → Approve current site. Nothing was sent in this attempt."
                val before = snapshot(beforeRaw)
                problem(before)?.let { return@withLock it }
                when (decode(eval(view, guardHost(insertJs(prompt), expectedHost)))) {
                    "ORIGIN_CHANGED" -> return@withLock "ERROR: Worker has navigated away from its approved HTTPS host."
                    "LOGIN" -> return@withLock "ERROR: Sign in to this Web AI tab first."
                    "NO_INPUT" -> return@withLock "ERROR: Message box not found. Open the tab and check it."
                    "DRAFT_PRESENT" -> return@withLock "ERROR: Worker already has an unsent draft. Open the tab before retrying."
                    "INPUT_FAILED" -> return@withLock "ERROR: The worker did not accept the message. Check the tab before retrying."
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
                    delay(1000)
                    if (views[tabId] !== view) return@withLock "ERROR: Web AI tab was closed."
                    val stateRaw = eval(view, guardHost(snapshotJs, expectedHost))
                    if (decode(stateRaw) == "ORIGIN_CHANGED") return@withLock "ERROR: Worker navigated away after send; check the tab before retrying."
                    val state = snapshot(stateRaw)
                    problem(state)?.let { return@withLock it }
                    val answer = state.answers.lastOrNull().orEmpty()
                    val changed = answer.isNotBlank() && (state.answers.size > before.answers.size || answer != before.answers.lastOrNull().orEmpty())
                    if (changed && answer == last && !state.stop) stable++ else stable = 0
                    last = answer
                    if (stable >= 3) return@withLock answer.take(16_000)
                }
                "ERROR: No complete answer detected. Check the Web AI tab; the message may already have been sent."
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                "ERROR: Web AI stopped responding. Open the tab and try again."
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { "ERROR: Web AI could not be read: ${e.message}" }
        }
    }
}
