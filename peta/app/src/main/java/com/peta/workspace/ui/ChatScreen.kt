package com.peta.workspace.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peta.workspace.data.Chat
import com.peta.workspace.data.Message
import com.peta.workspace.data.Role
import com.peta.workspace.data.SettingsStore
import com.peta.workspace.data.ToolActivity
import com.peta.workspace.ui.theme.LocalPetaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(vm: MainViewModel, onOpenDrawer: () -> Unit) {
    val c = LocalPetaColors.current
    val chat by vm.current.collectAsState()
    val busy by vm.busy.collectAsState()
    val liveText by vm.liveText.collectAsState()
    val liveTools by vm.liveTools.collectAsState()
    val draft by vm.draft.collectAsState()
    val attachments by vm.attachments.collectAsState()
    val settings by vm.aiSettings.collectAsState()
    val researchMode by vm.researchMode.collectAsState()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    var showModelMenu by remember { mutableStateOf(false) }
    var showWebMenu by remember { mutableStateOf(false) }
    var showWorkerStatus by remember { mutableStateOf(false) }
    var confirmAllowAll by remember { mutableStateOf(false) }
    var permission by remember { mutableStateOf(com.peta.workspace.agent.AgentSettings.load(context).permission) }
    var attachType by remember { mutableStateOf("*/*") }
    val webTabs by vm.webTabs.collectAsState()
    var renameTarget by remember { mutableStateOf<Chat?>(null) }
    var renameText by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.addAttachments(uris)
    }
    fun pickAttach(mime: String) {
        attachType = mime
        picker.launch(arrayOf(mime))
    }

    val workers = webTabs.filter { it.chatId == chat?.id }
    if (showWorkerStatus) {
        WorkerStatusDialog(workers = workers, onDismiss = { showWorkerStatus = false }, onOpen = { id ->
            showWorkerStatus = false
            if (id != null) vm.selectWebTab(id)
            vm.selectTab(MainTab.WEB)
        })
    }
    val messages = chat?.messages.orEmpty()
    LaunchedEffect(messages.size, liveText, liveTools.size) {
        val count = messages.size + if (busy) 1 else 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    if (confirmAllowAll) {
        AlertDialog(onDismissRequest = { confirmAllowAll = false }, title = { Text("Allow all actions?") },
            text = { Text("Most web actions, writes and uploads will run without asking. Deletes still require confirmation; sensitive-name and folder limits remain. Review the task before enabling.") },
            confirmButton = { TextButton(onClick = { permission = com.peta.workspace.agent.AgentPermission.ALL; vm.setAgentPermission(permission); vm.setDraft(""); confirmAllowAll = false }) { Text("Allow all") } },
            dismissButton = { TextButton(onClick = { confirmAllowAll = false }) { Text("Cancel") } })
    }

    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = c.surface,
            title = { Text("Rename chat", color = c.text) },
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
                    renameTarget?.let { vm.renameChat(it.id, renameText.ifBlank { "New chat" }) }
                    renameTarget = null
                }) { Text("Save", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel", color = c.subtext) } }
        )
    }

    Column(Modifier.fillMaxSize().background(c.bg).imePadding()) {
        // Top bar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onOpenDrawer) { Icon(Icons.Filled.Menu, "Menu", tint = c.text) }
            Column(Modifier.weight(1f)) {
                Text(
                    chat?.title?.ifBlank { "New chat" } ?: "TSRK",
                    color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).background(if (busy) c.green else c.subtext, CircleShape))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (busy) "Working" else if (chat?.agentMode == true) "Agent mode · ${settings.model}" else chat?.directWebTabId?.let { id -> webTabs.firstOrNull { it.id == id }?.title?.plus(" · Web") } ?: "${settings.preset.name} · ${settings.model}",
                        color = c.subtext, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box {
                IconButton(onClick = { showModelMenu = true }) { Icon(Icons.Filled.ArrowDropDown, "Model", tint = c.text) }
                DropdownMenu(
                    expanded = showModelMenu, onDismissRequest = { showModelMenu = false },
                    modifier = Modifier.background(c.surface)
                ) {
                    com.peta.workspace.ai.AiSettingsStore.configuredProviders(context).forEach { p ->
                        DropdownMenuItem(
                            text = { Text(p.name, color = c.text) },
                            onClick = {
                                vm.switchProvider(p.id)
                                showModelMenu = false
                            },
                            trailingIcon = {
                                if (p.id == settings.providerId) Icon(Icons.Filled.Check, null, tint = c.accent)
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Manage providers", color = c.accent) },
                        onClick = { showModelMenu = false; vm.selectTab(MainTab.SETTINGS) }
                    )
                }
            }
            Box {
                IconButton(onClick = { showWebMenu = true }, enabled = !busy) {
                    Icon(
                        Icons.Filled.Language, "Web AI tab",
                        tint = if (chat?.webTabId != null) c.accent else c.subtext
                    )
                }
                DropdownMenu(
                    expanded = showWebMenu, onDismissRequest = { showWebMenu = false },
                    modifier = Modifier.background(c.surface)
                ) {
                    DropdownMenuItem(
                        text = { Text("Agent mode", color = c.text) },
                        onClick = { vm.setAgentMode(true); showWebMenu = false },
                        trailingIcon = { if (chat?.agentMode == true) Icon(Icons.Filled.Check, null, tint = c.accent) }
                    )
                    DropdownMenuItem(
                        text = { Text("API chat", color = c.text) },
                        onClick = { vm.setDirectWebTab(null); showWebMenu = false },
                        trailingIcon = { if (chat?.directWebTabId == null && chat?.agentMode != true) Icon(Icons.Filled.Check, null, tint = c.accent) }
                    )
                    webTabs.filter { it.chatId == chat?.id }.forEach { t ->
                        DropdownMenuItem(
                            text = { Text("Direct: ${t.title}", color = c.text) },
                            onClick = { vm.setDirectWebTab(t.id); showWebMenu = false },
                            trailingIcon = { if (t.id == chat?.directWebTabId) Icon(Icons.Filled.Check, null, tint = c.accent) }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Open Web AI", color = c.accent) },
                        onClick = { showWebMenu = false; vm.selectTab(MainTab.WEB) }
                    )
                }
            }
            IconButton(onClick = {
                renameTarget = chat
                renameText = chat?.title.orEmpty()
            }) { Icon(Icons.Filled.Edit, "Rename", tint = c.subtext) }
            IconButton(onClick = { vm.newChat() }) { Icon(Icons.Filled.Add, "New chat", tint = c.text) }
        }

        if (chat?.agentMode == true) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Agent · ${workers.size} workers", color = c.accent, fontSize = 12.sp, modifier = Modifier.clickable { showWorkerStatus = true }.padding(end = 16.dp, top = 5.dp, bottom = 5.dp))
                Text("Controls", color = c.subtext, fontSize = 12.sp, modifier = Modifier.clickable { vm.openAgentSettings() }.padding(vertical = 5.dp))
            }
        }

        // Messages
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty() && !busy) {
                if (chat?.agentMode == true) AgentEmptyState(onSuggestion = { vm.setDraft(it) }) else EmptyState(onSuggestion = { vm.setDraft(it) })
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        MessageRow(msg = msg, vm = vm)
                    }
                    if (busy) {
                        item("live") {
                            Column {
                                if (liveTools.isNotEmpty()) ToolTimeline(liveTools)
                                if (liveText.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) { TypingDot(); Spacer(Modifier.width(6.dp)); Text("TSRK", color = c.subtext, fontSize = 11.sp) }
                                    MarkdownText(liveText, modifier = Modifier.padding(top = 4.dp), fontSize = 15f)
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                                        TypingDot()
                                        Spacer(Modifier.width(8.dp))
                                        Text(liveTools.lastOrNull()?.summary ?: "Thinking…", color = c.subtext, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (draft.trimStart().startsWith("/") && !busy) {
            val command = draft.trim().lowercase()
            val choices = listOf("/ask" to com.peta.workspace.agent.AgentPermission.ASK, "/smart" to com.peta.workspace.agent.AgentPermission.SMART, "/step" to com.peta.workspace.agent.AgentPermission.STEP, "/allow" to com.peta.workspace.agent.AgentPermission.ALL)
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(max = 240.dp).verticalScroll(rememberScrollState()).background(c.surface, RoundedCornerShape(14.dp)).padding(8.dp)) {
                Text("Shortcuts", color = c.subtext, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp))
                listOf("/rooms" to "Open AI rooms", "/web" to "Open Web AI tabs", "/agent" to "Agent mode", "/api" to "API chat").filter { command == "/" || it.first.startsWith(command) }.forEach { (shortcut, label) ->
                    Row(Modifier.fillMaxWidth().clickable {
                        vm.setDraft("")
                        when (shortcut) {
                            "/rooms" -> vm.selectTab(MainTab.HOTEL)
                            "/web" -> vm.selectTab(MainTab.WEB)
                            "/agent" -> vm.setAgentMode(true)
                            "/api" -> vm.setDirectWebTab(null)
                        }
                    }.padding(horizontal = 8.dp, vertical = 9.dp)) {
                        Text(shortcut, color = c.accent, fontSize = 13.sp, modifier = Modifier.width(72.dp)); Text(label, color = c.text, fontSize = 13.sp)
                    }
                }
                if (chat?.agentMode == true) choices.filter { command == "/" || it.first.startsWith(command) }.forEach { (shortcut, mode) ->
                    Row(Modifier.fillMaxWidth().clickable {
                        if (mode == com.peta.workspace.agent.AgentPermission.ALL) confirmAllowAll = true
                        else { permission = mode; vm.setAgentPermission(mode); vm.setDraft("") }
                    }.padding(horizontal = 8.dp, vertical = 9.dp)) {
                        Text(shortcut, color = c.accent, fontSize = 13.sp, modifier = Modifier.width(72.dp)); Text(mode.label, color = c.text, fontSize = 13.sp)
                    }
                }
            }
        }
        // Composer
        Composer(
            draft = draft,
            onDraft = vm::setDraft,
            busy = busy,
            attachments = attachments,
            onRemoveAttachment = { idx -> attachments.getOrNull(idx)?.let { vm.removeAttachment(it.path) } },
            onSend = { vm.send() },
            onStop = { vm.stop() },
            onAttach = { mime -> pickAttach(mime) },
            sendOnEnter = SettingsStore.sendWithEnter(context),
            researchMode = researchMode,
            researchEnabled = chat?.directWebTabId == null,
            onResearch = vm::setResearchMode
        )
    }
}

