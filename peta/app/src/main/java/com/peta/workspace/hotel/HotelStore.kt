package com.peta.workspace.hotel

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import java.io.File

/** Private app storage; one atomic JSON file per chat, never a shared workspace file. */
object HotelStore {
    private fun file(c: Context, chatId: String): AtomicFile {
        require(chatId.matches(Regex("[a-fA-F0-9-]{1,64}"))) { "Invalid chat ID" }
        val dir = File(c.filesDir, "hotel").apply { mkdirs() }
        return AtomicFile(File(dir, "$chatId.json"))
    }
    fun load(c: Context, chatId: String): List<HotelRoom> {
        val f = file(c, chatId)
        // AtomicFile restores its backup in openRead. Only absence is an empty store;
        // malformed data must not be overwritten silently.
        val contents = try { f.openRead().bufferedReader().use { it.readText() } }
            catch (_: java.io.FileNotFoundException) { return emptyList() }
        val a = JSONArray(contents)
        return List(a.length()) { HotelRoom.fromJson(a.getJSONObject(it)) }.filter { it.chatId == chatId }
    }
    fun delete(c: Context, chatId: String) { file(c, chatId).delete() }
    fun save(c: Context, chatId: String, rooms: List<HotelRoom>) {
        require(rooms.all { it.chatId == chatId })
        val f = file(c, chatId)
        val stream = f.startWrite()
        try { stream.write(JSONArray(rooms.map { it.json() }).toString().toByteArray(Charsets.UTF_8)); f.finishWrite(stream) }
        catch (t: Throwable) { f.failWrite(stream); throw t }
    }
}
