package com.peta.workspace.agent

import com.peta.workspace.hotel.HotelContext
import com.peta.workspace.hotel.HotelMessage
import com.peta.workspace.hotel.HotelRoom
import org.junit.Assert.*
import org.junit.Test

class HotelContextTest {
    @Test fun managerSpeaksLastAndTargetIsScoped() {
        val members = listOf("api:a", "web:b", "api:c")
        assertEquals(listOf("api:a", "web:b", "api:c", "api:a"), HotelContext.order(members, "api:a", null))
        assertEquals(listOf("web:b"), HotelContext.order(members, "api:a", "web:b"))
        assertTrue(HotelContext.order(members, "api:a", "web:other").isEmpty())
    }
    @Test fun transcriptExcludesErrorsAndLabelsManual() {
        val text = HotelContext.prompt(listOf(HotelMessage(sender="User", text="hello", kind="user"), HotelMessage(sender="Web", text="timeout", kind="error"), HotelMessage(sender="User", text="copied text", kind="manual")), "manager")
        assertTrue(text.contains("hello")); assertTrue(text.contains("manual")); assertFalse(text.contains("timeout"))
    }
    @Test fun blocksCommonCredentialsAndBoundsRounds() {
        assertTrue(HotelContext.containsLikelySecret(listOf(HotelMessage(sender="User", text="key sk-abcdefghijklmnop", kind="user"))))
        assertFalse(HotelContext.containsLikelySecret(listOf(HotelMessage(sender="User", text="hello", kind="user"))))
        assertEquals(7, HotelContext.order((1..10).map { "api:$it" }, "api:1", null).size)
    }
    @Test fun roundTripPreservesOwnershipAndMembers() {
        val room = HotelRoom(chatId="abc-123", name="Room 1", members=listOf("api:gemini", "web:abc"), manager="api:gemini")
        assertEquals(room, HotelRoom.fromJson(room.json()))
    }
}
