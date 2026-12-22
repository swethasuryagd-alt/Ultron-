package com.ultron.app

import android.content.Context
import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object FileBrain {
    fun analyse(ctx: Context, uri: Uri): String {
        val key = Prefs.get(ctx, "gemini_key")
        if (key.isBlank()) return "Gemini key is missing, boss. Add it in the Ultron app and save."
        val mime = ctx.contentResolver.getType(uri) ?: "application/octet-stream"
        val readable = mime.startsWith("image/") || mime == "application/pdf" || mime.startsWith("text/")
        if (!readable) return "I can read images, PDFs and text files. This one is $mime, boss."
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return "I couldn't open that file, boss."
        if (bytes.size > 15_000_000) return "That file is too big for me, boss."
        val data = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val parts = JSONArray()
            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", mime).put("data", data)))
            .put(JSONObject().put("text", "Boss shared this file. Say what it is in two sentences, give three key points as short lines, then suggest one next step. Plain text only."))
        return generate(key, parts)
    }

    fun generate(key: String, parts: JSONArray): String {
        var lastErr = ""
        val models = (listOf("gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-flash-latest") + Brain.discoverModels(key).take(3) + listOf("gemini-2.5-flash")).distinct()
        for (m in models) {
            try {
                val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$key")
                    .openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.connectTimeout = 10000
                conn.readTimeout = 60000
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.readText() ?: ""
                if (code !in 200..299) { lastErr = "$m returned $code"; continue }
                val out = JSONObject(text).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0)
                    .optString("text").trim()
                if (out.isNotEmpty()) return out
            } catch (e: Exception) {
                lastErr = e.message ?: "error"
            }
        }
        return "I couldn't read that right now, boss. ($lastErr)"
    }
}
