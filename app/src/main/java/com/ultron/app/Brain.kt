package com.ultron.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Prefs {
    private const val NAME = "ultron"
    fun get(ctx: Context, k: String): String =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString(k, "") ?: ""
    fun set(ctx: Context, k: String, v: String) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putString(k, v).apply()
    }
}

object Brain {
    private var cached: List<String>? = null

    fun discoverModels(key: String): List<String> {
        cached?.let { return it }
        return try {
            val c = URL("https://generativelanguage.googleapis.com/v1beta/models?key=$key")
                .openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 15000
            val arr = JSONObject(c.inputStream.bufferedReader().readText()).getJSONArray("models")
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val m = arr.getJSONObject(i)
                val name = m.getString("name").removePrefix("models/")
                val methods = m.optJSONArray("supportedGenerationMethods")
                var ok = false
                if (methods != null) for (j in 0 until methods.length()) {
                    if (methods.getString(j) == "generateContent") ok = true
                }
                if (ok && name.startsWith("gemini") && !name.contains("embedding") &&
                    !name.contains("tts") && !name.contains("image") && !name.contains("audio") &&
                    !name.contains("live")) list.add(name)
            }
            list.sortedByDescending { it }.also { cached = it }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun ask(ctx: Context, prompt: String, search: Boolean = false): String {
        val key = Prefs.get(ctx, "gemini_key")
        if (key.isBlank()) return "Gemini key is missing, boss. Add it in the Ultron app and save."
        val models = (listOf(Prefs.get(ctx, "model"), "gemini-flash-latest") + discoverModels(key) + listOf("gemini-2.5-flash-lite", "gemini-2.0-flash"))
            .filter { it.isNotBlank() }.distinct()
        var lastErr = ""
        val attempts = models.flatMap { name -> listOf("v1beta", "v1").map { ver -> Pair(ver, name) } }
        for ((ver, m) in attempts) {
            try {
                val body = JSONObject()
                body.put(
                    "contents",
                    JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt))))
                )
                if (search) body.put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                val conn = URL("https://generativelanguage.googleapis.com/$ver/models/$m:generateContent?key=$key")
                    .openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.connectTimeout = 8000
                conn.readTimeout = 20000
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.readText() ?: ""
                if (code !in 200..299) { lastErr = "$ver $m returned $code: " + text.take(220); continue }
                val parts = JSONObject(text).getJSONArray("candidates")
                    .getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                val sb = StringBuilder()
                for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
                val out = sb.toString().trim()
                if (out.isNotEmpty()) {
                    Prefs.set(ctx, "model", m)
                    return out
                }
            } catch (e: Exception) {
                lastErr = e.message ?: "unknown error"
            }
        }
        return "My brain is unreachable right now, boss. ($lastErr)"
    }
}
