package com.peta.workspace.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peta.workspace.data.SavedEntry
import com.peta.workspace.ui.theme.LocalPetaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SavedScreen(vm: MainViewModel) {
    val c = LocalPetaColors.current
    val saved by vm.saved.collectAsState()
    var opened by remember { mutableStateOf<SavedEntry?>(null) }

    BackHandler(enabled = opened != null) { opened = null }
    if (opened != null) {
        SavedDetail(
            vm = vm,
            entry = opened!!,
            onBack = { opened = null }
        )
        return
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Saved", color = c.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text("Bookmarked messages saved as text", color = c.subtext, fontSize = 12.sp)
        }
        if (saved.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(30.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Filled.Bookmark, null, tint = c.border, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(12.dp))
                Text("Nothing saved yet", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Bookmark a message to save it here.",
                    color = c.subtext, fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(saved, key = { it.fileName }) { e ->
                    Surface(
                        color = c.surface, shape = RoundedCornerShape(16.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth().clickable { opened = e }
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    e.title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { opened = e }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Filled.Delete, "Delete", tint = c.subtext, modifier = Modifier.size(16.dp))
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${e.fileName} · ${e.messageCount} messages · ${e.formattedSize()} · " +
                                    SimpleDateFormat("dd MMM, HH:mm", Locale.US).format(Date(e.updatedAt)),
                                color = c.subtext, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedDetail(vm: MainViewModel, entry: SavedEntry, onBack: () -> Unit) {
    val c = LocalPetaColors.current
    val content = remember(entry.fileName) { vm.readSaved(entry.fileName) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = c.surface,
            title = { Text("Delete saved file?", color = c.text) },
            text = { Text(entry.fileName, color = c.subtext, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = { vm.deleteSaved(entry.fileName); onBack() }) {
                    Text("Delete", color = c.red)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = c.subtext) } }
        )
    }

    Column(Modifier.fillMaxSize().background(c.bg).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Back", tint = c.text) }
            Column(Modifier.weight(1f)) {
                Text(entry.title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(entry.fileName, color = c.subtext, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Filled.Delete, "Delete", tint = c.subtext, modifier = Modifier.size(19.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row {
            TextButton(onClick = { vm.openSavedChat(entry) }) {
                Icon(Icons.Filled.ChatBubbleOutline, null, tint = c.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open chat", color = c.accent, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Surface(
            color = c.codeBg, shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, c.border),
            modifier = Modifier.fillMaxSize()
        ) {
            SelectionContainer {
                Text(
                    content,
                    color = c.text, fontSize = 12.sp, fontFamily = FontFamily.Monospace, lineHeight = 18.sp,
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)
                )
            }
        }
    }
}
