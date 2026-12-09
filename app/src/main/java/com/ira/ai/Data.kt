package com.ira.ai

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Row(val id: Long, val role: String, val text: String)

class Db(c: Context) : SQLiteOpenHelper(c, "ira.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        for (t in listOf("chat", "memory")) db.execSQL("CREATE TABLE $t(id INTEGER PRIMARY KEY, role TEXT, text TEXT)")
    }
    override fun onUpgrade(db: SQLiteDatabase, a: Int, b: Int) {}
    fun all(t: String): List<Row> = readableDatabase.rawQuery("SELECT id, role, text FROM $t ORDER BY id", null).use {
        buildList { while (it.moveToNext()) add(Row(it.getLong(0), it.getString(1), it.getString(2))) }
    }
    fun add(t: String, role: String, text: String) {
        writableDatabase.insert(t, null, ContentValues().apply { put("role", role); put("text", text) })
    }
    fun edit(id: Long, text: String) {
        writableDatabase.update("memory", ContentValues().apply { put("text", text) }, "id=$id", null)
    }
    fun delete(t: String, id: Long? = null) { writableDatabase.delete(t, id?.let { "id=$it" }, null) }
}

/** Blocking call; run off the main thread. Returns reply and suggested memory. */
fun askIra(base: String, token: String, history: List<Row>, memories: List<Row>): Pair<String, String> {
    val body = JSONObject()
        .put("messages", JSONArray(history.takeLast(20).map { JSONObject().put("role", it.role).put("text", it.text) }))
        .put("memories", JSONArray(memories.takeLast(50).map { it.text }))
    val c = URL(base.trim().trimEnd('/') + "/chat").openConnection() as HttpURLConnection
    try {
        c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 15000; c.readTimeout = 60000
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("Authorization", "Bearer ${token.trim()}")
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        val ok = c.responseCode == 200
        val text = (if (ok) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
        if (!ok) error("Server ${c.responseCode}: ${text.take(200)}")
        val j = JSONObject(text)
        return j.getString("reply") to j.optString("memory")
    } finally { c.disconnect() }
}
