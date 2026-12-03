package com.peta.workspace.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peta.workspace.data.Chat
import com.peta.workspace.ui.theme.LocalPetaColors
import kotlinx.coroutines.launch

@Composable
fun PetaRoot(vm: MainViewModel) {
    val c = LocalPetaColors.current
    val tab by vm.tab.collectAsState()
    val toast by vm.toast.collectAsState()
    val chats by vm.chats.collectAsState()
    val inbox by vm.inbox.collectAsState()
    val approval by vm.approval.collectAsState()
    val busy by vm.busy.collectAsState()
    val hotelBusy by vm.hotelBusy.collectAsState()
    val navHistory by vm.navHistory.collectAsState()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val edgeThreshold = with(LocalDensity.current) { 60.dp.toPx() }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var search by remember { mutableStateOf("") }
    var deleteChatId by remember { mutableStateOf<String?>(null) }
    deleteChatId?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteChatId = null },
            title = { Text("Delete chat?") },
            text = { Text("This chat and its AI rooms will be deleted. Saved message exports remain in Saved; website conversations are not deleted.") },
            confirmButton = { TextButton(onClick = { vm.deleteChat(id); deleteChatId = null }) { Text("Delete", color = c.red) } },
            dismissButton = { TextButton(onClick = { deleteChatId = null }) { Text("Cancel") } }
        )
    }
    val unread = inbox.count { !it.read }

    LaunchedEffect(toast) {
        val msg = toast ?: return@LaunchedEffect
        snackbar.showSnackbar(msg)
        vm.clearToast()
    }

    fun go(t: MainTab) {
        vm.selectTab(t)
        scope.launch { drawerState.close() }
    }

    approval?.let { request ->
        var detailsExpanded by remember(request) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { vm.answerApproval(false) },
            title = { Text("Allow ${request.summary}?") },
            text = { Column {
                Text(if (request.canAllowAll) "Allow all skips future confirmations, including file sharing and writes. Deletes still require confirmation." else "This action always requires confirmation.", fontSize = 12.sp)
                Text(request.details, maxLines = if (detailsExpanded) 12 else 3, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                TextButton(onClick = { detailsExpanded = !detailsExpanded }) { Text(if (detailsExpanded) "Less" else "View details") }
            } },
            confirmButton = { Row {
                TextButton(onClick = { vm.answerApproval(true) }) { Text("Allow once") }
                if (request.canAllowAll) TextButton(onClick = { vm.answerApproval(true, allowAll = true) }) { Text("Allow all") }
            } },
            dismissButton = { TextButton(onClick = { vm.answerApproval(false) }) { Text("Deny") } }
        )
    }
    BackHandler(enabled = drawerState.isOpen || navHistory.isNotEmpty() || tab != MainTab.CHAT) {
        if (drawerState.isOpen) scope.launch { drawerState.close() }
        else if (navHistory.isNotEmpty()) vm.goBack()
        else vm.selectTab(MainTab.CHAT, recordHistory = false)
    }
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = c.bg,
                modifier = Modifier.width(300.dp).fillMaxHeight()
            ) {
                DrawerContent(
                    chats = chats,
                    search = search,
                    onSearch = { search = it },
                    currentTab = tab,
                    unread = unread,
                    onNewChat = {
                        vm.newChat()
                        scope.launch { drawerState.close() }
                    },
                    onOpenChat = {
                        vm.openChat(it)
                        scope.launch { drawerState.close() }
                    },
                    onDeleteChat = { deleteChatId = it },
                    onGo = { go(it) }
                )
            }
        }
    ) {
        Scaffold(
            containerColor = c.bg,
            snackbarHost = { SnackbarHost(snackbar) }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                // Keep the WebViews mounted across navigation so a logged-in tab can answer chat.
                WebAiScreen(vm, onOpenDrawer = { scope.launch { drawerState.open() } },
                    visible = tab == MainTab.WEB, modifier = Modifier.fillMaxSize().alpha(if (tab == MainTab.WEB) 1f else 0f))
                if (tab != MainTab.WEB) {
                    Column(Modifier.fillMaxSize().background(c.bg)) {
                        if (tab != MainTab.CHAT && tab != MainTab.TOOLS) {
                            IconButton(onClick = { scope.launch { drawerState.open() } }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Filled.Menu, "Menu", tint = c.text)
                            }
                        }
                        AnimatedContent(targetState = tab, transitionSpec = {
                            fadeIn(tween(160)) togetherWith fadeOut(tween(110))
                        }, label = "tab") { t ->
                            when (t) {
                                MainTab.CHAT -> ChatScreen(vm, onOpenDrawer = { scope.launch { drawerState.open() } })
                                MainTab.TOOLS -> ToolsScreen(vm, onOpenDrawer = { scope.launch { drawerState.open() } })
                                MainTab.PROJECTS -> ProjectsScreen(vm)
                                MainTab.SAVED -> SavedScreen(vm)
                                MainTab.INBOX -> InboxScreen(vm)
                                MainTab.SETTINGS -> SettingsScreen(vm)
                                MainTab.WEB -> Box(Modifier.fillMaxSize())
                                MainTab.HOTEL -> HotelScreen(vm)
                            }
                        }
                    }
                }
                // Only the narrow left edge opens the drawer; ordinary swipes remain with the page.
                if (!drawerState.isOpen) {
                    Box(Modifier.align(Alignment.CenterStart).width(20.dp).fillMaxHeight()
                        .pointerInput(edgeThreshold) {
                            var distance = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { distance = 0f },
                                onHorizontalDrag = { change, delta -> distance += delta; change.consume() },
                                onDragEnd = { if (distance > edgeThreshold) scope.launch { drawerState.open() } }
                            )
                        })
                }
                if (hotelBusy && tab != MainTab.HOTEL) {
                    androidx.compose.material3.FilledTonalButton(onClick = { vm.stopHotel() }, modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)) { Text("Stop room") }
                }
                if (busy && tab != MainTab.CHAT) {
                    androidx.compose.material3.FilledTonalButton(onClick = { vm.stop() }, modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
                        Text("Stop")
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerContent(
    chats: List<Chat>,
    search: String,
    onSearch: (String) -> Unit,
    currentTab: MainTab,
    unread: Int,
    onNewChat: () -> Unit,
    onOpenChat: (String) -> Unit,
    onDeleteChat: (String) -> Unit,
    onGo: (MainTab) -> Unit
) {
    val c = LocalPetaColors.current
    val filtered = chats.filter { search.isBlank() || it.title.contains(search, true) }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(30.dp).background(c.text, CircleShape),
                contentAlignment = Alignment.Center
            ) { Text("T", color = c.bg, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
            Spacer(Modifier.width(10.dp))
            Text("TSRK", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { onGo(MainTab.SETTINGS) }) {
                Icon(Icons.Filled.Settings, "Settings", tint = c.subtext, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.text).clickable { onNewChat() }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Add, null, tint = c.bg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("New chat", color = c.bg, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, null, tint = c.subtext, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (search.isEmpty()) Text("Search chats", color = c.subtext, fontSize = 13.sp)
                androidx.compose.foundation.text.BasicTextField(
                    value = search, onValueChange = onSearch,
                    textStyle = androidx.compose.ui.text.TextStyle(color = c.text, fontSize = 13.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        DrawerNavItem(Icons.Filled.ChatBubbleOutline, "Chat", currentTab == MainTab.CHAT) { onGo(MainTab.CHAT) }
        DrawerNavItem(Icons.Filled.Language, "Web AI", currentTab == MainTab.WEB) { onGo(MainTab.WEB) }
        DrawerNavItem(Icons.Filled.ChatBubbleOutline, "AI rooms", currentTab == MainTab.HOTEL) { onGo(MainTab.HOTEL) }
        DrawerNavItem(Icons.Filled.Folder, "Projects", currentTab == MainTab.PROJECTS) { onGo(MainTab.PROJECTS) }
        DrawerNavItem(Icons.Filled.Terminal, "Tools", currentTab == MainTab.TOOLS) { onGo(MainTab.TOOLS) }
        DrawerNavItem(Icons.Filled.Bookmark, "Saved", currentTab == MainTab.SAVED) { onGo(MainTab.SAVED) }
        DrawerNavItem(Icons.Filled.NotificationsNone, "Inbox", currentTab == MainTab.INBOX, unread) { onGo(MainTab.INBOX) }
        Spacer(Modifier.height(8.dp))
        Text("Recent", color = c.subtext, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            items(filtered, key = { it.id }) { chat ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onOpenChat(chat.id) }
                        .padding(horizontal = 10.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            chat.title.ifBlank { "New chat" }, color = c.text, fontSize = 13.5.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            chat.messages.lastOrNull()?.text?.take(48)?.ifBlank { "No messages" } ?: "No messages",
                            color = c.subtext, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { onDeleteChat(chat.id) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Delete, "Delete", tint = c.subtext, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badge: Int = 0,
    onClick: () -> Unit
) {
    val c = LocalPetaColors.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (selected) c.surfaceHigh else androidx.compose.ui.graphics.Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (badge > 0) {
            BadgedBox(badge = { Badge(containerColor = c.red) { Text("$badge") } }) {
                Icon(icon, label, tint = if (selected) c.text else c.subtext, modifier = Modifier.size(20.dp))
            }
        } else {
            Icon(icon, label, tint = if (selected) c.text else c.subtext, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(label, color = if (selected) c.text else c.subtext, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}
