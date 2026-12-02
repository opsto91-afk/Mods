package com.peta.workspace.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.peta.workspace.core.PetaPaths
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

data class WorkspaceEntry(
    val name: String,
    val relativePath: String,
    val absolutePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long
) {
    fun formattedSize(): String = when {
        isDirectory -> "Folder"
        sizeBytes < 1024 -> "$sizeBytes B"
        sizeBytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", sizeBytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", sizeBytes / (1024.0 * 1024.0))
    }
    fun formattedTime(): String = if (lastModifiedMs <= 0) "" else
        SimpleDateFormat("dd MMM, HH:mm", Locale.US).format(Date(lastModifiedMs))
}

data class FileSlice(
    val relativePath: String,
    val startLine: Int,
    val endLine: Int,
    val totalLines: Int,
    val truncated: Boolean,
    val content: String
)

object WorkspaceFiles {
    fun root(context: Context): File = PetaPaths.defaultWorkspace(context)

    fun resolve(context: Context, path: String): File = PetaPaths.safeChild(root(context), path.trim())

    fun list(context: Context, subPath: String = ""): List<WorkspaceEntry> {
        val root = root(context)
        val dir = runCatching { resolve(context, subPath) }.getOrDefault(root)
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles().orEmpty()
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
            .map { f ->
                WorkspaceEntry(
                    name = f.name,
                    relativePath = f.canonicalPath.removePrefix(root.canonicalPath).trimStart(File.separatorChar),
                    absolutePath = f.absolutePath,
                    isDirectory = f.isDirectory,
                    sizeBytes = if (f.isFile) f.length() else 0,
                    lastModifiedMs = f.lastModified()
                )
            }
    }

    fun readText(context: Context, path: String, maxChars: Int = 200_000): Result<String> = runCatching {
        val f = resolve(context, path)
        require(f.isFile) { "File not found" }
        val text = f.readText()
        if (text.length > maxChars) text.take(maxChars) + "\n…[truncated]" else text
    }

    fun readSlice(context: Context, path: String, startLine: Int = 1, maxLines: Int = 250, maxChars: Int = 28_000): Result<FileSlice> = runCatching {
        val f = resolve(context, path)
        require(f.isFile) { "File not found" }
        val first = startLine.coerceAtLeast(1)
        val limit = maxLines.coerceIn(1, 2000)
        val sb = StringBuilder()
        var lineNo = 0
        var last = first - 1
        var hit = false
        BufferedReader(InputStreamReader(FileInputStream(f), Charsets.UTF_8), 65536).use { br ->
            while (true) {
                val line = br.readLine() ?: break
                lineNo++
                if (lineNo < first) continue
                if (lineNo >= first + limit || sb.length >= maxChars) { hit = true; continue }
                val clipped = if (line.length > 800) line.take(800) + " …" else line
                sb.append(lineNo).append(": ").appendLine(clipped)
                last = lineNo
            }
        }
        FileSlice(
            relativePath = f.name, startLine = first, endLine = last.coerceAtLeast(first),
            totalLines = lineNo, truncated = hit, content = sb.toString()
        )
    }

    fun searchInFile(context: Context, path: String, pattern: String, maxMatches: Int = 80): Result<String> = runCatching {
        val f = resolve(context, path)
        require(f.isFile) { "File not found" }
        val out = StringBuilder()
        var matches = 0
        var lineNo = 0
        val prev = ArrayDeque<Pair<Int, String>>(3)
        BufferedReader(InputStreamReader(FileInputStream(f), Charsets.UTF_8), 65536).use { br ->
            while (true) {
                val line = br.readLine() ?: break
                lineNo++
                if (line.contains(pattern, ignoreCase = true)) {
                    if (matches >= maxMatches) { out.appendLine("… stopped after $maxMatches matches"); break }
                    matches++
                    prev.forEach { out.append("  ").append(it.first).append("- ").appendLine(it.second.take(300)) }
                    out.append("> ").append(lineNo).append(": ").appendLine(line.take(500))
                    prev.clear()
                }
                if (prev.size >= 2) prev.removeFirst()
                prev.addLast(lineNo to line)
            }
        }
        "Matches: $matches\n$out"
    }

    fun writeText(context: Context, path: String, content: String, append: Boolean = false): Result<File> = runCatching {
        val f = resolve(context, path)
        f.parentFile?.mkdirs()
        if (append) f.appendText(content) else f.writeText(content)
        f
    }

    fun createFolder(context: Context, path: String): Result<File> = runCatching {
        val f = resolve(context, path)
        f.mkdirs()
        f
    }

    fun delete(context: Context, path: String): Result<Boolean> = runCatching { resolve(context, path).deleteRecursively() }

    fun importUri(context: Context, uri: Uri, targetDir: String = ""): Result<File> = runCatching {
        val dir = resolve(context, targetDir).apply { mkdirs() }
        val name = queryName(context, uri) ?: "import-${System.currentTimeMillis()}"
        val out = File(dir, name)
        context.contentResolver.openInputStream(uri)?.use { input -> out.outputStream().use { input.copyTo(it) } }
            ?: error("Cannot open selected file")
        out
    }

    private fun queryName(context: Context, uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
}
