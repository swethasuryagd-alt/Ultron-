package com.ultron.app

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

object Transcriber {
    fun wav(pcm: ByteArray, rate: Int): ByteArray {
        val out = ByteArrayOutputStream()
        fun i32(v: Int) {
            out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF)
        }
        fun i16(v: Int) {
            out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
        }
        out.write("RIFF".toByteArray()); i32(pcm.size + 36); out.write("WAVE".toByteArray())
        out.write("fmt ".toByteArray()); i32(16); i16(1); i16(1); i32(rate); i32(rate * 2); i16(2); i16(16)
        out.write("data".toByteArray()); i32(pcm.size); out.write(pcm)
        return out.toByteArray()
    }

    fun transcribe(ctx: Context, wav: ByteArray): String {
        val key = Prefs.get(ctx, "gemini_key")
        if (key.isBlank()) return ""
        val data = Base64.encodeToString(wav, Base64.NO_WRAP)
        val parts = JSONArray()
            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "audio/wav").put("data", data)))
            .put(JSONObject().put("text", "Transcribe this speech exactly. Output only the words spoken, nothing else. If there is no speech, output nothing."))
        val models = (listOf(Prefs.get(ctx, "model"), "gemini-flash-latest") + Brain.discoverModels(key))
            .filter { it.isNotBlank() }.distinct()
        for (m in models) {
            for (ver in listOf("v1beta", "v1")) {
                try {
                    val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                    val conn = URL("https://generativelanguage.googleapis.com/$ver/models/$m:generateContent?key=$key")
                        .openConnection() as HttpURLConnection
                    conn.requestMethod = "POST"
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.connectTimeout = 10000
                    conn.readTimeout = 30000
                    conn.doOutput = true
                    conn.outputStream.use { it.write(body.toString().toByteArray()) }
                    if (conn.responseCode !in 200..299) continue
                    val text = JSONObject(conn.inputStream.bufferedReader().readText())
                        .getJSONArray("candidates").getJSONObject(0)
                        .getJSONObject("content").getJSONArray("parts").getJSONObject(0)
                        .optString("text").trim()
                    Prefs.set(ctx, "model", m)
                    return text
                } catch (e: Exception) {
                }
            }
        }
        return ""
    }
}
