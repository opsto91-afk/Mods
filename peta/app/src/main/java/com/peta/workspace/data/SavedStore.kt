package com.peta.workspace.data

import android.content.Context
import com.peta.workspace.core.PetaPaths
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SavedEntry(
    val fileName: String,
    val title: String,
    val chatId: String,
    val updatedAt: Long,
    val sizeBytes: Long,
    val messageCount: Int
) {
    fun formattedSize(): String = when {
        sizeBytes < 1024 -> "$sizeBytes B"
        sizeBytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", sizeBytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", sizeBytes / (1024.0 * 1024.0))
    }
}

/**
 * Every chat is mirrored to a plain-text file in the Saved folder,
 * named after the chat title, so it stays findable even if the chat is deleted.
 */
object SavedStore {
    fun dir(c: Context): File = File(PetaPaths.appRoot(c), "saved").apply { mkdirs() }

    private fun safeName(title: String, chatId: String): String {
        val clean = title.trim().replace(Regex("[^A-Za-z0-9 _-]"), "").trim().take(60)
        return (if (clean.isBlank()) "chat-" + chatId.take(8) else clean) + ".txt"
    }

    fun sync(c: Context, chat: Chat) {
        if (chat.messages.isEmpty()) return
        runCatching {
            val d = dir(c)
            val name = safeName(chat.title, chat.id)
            val sb = StringBuilder()
            sb.appendLine("Title: ${chat.title.ifBlank { "New chat" }}")
            sb.appendLine("Chat ID: ${chat.id}")
            sb.appendLine("Updated: ${SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(chat.updatedAt))}")
            sb.appendLine("=".repeat(48))
            chat.messages.forEach { m ->
                val who = when (m.role) {
                    Role.USER -> "You"
                    Role.ASSISTANT -> m.modelTag.ifBlank { "TSRK" }
                    Role.SYSTEM -> "System"
                }
                sb.appendLine()
                sb.appendLine("--- $who · ${SimpleDateFormat("HH:mm", Locale.US).format(Date(m.createdAt))}${if (m.bookmarked) " · saved" else ""} ---")
                if (m.attachments.isNotEmpty()) {
                    sb.appendLine("[Attachments: ${m.attachments.joinToString(", ") { it.name }}]")
                }
                sb.appendLine(m.text)
            }
            File(d, name).writeText(sb.toString())
        }
    }

    fun list(c: Context): List<SavedEntry> {
        val d = dir(c)
        return d.listFiles().orEmpty()
            .filter { it.extension == "txt" }
            .mapNotNull { f ->
                runCatching {
                    val text = f.readText()
                    val title = text.lineSequence().firstOrNull { it.startsWith("Title:") }
                        ?.removePrefix("Title:")?.trim() ?: f.nameWithoutExtension
                    val chatId = text.lineSequence().firstOrNull { it.startsWith("Chat ID:") }
                        ?.removePrefix("Chat ID:")?.trim().orEmpty()
                    val count = text.lineSequence().count { it.startsWith("--- ") }
                    SavedEntry(f.name, title, chatId, f.lastModified(), f.length(), count)
                }.getOrNull()
            }
            .sortedByDescending { it.updatedAt }
    }

    fun read(c: Context, fileName: String): String =
        runCatching { File(dir(c), fileName).readText() }.getOrDefault("(could not read file)")

    fun delete(c: Context, fileName: String) {
        File(dir(c), fileName).delete()
    }
}
