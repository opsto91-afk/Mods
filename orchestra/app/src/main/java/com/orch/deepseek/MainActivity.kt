package com.orch.deepseek

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceError
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.delay
import org.json.JSONObject

class MainActivity : ComponentActivity() {

    private var web: WebView? = null
    private val webCreated = mutableStateOf(false)
    private var lastSent: String? = null
    private var lastSentAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { WebView.setDataDirectorySuffix("orch") }

        MainActivityBridge.attachFn = { wv -> attach(wv) }

        setContent {
            OrcheTheme {
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(3000)
                        if (!ChatStore.webReady) diag()
                    }
                }
                AppRoot(
                    webCreated = webCreated.value,
                    onWebCreated = { webCreated.value = true },
                    onSend = ::send,
                    onStop = ::stop,
                    onNewChat = ::newChat,
                    onReload = ::reload,
                    onCopy = ::copyText,
                    onToggleLog = { ChatStore.logOpen = !ChatStore.logOpen },
                    onCheck = ::checkState
                )
            }
        }
    }

    // ---------- WebView ----------

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private fun attach(wv: WebView) {
        web = wv
        ChatStore.log("webview created")
        wv.setBackgroundColor(0xFF0F1115.toInt())
        val s = wv.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.loadsImagesAutomatically = true
        s.mediaPlaybackRequiresUserGesture = false
        s.builtInZoomControls = false
        s.displayZoomControls = false
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.userAgentString = s.userAgentString + " OrchDeepSeek/1.0"

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(wv, true)
        }

        wv.addJavascriptInterface(Bridge(), "OrchNative")

        wv.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                if (m.message().contains("[orch]", ignoreCase = true)) {
                    ChatStore.log("js: " + m.message().take(200))
                }
                return true
            }
        }

        wv.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                ChatStore.pageLoads = ChatStore.pageLoads + 1
                ChatStore.log("page start: ${url?.take(80)}")
                ChatStore.webReady = false
                ChatStore.health = "loading…"
                if (ChatStore.mode == UiMode.SPLASH) ChatStore.mode = UiMode.READY
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                ChatStore.log("page done: ${url?.take(80)}")
                injectBridge(view)
                view?.postDelayed({ checkState() }, 1500)
                view?.postDelayed({ checkState() }, 4000)
            }

            override fun onReceivedError(
                view: WebView?, request: WebResourceRequest?, error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    ChatStore.log("load error: ${error?.description}")
                    ChatStore.lastError = "Page load nahi hua: ${error?.description}. Internet check karo, phir ⟳ dabao."
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url?.toString() ?: return false
                // Keep DeepSeek inside; anything else goes to the real browser.
                return !(u.contains("deepseek.com") || u.startsWith("about:"))
            }
        }

        injectBridge(wv)
        wv.loadUrl(SITE)
    }

    private fun injectBridge(target: WebView?) {
        val x = target ?: return
        val js = runCatching {
            assets.open("bridge.js").bufferedReader().use { it.readText() }
        }.getOrNull() ?: run {
            ChatStore.log("bridge.js missing!")
            return
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching { WebViewCompat.addDocumentStartJavaScript(x, js, setOf("*")) }
                .onSuccess { ChatStore.log("bridge: document-start OK") }
                .onFailure { ChatStore.log("bridge inject failed: ${it.message}") }
        } else {
            ChatStore.log("bridge: document-start NOT supported (old WebView)")
        }
        x.evaluateJavascript(js, null)
    }

    private fun checkState() {
        web?.evaluateJavascript("window.__orchCmd && window.__orchCmd('state')", null) ?: run {
            ChatStore.log("checkState: WebView null")
        }
    }

    private fun diag() {
        web?.evaluateJavascript("window.__orchCmd && window.__orchCmd('diag')", null)
    }

    private fun reload() {
        ChatStore.log("reload")
        ChatStore.clearChat()
        ChatStore.webReady = false
        ChatStore.health = "loading…"
        web?.loadUrl(SITE) ?: run { ChatStore.lastError = "WebView ban hi nahi raha" }
    }

    private fun newChat() {
        ChatStore.softNewChat()
        web?.loadUrl(SITE)
    }

    // ---------- commands ----------

    private fun send(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        if (!ChatStore.webReady) {
            ChatStore.toast = "DeepSeek abhi ready nahi — log dekho"
            ChatStore.logOpen = true
            diag()
            return
        }
        val now = System.currentTimeMillis()
        if (t == lastSent && now - lastSentAt < 3000) {
            ChatStore.toast = "Wahi message abhi bheja hai"
            return
        }
        lastSent = t
        lastSentAt = now

        ChatStore.addUser(t)
        ChatStore.startStreaming()
        ChatStore.log("send: ${t.take(40)}")

        web?.post {
            web?.evaluateJavascript(
                "window.__orchCmd && window.__orchCmd('send', ${JSONObject.quote(t)})", null
            )
        }
    }

    private fun stop() {
        web?.evaluateJavascript("window.__orchCmd && window.__orchCmd('stop')", null)
        ChatStore.busy = false
        ChatStore.streamingText = ""
    }

    private fun copyText(text: String) {
        val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("DeepSeek", text))
        ChatStore.toast = "Copy ho gaya"
    }

    // ---------- bridge ----------

    inner class Bridge {
        @JavascriptInterface
        fun post(json: String) {
            runOnUiThread { onBridge(json) }
        }
    }

    private fun onBridge(json: String) {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return
        val type = o.optString("type")
        when (type) {
            "ready" -> {
                ChatStore.webReady = true
                ChatStore.health = "ready"
                ChatStore.log("ready (answers=${o.optInt("n")})")
                if (ChatStore.mode != UiMode.CHAT) ChatStore.mode = UiMode.CHAT
                ChatStore.lastError = null
            }
            "login" -> {
                ChatStore.webReady = false
                ChatStore.health = "login needed"
                ChatStore.mode = UiMode.NEEDS_LOGIN
                ChatStore.log("login screen")
            }
            "state" -> {
                val ready = o.optBoolean("ready")
                val login = o.optBoolean("login")
                ChatStore.webReady = ready
                ChatStore.health = when {
                    login -> "login needed"
                    ready -> "ready"
                    else -> "not ready"
                }
                if (login) ChatStore.mode = UiMode.NEEDS_LOGIN
                if (ready && ChatStore.mode != UiMode.CHAT) ChatStore.mode = UiMode.CHAT
            }
            "diag" -> {
                ChatStore.log(
                    "diag: host=${o.optString("href")} title=${o.optString("title")} " +
                        "body=${o.optBoolean("bt")} input=${o.optBoolean("input")} " +
                        "ce=${o.optInt("n")} ans=${o.optInt("answers")} login=${o.optBoolean("login")}"
                )
            }
            "stream" -> ChatStore.updateStream(o.optString("text"))
            "done" -> {
                ChatStore.log("done (${o.optString("text").length} chars)")
                ChatStore.finishStream(o.optString("text"))
            }
            "err" -> {
                ChatStore.busy = false
                ChatStore.streamingText = ""
                val code = o.optString("code")
                ChatStore.log("js error: $code ${o.optString("detail")}")
                ChatStore.lastError = when (code) {
                    "NO_INPUT" -> "Message box nahi mila. Web view kholo aur check karo (log dekho)."
                    "INSERT_FAILED" -> "Message likha nahi ja saka."
                    "TIMEOUT" -> {
                        val t = o.optString("text")
                        if (t.isNotBlank()) ChatStore.finishStream(t)
                        "Reply pura detect nahi hua — 3 min wait ke baad rok diya."
                    }
                    else -> "Error: $code"
                }
            }
            "stopped" -> {
                ChatStore.busy = false
                ChatStore.streamingText = ""
                ChatStore.log("stopped")
            }
        }
    }

    override fun onDestroy() {
        web?.let {
            (it.parent as? android.view.ViewGroup)?.removeView(it)
            it.destroy()
        }
        web = null
        super.onDestroy()
    }

    companion object {
        const val SITE = "https://chat.deepseek.com/"
    }
}
