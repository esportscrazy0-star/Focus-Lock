package com.personal.transformos

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object ElevenLabsClient {

    /**
     * Calls ElevenLabs Text-to-Speech API (works on Free tier + custom cloned Voice ID)
     * and saves the generated MP3 permanently in internal app storage for instant offline replay!
     */
    fun generateAndSaveMp3(
        context: Context,
        apiKey: String,
        voiceId: String,
        text: String,
        sectionId: String
    ): Pair<String?, String> {
        val cleanKey = apiKey.trim()
        val cleanVoice = voiceId.trim().ifEmpty { "pNInz6obpgDQGcFmaJgB" }
        if (cleanKey.isEmpty()) return null to "Settings-e giye age ElevenLabs API Key save koro (ba Built-in TTS / Record My Voice use koro)."

        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://api.elevenlabs.io/v1/text-to-speech/$cleanVoice")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 20_000
                doOutput = true
                setRequestProperty("xi-api-key", cleanKey)
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "audio/mpeg")
            }

            val body = JSONObject().apply {
                put("text", text)
                put("model_id", "eleven_multilingual_v2")
                put("voice_settings", JSONObject().put("stability", 0.5).put("similarity_boost", 0.78))
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }

            val code = conn.responseCode
            if (code in 200..299) {
                val dir = File(context.filesDir, "voice_vault").apply { mkdirs() }
                val outFile = File(dir, "sec_${sectionId}.mp3")
                conn.inputStream.use { inp ->
                    FileOutputStream(outFile).use { out -> inp.copyTo(out) }
                }
                outFile.absolutePath to "✅ ElevenLabs Audio Saved!"
            } else {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() }?.take(160) ?: "HTTP $code"
                null to "❌ ElevenLabs Error ($code): $err"
            }
        } catch (e: Exception) {
            null to "❌ Network Error: ${e.message}"
        } finally {
            conn?.disconnect()
        }
    }
}
