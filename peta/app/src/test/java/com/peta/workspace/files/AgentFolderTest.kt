package com.peta.workspace.files

import org.junit.Assert.*
import org.junit.Test

class AgentFolderTest {
    @Test fun allowedRelative() { assertEquals(listOf("project", "hello.txt"), AgentFolder.segments("project/hello.txt")); assertTrue(AgentFolder.segments("").isEmpty()) }
    @Test fun blockedPaths() {
        for (path in listOf("../test", "/test", "a/../b", "a//b", "a\\b", "content://x", ".env", ".env.local", "project/credentials.json", "keys.txt", "secret/file.txt", "account.jks", "hello.pem")) {
            try { AgentFolder.segments(path); fail("Accepted $path") } catch (_: IllegalArgumentException) { }
        }
    }
}
