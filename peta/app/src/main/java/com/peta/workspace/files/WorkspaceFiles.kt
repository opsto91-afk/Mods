package com.peta.workspace.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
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
    private const val PREFS = "peta_files"

    fun root(context: Context): File = PetaPaths.defaultWorkspace(context)

    fun resolve(context: Context, path: String): File = PetaPaths.safeChild(root(context), path.trim())

    // ---------- SAF (user-chosen folder) ----------
    fun treeUri(context: Context): Uri? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("tree_uri", null)?.let { Uri.parse(it) }

    fun setTreeUri(context: Context, uri: Uri?) {
        val e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (uri == null) e.remove("tree_uri") else e.putString("tree_uri", uri.toString())
        e.apply()
    }

    fun isSafMode(context: Context): Boolean = treeUri(context) != null

    private fun docRoot(context: Context): DocumentFile? =
        treeUri(context)?.let { DocumentFile.fromTreeUri(context, it) }

    private fun resolveDoc(context: Context, path: String): DocumentFile? {
        var cur = docRoot(context) ?: return null
        val clean = path.trim().trim('/')
        if (clean.isBlank()) return cur
        for (seg in clean.split('/')) {
            if (seg.isBlank() || seg == ".") continue
            if (seg == "..") return null
            cur = cur.findFile(seg) ?: return null
        }
        return cur
    }

    private fun docEntry(doc: DocumentFile, parentPath: String): WorkspaceEntry {
        val name = doc.name.orEmpty()
        val rel = if (parentPath.isBlank()) name else "$parentPath/$name"
        return WorkspaceEntry(
            name = name,
            relativePath = rel,
            absolutePath = doc.uri.toString(),
            isDirectory = doc.isDirectory,
            sizeBytes = if (doc.isDirectory) 0 else doc.length(),
            lastModifiedMs = doc.lastModified()
        )
    }

    private fun readDocText(context: Context, doc: DocumentFile, maxChars: Int = 2_000_000): String {
        context.contentResolver.openInputStream(doc.uri)?.use { input ->
            val bytes = input.readBytes()
            val text = bytes.toString(Charsets.UTF_8)
            return if (text.length > maxChars) text.take(maxChars) + "\n…[truncated]" else text
        } ?: error("Cannot open file")
    }

    // ---------- List ----------
    fun list(context: Context, subPath: String = ""): List<WorkspaceEntry> {
        if (isSafMode(context)) {
            val dir = resolveDoc(context, subPath) ?: return emptyList()
            if (!dir.isDirectory) return emptyList()
            return dir.listFiles()
                .sortedWith(compareByDescending<DocumentFile> { it.isDirectory }.thenBy { it.name.orEmpty().lowercase() })
                .map { docEntry(it, subPath.trim().trim('/')) }
        }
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

    // ---------- Read ----------
    fun readText(context: Context, path: String, maxChars: Int = 200_000): Result<String> = runCatching {
        if (isSafMode(context)) {
            val doc = resolveDoc(context, path) ?: error("File not found")
            require(doc.isFile) { "File not found" }
            return@runCatching readDocText(context, doc, maxChars)
        }
        val f = resolve(context, path)
        require(f.isFile) { "File not found" }
        val text = f.readText()
        if (text.length > maxChars) text.take(maxChars) + "\n…[truncated]" else text
    }

    fun readSlice(context: Context, path: String, startLine: Int = 1, maxLines: Int = 250, maxChars: Int = 28_000): Result<FileSlice> = runCatching {
        if (isSafMode(context)) {
            val doc = resolveDoc(context, path) ?: error("File not found")
            require(doc.isFile) { "File not found" }
            val text = readDocText(context, doc)
            val lines = text.split("\n")
            val first = startLine.coerceAtLeast(1)
            val limit = maxLines.coerceIn(1, 2000)
            val slice = lines.drop(first - 1).take(limit)
            val sb = StringBuilder()
            slice.forEachIndexed { i, line ->
                if (sb.length >= maxChars) return@forEachIndexed
                val clipped = if (line.length > 800) line.take(800) + " …" else line
                sb.append(first + i).append(": ").appendLine(clipped)
            }
            return@runCatching FileSlice(
                relativePath = doc.name.orEmpty(), startLine = first,
                endLine = (first + slice.size - 1).coerceAtLeast(first),
                totalLines = lines.size, truncated = first + slice.size - 1 < lines.size,
                content = sb.toString()
            )
        }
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
        if (isSafMode(context)) {
            val doc = resolveDoc(context, path) ?: error("File not found")
            require(doc.isFile) { "File not found" }
            val lines = readDocText(context, doc).split("\n")
            val out = StringBuilder()
            var matches = 0
            lines.forEachIndexed { i, line ->
                if (matches >= maxMatches) return@forEachIndexed
                if (line.contains(pattern, ignoreCase = true)) {
                    matches++
                    out.append("> ").append(i + 1).append(": ").appendLine(line.take(500))
                }
            }
            return@runCatching "Matches: $matches\n$out"
        }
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

    // ---------- Write ----------
    fun writeText(context: Context, path: String, content: String, append: Boolean = false): Result<File> = runCatching {
        if (isSafMode(context)) {
            val clean = path.trim().trim('/')
            require(clean.isNotBlank()) { "Empty path" }
            val parentPath = clean.substringBeforeLast('/', "")
            val name = clean.substringAfterLast('/')
            val parent = resolveDoc(context, parentPath) ?: error("Folder not found: $parentPath")
            var doc = parent.findFile(name)
            if (doc == null) {
                doc = parent.createFile(mimeFor(name), name) ?: error("Cannot create file")
            }
            require(doc.isFile) { "Not a file" }
            context.contentResolver.openOutputStream(doc.uri, if (append) "wa" else "wt")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot write file")
            return@runCatching File(doc.uri.toString())
        }
        val f = resolve(context, path)
        f.parentFile?.mkdirs()
        if (append) f.appendText(content) else f.writeText(content)
        f
    }

    fun createFolder(context: Context, path: String): Result<File> = runCatching {
        if (isSafMode(context)) {
            val clean = path.trim().trim('/')
            require(clean.isNotBlank()) { "Empty path" }
            val parentPath = clean.substringBeforeLast('/', "")
            val name = clean.substringAfterLast('/')
            val parent = resolveDoc(context, parentPath) ?: error("Folder not found: $parentPath")
            val created = parent.createDirectory(name) ?: parent.findFile(name) ?: error("Cannot create folder")
            return@runCatching File(created.uri.toString())
        }
        val f = resolve(context, path)
        f.mkdirs()
        f
    }

    fun delete(context: Context, path: String): Result<Boolean> = runCatching {
        if (isSafMode(context)) {
            val doc = resolveDoc(context, path) ?: return@runCatching false
            return@runCatching doc.delete()
        }
        resolve(context, path).deleteRecursively()
    }

    fun importUri(context: Context, uri: Uri, targetDir: String = ""): Result<File> = runCatching {
        val name = queryName(context, uri) ?: "import-${System.currentTimeMillis()}"
        if (isSafMode(context)) {
            val dir = resolveDoc(context, targetDir) ?: error("Folder not found")
            val mime = context.contentResolver.getType(uri) ?: mimeFor(name)
            val out = dir.createFile(mime, name) ?: error("Cannot create file")
            context.contentResolver.openInputStream(uri)?.use { input ->
                context.contentResolver.openOutputStream(out.uri)?.use { output -> input.copyTo(output) }
            } ?: error("Cannot open selected file")
            return@runCatching File(out.uri.toString())
        }
        val dir = resolve(context, targetDir).apply { mkdirs() }
        val out = File(dir, name)
        context.contentResolver.openInputStream(uri)?.use { input -> out.outputStream().use { input.copyTo(it) } }
            ?: error("Cannot open selected file")
        out
    }

    private fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "txt", "md", "json", "kt", "java", "py", "cpp", "c", "h", "js", "ts", "xml", "yaml", "yml", "sh", "gradle", "html", "css" -> "text/plain"
        "png", "jpg", "jpeg", "gif", "webp" -> "image/*"
        "mp4", "mkv", "webm" -> "video/*"
        "mp3", "wav", "ogg" -> "audio/*"
        else -> "application/octet-stream"
    }

    private fun queryName(context: Context, uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
}
