package com.orch.deepseek

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.webkit.WebView
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

val Bg = Color(0xFF0F1115)
val Card = Color(0xFF171A21)
val UserBg = Color(0xFF2B3245)
val AiBg = Color(0xFF1B202B)
val Accent = Color(0xFF4D6BFE)
val Dim = Color(0xFF9AA4B2)
val Fg = Color(0xFFE7EAF0)

@Composable
fun OrcheTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            background = Bg,
            surface = Card,
            onBackground = Fg,
            onSurface = Fg
        ),
        content = content
    )
}

@Composable
fun AppRoot(
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onNewChat: () -> Unit,
    onRetry: () -> Unit,
    onCopy: (String) -> Unit,
    onCheckState: () -> Unit
) {
    Scaffold(
        containerColor = Bg,
        topBar = { TopBar(onNewChat = onNewChat, onRetry = onRetry) },
        bottomBar = {
            if (ChatStore.mode == UiMode.CHAT) Composer(onSend = onSend, onStop = onStop)
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (ChatStore.mode) {
                UiMode.SPLASH -> Splash()
                UiMode.NEEDS_LOGIN -> LoginHint(onCheckState = onCheckState)
                UiMode.CHAT -> ChatList(onCopy = onCopy)
            }
            ChatStore.lastError?.let { err ->
                ErrorBanner(err) { ChatStore.lastError = null }
            }
            ChatStore.toast?.let { ToastBubble(it) }
        }
    }
}

@Composable
private fun TopBar(onNewChat: () -> Unit, onRetry: () -> Unit) {
    Surface(color = Card) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(28.dp).background(Accent, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) { Text("D", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("DeepSeek", fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Fg)
                Text(statusLine(), fontSize = 11.sp, color = Dim)
            }
            IconButton(onClick = onRetry) {
                Icon(Icons.Filled.Refresh, contentDescription = "Reload", tint = Dim)
            }
            IconButton(onClick = onNewChat) {
                Icon(Icons.Filled.Add, contentDescription = "New chat", tint = Dim)
            }
        }
    }
}

private fun statusLine(): String = when {
    ChatStore.mode == UiMode.NEEDS_LOGIN -> "login baaki hai"
    !ChatStore.webReady -> ChatStore.health
    ChatStore.busy -> "soch raha hai…"
    else -> "online"
}

@Composable
private fun Splash() {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(color = Accent)
        Spacer(Modifier.height(16.dp))
        Text("DeepSeek khul raha hai…", color = Dim)
    }
}

@Composable
private fun LoginHint(onCheckState: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Login karo", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Fg)
        Spacer(Modifier.height(10.dp))
        Text(
            "Neeche DeepSeek ka login page khula hai — email ya phone se login karo. " +
                "Ek baar ka kaam hai, phir app seedha chat par khulega.",
            color = Dim, fontSize = 13.sp
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onCheckState) { Text("Login ho gaya — aage badho") }
        Spacer(Modifier.height(10.dp))
        Text("Google se login WebView me block hai — email/phone use karo.", color = Dim, fontSize = 11.sp)
    }
}

@Composable
private fun ChatList(onCopy: (String) -> Unit) {
    val listState = rememberLazyListState()
    val extra = if (ChatStore.busy) 1 else 0
    LaunchedEffect(ChatStore.messages.size, ChatStore.streamingText, ChatStore.busy) {
        val n = ChatStore.messages.size + extra
        if (n > 0) listState.animateScrollToItem(n - 1)
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(ChatStore.messages, key = { it.id }) { m -> Bubble(m, onCopy) }
        if (ChatStore.busy) {
            item {
                Bubble(
                    Msg(0L, false, ChatStore.streamingText, streaming = true),
                    onCopy
                )
            }
        }
        if (ChatStore.messages.isEmpty() && !ChatStore.busy) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(top = 80.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("DeepSeek", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Fg)
                    Spacer(Modifier.height(6.dp))
                    Text("kuch bhi pucho", color = Dim)
                }
            }
        }
    }
}

@Composable
private fun Bubble(m: Msg, onCopy: (String) -> Unit) {
    val isUser = m.fromUser
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            Modifier
                .widthIn(max = 320.dp)
                .background(if (isUser) UserBg else AiBg, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (m.text.isEmpty() && m.streaming) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(12.dp), color = Accent, strokeWidth = 1.5.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("soch raha hai…", fontSize = 12.sp, color = Dim)
                }
            } else {
                Text(m.text, fontSize = 15.sp, color = Fg)
            }
            if (m.streaming && m.text.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(10.dp), color = Accent, strokeWidth = 1.5.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("typing…", fontSize = 10.sp, color = Dim)
                }
            }
            if (!isUser && !m.streaming) {
                Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onCopy(m.text) }, modifier = Modifier.size(26.dp)) {
                        Icon(
                            Icons.Filled.ContentCopy, contentDescription = "Copy",
                            tint = Dim, modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Composer(onSend: (String) -> Unit, onStop: () -> Unit) {
    var text by remember { mutableStateOf("") }
    Surface(color = Card) {
        Column(Modifier.fillMaxWidth().padding(10.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Kuch bhi likho…", color = Dim) },
                textStyle = TextStyle(fontSize = 15.sp, color = Fg),
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    val t = text.trim()
                    if (t.isNotEmpty() && !ChatStore.busy) {
                        onSend(t)
                        text = ""
                    }
                }),
                maxLines = 5
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (ChatStore.busy) {
                    Button(onClick = onStop) {
                        Icon(Icons.Filled.Stop, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Stop")
                    }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        val t = text.trim()
                        if (t.isNotEmpty()) {
                            onSend(t)
                            text = ""
                        }
                    },
                    enabled = text.isNotBlank() && !ChatStore.busy
                ) { Text("Bhejo") }
            }
        }
    }
}

@Composable
private fun ErrorBanner(text: String, onDismiss: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
        Surface(color = Color(0xFF7F1D1D), shape = RoundedCornerShape(12.dp)) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(text, fontSize = 12.sp, color = Color.White, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                Button(onClick = onDismiss) { Text("OK") }
            }
        }
    }
}

@Composable
private fun ToastBubble(text: String) {
    Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.TopCenter) {
        Snackbar(shape = RoundedCornerShape(10.dp)) { Text(text, fontSize = 12.sp) }
    }
    LaunchedEffect(text) {
        delay(1800)
        ChatStore.toast = null
    }
}

/** One WebView for the whole app. Hidden (0dp) while chatting, fullscreen only during login. */
@Composable
fun WebHost(modifier: Modifier, onCreate: (WebView) -> Unit) {
    AndroidView(
        modifier = modifier,
        factory = { WebView(it).also(onCreate) }
    )
}
