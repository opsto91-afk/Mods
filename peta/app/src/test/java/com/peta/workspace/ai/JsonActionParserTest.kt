package com.peta.workspace.ai

import org.junit.Assert.*
import org.junit.Test

class JsonActionParserTest {
    @Test fun parsesWholeActionsForRegistryValidation() {
        val call = JsonActionParser.parse("{\"tool\":\"list_files\",\"args\":{\"path\":\"\"}}", setOf("list_files"))
        assertEquals("list_files", call?.name)
        assertEquals("delete_file", JsonActionParser.parse("{\"tool\":\"delete_file\",\"args\":{}}", setOf("list_files"))?.name)
        assertNull(JsonActionParser.parse("ignored {\"tool\":\"list_files\",\"args\":{}}", setOf("list_files")))
        assertNull(JsonActionParser.parse("{\"tool\":\"list_files\",\"args\":{},\"extra\":1}", setOf("list_files")))
    }
}
