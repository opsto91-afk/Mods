package com.peta.workspace.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.sp
import com.peta.workspace.ai.ActiveAiSettings
import com.peta.workspace.ai.AiProviderPreset
import com.peta.workspace.ai.AiSettingsStore
import com.peta.workspace.ai.BUILTIN_PROVIDERS
import com.peta.workspace.ai.LocalLlama
import com.peta.workspace.ai.ReasoningEffort
import com.peta.workspace.ai.ToolCallMode
import com.peta.workspace.connectors.ConnectorRegistry
import com.peta.workspace.data.SettingsStore
import com.peta.workspace.ui.theme.LocalPetaColors

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val c = LocalPetaColors.current
    var section by remember { mutableStateOf("home") }

    when (section) {
        "providers" -> ProviderSettings(vm, onBack = { section = "home" })
        "models" -> LocalModelsPane(vm, onBack = { section = "home" })
        "connectors" -> ConnectorsPane(onBack = { section = "home" })
        "general" -> GeneralSettings(vm, onBack = { section = "home" })
        else -> SettingsHome(vm, onOpen = { section = it })
    }
}

@Composable
private fun SettingsHome(vm: MainViewModel, onOpen: (String) -> Unit) {
    val c = LocalPetaColors.current
    val settings by vm.aiSettings.collectAsState()
    LazyColumn(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Settings", color = c.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text("Private · on-device · no account needed", color = c.subtext, fontSize = 12.sp)
        }
        item { SectionTitle("AI") }
        item {
            SettingRow("AI providers", "${settings.preset.name} · ${settings.model}") { onOpen("providers") }
        }
        item { SettingRow("Local models", "Download, import and load GGUF") { onOpen("models") } }
        item { SectionTitle("Connections") }
        item { SettingRow("Connectors", "Gmail, GitHub, Notion, Canva and more") { onOpen("connectors") } }
        item { SettingRow("Web AI logins", "Open Web AI tabs to sign in") { vm.selectTab(MainTab.WEB) } }
        item { SectionTitle("App") }
        item { SettingRow("General", "Theme, behavior, workspace, privacy") { onOpen("general") } }
        item {
            Spacer(Modifier.height(12.dp))
            Text("Peta 1.0.0", color = c.subtext, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(
        t.uppercase(), color = LocalPetaColors.current.subtext, fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
    )
}

@Composable
private fun SettingRow(title: String, subtitle: String, onClick: () -> Unit) {
    val c = LocalPetaColors.current
    Surface(
        color = c.surface, shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, c.border),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = c.subtext, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ProviderSettings(vm: MainViewModel, onBack: () -> Unit) {
    val c = LocalPetaColors.current
    val saved by vm.aiSettings.collectAsState()
    val test by vm.aiTest.collectAsState()
    val fetched by vm.fetchedModels.collectAsState()
    var baseUrl by remember(saved) { mutableStateOf(saved.baseUrl) }
    var apiKey by remember(saved) { mutableStateOf(saved.apiKey) }
    var model by remember(saved) { mutableStateOf(saved.model) }
    var showKey by remember { mutableStateOf(false) }
    var temperature by remember(saved) { mutableFloatStateOf(saved.temperature) }
    var effort by remember(saved) { mutableStateOf(saved.effort) }
    var toolMode by remember(saved) { mutableStateOf(saved.toolCallMode) }
    var customPrompt by remember(saved) { mutableStateOf(saved.customPrompt) }
    var maxSteps by remember(saved) { mutableIntStateOf(saved.maxAgentSteps) }

    fun draft() = saved.copy(
        baseUrl = baseUrl.trim().trimEnd('/'), apiKey = apiKey.trim(), model = model.trim().ifBlank { saved.preset.defaultModel },
        temperature = temperature, effort = effort, toolCallMode = toolMode,
        customPrompt = customPrompt, maxAgentSteps = maxSteps
    )

    LazyColumn(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹ Settings", color = c.accent) }
            }
            Text("AI providers", color = c.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        item {
            Text("PROVIDER", color = c.subtext, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp)) {
                BUILTIN_PROVIDERS.forEach { p ->
                    ProviderChip(p, p.id == saved.providerId) { vm.switchProvider(p.id) }
                }
            }
        }
        item {
            CardBlock {
                Text(saved.preset.name, color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                FieldLabel("Base URL")
                DialogField(baseUrl, { baseUrl = it }, saved.preset.baseUrl)
                Spacer(Modifier.height(8.dp))
                if (!saved.preset.isLocal) {
                    FieldLabel("API key")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(
                            value = apiKey, onValueChange = { apiKey = it },
                            singleLine = true,
                            textStyle = TextStyle(color = c.text, fontSize = 14.sp),
                            cursorBrush = SolidColor(c.accent),
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f).background(c.surfaceHigh, RoundedCornerShape(10.dp)).padding(12.dp),
                            decorationBox = { inner ->
                                if (apiKey.isEmpty()) Text(saved.preset.keyHint, color = c.subtext, fontSize = 13.sp)
                                inner()
                            }
                        )
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, null, tint = c.subtext, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                FieldLabel("Model")
                DialogField(model, { model = it }, saved.preset.defaultModel)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    saved.preset.suggestedModels.forEach { m ->
                        SmallChip(m, m == model) { model = m }
                    }
                    if (fetched.isNotEmpty()) {
                        fetched.take(60).forEach { m -> SmallChip(m, m == model) { model = m } }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row {
                    TextButton(onClick = { vm.fetchModels(draft()) }) { Text("Fetch models", color = c.accent, fontSize = 12.sp) }
                    TextButton(onClick = { vm.testAi(draft()) }) { Text("Test connection", color = c.accent, fontSize = 12.sp) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { vm.saveAiSettings(draft()) }) { Text("Save", color = c.accent, fontWeight = FontWeight.Bold) }
                }
                if (!test.isNullOrBlank()) {
                    Text(test!!, color = if (test!!.startsWith("Connected")) c.green else c.amber, fontSize = 12.sp)
                }
            }
        }
        item { SectionTitle("Behavior") }
        item {
            CardBlock {
                Text("Reasoning effort", color = c.text, fontSize = 13.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp)) {
                    ReasoningEffort.entries.forEach { e ->
                        SmallChip(e.label, e == effort) { effort = e }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Temperature: ${"%.1f".format(temperature)}", color = c.subtext, fontSize = 12.sp)
                Slider(value = temperature, onValueChange = { temperature = it }, valueRange = 0f..1.5f)
                Spacer(Modifier.height(6.dp))
                Text("Tool calling", color = c.text, fontSize = 13.sp)
                Row(Modifier.padding(top = 6.dp)) {
                    ToolCallMode.entries.forEach { m -> SmallChip(m.label, m == toolMode) { toolMode = m } }
                }
                Spacer(Modifier.height(10.dp))
                Text("Max agent steps: $maxSteps", color = c.subtext, fontSize = 12.sp)
                Slider(value = maxSteps.toFloat(), onValueChange = { maxSteps = it.toInt() }, valueRange = 1f..40f, steps = 38)
                Spacer(Modifier.height(8.dp))
                FieldLabel("Custom instructions")
                DialogField(customPrompt, { customPrompt = it }, "How Peta should think and respond", singleLine = false)
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { vm.saveAiSettings(draft()) }) { Text("Save behavior", color = c.accent) }
            }
        }
        item {
            Text(
                "Keys are stored only on this device. They are never sent anywhere except the provider you select.",
                color = c.subtext, fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun ProviderChip(p: AiProviderPreset, selected: Boolean, onClick: () -> Unit) {
    val c = LocalPetaColors.current
    Surface(
        color = if (selected) c.accent.copy(alpha = 0.16f) else c.surface,
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) c.accent else c.border),
        modifier = Modifier.padding(end = 6.dp).clickable { onClick() }
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected) {
                Icon(Icons.Filled.Check, null, tint = c.accent, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(p.name, color = if (selected) c.accent else c.text, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SmallChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalPetaColors.current
    Surface(
        color = if (selected) c.accent.copy(alpha = 0.16f) else c.surfaceHigh,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.padding(end = 6.dp, top = 4.dp, bottom = 4.dp).clickable { onClick() }
    ) {
        Text(
            label, color = if (selected) c.accent else c.subtext, fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), maxLines = 1
        )
    }
}

@Composable
private fun CardBlock(content: @Composable () -> Unit) {
    val c = LocalPetaColors.current
    Surface(
        color = c.surface, shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, c.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) { content() }
    }
}

@Composable
private fun FieldLabel(t: String) {
    Text(t, color = LocalPetaColors.current.subtext, fontSize = 11.sp, modifier = Modifier.padding(bottom = 4.dp))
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
            if (value.isEmpty()) Text(hint, color = c.subtext, fontSize = 13.sp)
            inner()
        }
    )
}

@Composable
private fun LocalModelsPane(vm: MainViewModel, onBack: () -> Unit) {
    val c = LocalPetaColors.current
    val context = LocalContext.current
    val models by LocalLlama.models.collectAsState()
    val status by LocalLlama.status.collectAsState()
    val loaded by LocalLlama.loaded.collectAsState()
    val transferring by LocalLlama.transferring.collectAsState()
    val options by LocalLlama.options.collectAsState()
    val scope = rememberCoroutineScope()
    var customUrl by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) LocalLlama.startImport(context, uri)
    }
    LaunchedEffect(Unit) { LocalLlama.restoreOptions(context); LocalLlama.refresh(context) }

    LazyColumn(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            TextButton(onClick = onBack) { Text("‹ Settings", color = c.accent) }
            Text("Local models", color = c.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("On-device GGUF · CPU · no API key", color = c.subtext, fontSize = 12.sp)
        }
        item {
            CardBlock {
                Text(if (loaded != null) "Loaded: $loaded" else "No model loaded", color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(status, color = c.subtext, fontSize = 11.sp)
                if (transferring) {
                    Spacer(Modifier.height(6.dp))
                    androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = { LocalLlama.cancelTransfer() }) { Text("Cancel", color = c.red, fontSize = 12.sp) }
                }
                Spacer(Modifier.height(6.dp))
                Row {
                    TextButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !transferring) { Text("Import GGUF", color = c.accent, fontSize = 12.sp) }
                    if (loaded != null) TextButton(onClick = { vm.loadLocalModel(loaded!!) }) { Text("Reload", color = c.accent, fontSize = 12.sp) }
                }
            }
        }
        item { SectionTitle("Downloaded") }
        if (models.isEmpty()) item { Text("None yet.", color = c.subtext, fontSize = 12.sp) }
        items(models, key = { it }) { name ->
            CardBlock {
                Text(name, color = c.text, fontSize = 12.sp)
                Row {
                    TextButton(onClick = { vm.loadLocalModel(name) }) {
                        Text(if (loaded == name) "Reload & use" else "Load & use", color = c.accent, fontSize = 12.sp)
                    }
                    TextButton(onClick = { scope.launch { LocalLlama.deleteModel(context, name); LocalLlama.refresh(context) } }) {
                        Text("Delete", color = c.red, fontSize = 12.sp)
                    }
                }
            }
        }
        item { SectionTitle("Download") }
        items(LocalLlama.catalogue, key = { it.url }) { m ->
            CardBlock {
                Text(m.name, color = c.text, fontSize = 12.sp)
                TextButton(onClick = { LocalLlama.startDownload(context, m) }, enabled = !transferring) {
                    Text("Download", color = c.accent, fontSize = 12.sp)
                }
            }
        }
        item {
            FieldLabel("Custom GGUF URL")
            DialogField(customUrl, { customUrl = it }, "https://…/model.gguf")
            TextButton(
                onClick = { LocalLlama.startDownload(context, LocalLlama.CatalogueItem("Custom model", customUrl.trim())) },
                enabled = !transferring && customUrl.trim().startsWith("https://")
            ) { Text("Download URL", color = c.accent, fontSize = 12.sp) }
        }
        item { SectionTitle("CPU settings") }
        item {
            CardBlock {
                Text("Context: ${options.context} tokens", color = c.subtext, fontSize = 12.sp)
                Slider(value = options.context.toFloat(), onValueChange = { LocalLlama.saveOptions(context, options.copy(context = (it / 1024).toInt() * 1024)) }, valueRange = 2048f..16384f, steps = 13)
                Text("Threads: ${options.threads}", color = c.subtext, fontSize = 12.sp)
                Slider(value = options.threads.toFloat(), onValueChange = { LocalLlama.saveOptions(context, options.copy(threads = it.toInt())) }, valueRange = 1f..8f, steps = 6)
                Text("Max output: ${options.maxTokens}", color = c.subtext, fontSize = 12.sp)
                Slider(value = options.maxTokens.toFloat(), onValueChange = { LocalLlama.saveOptions(context, options.copy(maxTokens = (it / 128).toInt() * 128)) }, valueRange = 128f..2048f, steps = 14)
                Text("Reload model to apply. Larger models need more RAM.", color = c.subtext, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun ConnectorsPane(onBack: () -> Unit) {
    val c = LocalPetaColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val connectors = remember { ConnectorRegistry.all() }
    LazyColumn(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            TextButton(onClick = onBack) { Text("‹ Settings", color = c.accent) }
            Text("Connectors & MCP", color = c.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Add tools and data sources for your AI", color = c.subtext, fontSize = 12.sp)
        }
        item { SectionTitle("MCP") }
        item {
            CardBlock {
                Text("MCP server URL", color = c.text, fontSize = 13.sp)
                var url by remember { mutableStateOf(com.peta.workspace.mcp.McpStore.serverUrl(context)) }
                Spacer(Modifier.height(6.dp))
                DialogField(url, { url = it; com.peta.workspace.mcp.McpStore.setServerUrl(context, it) }, "http://127.0.0.1:PORT/mcp or https://…")
                Spacer(Modifier.height(6.dp))
                Text(
                    "The agent can discover MCP tools from this server. Use localhost only for apps on this device.",
                    color = c.subtext, fontSize = 11.sp
                )
            }
        }
        item { SectionTitle("Connectors") }
        items(connectors, key = { it.id }) { conn ->
            CardBlock {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(conn.name, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(conn.description, color = c.subtext, fontSize = 11.sp)
                    }
                    Text(conn.category, color = c.accent, fontSize = 10.sp)
                }
                Spacer(Modifier.height(6.dp))
                Row {
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(conn.setupUrl)))
                        }
                    }) { Text("Open", color = c.accent, fontSize = 12.sp) }
                    TextButton(onClick = { clipboard.setText(AnnotatedString(conn.setupUrl)) }) {
                        Text("Copy link", color = c.subtext, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun GeneralSettings(vm: MainViewModel, onBack: () -> Unit) {
    val c = LocalPetaColors.current
    val context = LocalContext.current
    var dark by remember { mutableStateOf(SettingsStore.themeMode(context) != "light") }
    var enterSend by remember { mutableStateOf(SettingsStore.sendWithEnter(context)) }
    var haptics by remember { mutableStateOf(SettingsStore.haptics(context)) }
    var autoApprove by remember { mutableStateOf(SettingsStore.agentAutoApprove(context)) }
    var bgAutomation by remember { mutableStateOf(SettingsStore.bgAutomation(context)) }
    var workspace by remember { mutableStateOf(com.peta.workspace.core.PetaPaths.defaultWorkspace(context).absolutePath) }
    var customInstructions by remember { mutableStateOf(SettingsStore.customInstructions(context)) }

    LazyColumn(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            TextButton(onClick = onBack) { Text("‹ Settings", color = c.accent) }
            Text("General", color = c.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        item { SectionTitle("Appearance") }
        item { ToggleRow("Dark theme", "Grok-style black", dark) { dark = it; SettingsStore.setTheme(context, if (it) "dark" else "light") } }
        item { SectionTitle("Chat") }
        item { ToggleRow("Send with Enter", "Off shows a newline key", enterSend) { enterSend = it; SettingsStore.setSendWithEnter(context, it) } }
        item { ToggleRow("Haptics", "Vibrate on actions", haptics) { haptics = it; SettingsStore.setHaptics(context, it) } }
        item { SectionTitle("Agent") }
        item { ToggleRow("Auto-approve tools", "Skip confirmations for file writes and commands", autoApprove) { autoApprove = it; SettingsStore.setAgentAutoApprove(context, it) } }
        item { ToggleRow("Background automation", "Allow timers to run while app is closed", bgAutomation) { bgAutomation = it; SettingsStore.setBgAutomation(context, it) } }
        item { SectionTitle("Workspace") }
        item {
            CardBlock {
                FieldLabel("Folder")
                DialogField(workspace, { workspace = it; com.peta.workspace.core.PetaPaths.setWorkspace(context, it) }, "/storage/emulated/0/Documents/PetaWorkspace")
                Spacer(Modifier.height(6.dp))
                Text("Peta and its agent can read/write this folder.", color = c.subtext, fontSize = 11.sp)
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                        )
                    }
                }) { Text("Grant all-files access", color = c.accent, fontSize = 12.sp) }
            }
        }
        item { SectionTitle("Personalization") }
        item {
            CardBlock {
                FieldLabel("Custom instructions")
                DialogField(customInstructions, { customInstructions = it; SettingsStore.setCustomInstructions(context, it) }, "Tell Peta about you and how to respond", singleLine = false)
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalPetaColors.current
    Surface(
        color = c.surface, shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, c.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = c.text, fontSize = 14.sp)
                Text(subtitle, color = c.subtext, fontSize = 11.sp)
            }
            Switch(
                checked = checked, onCheckedChange = onChange,
                colors = SwitchDefaults.colors(checkedTrackColor = c.accent)
            )
        }
    }
}
