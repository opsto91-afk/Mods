package com.peta.workspace.ui

import android.net.Uri
import android.provider.DocumentsContract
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peta.workspace.data.Project
import com.peta.workspace.ui.theme.LocalPetaColors

@Composable
fun ProjectsScreen(vm: MainViewModel) {
    val c = LocalPetaColors.current
    val projects by vm.projects.collectAsState()
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Project?>(null) }

    if (showAdd || editing != null) {
        ProjectDialog(
            existing = editing,
            onDismiss = { showAdd = false; editing = null },
            onSave = { name, folder, instructions ->
                val e = editing
                if (e == null) vm.addProject(name, folder, instructions)
                else vm.updateProject(e.copy(name = name, folderPath = folder, instructions = instructions))
                showAdd = false; editing = null
            }
        )
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Projects", color = c.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { showAdd = true }) { Icon(Icons.Filled.Add, "New project", tint = c.text) }
        }
        if (projects.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Filled.Folder, null, tint = c.border, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(12.dp))
                Text("No projects yet", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "A project gives each AI a folder, instructions and memory.",
                    color = c.subtext, fontSize = 13.sp
                )
                Spacer(Modifier.height(14.dp))
                TextButton(onClick = { showAdd = true }) { Text("+ New project", color = c.accent) }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(projects, key = { it.id }) { p ->
                    Surface(
                        color = c.surface, shape = RoundedCornerShape(16.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth().clickable { editing = p }
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(10.dp).background(androidx.compose.ui.graphics.Color(p.color), RoundedCornerShape(3.dp)))
                                Spacer(Modifier.width(10.dp))
                                Text(p.name, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                IconButton(onClick = { vm.newChat(projectId = p.id) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Filled.ChatBubbleOutline, "Open chat", tint = c.accent, modifier = Modifier.size(17.dp))
                                }
                                IconButton(onClick = { vm.deleteProject(p.id) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Filled.Delete, "Delete", tint = c.subtext, modifier = Modifier.size(17.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(p.folderPath, color = c.subtext, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (p.instructions.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(p.instructions, color = c.subtext, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun treeUriToPath(uri: Uri): String? {
    val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return null
    val clean = docId.removePrefix("tree/")
    val sep = clean.indexOf(':')
    if (sep < 0) return null
    val volume = clean.substring(0, sep)
    val rest = clean.substring(sep + 1)
    val base = if (volume == "primary") "/storage/emulated/0" else "/storage/$volume"
    return if (rest.isBlank()) base else "$base/$rest"
}

@Composable
private fun ProjectDialog(existing: Project?, onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    val c = LocalPetaColors.current
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var folder by remember { mutableStateOf(existing?.folderPath.orEmpty()) }
    var instructions by remember { mutableStateOf(existing?.instructions.orEmpty()) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val path = treeUriToPath(uri)
            if (path != null) folder = path
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(if (existing == null) "New project" else "Edit project", color = c.text) },
        text = {
            Column {
                FieldLabel("Name")
                DialogField(name, { name = it }, "e.g. Minecraft mod")
                Spacer(Modifier.height(10.dp))
                FieldLabel("Folder (optional)")
                DialogField(folder, { folder = it }, "Auto-created if empty")
                TextButton(onClick = { folderPicker.launch(null) }) {
                    Text("Choose folder", color = c.accent, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                FieldLabel("Instructions for AI")
                DialogField(instructions, { instructions = it }, "Goals, rules, preferences…", singleLine = false)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onSave(name, folder, instructions) }) {
                Text("Save", color = c.accent)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.subtext) } }
    )
}

@Composable
private fun FieldLabel(t: String) {
    Text(t, color = LocalPetaColors.current.subtext, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
}

@Composable
private fun DialogField(value: String, onChange: (String) -> Unit, hint: String, singleLine: Boolean = true) {
    val c = LocalPetaColors.current
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = singleLine,
        textStyle = TextStyle(color = c.text, fontSize = 14.sp),
        cursorBrush = SolidColor(c.accent),
        modifier = Modifier.fillMaxWidth().background(c.surfaceHigh, RoundedCornerShape(10.dp)).padding(12.dp),
        decorationBox = { inner ->
            if (value.isEmpty()) Text(hint, color = c.subtext, fontSize = 14.sp)
            inner()
        }
    )
}
