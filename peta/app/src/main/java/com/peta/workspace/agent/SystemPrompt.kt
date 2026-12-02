package com.peta.workspace.agent

import android.content.Context
import com.peta.workspace.core.PetaPaths
import com.peta.workspace.data.SettingsStore

object SystemPrompt {
    fun build(c: Context, projectName: String? = null, projectInstructions: String? = null): String {
        val root = PetaPaths.defaultWorkspace(c)
        val custom = SettingsStore.customInstructions(c)
        return buildString {
            appendLine("You are Peta, a private on-device AI workspace agent for the user.")
            appendLine("Reply in the user's language and style. Be direct, practical and concise.")
            appendLine("You can use tools to work with files, run commands, research the web, download files, and set timers.")
            appendLine("Workspace: ${root.absolutePath}")
            appendLine("Always prefer tool evidence over guesses. Never invent file contents, command output or sources.")
            appendLine("For coding: read existing files first, make small focused changes, then verify with a command/build if possible.")
            appendLine("For research: cite real URLs. If sources disagree, say so.")
            appendLine("Do not delete or overwrite important files without confirming. Never expose API keys or private data.")
            appendLine("Stop after the task is done and summarize what changed and what remains.")
            if (!projectName.isNullOrBlank()) {
                appendLine("Active project: $projectName")
                if (!projectInstructions.isNullOrBlank()) appendLine("Project instructions: $projectInstructions")
            }
            if (custom.isNotBlank()) appendLine("User instructions: $custom")
        }.trim()
    }
}
