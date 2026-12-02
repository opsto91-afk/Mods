package com.peta.workspace.agent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.peta.workspace.MainActivity
import com.peta.workspace.R
import com.peta.workspace.ai.AiSettingsStore
import com.peta.workspace.data.ChatStore
import com.peta.workspace.data.Message
import com.peta.workspace.data.Role
import com.peta.workspace.data.ScheduledTask
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AgentService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIF_ID, notification("Working…"))
        when (intent?.action) {
            ACTION_STOP -> { job?.cancel(); stopSelf() }
            ACTION_CHAT -> {
                val chatId = intent.getStringExtra(EXTRA_CHAT_ID) ?: return START_NOT_STICKY
                val prompt = intent.getStringExtra(EXTRA_PROMPT) ?: return START_NOT_STICKY
                job?.cancel()
                job = scope.launch { runChat(chatId, prompt) }
            }
            ACTION_TASK -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID)
                val task = com.peta.workspace.data.ScheduleStore.list(this)
                    .firstOrNull { it.id == taskId }
                if (task != null) {
                    job?.cancel()
                    job = scope.launch { runScheduled(task) }
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun runChat(chatId: String, prompt: String) {
        val chat = ChatStore.get(this, chatId) ?: return
        val result = AgentEngine.run(this, chat, prompt)
        val updated = chat.copy(
            messages = chat.messages + Message(role = Role.ASSISTANT, text = result.text, toolCalls = result.tools)
        )
        ChatStore.save(this, updated)
        stopSelf()
    }

    private suspend fun runScheduled(task: ScheduledTask) {
        val chat = if (task.chatId != null) ChatStore.get(this, task.chatId)
            else ChatStore.newChat(this, modelId = task.modelId)
        if (chat == null) { stopSelf(); return }
        val withUser = chat.copy(
            messages = chat.messages + Message(role = Role.USER, text = task.prompt),
            title = if (chat.messages.isEmpty()) task.title else chat.title
        )
        ChatStore.save(this, withUser)
        val result = AgentEngine.run(this, withUser, task.prompt)
        val done = withUser.copy(
            messages = withUser.messages + Message(role = Role.ASSISTANT, text = result.text, toolCalls = result.tools)
        )
        ChatStore.save(this, done)
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(
            ("task" + task.id).hashCode(),
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(task.title)
                .setContentText(result.text.take(140))
                .setAutoCancel(true)
                .setContentIntent(openAppIntent())
                .build()
        )
        stopSelf()
    }

    private fun notification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("TSRK")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openAppIntent())
            .build()

    private fun openAppIntent(): PendingIntent =
        PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "peta_agent"
        const val NOTIF_ID = 42
        const val ACTION_STOP = "stop"
        const val ACTION_CHAT = "chat"
        const val ACTION_TASK = "task"
        const val EXTRA_CHAT_ID = "chat_id"
        const val EXTRA_PROMPT = "prompt"
        const val EXTRA_TASK_ID = "task_id"

        fun startChat(context: Context, chatId: String, prompt: String) {
            val i = Intent(context, AgentService::class.java).apply {
                action = ACTION_CHAT
                putExtra(EXTRA_CHAT_ID, chatId)
                putExtra(EXTRA_PROMPT, prompt)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i)
            else context.startService(i)
        }

        fun startTask(context: Context, task: ScheduledTask) {
            val i = Intent(context, AgentService::class.java).apply {
                action = ACTION_TASK
                putExtra(EXTRA_TASK_ID, task.id)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i)
            else context.startService(i)
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java)
                nm?.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "TSRK background work", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }
}
