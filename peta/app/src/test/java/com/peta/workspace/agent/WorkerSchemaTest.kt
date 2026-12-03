package com.peta.workspace.agent

import org.junit.Assert.*
import org.junit.Test

class WorkerSchemaTest {
    @Test fun pageActionsAreRegisteredWithoutDuplicateNames() {
        val schemas = AgentWorkerTools.schemas()
        val names = schemas.map { it.name }
        assertEquals(names.size, names.toSet().size)
        assertTrue(names.containsAll(listOf("snapshot", "click", "type", "press", "scroll", "select", "go_to", "back", "wait_for", "switch_tab", "ask", "list_workers", "health_check", "new_chat")))
        val type = schemas.first { it.name == "type" }.parametersJson.getJSONObject("properties")
        assertEquals("boolean", type.getJSONObject("submit").getString("type"))
    }
}
