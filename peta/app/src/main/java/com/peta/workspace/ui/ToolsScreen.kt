package com.peta.workspace.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Menu
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peta.workspace.terminal.ShellExecutor
import com.peta.workspace.ui.theme.LocalPetaColors

@Composable
fun ToolsScreen(vm: MainViewModel, onOpenDrawer: () -> Unit) {
    val c = LocalPetaColors.current
    var section by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onOpenDrawer) { Icon(Icons.Filled.Menu, "Menu", tint = c.text) }
            listOf("Files", "Terminal", "Timers").forEachIndexed { i, label ->
                val sel = section == i
                Text(
                    label,
                    color = if (sel) c.text else c.subtext,
                    fontSize = 15.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                        .padding(end = 18.dp)
                        .clickable { section = i }
                        .padding(vertical = 6.dp)
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
        when (section) {
            0 -> FilesPane(vm)
            1 -> TerminalPane(vm)
            2 -> TimersPane(vm)
        }
    }
}

@Composable
private fun FilesPane(vm: MainViewModel) {
    val c = LocalPetaColors.current
    val entries by vm.fileEntries.collectAsState()
    val folder by vm.currentFolder.collectAsState()
    val opened by vm.openedFile.collectAsState()
    var showNewFolder by remember { mutableStateOf(false) }
    var deletePath by remember { mutableStateOf<String?>(null) }
    deletePath?.let { path ->
        AlertDialog(
            onDismissRequest = { deletePath = null },
            title = { Text("Delete file or folder?") },
            text = { Text(path) },
            confirmButton = { TextButton(onClick = { vm.deleteFile(path); deletePath = null }) { Text("Delete", color = c.red) } },
            dismissButton = { TextButton(onClick = { deletePath = null }) { Text("Cancel") } }
        )
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFile(uri)
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.setWorkspaceFolder(uri)
    }
    LaunchedEffect(Unit) { vm.refreshFiles() }
    BackHandler(enabled = opened != null || folder.isNotBlank()) {
        if (opened != null) vm.closeFile() else vm.refreshFiles(folder.substringBeforeLast('/', ""))
    }

    if (showNewFolder) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolder = false },
            containerColor = c.surface,
            title = { Text("New folder", color = c.text) },
            text = {
                BasicTextField(
                    value = name, onValueChange = { name = it },
                    textStyle = TextStyle(color = c.text, fontSize = 15.sp),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth().background(c.surfaceHigh, RoundedCornerShape(10.dp)).padding(12.dp)
                )
            },
            confirmButton = {
                TextButton(onClick = { if (name.isNotBlank()) vm.createFolder(name); showNewFolder = false }) {
                    Text("Create", color = c.accent)
                }
            },
            dismissButton = { TextButton(onClick = { showNewFolder = false }) { Text("Cancel", color = c.subtext) } }
        )
    }

    if (opened != null) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.closeFile() }) { Icon(Icons.Filled.ArrowBack, "Back", tint = c.text) }
                Text(opened!!.first, color = c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Surface(
                color = c.codeBg, shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, c.border),
                modifier = Modifier.fillMaxSize()
            ) {
                SelectionContainer {
                    Text(
                        opened!!.second.ifBlank { "(empty file)" },
                        color = c.text, fontSize = 12.sp, fontFamily = FontFamily.Monospace, lineHeight = 18.sp,
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)
                    )
                }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (folder.isNotBlank()) {
                IconButton(onClick = {
                    val parent = folder.substringBeforeLast('/', "")
                    vm.refreshFiles(parent)
                }, modifier = Modifier.size(32.dp)) { Icon(Icons.Filled.ArrowBack, "Up", tint = c.text, modifier = Modifier.size(18.dp)) }
            }
            Text(
                if (folder.isBlank()) vm.workspaceFolderLabel() else folder,
                color = c.subtext, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
            )
            IconButton(onClick = { folderPicker.launch(null) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.FolderOpen, "Set folder", tint = c.accent, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.UploadFile, "Import", tint = c.text, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = { showNewFolder = true }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.CreateNewFolder, "New folder", tint = c.text, modifier = Modifier.size(19.dp))
            }
        }
        if (entries.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(30.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Empty folder", color = c.subtext, fontSize = 14.sp)
                Text("TSRK can create files here automatically.", color = c.subtext, fontSize = 12.sp)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                items(entries, key = { it.absolutePath }) { e ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            if (e.isDirectory) vm.refreshFiles(e.relativePath) else vm.openFile(e.relativePath)
                        }.padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (e.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                            null, tint = if (e.isDirectory) c.accent else c.subtext, modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.name, color = c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${e.formattedSize()} · ${e.formattedTime()}", color = c.subtext, fontSize = 10.sp)
                        }
                        IconButton(onClick = { deletePath = e.relativePath }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Delete, "Delete", tint = c.subtext, modifier = Modifier.size(15.dp))
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.border.copy(alpha = 0.5f)))
                }
            }
        }
    }
}

