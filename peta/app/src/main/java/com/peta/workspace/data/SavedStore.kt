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
        val clean = title.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(60)
        return (if (clean.isBlank() || clean == "." || clean == "..") "Chat" else clean) + "-" + chatId.take(8)
    }

    fun sync(c: Context, chat: Chat) {
        if (chat.messages.none { it.bookmarked }) return
        runCatching {
            val d = dir(c)
            val name = safeName(chat.title, chat.id)
            val folder = File(d, name)
            d.listFiles().orEmpty().filter { it.isDirectory && it.name.endsWith("-" + chat.id.take(8)) && it != folder }.forEach { old ->
                if (!folder.exists()) old.renameTo(folder)
            }
            folder.mkdirs()
            val sb = StringBuilder()
            sb.appendLine("Title: ${chat.title.ifBlank { "New chat" }}")
            sb.appendLine("Chat ID: ${chat.id}")
            sb.appendLine("Updated: ${SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(chat.updatedAt))}")
            sb.appendLine("=".repeat(48))
            chat.messages.filter { it.bookmarked }.forEach { m ->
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
            File(folder, "Saved.txt").writeText(sb.toString())
        }
    }

    fun list(c: Context): List<SavedEntry> {
        val d = dir(c)
        return d.listFiles().orEmpty().flatMap { f -> if (f.isDirectory) f.listFiles().orEmpty().toList() else listOf(f) }
            .filter { it.isFile && it.extension == "txt" }
            .mapNotNull { f ->
                runCatching {
                    val text = f.readText()
                    val title = text.lineSequence().firstOrNull { it.startsWith("Title:") }
                        ?.removePrefix("Title:")?.trim() ?: f.nameWithoutExtension
                    val chatId = text.lineSequence().firstOrNull { it.startsWith("Chat ID:") }
                        ?.removePrefix("Chat ID:")?.trim().orEmpty()
                    val count = text.lineSequence().count { it.startsWith("--- ") }
                    SavedEntry(f.relativeTo(d).path, title, chatId, f.lastModified(), f.length(), count)
                }.getOrNull()
            }
            .sortedByDescending { it.updatedAt }
    }

    fun read(c: Context, fileName: String): String =
        runCatching {
            val root = dir(c).canonicalFile
            val f = File(root, fileName).canonicalFile
            require(f.path.startsWith(root.path + File.separator))
            f.readText()
        }.getOrDefault("(could not read file)")

    fun delete(c: Context, fileName: String) {
        val root = dir(c).canonicalFile
        val file = File(root, fileName).canonicalFile
        require(file.path.startsWith(root.path + File.separator))
        file.delete()
        file.parentFile?.takeIf { it != root && it.listFiles().isNullOrEmpty() }?.delete()
    }
}
