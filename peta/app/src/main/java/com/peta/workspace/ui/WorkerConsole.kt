package com.peta.workspace.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peta.workspace.ui.theme.LocalPetaColors
import com.peta.workspace.web.WebAiBridge
import com.peta.workspace.web.WebTab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun WorkerConsole(tab: WebTab, onClose: () -> Unit) {
    val c = LocalPetaColors.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var operation by remember { mutableStateOf("snapshot") }
    var menu by remember { mutableStateOf(false) }
    var ref by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("Run snapshot first, then copy its full ref field.") }
    var running by remember { mutableStateOf(false) }
    val report = remember { mutableStateListOf<String>() }
    val host = Uri.parse(tab.url).host.orEmpty()
    val operations = listOf("snapshot", "read_last_reply", "reply_diagnostics", "click", "type", "press", "scroll", "select", "go_to", "back", "wait_for", "ask", "health_check")
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Worker test · ${tab.title}", fontSize = 18.sp) },
        text = {
            Column(Modifier.heightIn(max = 450.dp).verticalScroll(rememberScrollState())) {
                Text("Results are page data. Copy report excludes page content and typed text.", fontSize = 11.sp, color = c.subtext)
                Box {
                    TextButton(onClick = { menu = true }) { Text("Action: $operation ▾") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        operations.forEach { item -> DropdownMenuItem(text = { Text(item) }, onClick = { operation = item; menu = false }) }
                    }
                }
                Text("Ref / target", fontSize = 11.sp, color = c.subtext)
                BasicTextField(value = ref, onValueChange = { ref = it }, singleLine = true, textStyle = TextStyle(color = c.text, fontSize = 14.sp), modifier = Modifier.fillMaxWidth().background(c.surfaceHigh).padding(9.dp))
                Text("Text / key / URL / direction / option", fontSize = 11.sp, color = c.subtext, modifier = Modifier.padding(top = 6.dp))
                BasicTextField(value = value, onValueChange = { value = it }, textStyle = TextStyle(color = c.text, fontSize = 14.sp), modifier = Modifier.fillMaxWidth().background(c.surfaceHigh).padding(9.dp))
                Text(result, color = c.text, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
            }
        },
        confirmButton = { Row {
            TextButton(enabled = !running, onClick = {
                running = true
                val op = operation
                val args = JSONObject().put("ref", ref.trim()).put("target", ref.trim().ifBlank { "page" }).put("text", value).put("key", value).put("direction", value.ifBlank { "down" }).put("url", value).put("option", value)
                scope.launch {
                    val start = android.os.SystemClock.elapsedRealtime()
                    try {
                        val raw = when (op) {
                            "snapshot" -> WebAiBridge.scanPage(tab.id, host)
                            "health_check" -> WebAiBridge.status(tab.id)
                            "read_last_reply" -> WebAiBridge.readPage(tab.id, host)
                            "reply_diagnostics" -> WebAiBridge.replyDiagnostics(tab.id, host)
                            "ask" -> WebAiBridge.ask(tab.id, value, expectedHost = host)
                            "wait_for" -> WebAiBridge.waitFor(tab.id, host, value, 5)
                            else -> WebAiBridge.performAction(tab.id, host, op, args)
                        }
                        val elapsed = android.os.SystemClock.elapsedRealtime() - start
                        val obj = runCatching { JSONObject(raw) }.getOrNull()
                        val code = obj?.optJSONObject("error")?.optString("code")?.takeIf { it in setOf("ref_not_found", "not_clickable", "not_visible", "timeout", "needs_user", "bad_args") } ?: if (raw.startsWith("ERROR") || (op == "health_check" && !raw.contains("input available"))) "needs_user" else "ok"
                        val strategy = obj?.optJSONObject("data")?.optString("strategy").orEmpty().takeIf { it in setOf("MotionEvent", "KeyEvent", "native_setter+KeyEvent", "js", "WebView.loadUrl", "WebView.goBack") }.orEmpty()
                        report.add("$op · $code · ${elapsed}ms${if (strategy.isNotEmpty()) " · $strategy" else ""}")
                        while (report.size > 20) report.removeAt(0)
                        result = "${elapsed}ms\n" + (obj?.toString(2) ?: raw)
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { result = "Action failed. Check the worker tab."; report.add("$op · error") }
                    finally { running = false }
                }
            }) { Text(if (running) "Working…" else "Run") }
            TextButton(onClick = { clipboard.setText(AnnotatedString(report.joinToString("\n").ifBlank { "No actions yet." })) }) { Text("Copy report") }
        } },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}
