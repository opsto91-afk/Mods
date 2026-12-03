package com.peta.workspace.data

import org.junit.Assert.*
import org.junit.Test

class ChatAgentModeTest {
    @Test fun agentModeSurvivesSerialization() {
        val chat = Chat(title = "Delegation", agentMode = true, directWebTabId = null)
        val restored = Chat.fromJson(chat.toJson())
        assertTrue(restored.agentMode)
        assertNull(restored.directWebTabId)
        assertEquals(chat.id, restored.id)
    }
    @Test fun legacyChatDoesNotEnableAgentByDefault() {
        val json = Chat().toJson()
        json.remove("agentMode")
        assertFalse(Chat.fromJson(json).agentMode)
    }
    @Test fun directTabSurvivesSerialization() {
        val restored = Chat.fromJson(Chat(agentMode = false, directWebTabId = "worker-1").toJson())
        assertFalse(restored.agentMode)
        assertEquals("worker-1", restored.directWebTabId)
    }
}
