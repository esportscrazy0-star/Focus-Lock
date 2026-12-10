package com.personal.transformos

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object AiGatekeeperEngine {

    data class GateDecision(val approved: Boolean, val reply: String, val waitSeconds: Int = 30)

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

    private fun callGeminiDetailed(apiKey: String, sys: String, prompt: String, maxTokens: Int = 260): Pair<String?, String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) return null to "No Gemini API key set"
        var lastErr = "Connection failed"
        for (model in listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-1.5-flash")) {
            var conn: HttpURLConnection? = null
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$cleanKey")
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 9000
                    readTimeout = 15000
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
                val code = conn.responseCode
                if (code in 200..299) {
                    val txt = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                    val ans = JSONObject(txt).getJSONArray("candidates").getJSONObject(0)
                        .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim()
                    return ans to "OK ($model)"
                } else {
                    lastErr = "HTTP $code ($model)"
                }
            } catch (e: Exception) {
                lastErr = e.message ?: "Network error"
            } finally {
                conn?.disconnect()
            }
        }
        return null to lastErr
    }

    fun testGeminiApi(apiKey: String): Pair<Boolean, String> {
        val (ans, info) = callGeminiDetailed(apiKey, "Reply in 4 words.", "Say: Gemini API Connected!", 32)
        return if (ans != null) true to "✅ Gemini Working! ($info): $ans"
        else false to "❌ Gemini Failed: $info"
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
            val extraRule = if (mode == "EMERGENCY_INSTA") {
                "This is an EMERGENCY INSTAGRAM UNLOCK (5 minutes only). Approve ONLY for genuine urgent client DM, business post, or real emergency. Reject boredom/scrolling strictly."
            } else {
                "For REMOVE_APP (turning off blocker), be extra strict."
            }
            val sys = """
                You are an Anti-Yes-Man 6-Month Personal Transformation Gatekeeper AI.
                NEVER flatter or accept weak excuses. $extraRule
                Reply ONLY in valid JSON (no markdown):
                {"approved": true/false, "reply": "sharp Banglish response max 2 sentences"}
            """.trimIndent()
            val prompt = "MODE: $mode\nAPP: $appName\nDAY: ${store.getChallengeDay()}/180\nTODAY PROGRESS: ${store.getDailyProgressPct()}%\nUSER REASON: $clean"
            val (raw, _) = callGeminiDetailed(apiKey, sys, prompt, 180)
            if (raw != null) {
                try {
                    val s = raw.indexOf('{'); val e = raw.lastIndexOf('}')
                    if (s >= 0 && e > s) {
                        val o = JSONObject(raw.substring(s, e + 1))
                        val ok = o.optBoolean("approved", false)
                        val rep = o.optString("reply", if (ok) "Approved. Kaj shesh holei beriye ashbe." else "Rejected.")
                        if (ok) store.addPastExcuse(clean)
                        val waitSec = when (mode) { "REMOVE_APP" -> 60; "EMERGENCY_INSTA" -> 25; else -> 30 }
                        return GateDecision(ok, "🤖 Gemini AI: $rep", waitSec)
                    }
                } catch (_: Exception) {}
            }
        }

        val words = clean.split(Regex("\\s+")).size
        return if (workKeywords.any { low.contains(it) } && words >= 4) {
            store.addPastExcuse(clean)
            val waitSec = when (mode) { "REMOVE_APP" -> 60; "EMERGENCY_INSTA" -> 25; else -> 30 }
            GateDecision(true, "Strict Gatekeeper Approved: Valid kajer karon. Countdown shesh holei khulbe!", waitSec)
        } else {
            GateDecision(false, "REJECTED: Clear kajer karon (business, client, upload, urgent DM, family, payment) likho.")
        }
    }

    fun generateWeaknessFix(weakness: String, store: TransformStore): String {
        val (raw, _) = callGeminiDetailed(
            store.getGeminiKey(),
            "You are a direct, Anti-Yes-Man 6-Month Transformation Coach. Give ONE sharp 2-sentence action rule in Banglish to kill this weakness in 7 days.",
            "WEAKNESS: $weakness", 160
        )
        return raw ?: "Trigger ashlei phone 5 foot dure rekhe 1h Hardcore Mode ON korbe ar 1 glass jol khabe."
    }

    fun analyzeMindJournal(workLog: String, todayMistakes: String, store: TransformStore): String {
        val (raw, err) = callGeminiDetailed(
            store.getGeminiKey(),
            "You are a strict Anti-Yes-Man 6-Month Transformation Coach. Analyze the user's daily work & mistakes. Never flatter. Give: 1) Real flaw/blindspot, 2) Exact fix for tomorrow. Max 4 crisp lines in Banglish.",
            "DAY: ${store.getChallengeDay()}/180\nDAILY PROGRESS: ${store.getDailyProgressPct()}%\nWORK LOG: $workLog\nMISTAKES: $todayMistakes",
            260
        )
        return raw ?: "Gemini API key add koro Settings (⚙)-e live AI analysis-er jonno. ($err)"
    }
}