@Composable
private fun ModeChoice(label: String, selected: Boolean, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LocalPetaColors.current
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(if (selected) c.surfaceHigh else Color.Transparent).clickable(enabled = enabled, onClick = onClick).padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (selected) c.accent else c.subtext, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
    }
}

@Composable
private fun WorkerStatusDialog(workers: List<com.peta.workspace.web.WebTab>, onDismiss: () -> Unit, onOpen: (String?) -> Unit) {
    val c = LocalPetaColors.current
    val statuses = remember { mutableStateMapOf<String, String>() }
    var refresh by remember { mutableStateOf(0) }
    LaunchedEffect(workers.map { it.id }, refresh) {
        statuses.clear()
        coroutineScope {
            workers.forEach { tab -> launch {
                statuses[tab.id] = "Checking…"
                statuses[tab.id] = com.peta.workspace.web.WebAiBridge.status(tab.id)
            } }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Web AI workers", color = c.text) },
        text = {
            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                Text("Open each tab and sign in. Status is a page heuristic, not proof of login or successful messaging.", color = c.subtext, fontSize = 12.sp)
                if (workers.isEmpty()) Text("No workers in this chat yet. Add one in Web AI.", color = c.text, modifier = Modifier.padding(top = 12.dp), fontSize = 13.sp)
                workers.forEach { tab ->
                    Column(Modifier.fillMaxWidth().clickable { onOpen(tab.id) }.padding(vertical = 9.dp)) {
                        Text(tab.title, color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(statuses[tab.id] ?: "Checking…", color = c.subtext, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onOpen(null) }) { Text("Open Web AI") } },
        dismissButton = { Row { TextButton(onClick = { refresh++ }) { Text("Refresh") }; TextButton(onClick = onDismiss) { Text("Close") } } }
    )
}

@Composable
private fun AgentEmptyState(onSuggestion: (String) -> Unit) {
    val c = LocalPetaColors.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 18.dp), verticalArrangement = Arrangement.Center) {
        Text("Your master agent", color = c.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("The API model can delegate tasks to your Web AI tabs, read replies and follow up. Approve actions when asked.", color = c.subtext, fontSize = 13.sp, lineHeight = 19.sp)
        Spacer(Modifier.height(14.dp))
        Text("1. Set up an API provider\n2. Add and sign in to Web AI workers\n3. Give the agent a task", color = c.text, fontSize = 13.sp, lineHeight = 21.sp)
        Spacer(Modifier.height(16.dp))
        Surface(color = c.surface, shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, c.border), modifier = Modifier.fillMaxWidth().clickable {
            onSuggestion("Ask DeepSeek to write a Python function that checks whether a number is prime. Ask Gemini to review it, then summarize their actual replies.")
        }) { Text("Try an example: delegate code, get a review →", color = c.accent, fontSize = 13.sp, modifier = Modifier.padding(14.dp)) }
    }
}

@Composable
private fun EmptyState(onSuggestion: (String) -> Unit) {
    val c = LocalPetaColors.current
    val suggestions = listOf(
        "Plan a small project and create its files",
        "Search the web and summarize with sources",
        "Write a script and run it in the terminal",
        "Set a timer to remind me in 30 minutes"
    )
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("TSRK", color = c.text, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("Your private AI workspace", color = c.subtext, fontSize = 14.sp)
        Spacer(Modifier.height(26.dp))
        suggestions.forEach { s ->
            Surface(
                color = c.surface, shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, c.border),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onSuggestion(s) }
            ) {
                Text(s, color = c.text, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
            }
        }
    }
}

