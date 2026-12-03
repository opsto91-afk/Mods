package com.peta.workspace.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebChromeClient.FileChooserParams
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.peta.workspace.data.InboxItem
import com.peta.workspace.data.InboxStore
import com.peta.workspace.ui.theme.LocalPetaColors
import com.peta.workspace.web.WebAiBridge
import com.peta.workspace.web.WebAiPreset
import com.peta.workspace.web.WebTab
import kotlinx.coroutines.launch

private class WebViewHolder(val webView: WebView, var loadedUrl: String = "")

@Composable
fun WebAiScreen(vm: MainViewModel, onOpenDrawer: () -> Unit, visible: Boolean, modifier: Modifier = Modifier) {
    val c = LocalPetaColors.current
    val allTabs by vm.webTabs.collectAsState()
    val chat by vm.current.collectAsState()
    val tabs = allTabs.filter { it.chatId == chat?.id }
    val activeId by vm.activeWebTab.collectAsState()
    val presets by vm.webAi.collectAsState()
    val active = tabs.firstOrNull { it.id == activeId } ?: tabs.firstOrNull()
    var showPicker by remember { mutableStateOf(false) }
    var showAddCustom by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<WebTab?>(null) }
    var renameText by remember { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<WebTab?>(null) }
    val holders = remember { mutableStateMapOf<String, WebViewHolder>() }
    val visited = remember { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(visible, active?.id) { if (visible && active != null) visited[active.id] = true }
    DisposableEffect(allTabs) {
        val ids = allTabs.map { it.id }.toSet()
        visited.keys.toList().filter { it !in ids }.forEach { visited.remove(it) }
        holders.keys.toList().filter { it !in ids }.forEach { id ->
            holders.remove(id)?.let { WebAiBridge.unregister(id, it.webView); it.webView.destroy() }
        }
        WebAiBridge.retainOnly(ids)
        onDispose { }
    }
    DisposableEffect(Unit) {
        onDispose {
            holders.forEach { (id, holder) -> WebAiBridge.unregister(id, holder.webView); holder.webView.destroy() }
            holders.clear()
        }
    }

    if (showPicker) {
        WebAiPicker(
            presets = presets,
            onDismiss = { showPicker = false },
            onPick = { vm.addWebTab(it); showPicker = false },
            onAddCustom = { showAddCustom = true; showPicker = false },
            onRemoveCustom = { vm.removeCustomWebAi(it) }
        )
    }

    if (showAddCustom) {
        CustomWebAiDialog(
            onDismiss = { showAddCustom = false },
            onAdd = { name, url -> vm.addCustomWebAi(name, url); showAddCustom = false }
        )
    }

    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = c.surface,
            title = { Text("Tab name", color = c.text) },
            text = {
                BasicTextField(
                    value = renameText, onValueChange = { renameText = it },
                    textStyle = TextStyle(color = c.text, fontSize = 15.sp),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth().background(c.surfaceHigh, RoundedCornerShape(10.dp)).padding(12.dp)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    renameTarget?.let { vm.renameWebTab(it.id, renameText.ifBlank { it.title }) }
                    renameTarget = null
                }) { Text("Save", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel", color = c.subtext) } }
        )
    }

    Column(modifier.background(c.bg)) {
        // Tab strip
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onOpenDrawer, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Menu, "Menu", tint = c.text)
            }
            tabs.forEach { tab ->
                val selected = tab.id == activeId
                Row(
                    Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) c.surfaceHigh else Color.Transparent)
                        .border(1.dp, if (selected) c.border else Color.Transparent, RoundedCornerShape(18.dp))
                        .clickable { vm.selectWebTab(tab.id) }
                        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tab.title, color = if (selected) c.text else c.subtext,
                        fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 110.dp)
                    )
                    IconButton(onClick = { vm.closeWebTab(tab.id) }, modifier = Modifier.size(22.dp)) {
                        Icon(Icons.Filled.Close, "Close", tint = c.subtext, modifier = Modifier.size(13.dp))
                    }
                }
            }
            IconButton(onClick = { showPicker = true }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.Add, "Add Web AI", tint = c.text)
            }
        }

        if (active == null) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("No Web AI tab", color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text("Add Claude, ChatGPT, Grok, Gemini or any custom URL.", color = c.subtext, fontSize = 13.sp)
                Spacer(Modifier.height(16.dp))
                TextButton(onClick = { showPicker = true }) { Text("+ Add Web AI", color = c.accent) }
            }
        }
        // All opened views stay attached; only the selected tab is visible and handles Back.
        Box(Modifier.weight(1f).fillMaxWidth()) {
            allTabs.filter { visited[it.id] == true }.sortedBy { it.id == active?.id }.forEach { item ->
                val shown = active?.id == item.id && visible
                key(item.id) { WebSessionView(vm, item, holders, shown, Modifier.fillMaxSize().alpha(if (shown) 1f else 0f)) }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebSessionView(vm: MainViewModel, tab: WebTab, holders: MutableMap<String, WebViewHolder>, visible: Boolean, modifier: Modifier = Modifier) {
    val c = LocalPetaColors.current
    val context = LocalContext.current
    var progress by remember { mutableStateOf(0) }
    var pageTitle by remember { mutableStateOf(tab.title) }
    var currentUrl by remember { mutableStateOf(tab.url) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var prompt by remember { mutableStateOf("") }
    var showSendBar by remember { mutableStateOf(false) }
    var askResult by remember { mutableStateOf<String?>(null) }
    var showConsole by remember { mutableStateOf(false) }
    var approveHost by remember(tab.id) { mutableStateOf<String?>(null) }
    if (showConsole && visible) WorkerConsole(tab = tab, onClose = { showConsole = false })
    val readerScope = rememberCoroutineScope()
    if (askResult != null) {
        AlertDialog(onDismissRequest = { askResult = null }, title = { Text("Page reader · controls") },
            text = { Text(askResult.orEmpty(), modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), fontSize = 11.sp) },
            confirmButton = { TextButton(onClick = { askResult = null }) { Text("Close") } })
    }
    var filePathCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val fileChooser = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        filePathCallback?.onReceiveValue(uris.toTypedArray())
        filePathCallback = null
    }

    val holder = remember(tab.id) {
        holders.getOrPut(tab.id) {
            val wv = WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    loadsImagesAutomatically = true
                    mediaPlaybackRequiresUserGesture = false
                    allowFileAccess = true
                    allowContentAccess = true
                    javaScriptCanOpenWindowsAutomatically = true
                    setSupportMultipleWindows(false)
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    userAgentString = userAgentString.replace("; wv", "") + " TSRKWebAI/1.0"
                    cacheMode = WebSettings.LOAD_DEFAULT
                    useWideViewPort = true
                    loadWithOverviewMode = true
                }
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                setDownloadListener { url, _, _, _, _ ->
                    InboxStore.add(context, InboxItem(
                        title = "Web AI download",
                        body = "Download requested: $url",
                        kind = "download",
                        actionLabel = "Open",
                        actionData = url
                    ))
                }
            }
            WebViewHolder(wv)
        }
    }
    WebAiBridge.register(tab.id, holder.webView)
    approveHost?.let { candidate ->
        AlertDialog(
            onDismissRequest = { approveHost = null },
            title = { Text(if (candidate.isBlank()) "Site cannot be approved" else "Approve current site?") },
            text = { Text(if (candidate.isBlank()) "Only a secure HTTPS site on the standard port without URL credentials can be approved."
                else "Currently approved: ${tab.automationHost.ifBlank { "none" }}\nNew site: $candidate\n\nOnly approve if you trust this site. TSRK may read and send messages on this exact host for this tab. Other hosts remain blocked; existing approval is replaced. No message is sent now.") },
            confirmButton = { if (candidate.isNotBlank()) TextButton(onClick = {
                val actualUrl = holder.webView.url.orEmpty()
                vm.approveWebAutomationHost(tab.id, candidate, actualUrl)
                approveHost = null
            }) { Text("Approve site") } },
            dismissButton = { TextButton(onClick = { approveHost = null }) { Text("Cancel") } }
        )
    }

    DisposableEffect(tab.id) {
        val wv = holder.webView
        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                currentUrl = url.orEmpty(); canGoBack = view?.canGoBack() == true; canGoForward = view?.canGoForward() == true
            }
            override fun onPageFinished(view: WebView?, url: String?) {
                currentUrl = url.orEmpty(); canGoBack = view?.canGoBack() == true; canGoForward = view?.canGoForward() == true
                if (url != null) vm.rememberWebTabLocation(tab.id, url)
                pageTitle = view?.title?.takeIf { it.isNotBlank() } ?: pageTitle
                view?.evaluateJavascript(
                    "(function(){var t=(document.body?document.body.innerText:'').toLowerCase();"
                        + "return (t.includes('captcha')||t.includes('verify you are human')||t.includes('cloudflare'))?'captcha':"
                        + "(t.includes('rate limit')||t.includes('usage limit')||t.includes('message limit')||t.includes('too many requests'))?'limit':'';})()"
                ) { result ->
                    val kind = result?.trim('"').orEmpty()
                    if (kind == "captcha" || kind == "limit") {
                        val msg = if (kind == "captcha") "Captcha / human check on $pageTitle" else "$pageTitle hit a usage limit"
                        InboxStore.add(
                            context,
                            InboxItem(
                                title = msg,
                                body = "$msg at $currentUrl. Open the tab to solve it or switch to another AI.",
                                kind = kind,
                                actionLabel = "Open tab",
                                actionData = currentUrl
                            )
                        )
                    }
                }
            }
        }
        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) { progress = newProgress }
            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) pageTitle = title
            }
            override fun onShowFileChooser(
                webView: WebView?,
                callback: ValueCallback<Array<Uri>>?,
                params: FileChooserParams?
            ): Boolean {
                if (WebAiBridge.handleFileChooser(tab.id, webView, callback, params)) return true
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback
                val types = params?.acceptTypes?.filter { it.isNotBlank() }?.toTypedArray()
                fileChooser.launch(if (types.isNullOrEmpty()) arrayOf("*/*") else types)
                return true
            }
        }
        if (holder.loadedUrl.isBlank()) {
            holder.loadedUrl = tab.lastUrl ?: tab.url
            wv.loadUrl(holder.loadedUrl)
        }
        onDispose { }
    }

    BackHandler(enabled = visible && canGoBack) { holder.webView.goBack() }

    Column(modifier) {
        // Browser bar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { holder.webView.goBack() }, enabled = canGoBack, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.ArrowBack, "Back", tint = if (canGoBack) c.text else c.border, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = { holder.webView.goForward() }, enabled = canGoForward, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.ArrowForward, "Forward", tint = if (canGoForward) c.text else c.border, modifier = Modifier.size(18.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(pageTitle, color = c.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(currentUrl, color = c.subtext, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { holder.webView.reload() }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.Refresh, "Reload", tint = c.text, modifier = Modifier.size(18.dp))
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Filled.MoreVert, "More", tint = c.text, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(c.surface)) {
                    DropdownMenuItem(
                        text = { Text("Approve current site for automation", color = c.text) },
                        onClick = { menu = false; approveHost = com.peta.workspace.web.HttpsHostPolicy.host(holder.webView.url.orEmpty()).orEmpty() }
                    )
                    DropdownMenuItem(
                        text = { Text("Test console", color = c.text) },
                        onClick = { menu = false; showConsole = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Reader view · controls", color = c.text) },
                        onClick = { menu = false; askResult = "Scanning…"; readerScope.launch {
                            val scanned = WebAiBridge.scanPage(tab.id, tab.automationHost)
                            askResult = runCatching { org.json.JSONObject(scanned).toString(2) }.getOrDefault(scanned)
                        } }
                    )
                    DropdownMenuItem(
                        text = { Text("Send page to TSRK", color = c.text) },
                        onClick = {
                            menu = false
                            holder.webView.evaluateJavascript(
                                "(function(){return document.body ? document.body.innerText.substring(0,20000) : '';})()"
                            ) { raw ->
                                val text = raw?.trim('"')?.replace("\\n", "\n")?.replace("\\\"", "\"") ?: ""
                                vm.sendWebPageToAgent(pageTitle, currentUrl, text)
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Ask this page", color = c.text) },
                        onClick = { menu = false; showSendBar = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Use for this chat", color = c.text) },
                        onClick = { menu = false; vm.setChatWebTab(tab.id) }
                    )
                    DropdownMenuItem(
                        text = { Text("Desktop site", color = c.text) },
                        onClick = {
                            menu = false
                            val s = holder.webView.settings
                            s.userAgentString = if (s.userAgentString.contains("Mobile")) {
                                s.userAgentString.replace("Mobile", "")
                            } else s.userAgentString + " Mobile"
                            holder.webView.reload()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Report problem", color = c.text) },
                        onClick = {
                            menu = false
                            InboxStore.add(
                                context,
                                InboxItem(
                                    title = "$pageTitle needs attention",
                                    body = "Captcha, login wall or page problem at $currentUrl",
                                    kind = "web_problem"
                                )
                            )
                        }
                    )
                }
            }
        }
        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = c.accent,
                trackColor = Color.Transparent
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(factory = { holder.webView }, modifier = Modifier.fillMaxSize())
        }
        if (showSendBar) {
            Surface(color = c.surface, tonalElevation = 0.dp) {
                Column(Modifier.fillMaxWidth().padding(10.dp)) {
                    Text("Ask TSRK about this page", color = c.subtext, fontSize = 11.sp, modifier = Modifier.padding(bottom = 6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(
                            value = prompt, onValueChange = { prompt = it },
                            textStyle = TextStyle(color = c.text, fontSize = 14.sp),
                            cursorBrush = SolidColor(c.accent),
                            modifier = Modifier.weight(1f).background(c.surfaceHigh, RoundedCornerShape(12.dp)).padding(10.dp),
                            decorationBox = { inner ->
                                if (prompt.isEmpty()) Text("e.g. summarize this answer", color = c.subtext, fontSize = 14.sp)
                                inner()
                            }
                        )
                        IconButton(onClick = {
                            val q = prompt
                            holder.webView.evaluateJavascript(
                                "(function(){return document.body ? document.body.innerText.substring(0,20000) : '';})()"
                            ) { raw ->
                                val text = raw?.trim('"')?.replace("\\n", "\n")?.replace("\\\"", "\"") ?: ""
                                vm.sendWebPageToAgent(pageTitle, currentUrl, "$q\n\n$text")
                                showSendBar = false
                                prompt = ""
                            }
                        }) { Icon(Icons.Filled.Send, "Send", tint = c.accent) }
                        IconButton(onClick = { showSendBar = false }) { Icon(Icons.Filled.Close, "Close", tint = c.subtext) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebAiPicker(
    presets: List<WebAiPreset>,
    onDismiss: () -> Unit,
    onPick: (WebAiPreset) -> Unit,
    onAddCustom: () -> Unit,
    onRemoveCustom: (String) -> Unit
) {
    val c = LocalPetaColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Add Web AI", color = c.text) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(presets, key = { it.id }) { p ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(p) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(32.dp).background(Color(p.color), CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Text(p.initials, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, color = c.text, fontSize = 14.sp)
                            Text(p.url, color = c.subtext, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (p.custom) {
                            TextButton(onClick = { onRemoveCustom(p.id) }) { Text("Remove", color = c.red, fontSize = 11.sp) }
                        }
                    }
                }
                item {
                    TextButton(onClick = onAddCustom, modifier = Modifier.fillMaxWidth()) {
                        Text("+ Custom URL", color = c.accent)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = c.subtext) } }
    )
}

@Composable
private fun CustomWebAiDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    val c = LocalPetaColors.current
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Custom Web AI", color = c.text) },
        text = {
            Column {
                Text("Name", color = c.subtext, fontSize = 12.sp)
                BasicTextField(
                    value = name, onValueChange = { name = it },
                    textStyle = TextStyle(color = c.text, fontSize = 15.sp),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).background(c.surfaceHigh, RoundedCornerShape(10.dp)).padding(12.dp)
                )
                Text("URL", color = c.subtext, fontSize = 12.sp)
                BasicTextField(
                    value = url, onValueChange = { url = it },
                    textStyle = TextStyle(color = c.text, fontSize = 15.sp),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).background(c.surfaceHigh, RoundedCornerShape(10.dp)).padding(12.dp),
                    decorationBox = { inner ->
                        if (url.isEmpty()) Text("https://", color = c.subtext, fontSize = 15.sp)
                        inner()
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank() && url.isNotBlank()) onAdd(name, url) }) {
                Text("Add", color = c.accent)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.subtext) } }
    )
}
