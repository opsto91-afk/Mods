package com.orch.deepseek

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

class MainActivity : ComponentActivity() {

    private var web: WebView? = null
    private val loginMode = mutableStateOf(false)
    private var lastSent: String? = null
    private var lastSentAt = 0L
    private var finishedLoginOnce = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // One WebView data dir per process. Second app instance gets its own.
        runCatching { WebView.setDataDirectorySuffix("orch") }

        setContent {
            OrcheTheme {
                Box(Modifier.fillMaxSize()) {
                    AppRoot(
                        onSend = ::send,
                        onStop = ::stop,
                        onNewChat = ::newChat,
                        onRetry = ::reload,
                        onCopy = ::copyText,
                        onCheckState = ::checkState
                    )

                    if (loginMode.value) {
                        // Login is the only moment the page is visible.
                        Surface(color = Bg, modifier = Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxSize()) {
                                WebSlot(Modifier.fillMaxSize())
                                LoginBar(
                                    onDone = {
                                        loginMode.value = false
                                        finishedLoginOnce = true
                                        checkState()
                                    }
                                )
                            }
                        }
                    } else {
                        WebSlot(Modifier.size(0.dp))
                    }
                }
            }
        }

        SideEffect { checkState() }
    }

    @Composable
    private fun WebSlot(modifier: Modifier) {
        WebHost(modifier) { wv -> if (web == null) attach(wv) }
    }

    @Composable
    private fun LoginBar(onDone: () -> Unit) {
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize().padding(bottom = 16.dp),
            contentAlignment = androidx.compose.ui.Alignment.BottomCenter
        ) {
            androidx.compose.material3.Button(onClick = onDone) {
                Text("Login ho gaya — chat par jao")
            }
        }
    }

    // ---------- WebView ----------

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private fun attach(wv: WebView) {
        web = wv
        wv.setBackgroundColor(0xFF0F1115.toInt())
        val s = wv.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.loadsImagesAutomatically = true
        s.mediaPlaybackRequiresUserGesture = false
        s.userAgentString = s.userAgentString + " OrchDeepSeek/1.0"
        s.useWideViewPort = true
        s.loadWithOverviewMode = true

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(wv, true)
        }

        wv.addJavascriptInterface(Bridge(), "OrchNative")

        wv.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (!loginMode.value) {
                    ChatStore.webReady = false
                    ChatStore.health = "loading…"
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                injectBridge(view)
                ChatStore.health = "page loaded"
                view?.postDelayed({ checkState() }, 1200)
                view?.postDelayed({ checkState() }, 3500)
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url?.toString() ?: return false
                // Login + chat stay in-app; everything else goes to the real browser.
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
        }.getOrNull() ?: return
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            // Survives every reload/navigation; that is what makes this refresh-proof.
            runCatching { WebViewCompat.addDocumentStartJavaScript(x, js, setOf("*")) }
        }
        x.evaluateJavascript(js, null)
    }

    private fun checkState() {
        web?.evaluateJavascript("window.__orchCmd && window.__orchCmd('state')", null)
    }

    private fun reload() {
        ChatStore.reset()
        loginMode.value = false
        web?.loadUrl(SITE)
    }

    private fun newChat() {
        if (ChatStore.busy) stop()
        ChatStore.clearChat()
        web?.loadUrl(SITE)
    }

    // ---------- commands to the page ----------

    private fun send(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        if (!ChatStore.webReady) {
            ChatStore.toast = "DeepSeek abhi ready nahi — thoda ruko"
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

    // ---------- bridge from the page ----------

    inner class Bridge {
        @JavascriptInterface
        fun post(json: String) {
            runOnUiThread { onBridge(json) }
        }
    }

    private fun onBridge(json: String) {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return
        when (o.optString("type")) {
            "ready" -> {
                ChatStore.webReady = true
                ChatStore.health = "ready"
                ChatStore.mode = if (loginMode.value) ChatStore.mode else UiMode.CHAT
                if (loginMode.value) {
                    // Login page still open: page turned chatty, so release the screen.
                    loginMode.value = false
                }
                ChatStore.lastError = null
            }
            "login" -> {
                ChatStore.webReady = false
                ChatStore.health = "login needed"
                if (!finishedLoginOnce && ChatStore.mode != UiMode.CHAT) {
                    ChatStore.mode = UiMode.NEEDS_LOGIN
                    loginMode.value = true
                }
            }
            "state" -> {
                val ready = o.optBoolean("ready")
                val login = o.optBoolean("login")
                val loading = o.optBoolean("loading")
                ChatStore.webReady = ready
                ChatStore.health = when {
                    login -> "login needed"
                    ready -> "ready"
                    loading -> "loading…"
                    else -> "not ready"
                }
                ChatStore.mode = when {
                    login -> UiMode.NEEDS_LOGIN
                    ready -> UiMode.CHAT
                    loading -> ChatStore.mode
                    else -> ChatStore.mode
                }
                if (login && !finishedLoginOnce) loginMode.value = true
                if (ready && loginMode.value) loginMode.value = false
            }
            "stream" -> ChatStore.updateStream(o.optString("text"))
            "done" -> ChatStore.finishStream(o.optString("text"))
            "err" -> {
                ChatStore.busy = false
                ChatStore.streamingText = ""
                ChatStore.lastError = when (o.optString("code")) {
                    "NO_INPUT" -> "DeepSeek ka message box nahi mila. Reload dabao (⟳) ya ek baar login check karo."
                    "INSERT_FAILED" -> "Message likha nahi ja saka. Reload karke dobara try karo."
                    else -> "Kuch galat hua: ${o.optString("code")}"
                }
            }
            "stopped" -> {
                ChatStore.busy = false
                ChatStore.streamingText = ""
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
