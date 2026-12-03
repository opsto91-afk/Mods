package com.peta.workspace.files

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

/** Fail-closed SAF access for agent tools. No fallback to filesystem paths. */
object AgentFolder {
    private val blocked = Regex("(?i)(^\\.env($|[._-])|key|secret|credential|password|token|^\\.ssh$|^\\.git$|^id_rsa|^id_ed25519|\\.(jks|keystore|p12|pfx|pem|key)$)")
    fun segments(path: String): List<String> {
        require(!path.startsWith('/') && !path.startsWith('\\') && !path.contains('\\') && !path.contains(':') && !path.contains('\u0000')) { "Only relative folder paths are allowed" }
        if (path.isBlank()) return emptyList()
        return path.split('/').also { parts ->
            require(parts.all { it.isNotBlank() && it != "." && it != ".." && !blocked.containsMatchIn(it) }) { "Path blocked or contains sensitive name" }
        }
    }
    private fun root(c: Context): DocumentFile {
        val uri = WorkspaceFiles.treeUri(c) ?: error("Choose a folder first in Tools or Settings")
        return DocumentFile.fromTreeUri(c, uri)?.takeIf { it.isDirectory && it.canRead() } ?: error("Folder permission unavailable; choose it again")
    }
    fun folderName(c: Context): String = root(c).name ?: "Selected folder"
    fun resolve(c: Context, path: String): DocumentFile {
        var file = root(c)
        for (part in segments(path)) {
            require(file.isDirectory) { "Not a folder" }
            file = file.findFile(part) ?: error("Path not found")
        }
        return file
    }
    fun list(c: Context, path: String): List<String> {
        val folder = resolve(c, path)
        require(folder.isDirectory) { "Not a folder" }
        return folder.listFiles().mapNotNull { child ->
            val name = child.name ?: return@mapNotNull null
            if (blocked.containsMatchIn(name) || name.contains('/') || name.contains('\\')) null
            else (if (child.isDirectory) "[folder] " else "[file] ") + name
        }.sorted().take(500)
    }
    fun read(c: Context, path: String): String {
        val file = resolve(c, path)
        require(file.isFile) { "Not a file" }
        return c.contentResolver.openInputStream(file.uri)?.bufferedReader()?.use { reader ->
            val result = StringBuilder(); val chars = CharArray(4096)
            while (result.length <= 60_000) {
                val n = reader.read(chars, 0, minOf(chars.size, 60_001 - result.length))
                if (n < 0) break
                result.append(chars, 0, n)
            }
            require(result.length <= 60_000) { "File too large to read" }
            result.toString()
        } ?: error("Cannot read file")
    }
    fun delete(c: Context, path: String): String {
        require(segments(path).isNotEmpty()) { "Cannot delete the selected folder" }
        val doc = resolve(c, path)
        require(doc.isFile) { "Only individual files can be deleted" }
        check(doc.delete()) { "Delete failed" }
        return path
    }
    fun fileUri(c: Context, path: String): Uri {
        val doc = resolve(c, path)
        require(doc.isFile) { "Not a file" }
        return doc.uri
    }
    fun write(c: Context, path: String, bytes: ByteArray, mime: String = "text/plain"): String {
        require(bytes.size <= 10 * 1024 * 1024) { "File too large" }
        val parts = segments(path)
        require(parts.isNotEmpty()) { "File name required" }
        val folder = resolve(c, parts.dropLast(1).joinToString("/"))
        require(folder.isDirectory) { "Not a folder" }
        val existing = folder.findFile(parts.last())
        require(existing == null || existing.isFile) { "Not a file" }
        val doc = existing ?: folder.createFile(mime, parts.last()) ?: error("Cannot create file")
        c.contentResolver.openOutputStream(doc.uri, "wt")?.use { it.write(bytes) } ?: error("Cannot write file")
        return path
    }
}
