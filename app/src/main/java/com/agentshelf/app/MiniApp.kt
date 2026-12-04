package com.agentshelf.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Component(val type: String, val label: String)
data class Screen(val title: String, val components: List<Component>)
data class MiniApp(val title: String, val screens: List<Screen>)

private fun JSONObject.text(key: String, limit: Int): String =
    (get(key) as String).trim().also { require(it.length in 1..limit) }

private fun <T> JSONArray.objects(limit: Int, read: (JSONObject) -> T): List<T> {
    require(length() in 1..limit)
    return List(length()) { read(getJSONObject(it)) }
}

fun parseMiniApp(json: String): MiniApp {
    val doc = JSONObject(json)
    return MiniApp(doc.text("title", 60), doc.getJSONArray("screens").objects(6) { screen ->
        Screen(screen.text("title", 60), screen.getJSONArray("components").objects(12) { component ->
            val type = component.text("type", 12)
            require(type in setOf("text", "counter", "check", "note"))
            Component(type, component.text("label", 240))
        })
    })
}

fun generate(idea: String, schema: String, model: String): String {
    val instructions = "Design a small useful interactive app specifically for the user's idea. " +
        "Use 1 to 4 distinct screens. Compose each from the host's text, counter, check and note components. " +
        "Counters start at zero, checks start unchecked, notes are editable. Give each control a clear label. " +
        "Use the same language as the brief. Return only JSON matching this schema: " + schema
    val messages = JSONArray()
        .put(JSONObject().put("role", "system").put("content", instructions))
        .put(JSONObject().put("role", "user").put("content", idea))
    val request = JSONObject().put("model", model).put("messages", messages)
        .put("format", JSONObject(schema)).put("stream", false).put("think", false)
        .put("options", JSONObject().put("temperature", 0.2))
    val connection = URL("http://127.0.0.1:11434/api/chat").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 5000
        connection.readTimeout = 180000
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.outputStream.use { it.write(request.toString().toByteArray(Charsets.UTF_8)) }
        check(connection.responseCode == 200) { "Ollama returned HTTP ${connection.responseCode}. Check the model name." }
        val result = connection.inputStream.bufferedReader().use { it.readText() }
        val document = JSONObject(result).getJSONObject("message").getString("content")
        parseMiniApp(document)
        return document
    } finally {
        connection.disconnect()
    }
}
