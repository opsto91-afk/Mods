package com.peta.workspace.agent

import com.peta.workspace.web.HttpsHostPolicy
import org.junit.Assert.*
import org.junit.Test

class HttpsHostPolicyTest {
    @Test fun onlyExactApprovedSecureHost() {
        assertEquals("www.sarvam.ai", HttpsHostPolicy.host("https://www.sarvam.ai/"))
        assertFalse(HttpsHostPolicy.allowed("https://indus.sarvam.ai/chat", "www.sarvam.ai"))
        assertTrue(HttpsHostPolicy.allowed("https://indus.sarvam.ai/chat?x=1", "indus.sarvam.ai"))
        assertFalse(HttpsHostPolicy.allowed("https://evil.indus.sarvam.ai/", "indus.sarvam.ai"))
        assertFalse(HttpsHostPolicy.allowed("http://indus.sarvam.ai/", "indus.sarvam.ai"))
        assertFalse(HttpsHostPolicy.allowed("https://indus.sarvam.ai:8443/", "indus.sarvam.ai"))
        assertFalse(HttpsHostPolicy.allowed("https://user:pass@indus.sarvam.ai/", "indus.sarvam.ai"))
        assertTrue(HttpsHostPolicy.allowed("https://indus.sarvam.ai:443/", "indus.sarvam.ai"))
    }
}
