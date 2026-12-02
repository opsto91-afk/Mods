package com.peta.workspace.core

import android.content.Context
import android.os.Environment
import java.io.File

object PetaPaths {
    private const val PREFS = "peta_paths"

    fun appRoot(context: Context): File = File(context.filesDir, "peta").apply { mkdirs() }
    fun projectsDir(context: Context): File = File(appRoot(context), "projects").apply { mkdirs() }
    fun chatsDir(context: Context): File = File(appRoot(context), "chats").apply { mkdirs() }
    fun modelsDir(context: Context): File = File(context.filesDir, "local-models").apply { mkdirs() }
    fun downloadsDir(context: Context): File = File(appRoot(context), "downloads").apply { mkdirs() }
    fun webProfilesDir(context: Context): File = File(appRoot(context), "web_profiles").apply { mkdirs() }

    fun defaultWorkspace(context: Context): File {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = p.getString("workspace", null)
        if (!saved.isNullOrBlank()) return File(saved).apply { mkdirs() }
        val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        val dir = File(base, "PetaWorkspace").apply { mkdirs() }
        p.edit().putString("workspace", dir.absolutePath).apply()
        return dir
    }

    fun setWorkspace(context: Context, path: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("workspace", path).apply()
    }

    fun safeChild(root: File, relative: String): File {
        val r = root.canonicalFile
        val f = if (relative.startsWith("/")) File(relative).canonicalFile else File(r, relative).canonicalFile
        require(f.path == r.path || f.path.startsWith(r.path + File.separator)) {
            "Path outside workspace blocked: $relative"
        }
        return f
    }
}