@Composable
private fun TypingDot() {
    val c = LocalPetaColors.current
    val t = rememberInfiniteTransition(label = "dot")
    val a by t.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "a"
    )
    Box(Modifier.size(8.dp).alpha(a).background(c.accent, CircleShape))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageRow(msg: Message, vm: MainViewModel) {
    val c = LocalPetaColors.current
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val copy = { text: String ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("TSRK", text))
    }
    val share = {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, msg.text)
        }
        context.startActivity(Intent.createChooser(intent, "Share"))
    }

    Column(Modifier.fillMaxWidth()) {
        if (msg.role == Role.USER) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Surface(
                    color = c.surfaceHigh, shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
                    modifier = Modifier.widthIn(max = 320.dp).combinedClickable(
                        onClick = {}, onLongClick = { menu = true }
                    )
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        if (msg.attachments.isNotEmpty()) {
                            Text(
                                msg.attachments.joinToString(", ") { it.name },
                                color = c.accent, fontSize = 11.sp, modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        Text(msg.text, color = c.text, fontSize = 15.sp, lineHeight = 22.sp)
                        if (msg.text.isNotBlank()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                IconButton(onClick = { copy(msg.text) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Filled.ContentCopy, "Copy", tint = c.subtext, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(c.surface)) {
                        DropdownMenuItem(text = { Text("Copy", color = c.text) }, onClick = { copy(msg.text); menu = false })
                        DropdownMenuItem(text = { Text("Share", color = c.text) }, onClick = { share(); menu = false })
                        DropdownMenuItem(text = { Text("Delete", color = c.red) }, onClick = { vm.deleteMessage(msg.id); menu = false })
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(22.dp).background(c.text, CircleShape),
                        contentAlignment = Alignment.Center
                    ) { Text("T", color = c.bg, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    Spacer(Modifier.width(7.dp))
                    Text(
                        msg.modelTag.ifBlank { "TSRK" }, color = c.subtext, fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    Text(
                        SimpleDateFormat("HH:mm", Locale.US).format(Date(msg.createdAt)),
                        color = c.subtext, fontSize = 10.sp
                    )
                }
                if (msg.toolCalls.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    ToolTimeline(msg.toolCalls)
                }
                if (msg.text.isNotBlank()) {
                    MarkdownText(msg.text, modifier = Modifier.padding(top = 6.dp))
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallAction(Icons.Filled.ContentCopy, "Copy") { copy(msg.text) }
                    SmallAction(Icons.Filled.Share, "Share") { share() }
                    SmallAction(if (msg.liked == true) Icons.Filled.ThumbUp else Icons.Filled.ThumbUp, "Good", tint = if (msg.liked == true) c.green else c.subtext) {
                        vm.toggleLike(msg.id, true)
                    }
                    SmallAction(Icons.Filled.ThumbDown, "Bad", tint = if (msg.liked == false) c.red else c.subtext) {
                        vm.toggleLike(msg.id, false)
                    }
                    SmallAction(if (msg.bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, "Save",
                        tint = if (msg.bookmarked) c.amber else c.subtext) { vm.toggleBookmark(msg.id) }
                    SmallAction(Icons.Filled.Refresh, "Regenerate") { vm.regenerate() }
                }
            }
        }
    }
}

@Composable
private fun SmallAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = LocalPetaColors.current.subtext,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, modifier = Modifier.size(34.dp)) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun ToolTimeline(tools: List<ToolActivity>) {
    val c = LocalPetaColors.current
    var expanded by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(bottom = 6.dp)
            .background(c.surface, RoundedCornerShape(12.dp))
            .border(1.dp, c.border, RoundedCornerShape(12.dp))
            .clickable { expanded = !expanded }
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(7.dp).background(
                    when {
                        tools.any { it.running } -> c.amber
                        tools.any { it.error } -> c.red
                        else -> c.green
                    }, CircleShape
                )
            )
            Spacer(Modifier.width(7.dp))
            Text(
                if (tools.any { it.running }) "Working · ${tools.last().summary}"
                else "${tools.size} tool${if (tools.size > 1) "s" else " used"}",
                color = c.subtext, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(if (expanded) "Hide" else "Show", color = c.accent, fontSize = 11.sp)
        }
        AnimatedVisibility(expanded || tools.any { it.running }) {
            Column(Modifier.padding(top = 8.dp)) {
                tools.forEach { t ->
                    Column(Modifier.padding(vertical = 3.dp)) {
                        Text(
                            "${if (t.step > 0) "Step ${t.step} · " else ""}${if (t.running) "…" else if (t.error) "✕" else "✓"} ${t.summary}",
                            color = if (t.error) c.red else c.text, fontSize = 11.5.sp
                        )
                        if (expanded && t.output.isNotBlank()) {
                            Text(
                                t.output.take(1800), color = c.subtext, fontSize = 10.5.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                modifier = Modifier.padding(start = 12.dp, top = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Composer(
    draft: String,
    onDraft: (String) -> Unit,
    busy: Boolean,
    attachments: List<PendingAttachment>,
    onRemoveAttachment: (Int) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onAttach: (String) -> Unit,
    sendOnEnter: Boolean,
    researchMode: String,
    researchEnabled: Boolean,
    onResearch: (String) -> Unit
) {
    val c = LocalPetaColors.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
        if (attachments.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                attachments.forEachIndexed { i, att ->
                    Surface(
                        color = c.surfaceHigh, shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Row(Modifier.padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                when {
                                    att.mimeType.startsWith("image") -> Icons.Filled.Image
                                    att.mimeType.startsWith("video") -> Icons.Filled.Videocam
                                    att.mimeType.startsWith("audio") -> Icons.Filled.AudioFile
                                    else -> Icons.Filled.Description
                                },
                                null, tint = c.accent, modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(att.name, color = c.text, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
                            IconButton(onClick = { onRemoveAttachment(i) }, modifier = Modifier.size(22.dp)) {
                                Icon(Icons.Filled.Close, "Remove", tint = c.subtext, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }
        }
        if (researchEnabled && researchMode != "Chat") Text(researchMode, color = c.accent, fontSize = 11.sp, modifier = Modifier.padding(start = 12.dp, bottom = 4.dp))
        Surface(
            color = c.surface, shape = RoundedCornerShape(24.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, c.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            var attachMenu by remember { mutableStateOf(false) }
            Row(Modifier.padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
                Box {
                    IconButton(onClick = { attachMenu = true }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Filled.Add, "Tools and attachments", tint = c.subtext, modifier = Modifier.size(22.dp))
                    }
                    DropdownMenu(
                        expanded = attachMenu, onDismissRequest = { attachMenu = false },
                        modifier = Modifier.background(c.surface)
                    ) {
                        if (researchEnabled) listOf("Chat", "Search", "Deep research").forEach { mode ->
                            DropdownMenuItem(text = { Text(if (mode == researchMode) "$mode ✓" else mode, color = c.text) },
                                onClick = { attachMenu = false; onResearch(mode) })
                        }
                        DropdownMenuItem(
                            text = { Text("Photos", color = c.text) },
                            leadingIcon = { Icon(Icons.Filled.Image, null, tint = c.subtext, modifier = Modifier.size(18.dp)) },
                            onClick = { attachMenu = false; onAttach("image/*") }
                        )
                        DropdownMenuItem(
                            text = { Text("Video", color = c.text) },
                            leadingIcon = { Icon(Icons.Filled.Videocam, null, tint = c.subtext, modifier = Modifier.size(18.dp)) },
                            onClick = { attachMenu = false; onAttach("video/*") }
                        )
                        DropdownMenuItem(
                            text = { Text("Audio", color = c.text) },
                            leadingIcon = { Icon(Icons.Filled.AudioFile, null, tint = c.subtext, modifier = Modifier.size(18.dp)) },
                            onClick = { attachMenu = false; onAttach("audio/*") }
                        )
                        DropdownMenuItem(
                            text = { Text("Files", color = c.text) },
                            leadingIcon = { Icon(Icons.Filled.Description, null, tint = c.subtext, modifier = Modifier.size(18.dp)) },
                            onClick = { attachMenu = false; onAttach("*/*") }
                        )
                    }
                }
                BasicTextField(
                    value = draft,
                    onValueChange = onDraft,
                    textStyle = TextStyle(color = c.text, fontSize = 15.sp, lineHeight = 21.sp),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp, max = 140.dp).padding(vertical = 10.dp),
                    keyboardOptions = KeyboardOptions(imeAction = if (sendOnEnter) ImeAction.Send else ImeAction.Default),
                    keyboardActions = KeyboardActions(onSend = { if (!busy) onSend() }),
                    decorationBox = { inner ->
                        if (draft.isEmpty()) Text("Ask anything", color = c.subtext, fontSize = 15.sp)
                        inner()
                    }
                )
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (draft.isBlank() && !busy) c.surfaceHigh else c.text)
                        .clickable { if (busy) onStop() else if (draft.isNotBlank()) onSend() },
                    contentAlignment = Alignment.Center
                ) {
                    if (busy) Icon(Icons.Filled.Stop, "Stop", tint = c.bg, modifier = Modifier.size(18.dp))
                    else Text("↑", color = if (draft.isBlank()) c.subtext else c.bg, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
