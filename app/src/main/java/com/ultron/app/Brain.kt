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
    private val models = listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-1.5-flash")

    fun ask(ctx: Context, prompt: String, search: Boolean = false): String {
        val key = Prefs.get(ctx, "gemini_key")
        if (key.isBlank()) return "Gemini key is missing, boss. Add it in the Ultron app and save."
        var lastErr = ""
        for (m in models) {
            try {
                val body = JSONObject()
                body.put(
                    "contents",
                    JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt))))
                )
                if (search) body.put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$key")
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
                if (code !in 200..299) { lastErr = "$m returned $code"; continue }
                val parts = JSONObject(text).getJSONArray("candidates")
                    .getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                val sb = StringBuilder()
                for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
                val out = sb.toString().trim()
                if (out.isNotEmpty()) return out
            } catch (e: Exception) {
                lastErr = e.message ?: "unknown error"
            }
        }
        return "My brain is unreachable right now, boss. ($lastErr)"
    }
}