@Composable
private fun TerminalPane(vm: MainViewModel) {
    val c = LocalPetaColors.current
    val history by vm.termHistory.collectAsState()
    val busy by vm.termBusy.collectAsState()
    val online by vm.termuxOnline.collectAsState()
    val context = LocalContext.current
    var cmd by remember { mutableStateOf("") }
    var showSetup by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refreshTermux() }

    if (showSetup) {
        val bridge = remember { ShellExecutor.generateTermuxBridgeCommand(context) }
        AlertDialog(
            onDismissRequest = { showSetup = false },
            containerColor = c.surface,
            title = { Text("Connect Termux", color = c.text) },
            text = {
                Column {
                    Text(
                        "Install Termux (F-Droid), then run this once in Termux. Python, git, clang, etc. become available to Peta.",
                        color = c.subtext, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    SelectionContainer {
                        Text(
                            bridge.take(500) + if (bridge.length > 500) "…" else "",
                            color = c.text, fontSize = 10.sp, fontFamily = FontFamily.Monospace,
                            modifier = Modifier.background(c.codeBg, RoundedCornerShape(8.dp)).padding(8.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { ShellExecutor.launchBridgeViaTermuxIntent(context) }) {
                        Text("Run in Termux", color = c.accent)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSetup = false; vm.refreshTermux() }) { Text("Done", color = c.accent) } }
        )
    }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(7.dp).background(
                    if (online) c.green else c.subtext,
                    androidx.compose.foundation.shape.CircleShape
                )
            )
            Spacer(Modifier.width(7.dp))
            Text(
                if (online) "Termux connected" else "Android shell",
                color = c.subtext, fontSize = 12.sp, modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { showSetup = true }) { Text("Connect Termux", color = c.accent, fontSize = 12.sp) }
        }
        Spacer(Modifier.height(8.dp))
        Surface(
            color = c.codeBg, shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, c.border),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            LazyColumn(Modifier.fillMaxSize().padding(10.dp)) {
                if (history.isEmpty()) {
                    item {
                        Text(
                            "$ Try: ls, python --version, git status\n$ With Termux: python3, clang++, rg, git",
                            color = c.subtext, fontSize = 12.sp, fontFamily = FontFamily.Monospace, lineHeight = 18.sp
                        )
                    }
                }
                items(history) { (command, output) ->
                    Column(Modifier.padding(bottom = 10.dp)) {
                        Text("$ $command", color = c.accent, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        SelectionContainer {
                            Text(output, color = c.text, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, lineHeight = 16.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = cmd, onValueChange = { cmd = it },
                textStyle = TextStyle(color = c.text, fontSize = 14.sp, fontFamily = FontFamily.Monospace),
                cursorBrush = SolidColor(c.accent),
                modifier = Modifier.weight(1f).background(c.surface, RoundedCornerShape(12.dp)).padding(12.dp),
                decorationBox = { inner ->
                    if (cmd.isEmpty()) Text("Command", color = c.subtext, fontSize = 14.sp)
                    inner()
                }
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = { if (!busy) { vm.runCommand(cmd); cmd = "" } },
                modifier = Modifier.size(44.dp).background(c.text, RoundedCornerShape(12.dp))
            ) {
                Icon(Icons.Filled.PlayArrow, "Run", tint = c.bg)
            }
        }
    }
}

@Composable
private fun TimersPane(vm: MainViewModel) {
    val c = LocalPetaColors.current
    val timers by vm.schedules.collectAsState()
    var showAdd by remember { mutableStateOf(false) }

    if (showAdd) {
        var title by remember { mutableStateOf("") }
        var prompt by remember { mutableStateOf("") }
        var delay by remember { mutableStateOf("30") }
        var repeat by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            containerColor = c.surface,
            title = { Text("New timer", color = c.text) },
            text = {
                Column {
                    TimerField("Title", title) { title = it }
                    Spacer(Modifier.height(8.dp))
                    TimerField("What should TSRK do?", prompt) { prompt = it }
                    Spacer(Modifier.height(8.dp))
                    TimerField("Run after (minutes)", delay) { delay = it.filter { ch -> ch.isDigit() } }
                    Spacer(Modifier.height(8.dp))
                    TimerField("Repeat every (minutes, 0 = once)", repeat) { repeat = it.filter { ch -> ch.isDigit() } }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (title.isNotBlank() && prompt.isNotBlank()) {
                        vm.addTimer(title, prompt, delay.toLongOrNull() ?: 30, repeat.toIntOrNull() ?: 0)
                        showAdd = false
                    }
                }) { Text("Set", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel", color = c.subtext) } }
        )
    }

    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Timers & automation", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = { showAdd = true }) { Text("+ New", color = c.accent) }
        }
        Spacer(Modifier.height(8.dp))
        if (timers.isEmpty()) {
            Text("No timers. Create one and TSRK will work in the background at that time.", color = c.subtext, fontSize = 13.sp)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(timers, key = { it.id }) { t ->
                    Surface(
                        color = c.surface, shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t.title, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(t.prompt, color = c.subtext, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.US).format(java.util.Date(t.runAtMs)) +
                                        if (t.repeatMinutes > 0) " · every ${t.repeatMinutes}m" else " · once",
                                    color = c.accent, fontSize = 11.sp
                                )
                            }
                            IconButton(onClick = { vm.deleteTimer(t.id) }) {
                                Icon(Icons.Filled.Delete, "Delete", tint = c.subtext, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimerField(label: String, value: String, onChange: (String) -> Unit) {
    val c = LocalPetaColors.current
    Column {
        Text(label, color = c.subtext, fontSize = 11.sp)
        BasicTextField(
            value = value, onValueChange = onChange,
            textStyle = TextStyle(color = c.text, fontSize = 14.sp),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).background(c.surfaceHigh, RoundedCornerShape(10.dp)).padding(10.dp)
        )
    }
}
