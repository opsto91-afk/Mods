package com.peta.workspace.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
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
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var search by remember { mutableStateOf("") }

    LaunchedEffect(toast) {
        val msg = toast ?: return@LaunchedEffect
        snackbar.showSnackbar(msg)
        vm.clearToast()
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = c.bg,
                modifier = Modifier.width(300.dp).fillMaxHeight()
            ) {
                DrawerContent(
                    chats = chats,
                    search = search,
                    onSearch = { search = it },
                    onNewChat = {
                        vm.newChat()
                        scope.launch { drawerState.close() }
                    },
                    onOpenChat = {
                        vm.openChat(it)
                        scope.launch { drawerState.close() }
                    },
                    onDeleteChat = { vm.deleteChat(it) },
                    onOpenProjects = {
                        vm.selectTab(MainTab.PROJECTS)
                        scope.launch { drawerState.close() }
                    },
                    onOpenSettings = {
                        vm.selectTab(MainTab.SETTINGS)
                        scope.launch { drawerState.close() }
                    }
                )
            }
        }
    ) {
        Scaffold(
            containerColor = c.bg,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar(containerColor = c.bg, tonalElevation = 0.dp) {
                    val items = listOf(
                        Triple(MainTab.CHAT, Icons.Filled.ChatBubbleOutline, "Chat"),
                        Triple(MainTab.WEB, Icons.Filled.Language, "Web AI"),
                        Triple(MainTab.PROJECTS, Icons.Filled.Folder, "Projects"),
                        Triple(MainTab.TOOLS, Icons.Filled.Terminal, "Tools"),
                        Triple(MainTab.INBOX, Icons.Filled.NotificationsNone, "Inbox")
                    )
                    items.forEach { (t, icon, label) ->
                        val selected = tab == t
                        val unread = inbox.count { !it.read }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { vm.selectTab(t) },
                            icon = {
                                if (t == MainTab.INBOX && unread > 0) {
                                    BadgedBox(badge = { Badge(containerColor = c.red) { Text("$unread") } }) {
                                        Icon(icon, label, modifier = Modifier.size(22.dp))
                                    }
                                } else Icon(icon, label, modifier = Modifier.size(22.dp))
                            },
                            label = { Text(label, fontSize = 10.sp, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = c.text,
                                selectedTextColor = c.text,
                                indicatorColor = c.surfaceHigh,
                                unselectedIconColor = c.subtext,
                                unselectedTextColor = c.subtext
                            )
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    MainTab.CHAT -> ChatScreen(vm, onOpenDrawer = { scope.launch { drawerState.open() } })
                    MainTab.WEB -> WebAiScreen(vm)
                    MainTab.PROJECTS -> ProjectsScreen(vm)
                    MainTab.TOOLS -> ToolsScreen(vm)
                    MainTab.INBOX -> InboxScreen(vm)
                    MainTab.SETTINGS -> SettingsScreen(vm)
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
    onNewChat: () -> Unit,
    onOpenChat: (String) -> Unit,
    onDeleteChat: (String) -> Unit,
    onOpenProjects: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val c = LocalPetaColors.current
    val filtered = chats.filter { search.isBlank() || it.title.contains(search, true) }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(30.dp).background(c.text, CircleShape),
                contentAlignment = Alignment.Center
            ) { Text("P", color = c.bg, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
            Spacer(Modifier.width(10.dp))
            Text("Peta", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = onOpenProjects) {
                Icon(Icons.Filled.Folder, "Projects", tint = c.subtext, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, "Settings", tint = c.subtext, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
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
        Spacer(Modifier.height(14.dp))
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
