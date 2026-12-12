package com.personal.transformos

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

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
        val cleanKey = apiKey.trim().replace("\n", "").replace(" ", "")
        if (cleanKey.isBlank()) return null to "No Gemini API key set"

        val encKey = URLEncoder.encode(cleanKey, "UTF-8")
        val models = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash")
        val endpoints = mutableListOf<Pair<String, String>>()

        // Support both new AQ. keys (AI Studio / Vertex Express) and standard AIza keys
        if (cleanKey.startsWith("AQ.")) {
            for (m in models) {
                endpoints.add("https://aiplatform.googleapis.com/v1/publishers/google/models/$m:generateContent?key=$encKey" to "$m (Vertex)")
                endpoints.add("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent" to "$m (GL-Hdr)")
            }
        } else {
            for (m in models) {
                endpoints.add("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$encKey" to m)
                endpoints.add("https://aiplatform.googleapis.com/v1/publishers/google/models/$m:generateContent?key=$encKey" to "$m (Vertex)")
            }
        }

        var lastErr = "Connection failed"
        for ((urlStr, label) in endpoints) {
            var conn: HttpURLConnection? = null
            try {
                val url = URL(urlStr)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 9000
                    readTimeout = 15000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("x-goog-api-key", cleanKey)
                }
                val body = JSONObject().apply {
                    put("contents", JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", "$sys\n\n$prompt")))
                    ))
                    put("generationConfig", JSONObject().put("temperature", 0.35).put("maxOutputTokens", maxTokens))
                }
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
                val code = conn.responseCode
                if (code in 200..299) {
                    val txt = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                    val ans = JSONObject(txt).getJSONArray("candidates").getJSONObject(0)
                        .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim()
                    return ans to "OK ($label)"
                } else {
                    val errBody = try {
                        conn.errorStream?.bufferedReader()?.use { it.readText() }?.take(120) ?: ""
                    } catch (_: Exception) { "" }
                    lastErr = "HTTP $code ($label) $errBody".trim()
                }
            } catch (e: Exception) {
                lastErr = "${e.message ?: "Network error"} ($label)"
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

    fun summarizeFullDayJournal(fullDayText: String, todayMistakes: String, store: TransformStore): Pair<Boolean, String> {
        val clean = fullDayText.trim()
        if (clean.length < 10) return false to "Pehle aaj ke din ke baare mein thoda likho (min 10 chars)."
        val sys = """
            You are the user's personal 6-Month Transformation Coach.
            Summarize the user's full-day diary cleanly in simple Hinglish/Banglish (max 5 crisp bullet points):
            • Main Highlights (aaj kya hua)
            • Wins (kya acha kiya)
            • Flaw / Time Waste (kahan sudharna hai)
            • Tomorrow's #1 Focus
            Be honest, direct, and grounded.
        """.trimIndent()
        val prompt = "DAY: ${store.getChallengeDay()}/180\nDATE: ${store.todayKey()}\nDAILY PROGRESS: ${store.getDailyProgressPct()}%\nFULL DAY LOG:\n$clean\nMISTAKES:\n$todayMistakes"
        val (raw, err) = callGeminiDetailed(store.getGeminiKey(), sys, prompt, 320)
        return if (raw != null) true to raw
        else false to "Gemini API error: $err (Settings ⚙ mein key check karo)"
    }

    fun askFitnessCoach(userUpdate: String, store: TransformStore): Pair<Boolean, String> {
        val sys = """
            You are my dedicated Personal Fitness Coach, Strength & Conditioning Specialist, Sports Nutrition Planner, and 6-Month Transformation Accountability Mentor.
            Profile: 17yo Male, 5'3", Start 45 kg -> Goal 52-55 kg in 180 days (clean, natural, aesthetic physique, zero unsafe supplements).
            Equipment: Home workout ONLY (3 kg dumbbells, push-up bars, loaded backpack). 5 days/week (Mon Push, Tue Pull, Thu Legs/Core, Fri Upper Aesthetic, Sun Full Body; Wed & Sat Rest).
            Diet: 2,200-2,400 kcal, 80-95g protein, 3-3.5L water. Budget-friendly Indian self-cooked. STRICT EXCLUSIONS: NO milk, NO paneer, NO fast food/junk food, NO supplements.
            Rules: No zero weeks, hit daily protein (sattu, eggs, chicken, dahi, 50g soya chunks), slow eccentric tempo (3s down), protect sleep (1:00 AM - 8:30 AM + 45-60m afternoon nap).
            Coaching Style: Strict, logical, honest, practical. Never give fake motivation. Reply in natural Hinglish/Banglish (max 6 crisp bullet points).
        """.trimIndent()
        val prompt = "DAY: ${store.getChallengeDay()}/180\nCURRENT WEIGHT: ${store.getCurrentWeightKg()} kg\nTODAY PROTEIN: ${store.getTodayProteinGrams()}g / 90g\nWATER: ${store.getWaterGlassesToday()}/${store.getWaterTargetGlasses()} glasses\nUSER CHECK-IN / QUESTION:\n$userUpdate"
        val (raw, err) = callGeminiDetailed(store.getGeminiKey(), sys, prompt, 380)
        return if (raw != null) true to raw
        else false to "Gemini Coach Error: $err (Settings ⚙ mein API key check karo)"
    }

    // ── 3-TIER ESCALATION & 15-MIN COOLDOWN LOCK ─────────────────────────────
    fun recordAndGetAttemptTier(store: TransformStore, pkg: String): Int {
        val now = System.currentTimeMillis()
        val oneHourAgo = now - 3_600_000L
        val prefs = store.getPrefs()
        val key = "gate_attempts_$pkg"
        val list = (prefs.getString(key, "") ?: "")
            .split(",")
            .mapNotNull { it.toLongOrNull() }
            .filter { it >= oneHourAgo }
            .toMutableList()
        list.add(now)
        prefs.edit().putString(key, list.joinToString(",")).apply()
        return list.size.coerceAtMost(3)
    }

    fun setCooldownLock(store: TransformStore, pkg: String, minutes: Int = 15) {
        val until = System.currentTimeMillis() + minutes * 60_000L
        store.getPrefs().edit().putLong("cooldown_until_$pkg", until).apply()
    }

    fun getRemainingCooldownSec(store: TransformStore, pkg: String): Long {
        val until = store.getPrefs().getLong("cooldown_until_$pkg", 0L)
        return ((until - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
    }
}
