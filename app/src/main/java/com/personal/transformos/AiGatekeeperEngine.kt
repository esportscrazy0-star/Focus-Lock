package com.personal.transformos

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object AiGatekeeperEngine {

    data class GateDecision(val approved: Boolean, val reply: String, val waitSeconds: Int = 45)

    private val weakExcuses = listOf(
        "bored", "bore", "timepass", "time pass", "just 5 min", "reels", "scroll",
        "scrolling", "fun", "nothing", "kichu na", "emni", "mon chaiche", "please",
        "khule dao", "dekhte chai", "pass time", "ekbar", "just once", "relax"
    )
    private val workKeywords = listOf(
        "client", "work", "kaj", "business", "urgent", "emergency", "reply", "dm",
        "upload", "post", "youtube", "channel", "sponsor", "payment", "family",
        "maa", "baba", "tuition", "class", "study", "notes", "otp", "bank", "upi"
    )

    private fun callGemini(apiKey: String, sys: String, prompt: String, maxTokens: Int = 240): String? {
        if (apiKey.isBlank()) return null
        for (model in listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-1.5-flash")) {
            var conn: HttpURLConnection? = null
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8000
                    readTimeout = 14000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
                val body = JSONObject().apply {
                    put("contents", JSONArray().put(
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "$sys\n\n$prompt")))
                    ))
                    put("generationConfig", JSONObject().put("temperature", 0.35).put("maxOutputTokens", maxTokens))
                }
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
                if (conn.responseCode in 200..299) {
                    val txt = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                    return JSONObject(txt).getJSONArray("candidates").getJSONObject(0)
                        .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim()
                }
            } catch (_: Exception) {
            } finally {
                conn?.disconnect()
            }
        }
        return null
    }

    fun evaluateAppUnlock(mode: String, appName: String, reason: String, store: TransformStore): GateDecision {
        val clean = reason.trim()
        val low = clean.lowercase()
        if (clean.length < 15) return GateDecision(false, "Eto chhoto karon cholbe na! Specific, sotti kajer karon likho (min 15 chars).")
        if (store.getPastExcuses().contains(low)) return GateDecision(false, "Aaj ei eki excuse ageo diyecho! Repeat excuse REJECTED.")
        if (weakExcuses.any { low.contains(it) } && workKeywords.none { low.contains(it) }) {
            return GateDecision(false, "REJECTED! 6-Month Transformation cholche — timepass ba reels-er jonno lock khulbe na!")
        }

        val apiKey = store.getGeminiKey()
        if (apiKey.isNotBlank()) {
            val sys = """
                You are an Anti-Yes-Man 6-Month Personal Transformation Gatekeeper AI.
                NEVER flatter or accept weak excuses. Reply ONLY in valid JSON (no markdown):
                {"approved": true/false, "reply": "sharp Banglish response max 2 sentences"}
                For REMOVE_APP (turning off blocker), be extra strict.
            """.trimIndent()
            val prompt = "MODE: $mode\nAPP: $appName\nDAY: ${store.getChallengeDay()}/180\nTODAY PROGRESS: ${store.getDailyProgressPct()}%\nUSER REASON: $clean"
            val raw = callGemini(apiKey, sys, prompt, 180)
            if (raw != null) {
                try {
                    val s = raw.indexOf('{'); val e = raw.lastIndexOf('}')
                    if (s >= 0 && e > s) {
                        val o = JSONObject(raw.substring(s, e + 1))
                        val ok = o.optBoolean("approved", false)
                        val rep = o.optString("reply", if (ok) "Approved. Kaj shesh holei beriye ashbe." else "Rejected.")
                        if (ok) store.addPastExcuse(clean)
                        return GateDecision(ok, rep, if (mode == "REMOVE_APP") 60 else 30)
                    }
                } catch (_: Exception) {}
            }
        }

        val words = clean.split(Regex("\\s+")).size
        return if (workKeywords.any { low.contains(it) } && words >= 4) {
            store.addPastExcuse(clean)
            GateDecision(true, "Strict AI Approved: Valid kajer karon. Countdown shesh holei khulbe!", if (mode == "REMOVE_APP") 60 else 30)
        } else {
            GateDecision(false, "REJECTED: Clear kajer karon (business, client, upload, tuition, family, payment) likho.")
        }
    }

    fun generateWeaknessFix(weakness: String, store: TransformStore): String {
        val raw = callGemini(
            store.getGeminiKey(),
            "You are a direct, practical 6-Month Transformation Coach. Give ONE sharp 2-sentence action rule in Banglish to kill this weakness in 7 days.",
            "WEAKNESS: $weakness", 150
        )
        return raw ?: "Trigger ashlei phone 5 foot dure rekhe 1h Hardcore Mode ON korbe ar 1 glass jol khabe."
    }
}
