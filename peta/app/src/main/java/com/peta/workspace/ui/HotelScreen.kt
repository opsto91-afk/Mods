package com.peta.workspace.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peta.workspace.hotel.HotelRoom
import com.peta.workspace.ui.theme.LocalPetaColors

@Composable
fun HotelScreen(vm: MainViewModel) {
    val c = LocalPetaColors.current
    val rooms by vm.hotelRooms.collectAsState()
    val busy by vm.hotelBusy.collectAsState()
    val progress by vm.hotelProgress.collectAsState()
    val runningRoom by vm.hotelRunningRoom.collectAsState()
    val error by vm.hotelError.collectAsState()
    val chat by vm.current.collectAsState()
    val webTabs by vm.webTabs.collectAsState()
    val aiSettings by vm.aiSettings.collectAsState()
    val choices = remember(chat?.id, webTabs, aiSettings, rooms) { vm.hotelChoices() }
    var selectedId by remember(chat?.id) { mutableStateOf<String?>(null) }
    val room = rooms.firstOrNull { it.id == selectedId }
    var editing by remember { mutableStateOf(false) }
    var editingRoom by remember { mutableStateOf<HotelRoom?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var draft by remember(room?.id) { mutableStateOf("") }
    var target by remember(room?.id) { mutableStateOf<String?>(null) }
    var targetMenu by remember { mutableStateOf(false) }
    var confirmSend by remember { mutableStateOf(false) }
    var roomMenu by remember { mutableStateOf(false) }
    var showMembers by remember { mutableStateOf(false) }
    fun name(key: String) = choices.firstOrNull { it.key == key }?.name ?: "Unavailable · ${key.substringBefore(':')}"

    if (editing) HotelRoomDialog(editingRoom, choices, onDismiss = { editing = false }, onSave = { title, members, manager ->
        vm.saveHotelRoom(editingRoom?.id, title, members, manager); editing = false
    })
    if (deleting && room != null) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Delete room?") },
        text = { Text("This deletes the room and its transcript only. Web AI tabs and website conversations stay intact.") },
        confirmButton = { TextButton(onClick = { vm.deleteHotelRoom(room.id); selectedId = null; deleting = false }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } })
    if (importing && room != null) {
        var source by remember { mutableStateOf("Web reply") }
        var copied by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { importing = false }, title = { Text("Paste a reply manually") },
            text = { Column { Text("It will be labeled as user-copied, not automatically verified. Later sends may share it with room participants.", fontSize = 12.sp)
                OutlinedTextField(value = source, onValueChange = { source = it.take(60) }, label = { Text("Source label") }, singleLine = true)
                OutlinedTextField(value = copied, onValueChange = { copied = it.take(8000) }, label = { Text("Copied reply") }, modifier = Modifier.fillMaxWidth(), maxLines = 6)
            } },
            confirmButton = { TextButton(enabled = copied.isNotBlank(), onClick = { vm.importHotelReply(room.id, source, copied); importing = false }) { Text("Add to room") } },
            dismissButton = { TextButton(onClick = { importing = false }) { Text("Cancel") } })
    }
    if (showMembers && room != null) AlertDialog(onDismissRequest = { showMembers = false },
        title = { Text("Members · ${room.name}") },
        text = { Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
            Text("Tap a member to address them. Coordinator is a text role, not an app admin.", fontSize = 12.sp)
            room.members.forEach { key ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable(enabled = !busy) { target = key; showMembers = false }.padding(8.dp)) {
                        Text(name(key), fontSize = 14.sp)
                        Text((if (key.startsWith("web:")) "Web" else "API") + if (key == room.manager) " · Coordinator" else " · Member", fontSize = 11.sp)
                    }
                    if (key.startsWith("web:")) TextButton(onClick = { showMembers = false; vm.selectWebTab(key.removePrefix("web:")); vm.selectTab(MainTab.WEB) }) { Text("Open") }
                }
            }
        } }, confirmButton = { TextButton(onClick = { showMembers = false }) { Text("Done") } })
    if (confirmSend && room != null) {
        val targets = if (target == null) room.members else room.members.filter { it == target }
        AlertDialog(onDismissRequest = { confirmSend = false }, title = { Text("Send to ${targets.size} participant(s)?") },
            text = { Column {
                Text(targets.joinToString("\n") { "• ${name(it)}" }, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                Text("The latest 8 room messages (up to 1,200 characters each) are shared with these services, one at a time. Later participants can see earlier replies. A coordinator may be called twice. API usage may cost money. Web messages cannot be unsent.", fontSize = 12.sp)
            } },
            confirmButton = { TextButton(onClick = { val text = draft; confirmSend = false; if (vm.sendHotel(room.id, text, target)) draft = "" }) { Text("Send once") } },
            dismissButton = { TextButton(onClick = { confirmSend = false }) { Text("Cancel") } })
    }

    Column(Modifier.fillMaxSize().background(c.bg).imePadding().padding(horizontal = 14.dp)) {
        if (room == null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("AI rooms", color = c.text, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("Private to this chat · You control every run", color = c.subtext, fontSize = 12.sp)
                }
                if (busy) TextButton(onClick = vm::stopHotel) { Text("Stop", color = c.red) }
                TextButton(enabled = !busy && error == null, onClick = { editingRoom = null; editing = true }) { Text("+ Room") }
            }
            Text("Create a room with one AI, or a group with several. Open Web AI tabs and sign in first. A coordinator plans first and summarizes last. Rooms are text-only; no tools or admin powers are granted.", color = c.subtext, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
            if (error != null) Text(error.orEmpty(), color = c.red, fontSize = 12.sp)
            if (rooms.isEmpty() && error == null) Text("No rooms yet. Tap + Room to choose participants.", color = c.subtext, fontSize = 14.sp, modifier = Modifier.padding(vertical = 24.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(rooms, key = { it.id }) { r ->
                    Column(Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(14.dp)).clickable { selectedId = r.id }.padding(14.dp)) {
                        Text("# ${r.name}${if (r.muted) " · muted" else ""}", color = c.text, fontWeight = FontWeight.SemiBold)
                        Text(r.members.joinToString(" · ") { name(it) }, color = c.subtext, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(r.messages.lastOrNull()?.text?.take(90) ?: "No messages yet", color = c.subtext, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        } else {
            // Compact channel navigation on mobile; all actions remain reachable without a swipe gesture.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { selectedId = null }) { Text("‹") }
                Column(Modifier.weight(1f)) {
                    Text("# ${room.name}", color = c.text, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${room.members.size} members${if (room.muted) " · muted" else ""}", color = c.subtext, fontSize = 11.sp)
                }
                TextButton(onClick = { showMembers = true }) { Text("Members") }
                if (busy) TextButton(onClick = vm::stopHotel) { Text("Stop", color = c.red) }
                Box {
                    TextButton(onClick = { roomMenu = true }) { Text("⋮") }
                    DropdownMenu(expanded = roomMenu, onDismissRequest = { roomMenu = false }) {
                        DropdownMenuItem(text = { Text("Manage room") }, enabled = !busy, onClick = { roomMenu = false; editingRoom = room; editing = true })
                        DropdownMenuItem(text = { Text(if (room.muted) "Unmute room" else "Mute room") }, onClick = { roomMenu = false; vm.muteHotelRoom(room.id) })
                        DropdownMenuItem(text = { Text("Paste reply") }, enabled = !busy, onClick = { roomMenu = false; importing = true })
                        DropdownMenuItem(text = { Text("Delete room") }, enabled = !busy, onClick = { roomMenu = false; deleting = true })
                    }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rooms.forEach { channel ->
                    Text("# ${channel.name}", color = if (channel.id == room.id) c.text else c.subtext, fontSize = 12.sp,
                        maxLines = 1, modifier = Modifier.background(if (channel.id == room.id) c.surfaceHigh else c.surface, RoundedCornerShape(9.dp))
                            .clickable { selectedId = channel.id }.padding(horizontal = 11.dp, vertical = 8.dp))
                }
                Text("+", color = c.accent, modifier = Modifier.background(c.surface, RoundedCornerShape(9.dp)).clickable(enabled = !busy) { editingRoom = null; editing = true }.padding(horizontal = 12.dp, vertical = 8.dp))
            }
            Text("Select Members to address someone or open a web tab. Coordinator has no admin powers.", color = c.subtext, fontSize = 10.sp, modifier = Modifier.padding(vertical = 4.dp))
            if (error != null) Text(error.orEmpty(), color = c.red, fontSize = 12.sp)
            if (busy) Text(if (runningRoom == room.id) progress.ifBlank { "Starting…" } else "Another room is running", color = c.accent, fontSize = 11.sp)
            val listState = rememberLazyListState()
            LaunchedEffect(room.messages.size, room.id) { if (room.messages.isNotEmpty()) listState.animateScrollToItem(room.messages.lastIndex) }
            LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                items(room.messages, key = { it.id }) { message ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                        val badgeColor = if (message.kind == "error") c.red else if (message.kind == "user") c.accent else c.surfaceHigh
                        Box(Modifier.size(34.dp).background(badgeColor, CircleShape), contentAlignment = Alignment.Center) {
                            Text(message.sender.take(1).uppercase().ifBlank { "?" }, color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(message.sender + when (message.kind) { "error" -> " · error"; "manual" -> " · user-copied, unverified"; "status" -> " · status"; else -> "" }, color = if (message.kind == "error") c.red else c.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            SelectionContainer { MarkdownText(message.text, modifier = Modifier.padding(top = 3.dp), fontSize = 14f) }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    TextButton(enabled = !busy, onClick = { targetMenu = true }) { Text(if (target == null) "To: everyone ▾" else "To: ${name(target!!)} ▾", maxLines = 1) }
                    DropdownMenu(expanded = targetMenu, onDismissRequest = { targetMenu = false }) {
                        DropdownMenuItem(text = { Text("Everyone") }, onClick = { target = null; targetMenu = false })
                        room.members.forEach { key -> DropdownMenuItem(text = { Text(name(key)) }, onClick = { target = key; targetMenu = false }) }
                    }
                }
            }
            if (draft.trim() == "/") Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                TextButton(onClick = { target = null; draft = "" }) { Text("/all · everyone") }
                TextButton(onClick = { importing = true; draft = "" }) { Text("/paste · reply") }
            }
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).background(c.surfaceHigh, RoundedCornerShape(14.dp)).padding(12.dp)) {
                    if (draft.isEmpty()) Text("Message this room…", color = c.subtext, fontSize = 14.sp)
                    BasicTextField(value = draft, onValueChange = { draft = it.take(8000) }, enabled = !busy, modifier = Modifier.fillMaxWidth(), textStyle = TextStyle(color = c.text, fontSize = 14.sp), cursorBrush = SolidColor(c.accent), maxLines = 4)
                }
                TextButton(enabled = !busy && draft.isNotBlank(), onClick = { confirmSend = true }) { Text("Send") }
            }
        }
    }
}

@Composable
private fun HotelRoomDialog(existing: HotelRoom?, choices: List<MainViewModel.HotelMemberChoice>, onDismiss: () -> Unit, onSave: (String, List<String>, String?) -> Unit) {
    var title by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var selected by remember(existing?.id) { mutableStateOf(existing?.members.orEmpty()) }
    var manager by remember(existing?.id) { mutableStateOf(existing?.manager) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "Create room or group" else "Manage room") },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            OutlinedTextField(value = title, onValueChange = { title = it.take(60) }, label = { Text("Room name") }, singleLine = true)
            Text("Choose up to 6 participants. Web tabs belong to the current chat; open each tab before sending.", fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
            if (choices.isEmpty()) Text("Configure an API or add a Web AI tab first.")
            choices.forEach { choice ->
                Row(Modifier.fillMaxWidth().clickable {
                    selected = if (choice.key in selected) selected - choice.key else if (selected.size < 6) selected + choice.key else selected
                    if (manager != null && selected.none { it == manager }) manager = null
                }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = choice.key in selected, onCheckedChange = { checked ->
                        selected = if (checked && selected.size < 6) selected + choice.key else if (!checked) selected - choice.key else selected
                        if (manager != null && selected.none { it == manager }) manager = null
                    })
                    Column { Text(choice.name, fontSize = 14.sp); Text(choice.type, fontSize = 11.sp) }
                }
            }
            val api = choices.filter { it.key in selected && it.type == "API" }
            if (api.isNotEmpty()) {
                Text("Coordinator · optional (plans and summarizes)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { manager = null }) { RadioButton(selected = manager == null, onClick = { manager = null }); Text("None") }
                api.forEach { choice -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { manager = choice.key }) { RadioButton(selected = manager == choice.key, onClick = { manager = choice.key }); Text(choice.name) } }
                Text("Only you can manage rooms and permissions. This does not grant the AI admin powers.", fontSize = 11.sp)
            }
        } },
        confirmButton = { TextButton(enabled = title.isNotBlank() && selected.isNotEmpty(), onClick = { onSave(title, selected, manager) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
