package com.personal.transformos

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

data class RoutineTask(
    val id: String,
    val title: String,
    val pillar: String, // LOOK, BODY, MONEY, POWER, NAMAJ, BUSINESS
    val done: Boolean,
    val timeSlot: String = "",
    val details: String = ""
)

data class MediaReminder(
    val id: String,
    val title: String,
    val textNote: String,
    val mediaType: String, // TEXT, PHOTO, VIDEO
    val mediaUri: String,
    val timeHHMM: String,
    val repeatDaily: Boolean,
    val enabled: Boolean
)

data class VoiceSection(
    val id: String,
    val sectionNumber: Int,
    val name: String,
    val text: String,
    val audioPath: String, // local mp3/m4a file path if ElevenLabs or Recorded
    val audioSource: String // TTS, ELEVENLABS, RECORDED
)

data class IdeaItem(
    val id: String,
    val title: String,
    val details: String,
    val category: String, // CONTENT, BUSINESS, DESIGN, APP, LIFE
    val priority: Int,    // 2 = HIGH, 1 = NORMAL
    val nextStep: String,
    val status: String,   // ACTIVE, DONE
    val createdDate: String,
    val lastRemindedTs: Long
)

data class MoneyEntry(
    val id: String,
    val date: String,
    val amount: Long,
    val note: String,
    val timestamp: Long
)

class TransformStore(context: Context) {
    private val prefs = context.getSharedPreferences("transform_os_6month_v1", Context.MODE_PRIVATE)

    companion object {
        const val INSTA_DEFAULT_LIMIT_MIN = 45
        const val INSTA_HARD_MAX_MIN = 60 // NEVER allowed above 1 hour!
        const val INSTA_MIN_LIMIT_MIN = 0
        const val GLASS_ML = 250
        const val CHALLENGE_DAYS = 180
        const val WEAKNESS_KILL_DAYS = 7

        val INSTAGRAM_PKGS = setOf("com.instagram.android", "com.instagram.lite")

        val DEFAULT_SOCIAL_BLOCKED = setOf(
            "com.instagram.android",
            "com.instagram.lite",
            "com.facebook.katana",
            "com.facebook.lite",
            "com.snapchat.android",
            "com.zhiliaoapp.musically",
            "com.twitter.android",
            "com.reddit.frontpage",
            "com.google.android.youtube"
        )

        val ESSENTIAL_PACKAGES = setOf(
            "com.whatsapp", "com.whatsapp.w4b",
            "com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer",
            "com.google.android.apps.maps",
            "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp",
            "com.android.camera", "com.android.camera2", "com.google.android.GoogleCamera", "com.sec.android.app.camera",
            "com.android.systemui", "com.android.launcher", "com.android.launcher3",
            "com.google.android.apps.nexuslauncher", "com.miui.home", "com.sec.android.app.launcher",
            "com.oppo.launcher", "com.bbk.launcher2", "com.oneplus.launcher", "com.transsion.hilauncher"
        )

        val DEFAULT_ROUTINE = listOf(
            Triple("5 Waqt Namaj (Fajr, Zuhr, Asr, Maghrib, Isha)", "NAMAJ", false),
            Triple("Hard Home Workout / Gym (45–60 min)", "BODY", false),
            Triple("Business Build / YouTube Content Creation", "BUSINESS", false),
            Triple("Look, Grooming & Hair/Skin Routine", "LOOK", false),
            Triple("Money Skill / Video Editing (60 min)", "MONEY", false),
            Triple("Mind Power & Book Reading (2 Hours)", "POWER", false)
        )
    }

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun ensureInitializedAndRollover() {
        val today = todayKey()
        if (prefs.getString("challenge_start_date", "").isNullOrEmpty()) {
            prefs.edit().putString("challenge_start_date", today).apply()
        }
        if (!prefs.getBoolean("water_hours_v521_migrated", false)) {
            prefs.edit()
                .putInt("water_start_hour", 9)
                .putInt("water_end_hour", 24)
                .putBoolean("water_hours_v521_migrated", true)
                .apply()
        }
        if (prefs.getString("routine_tasks_json", "").isNullOrEmpty()) {
            val arr = JSONArray()
            for ((title, pillar, done) in DEFAULT_ROUTINE) {
                arr.put(JSONObject().apply {
                    put("id", UUID.randomUUID().toString())
                    put("title", title)
                    put("pillar", pillar)
                    put("done", done)
                })
            }
            prefs.edit().putString("routine_tasks_json", arr.toString()).apply()
        }

        val lastDate = prefs.getString("active_date", "") ?: ""
        if (lastDate.isEmpty()) {
            prefs.edit().putString("active_date", today).apply()
        } else if (today > lastDate) {
            if (true) {
                // Save yesterday's final daily score & missed list before resetting ticks
                val yTasks = getRoutineTasksRaw()
                val yDone = yTasks.count { it.done }
                val yPct = if (yTasks.isEmpty()) 0 else (yDone * 100) / yTasks.size
                saveDayScoreHistory(lastDate, yPct)

                val yMissed = yTasks.filter { !it.done }.map { it.title }
                val missedArr = JSONArray()
                yMissed.forEach { missedArr.put(it) }
                prefs.edit().putString("yesterday_missed_tasks_json", missedArr.toString()).apply()

                // Rollover today's mistakes into yesterday's mistakes for Zero-Repeat Guard
                val prevTodayMistakes = prefs.getString("today_mistakes_json", "[]") ?: "[]"
                if (prevTodayMistakes != "[]") {
                    prefs.edit().putString("yesterday_mistakes_json", prevTodayMistakes).apply()
                }
            }

            // Load Tomorrow's planned detailed routine if set last night; otherwise reset yesterday's checkmarks
            val plannedTomorrow = getTomorrowRoutineTasksRaw()
            val nextSource = if (plannedTomorrow.isNotEmpty()) plannedTomorrow else getRoutineTasksRaw()
            val resetArr = JSONArray()
            for (t in nextSource) {
                resetArr.put(JSONObject().apply {
                    put("id", UUID.randomUUID().toString())
                    put("title", t.title)
                    put("pillar", t.pillar)
                    put("done", false)
                    put("timeSlot", t.timeSlot)
                    put("details", t.details)
                })
            }

            prefs.edit()
                .putString("active_date", today)
                .putString("routine_tasks_json", resetArr.toString())
                .putString("tomorrow_routine_json", "[]")
                .putInt("insta_used_sec", 0)
                .putInt("water_glasses_today", 0)
                .putInt("porn_blocks_today", 0)
                .putString("today_work_log", "")
                .putString("today_mistakes_json", "[]")
                .putStringSet("fired_triggers", emptySet())
                .putStringSet("past_excuses", emptySet())
                .apply()
        }
    }

    // ── 6-Month Challenge Day & 10AM/6PM Pop-up Settings ────────────────────
    fun getChallengeDay(): Int {
        ensureInitializedAndRollover()
        val startStr = prefs.getString("challenge_start_date", todayKey()) ?: todayKey()
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val startMs = sdf.parse(startStr)?.time ?: System.currentTimeMillis()
            val diffDays = ((System.currentTimeMillis() - startMs) / 86_400_000L).toInt() + 1
            diffDays.coerceIn(1, CHALLENGE_DAYS)
        } catch (_: Exception) { 1 }
    }

    fun isChallengePopupEnabled(): Boolean = prefs.getBoolean("challenge_popup_enabled", true)
    fun setChallengePopupEnabled(v: Boolean) = prefs.edit().putBoolean("challenge_popup_enabled", v).apply()

    // ── Dynamic Daily Routine & Tomorrow's Planned Routine ──────────────────
    private fun parseRoutineArray(raw: String): MutableList<RoutineTask> {
        val out = mutableListOf<RoutineTask>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    RoutineTask(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        title = o.optString("title", "Task"),
                        pillar = o.optString("pillar", "POWER"),
                        done = o.optBoolean("done", false),
                        timeSlot = o.optString("timeSlot", ""),
                        details = o.optString("details", "")
                    )
                )
            }
        } catch (_: Exception) {}
        return out
    }

    private fun serializeRoutineList(list: List<RoutineTask>): String {
        val arr = JSONArray()
        for (t in list) {
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("title", t.title)
                put("pillar", t.pillar)
                put("done", t.done)
                put("timeSlot", t.timeSlot)
                put("details", t.details)
            })
        }
        return arr.toString()
    }

    private fun getRoutineTasksRaw(): MutableList<RoutineTask> =
        parseRoutineArray(prefs.getString("routine_tasks_json", "[]") ?: "[]")

    private fun getTomorrowRoutineTasksRaw(): MutableList<RoutineTask> =
        parseRoutineArray(prefs.getString("tomorrow_routine_json", "[]") ?: "[]")

    fun getRoutineTasks(): MutableList<RoutineTask> {
        ensureInitializedAndRollover()
        return getRoutineTasksRaw()
    }

    private fun saveRoutineTasks(list: List<RoutineTask>) {
        prefs.edit().putString("routine_tasks_json", serializeRoutineList(list)).apply()
        val pct = if (list.isEmpty()) 0 else (list.count { it.done } * 100) / list.size
        saveDayScoreHistory(todayKey(), pct)
    }

    fun addRoutineTask(title: String, pillar: String, timeSlot: String = "", details: String = "") {
        val list = getRoutineTasks()
        list.add(RoutineTask(UUID.randomUUID().toString(), title.trim(), pillar.uppercase(Locale.US), false, timeSlot.trim(), details.trim()))
        saveRoutineTasks(list)
    }

    fun getTomorrowRoutineTasks(): MutableList<RoutineTask> {
        ensureInitializedAndRollover()
        return getTomorrowRoutineTasksRaw()
    }

    fun saveTomorrowRoutineTasks(list: List<RoutineTask>) {
        prefs.edit().putString("tomorrow_routine_json", serializeRoutineList(list)).apply()
    }

    fun addTomorrowRoutineTask(title: String, pillar: String, timeSlot: String = "", details: String = "") {
        val list = getTomorrowRoutineTasks()
        list.add(RoutineTask(UUID.randomUUID().toString(), title.trim(), pillar.uppercase(Locale.US), false, timeSlot.trim(), details.trim()))
        saveTomorrowRoutineTasks(list)
    }

    fun deleteTomorrowRoutineTask(id: String) {
        val list = getTomorrowRoutineTasks().filterNot { it.id == id }
        saveTomorrowRoutineTasks(list)
    }

    // ── 11:00 PM Mandatory 3-Step Night Ritual (Journey -> Money -> Routine) ──
    fun isNightJourneyDoneToday(): Boolean = prefs.getString("night_journey_done_date", "") == todayKey()
    fun markNightJourneyDoneToday() = prefs.edit().putString("night_journey_done_date", todayKey()).apply()
    fun isNightMoneyDoneToday(): Boolean = prefs.getString("night_money_done_date", "") == todayKey()
    fun markNightMoneyDoneToday() = prefs.edit().putString("night_money_done_date", todayKey()).apply()
    fun isTomorrowRoutineFixedToday(): Boolean = prefs.getString("tomorrow_routine_fixed_date", "") == todayKey()
    fun markTomorrowRoutineFixedToday() = prefs.edit().putString("tomorrow_routine_fixed_date", todayKey()).apply()
    fun isNightRitualCompleteToday(): Boolean =
        isNightJourneyDoneToday() && isNightMoneyDoneToday() && isTomorrowRoutineFixedToday()
    fun isNightRitualMandatoryWindow(): Boolean {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return h == 23 && !isNightRitualCompleteToday()
    }

    // ── 💰 CUSTOM MONEY TARGET + DAILY EARNINGS + DEADLINE TRACKER ───────────
    fun parseMoneyAmount(raw: String): Long? {
        val s = raw.trim().lowercase(Locale.US)
            .replace("₹", "").replace("rs.", "").replace("rs", "")
            .replace(",", "").replace(" ", "")
        if (s.isEmpty()) return null
        return try {
            when {
                s.endsWith("cr") || s.endsWith("crore") -> {
                    val num = s.removeSuffix("crore").removeSuffix("cr").toDoubleOrNull() ?: return null
                    (num * 10_000_000.0).toLong()
                }
                s.endsWith("lakh") || s.endsWith("lac") || s.endsWith("l") -> {
                    val num = s.removeSuffix("lakh").removeSuffix("lac").removeSuffix("l").toDoubleOrNull() ?: return null
                    (num * 100_000.0).toLong()
                }
                s.endsWith("k") -> {
                    val num = s.removeSuffix("k").toDoubleOrNull() ?: return null
                    (num * 1_000.0).toLong()
                }
                else -> s.toDoubleOrNull()?.toLong()
            }
        } catch (_: Exception) { null }
    }

    fun formatInr(amount: Long): String {
        val neg = amount < 0L
        val digits = kotlin.math.abs(amount).toString()
        val formatted = if (digits.length <= 3) {
            digits
        } else {
            val last3 = digits.substring(digits.length - 3)
            var rest = digits.substring(0, digits.length - 3)
            val sb = StringBuilder()
            while (rest.length > 2) {
                sb.insert(0, "," + rest.substring(rest.length - 2))
                rest = rest.substring(0, rest.length - 2)
            }
            sb.insert(0, rest)
            sb.append(",").append(last3)
            sb.toString()
        }
        return if (neg) "-₹$formatted" else "₹$formatted"
    }

    fun getMoneyTargetRupees(): Long = prefs.getLong("money_target_rupees", 100_000L).coerceAtLeast(100L)
    fun setMoneyTargetRupees(v: Long) = prefs.edit().putLong("money_target_rupees", v.coerceAtLeast(100L)).apply()

    fun getMoneyDeadlineDate(): String {
        val saved = prefs.getString("money_deadline_date", "") ?: ""
        if (saved.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) return saved
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, 180)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun setMoneyDeadlineDate(yyyyMmDd: String) {
        if (yyyyMmDd.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) {
            prefs.edit().putString("money_deadline_date", yyyyMmDd).apply()
        }
    }

    fun getMoneyDeadlinePretty(): String {
        return try {
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(getMoneyDeadlineDate())
            if (d != null) SimpleDateFormat("dd MMM yyyy", Locale.US).format(d) else getMoneyDeadlineDate()
        } catch (_: Exception) { getMoneyDeadlineDate() }
    }

    fun getMoneyDaysLeft(): Int {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val todayMs = sdf.parse(todayKey())?.time ?: System.currentTimeMillis()
            val deadMs = sdf.parse(getMoneyDeadlineDate())?.time ?: (todayMs + 180L * 86_400_000L)
            val diff = ((deadMs - todayMs) / 86_400_000L).toInt()
            diff.coerceAtLeast(0)
        } catch (_: Exception) { 180 }
    }

    fun getMoneyEntries(): List<MoneyEntry> {
        val raw = prefs.getString("money_entries_json", "[]") ?: "[]"
        val out = mutableListOf<MoneyEntry>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    MoneyEntry(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        date = o.optString("date", todayKey()),
                        amount = o.optLong("amount", 0L),
                        note = o.optString("note", ""),
                        timestamp = o.optLong("timestamp", 0L)
                    )
                )
            }
        } catch (_: Exception) {}
        return out
    }

    private fun saveMoneyEntries(list: List<MoneyEntry>) {
        val arr = JSONArray()
        list.take(500).forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("date", e.date)
                put("amount", e.amount)
                put("note", e.note)
                put("timestamp", e.timestamp)
            })
        }
        prefs.edit().putString("money_entries_json", arr.toString()).apply()
    }

    fun addMoneyEntry(amount: Long, note: String = "") {
        val list = getMoneyEntries().toMutableList()
        list.add(
            0,
            MoneyEntry(
                id = UUID.randomUUID().toString(),
                date = todayKey(),
                amount = amount,
                note = note.trim(),
                timestamp = System.currentTimeMillis()
            )
        )
        saveMoneyEntries(list)
    }

    fun deleteMoneyEntry(id: String) {
        saveMoneyEntries(getMoneyEntries().filterNot { it.id == id })
    }

    fun getTotalMoneyEarned(): Long = getMoneyEntries().sumOf { it.amount }.coerceAtLeast(0L)

    fun getTodayMoneyEarned(): Long {
        val tk = todayKey()
        return getMoneyEntries().filter { it.date == tk }.sumOf { it.amount }.coerceAtLeast(0L)
    }

    fun getMoneyRemaining(): Long = (getMoneyTargetRupees() - getTotalMoneyEarned()).coerceAtLeast(0L)

    fun getMoneyProgressPct(): Int {
        val tgt = getMoneyTargetRupees().coerceAtLeast(1L)
        return ((getTotalMoneyEarned() * 100L) / tgt).toInt().coerceIn(0, 100)
    }

    fun getRequiredDailyMoney(): Long {
        val rem = getMoneyRemaining()
        if (rem <= 0L) return 0L
        val days = getMoneyDaysLeft().coerceAtLeast(1)
        return (rem + days - 1) / days
    }

    fun toggleRoutineTask(id: String, done: Boolean) {
        val list = getRoutineTasks().map { if (it.id == id) it.copy(done = done) else it }
        saveRoutineTasks(list)
    }

    fun deleteRoutineTask(id: String) {
        val list = getRoutineTasks().filterNot { it.id == id }
        saveRoutineTasks(list)
    }

    // ── 4 LIVE PROGRESS BARS (Daily / Weekly / 6-Month / Missed) ────────────
    private fun saveDayScoreHistory(dateKey: String, pct: Int) {
        val obj = try { JSONObject(prefs.getString("score_history_json", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        obj.put(dateKey, pct.coerceIn(0, 100))
        prefs.edit().putString("score_history_json", obj.toString()).apply()
    }

    fun getDailyProgressPct(): Int {
        val tasks = getRoutineTasks()
        if (tasks.isEmpty()) return 0
        return (tasks.count { it.done } * 100) / tasks.size
    }

    fun getWeeklyProgressPct(): Int {
        ensureInitializedAndRollover()
        val obj = try { JSONObject(prefs.getString("score_history_json", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        var sum = 0
        var count = 0
        for (i in 0 until 7) {
            val k = sdf.format(cal.time)
            if (k == todayKey()) {
                sum += getDailyProgressPct()
                count++
            } else if (obj.has(k)) {
                sum += obj.optInt(k, 0)
                count++
            }
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return if (count == 0) getDailyProgressPct() else (sum / count).coerceIn(0, 100)
    }

    fun getSixMonthProgressPct(): Int {
        val day = getChallengeDay()
        val timePct = (day * 100) / CHALLENGE_DAYS
        val obj = try { JSONObject(prefs.getString("score_history_json", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        var sum = getDailyProgressPct()
        var cnt = 1
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k != todayKey()) { sum += obj.optInt(k, 0); cnt++ }
        }
        val consistencyPct = sum / cnt
        // Combine timeline progress & execution consistency for honest 6-month bar
        return ((timePct * 0.4) + (consistencyPct * 0.6)).toInt().coerceIn(1, 100)
    }

    fun getMissedProgressPct(): Int {
        val tasks = getRoutineTasks()
        if (tasks.isEmpty()) return 0
        return (tasks.count { !it.done } * 100) / tasks.size
    }

    fun getMissedTasksSummary(): String {
        val todayMissed = getRoutineTasks().filter { !it.done }.map { "• [TODAY] ${it.title}" }
        val yArr = try { JSONArray(prefs.getString("yesterday_missed_tasks_json", "[]")) } catch (_: Exception) { JSONArray() }
        val yMissed = (0 until yArr.length()).map { "• [YESTERDAY] ${yArr.optString(it)}" }
        val all = todayMissed + yMissed
        return if (all.isEmpty()) "Zero missed tasks! Pure 100% execution!" else all.joinToString("\n")
    }

    // ── Water Tracker (Custom Glass ml + +/- Target Glasses + Full-Screen Pop-Up) ─
    fun getWaterGlassMl(): Int = prefs.getInt("water_glass_ml", 300).coerceIn(150, 750)
    fun setWaterGlassMl(ml: Int) {
        val clean = ml.coerceIn(150, 750)
        val targetMl = getWaterTargetMl()
        val newGlasses = ((targetMl + clean - 1) / clean).coerceIn(4, 30)
        prefs.edit().putInt("water_glass_ml", clean).putInt("water_target_glasses", newGlasses).apply()
    }
    fun getWaterTargetGlasses(): Int {
        val saved = prefs.getInt("water_target_glasses", -1)
        if (saved in 4..30) return saved
        val glassMl = getWaterGlassMl()
        return ((prefs.getInt("water_target_ml", 3600) + glassMl - 1) / glassMl).coerceIn(4, 30)
    }
    fun setWaterTargetGlasses(glasses: Int) {
        val g = glasses.coerceIn(4, 30)
        prefs.edit().putInt("water_target_glasses", g).putInt("water_target_ml", g * getWaterGlassMl()).apply()
    }
    fun adjustWaterTargetGlasses(delta: Int) {
        setWaterTargetGlasses(getWaterTargetGlasses() + delta)
    }
    fun getWaterTargetMl(): Int = getWaterTargetGlasses() * getWaterGlassMl()
    fun setWaterTargetMl(ml: Int) {
        val cleanMl = ml.coerceIn(1500, 7000)
        val glassMl = getWaterGlassMl()
        val glasses = ((cleanMl + glassMl - 1) / glassMl).coerceIn(4, 30)
        prefs.edit().putInt("water_target_ml", cleanMl).putInt("water_target_glasses", glasses).apply()
    }
    fun getWaterGlassesToday(): Int { ensureInitializedAndRollover(); return prefs.getInt("water_glasses_today", 0) }
    fun addWaterGlass(delta: Int = 1) {
        ensureInitializedAndRollover()
        val next = (getWaterGlassesToday() + delta).coerceAtLeast(0)
        prefs.edit().putInt("water_glasses_today", next).putLong("last_water_alert_ts", System.currentTimeMillis()).apply()
    }
    fun getWaterMlToday(): Int = getWaterGlassesToday() * getWaterGlassMl()
    fun getWaterProgressPct(): Int {
        val tgt = getWaterTargetMl().coerceAtLeast(1)
        return ((getWaterMlToday() * 100) / tgt).coerceIn(0, 100)
    }
    fun isWaterAlertsEnabled(): Boolean = prefs.getBoolean("water_alerts_enabled", true)
    fun setWaterAlertsEnabled(v: Boolean) = prefs.edit().putBoolean("water_alerts_enabled", v).apply()
    // Smart Water Active Hours (Default 9:00 AM to 12:00 AM Midnight!)
    fun getWaterStartHour(): Int = prefs.getInt("water_start_hour", 9).coerceIn(5, 14)
    fun setWaterStartHour(h: Int) = prefs.edit().putInt("water_start_hour", h.coerceIn(5, 14)).apply()
    fun getWaterEndHour(): Int = prefs.getInt("water_end_hour", 24).coerceIn(16, 24)
    fun setWaterEndHour(h: Int) = prefs.edit().putInt("water_end_hour", h.coerceIn(16, 24)).apply()
    fun isWithinWaterActiveHours(): Boolean {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return h in getWaterStartHour() until getWaterEndHour()
    }
    // Custom interval: 0 = Auto-spread across active hours, else 60 / 90 / 120 min
    fun getWaterCustomIntervalMin(): Int = prefs.getInt("water_custom_interval_min", 0)
    fun setWaterCustomIntervalMin(min: Int) = prefs.edit().putInt("water_custom_interval_min", min.coerceIn(0, 180)).apply()
    fun getWaterIntervalMin(): Int {
        val custom = getWaterCustomIntervalMin()
        if (custom >= 30) return custom
        val activeMins = ((getWaterEndHour() - getWaterStartHour()).coerceAtLeast(6)) * 60
        val glasses = getWaterTargetGlasses().coerceAtLeast(6)
        return (activeMins / glasses).coerceIn(35, 120)
    }

    // 180-Day Streak Heatmap Array (-1 = future, 0..100 = day score)
    fun getHeatmapScores(): Pair<IntArray, Int> {
        ensureInitializedAndRollover()
        val arr = IntArray(CHALLENGE_DAYS) { -1 }
        val startStr = prefs.getString("challenge_start_date", todayKey()) ?: todayKey()
        val obj = try { JSONObject(prefs.getString("score_history_json", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        try { cal.time = sdf.parse(startStr) ?: Date() } catch (_: Exception) {}
        val todayIdx = (getChallengeDay() - 1).coerceIn(0, CHALLENGE_DAYS - 1)
        val todayK = todayKey()
        for (i in 0..todayIdx) {
            val k = sdf.format(cal.time)
            arr[i] = if (k == todayK) getDailyProgressPct() else obj.optInt(k, 0)
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return arr to todayIdx
    }
    fun getLastWaterAlertTs(): Long = prefs.getLong("last_water_alert_ts", 0L)
    fun setLastWaterAlertTs(ts: Long) = prefs.edit().putLong("last_water_alert_ts", ts).apply()

    // ── Instagram Daily Limit (45m Default, HARD MAX 60m, Lowerable Anytime) ─
    fun getInstaDailyLimitMin(): Int = prefs.getInt("insta_daily_limit_min", INSTA_DEFAULT_LIMIT_MIN).coerceIn(INSTA_MIN_LIMIT_MIN, INSTA_HARD_MAX_MIN)
    fun setInstaDailyLimitMin(min: Int) {
        // Hard cap enforced: NEVER above 60 minutes (1 Hour)!
        val clamped = min.coerceIn(INSTA_MIN_LIMIT_MIN, INSTA_HARD_MAX_MIN)
        prefs.edit().putInt("insta_daily_limit_min", clamped).apply()
    }
    fun getInstaUsedSec(): Int { ensureInitializedAndRollover(); return prefs.getInt("insta_used_sec", 0) }
    fun getInstaUsedMin(): Int = getInstaUsedSec() / 60
    fun addInstaUsedSec(sec: Int) {
        ensureInitializedAndRollover()
        prefs.edit().putInt("insta_used_sec", getInstaUsedSec() + sec).apply()
    }
    fun syncInstaUsedSec(exactSec: Int) {
        ensureInitializedAndRollover()
        val cur = getInstaUsedSec()
        if (exactSec > cur) {
            prefs.edit().putInt("insta_used_sec", exactSec).apply()
        }
    }
    fun isInstaLimitReached(): Boolean = getInstaDailyLimitMin() <= 0 || getInstaUsedSec() >= getInstaDailyLimitMin() * 60
    // Wed & Sat 8:00 AM - 10:30 AM OPEN; all other morning hours locked until 1:00 PM (13:00)!
    fun isWedSatMorningWindow(): Boolean {
        val cal = Calendar.getInstance()
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        if (dow != Calendar.WEDNESDAY && dow != Calendar.SATURDAY) return false
        val totalMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return totalMin in (8 * 60) until (10 * 60 + 30)
    }

    fun isInstaLockedBefore1PM(): Boolean {
        val cal = Calendar.getInstance()
        if (cal.get(Calendar.HOUR_OF_DAY) >= 13) return false
        if (isWedSatMorningWindow()) return false
        return true
    }
    fun getInstaEmergencyUnlockUntil(): Long = prefs.getLong("insta_emergency_until", 0L)
    fun setInstaEmergencyUnlockUntil(ts: Long) = prefs.edit().putLong("insta_emergency_until", ts).apply()
    fun isInstaEmergencyUnlocked(): Boolean = System.currentTimeMillis() < getInstaEmergencyUnlockUntil()

    // ── Master App Blocker + Hardcore Mode + Permanent Porn Block ───────────
    fun getBlockedApps(): Set<String> = prefs.getStringSet("blocked_apps", null)?.toSet() ?: DEFAULT_SOCIAL_BLOCKED
    fun addBlockedApp(pkg: String) {
        val s = HashSet(getBlockedApps()); s.add(pkg)
        prefs.edit().putStringSet("blocked_apps", s).apply()
    }
    fun removeBlockedApp(pkg: String) {
        val s = HashSet(getBlockedApps()); s.remove(pkg)
        prefs.edit().putStringSet("blocked_apps", s).apply()
    }
    fun isAnyInstaBlocked(): Boolean = getBlockedApps().any { isInstagramPkg(it) }
    fun isInstagramPkg(pkg: String): Boolean {
        val p = pkg.lowercase(Locale.US)
        return INSTAGRAM_PKGS.contains(p) || p.contains("instagram") || p.contains("instander") || p.contains("honista") || p.contains("aeroinsta")
    }

    fun getAppTempUnlockUntil(pkg: String): Long = prefs.getLong("unlock_until_$pkg", 0L)
    fun setAppTempUnlockUntil(pkg: String, ts: Long) = prefs.edit().putLong("unlock_until_$pkg", ts).apply()
    fun isAppTempUnlocked(pkg: String): Boolean = System.currentTimeMillis() < getAppTempUnlockUntil(pkg)

    fun getHardcoreUntil(): Long = prefs.getLong("hardcore_until", 0L)
    fun setHardcoreUntil(ts: Long) = prefs.edit().putLong("hardcore_until", ts).apply()
    fun isHardcoreActive(): Boolean = System.currentTimeMillis() < getHardcoreUntil()

    fun isDnsGuardLocked(): Boolean = prefs.getBoolean("dns_guard_locked", false)
    fun setDnsGuardLocked(v: Boolean) = prefs.edit().putBoolean("dns_guard_locked", v).apply()

    fun getPornBlocksToday(): Int { ensureInitializedAndRollover(); return prefs.getInt("porn_blocks_today", 0) }
    fun incPornBlocks() { ensureInitializedAndRollover(); prefs.edit().putInt("porn_blocks_today", getPornBlocksToday() + 1).apply() }

    fun getPastExcuses(): Set<String> { ensureInitializedAndRollover(); return prefs.getStringSet("past_excuses", emptySet())?.toSet() ?: emptySet() }
    fun addPastExcuse(e: String) {
        ensureInitializedAndRollover()
        val s = getPastExcuses().toMutableSet(); s.add(e.lowercase().trim())
        prefs.edit().putStringSet("past_excuses", s).apply()
    }

    // ── Custom Media Reminder Vault (Video / Photo / Text + Scheduled Time) ─
    fun getMediaReminders(): MutableList<MediaReminder> {
        val raw = prefs.getString("media_reminders_json", "[]") ?: "[]"
        val out = mutableListOf<MediaReminder>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    MediaReminder(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        title = o.optString("title", "Reminder"),
                        textNote = o.optString("textNote", ""),
                        mediaType = o.optString("mediaType", "TEXT"),
                        mediaUri = o.optString("mediaUri", ""),
                        timeHHMM = o.optString("timeHHMM", "10:00"),
                        repeatDaily = o.optBoolean("repeatDaily", true),
                        enabled = o.optBoolean("enabled", true)
                    )
                )
            }
        } catch (_: Exception) {}
        return out
    }

    private fun saveMediaReminders(list: List<MediaReminder>) {
        val arr = JSONArray()
        for (r in list) {
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("title", r.title)
                put("textNote", r.textNote)
                put("mediaType", r.mediaType)
                put("mediaUri", r.mediaUri)
                put("timeHHMM", r.timeHHMM)
                put("repeatDaily", r.repeatDaily)
                put("enabled", r.enabled)
            })
        }
        prefs.edit().putString("media_reminders_json", arr.toString()).apply()
    }

    fun addMediaReminder(title: String, note: String, type: String, uri: String, timeHHMM: String, daily: Boolean) {
        val list = getMediaReminders()
        list.add(MediaReminder(UUID.randomUUID().toString(), title.trim().ifEmpty { "Reminder" }, note.trim(), type, uri, timeHHMM, daily, true))
        saveMediaReminders(list)
    }

    fun toggleMediaReminder(id: String, enabled: Boolean) {
        saveMediaReminders(getMediaReminders().map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    fun deleteMediaReminder(id: String) {
        saveMediaReminders(getMediaReminders().filterNot { it.id == id })
    }

    // ── Daily Work, Mistake (Zero-Repeat) & Weakness (Durbolota) Journal ────
    fun getTodayWorkLog(): String { ensureInitializedAndRollover(); return prefs.getString("today_work_log", "") ?: "" }
    fun setTodayWorkLog(txt: String) {
        ensureInitializedAndRollover()
        prefs.edit().putString("today_work_log", txt).apply()
        saveDailyJournalEntry(todayKey(), txt, getTodayJournalSummary())
    }
    fun getTodayJournalSummary(): String {
        ensureInitializedAndRollover()
        return getJournalEntry(todayKey())?.optString("summary", "") ?: ""
    }
    fun saveDailyJournalEntry(dateKey: String, rawLog: String, summary: String) {
        val obj = try { JSONObject(prefs.getString("journal_history_json", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        val entry = JSONObject().apply {
            put("date", dateKey)
            put("day_num", getChallengeDay())
            put("log", rawLog.trim())
            put("summary", summary.trim())
        }
        obj.put(dateKey, entry)
        prefs.edit().putString("journal_history_json", obj.toString()).apply()
    }
    fun getJournalEntry(dateKey: String): JSONObject? {
        val obj = try { JSONObject(prefs.getString("journal_history_json", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        return obj.optJSONObject(dateKey)
    }
    fun getAllJournalDatesDesc(): List<String> {
        val obj = try { JSONObject(prefs.getString("journal_history_json", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        val list = mutableListOf<String>()
        val keys = obj.keys()
        while (keys.hasNext()) list.add(keys.next())
        return list.sortedDescending()
    }

    fun getYesterdayMistakes(): JSONArray { ensureInitializedAndRollover(); return try { JSONArray(prefs.getString("yesterday_mistakes_json", "[]")) } catch (_: Exception) { JSONArray() } }
    fun getTodayMistakes(): JSONArray { ensureInitializedAndRollover(); return try { JSONArray(prefs.getString("today_mistakes_json", "[]")) } catch (_: Exception) { JSONArray() } }

    fun addTodayMistake(mistake: String, fixRule: String) {
        ensureInitializedAndRollover()
        val clean = mistake.trim(); if (clean.isEmpty()) return
        val arr = getTodayMistakes()
        arr.put(JSONObject().put("mistake", clean).put("rule", fixRule.trim().ifEmpty { "Pause & execute system rule." }))
        prefs.edit().putString("today_mistakes_json", arr.toString()).apply()
    }

    fun clearYesterdayMistakesAsAvoided() {
        ensureInitializedAndRollover()
        prefs.edit().putString("yesterday_mistakes_json", "[]").apply()
    }

    fun formatYesterdayMistakes(): String {
        val arr = getYesterdayMistakes()
        if (arr.length() == 0) return ""
        return (0 until arr.length()).joinToString("\n") { i ->
            val o = arr.getJSONObject(i)
            "• ${o.optString("mistake")}\n  → Fix: ${o.optString("rule")}"
        }
    }

    fun formatTodayMistakes(): String {
        val arr = getTodayMistakes()
        if (arr.length() == 0) return "Aaj ekhono kono bhul log kora hoyni."
        return (0 until arr.length()).joinToString("\n") { i ->
            val o = arr.getJSONObject(i)
            "${i + 1}. ${o.optString("mistake")} → ${o.optString("rule")}"
        }
    }

    fun getWeaknesses(): JSONArray = try { JSONArray(prefs.getString("weaknesses_json", "[]")) } catch (_: Exception) { JSONArray() }

    fun addWeakness(title: String, fixPlan: String) {
        val clean = title.trim(); if (clean.isEmpty()) return
        val arr = getWeaknesses()
        arr.put(JSONObject().apply {
            put("title", clean)
            put("fix", fixPlan.trim().ifEmpty { "Accepted — 7-day strict elimination mode." })
            put("clean_days", 0)
            put("status", "ACTIVE")
        })
        prefs.edit().putString("weaknesses_json", arr.toString()).apply()
    }

    fun updateWeaknessDay(index: Int, cleanDay: Boolean) {
        val arr = getWeaknesses()
        val o = arr.optJSONObject(index) ?: return
        if (cleanDay) {
            val next = o.optInt("clean_days", 0) + 1
            o.put("clean_days", next)
            if (next >= WEAKNESS_KILL_DAYS) o.put("status", "ELIMINATED")
        } else {
            o.put("clean_days", 0); o.put("status", "ACTIVE")
        }
        prefs.edit().putString("weaknesses_json", arr.toString()).apply()
    }

    fun formatWeaknesses(): String {
        val arr = getWeaknesses()
        if (arr.length() == 0) return "Kono durbolota add kora hoyni. '+ Add & Accept Durbolota' tap koro!"
        return (0 until arr.length()).joinToString("\n\n") { i ->
            val o = arr.getJSONObject(i)
            val badge = if (o.optString("status") == "ELIMINATED") "✅ SHESH!" else "🔥 ${o.optInt("clean_days")}/$WEAKNESS_KILL_DAYS days"
            "${i + 1}. ${o.optString("title")} [$badge]\n   Fix: ${o.optString("fix")}"
        }
    }

    // ── Text-to-Voice Section Vault (1, 2, 3, 4... with Custom Name) ────────
    fun getVoiceSections(): MutableList<VoiceSection> {
        val raw = prefs.getString("voice_sections_json", "[]") ?: "[]"
        val out = mutableListOf<VoiceSection>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    VoiceSection(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        sectionNumber = o.optInt("num", i + 1),
                        name = o.optString("name", "Section ${i + 1}"),
                        text = o.optString("text", ""),
                        audioPath = o.optString("audioPath", ""),
                        audioSource = o.optString("audioSource", "TTS")
                    )
                )
            }
        } catch (_: Exception) {}
        return out
    }

    private fun saveVoiceSections(list: List<VoiceSection>) {
        val arr = JSONArray()
        list.forEachIndexed { idx, s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("num", idx + 1)
                put("name", s.name)
                put("text", s.text)
                put("audioPath", s.audioPath)
                put("audioSource", s.audioSource)
            })
        }
        prefs.edit().putString("voice_sections_json", arr.toString()).apply()
    }

    fun addVoiceSection(name: String, text: String, audioPath: String = "", source: String = "TTS"): VoiceSection {
        val list = getVoiceSections()
        val item = VoiceSection(
            id = UUID.randomUUID().toString(),
            sectionNumber = list.size + 1,
            name = name.trim().ifEmpty { "Voice Note #${list.size + 1}" },
            text = text.trim(),
            audioPath = audioPath,
            audioSource = source
        )
        list.add(item)
        saveVoiceSections(list)
        return item
    }

    fun updateVoiceSectionAudio(id: String, audioPath: String, source: String) {
        saveVoiceSections(getVoiceSections().map { if (it.id == id) it.copy(audioPath = audioPath, audioSource = source) else it })
    }

    fun deleteVoiceSection(id: String) {
        saveVoiceSections(getVoiceSections().filterNot { it.id == id })
    }

    // ── All-Time HUD: Floating Top Pill & Live Status Bar Icon ───────────────
    fun isFloatingPillEnabled(): Boolean = prefs.getBoolean("floating_pill_enabled", true)
    fun setFloatingPillEnabled(v: Boolean) = prefs.edit().putBoolean("floating_pill_enabled", v).apply()
    fun getStatusBarIconMode(): String = prefs.getString("status_bar_icon_mode", "DAY") ?: "DAY" // "DAY" or "PCT"
    fun setStatusBarIconMode(m: String) = prefs.edit().putString("status_bar_icon_mode", m).apply()


    // ── ASTAGFIRULLAH 1000x DAILY COUNTER ────────────────────────────────────
    fun getAstagToday(): Int {
        ensureInitializedAndRollover()
        return prefs.getInt("astag_count_${todayKey()}", 0)
    }
    fun addAstag(delta: Int): Int {
        ensureInitializedAndRollover()
        val next = (getAstagToday() + delta).coerceAtLeast(0)
        prefs.edit().putInt("astag_count_${todayKey()}", next).apply()
        return next
    }
    fun resetAstagToday() {
        ensureInitializedAndRollover()
        prefs.edit().putInt("astag_count_${todayKey()}", 0).apply()
    }

    // ── WEEKLY VIDEO TARGET (Default: 2 Long + 2 Short, Customizable) ────────
    private fun currentWeekKey(): String {
        val cal = Calendar.getInstance()
        return "${cal.get(Calendar.YEAR)}_W${cal.get(Calendar.WEEK_OF_YEAR)}"
    }
    fun getWeeklyLongTarget(): Int = prefs.getInt("vid_long_target", 2).coerceIn(1, 20)
    fun setWeeklyLongTarget(v: Int) = prefs.edit().putInt("vid_long_target", v.coerceIn(1, 20)).apply()
    fun getWeeklyShortTarget(): Int = prefs.getInt("vid_short_target", 2).coerceIn(1, 30)
    fun setWeeklyShortTarget(v: Int) = prefs.edit().putInt("vid_short_target", v.coerceIn(1, 30)).apply()
    fun getWeeklyLongDone(): Int = prefs.getInt("vid_long_done_${currentWeekKey()}", 0)
    fun addWeeklyLongDone(delta: Int) {
        val n = (getWeeklyLongDone() + delta).coerceAtLeast(0)
        prefs.edit().putInt("vid_long_done_${currentWeekKey()}", n).apply()
    }
    fun getWeeklyShortDone(): Int = prefs.getInt("vid_short_done_${currentWeekKey()}", 0)
    fun addWeeklyShortDone(delta: Int) {
        val n = (getWeeklyShortDone() + delta).coerceAtLeast(0)
        prefs.edit().putInt("vid_short_done_${currentWeekKey()}", n).apply()
    }
    fun getWeeklyInstaShortTarget(): Int = prefs.getInt("vid_insta_short_target", 2).coerceIn(1, 30)
    fun setWeeklyInstaShortTarget(v: Int) = prefs.edit().putInt("vid_insta_short_target", v.coerceIn(1, 30)).apply()
    fun getWeeklyInstaShortDone(): Int = prefs.getInt("vid_insta_short_done_${currentWeekKey()}", 0)
    fun addWeeklyInstaShortDone(delta: Int) {
        val n = (getWeeklyInstaShortDone() + delta).coerceAtLeast(0)
        prefs.edit().putInt("vid_insta_short_done_${currentWeekKey()}", n).apply()
    }

    // ── 6-TIME CUSTOM DREAM / MAA-ER KOSTO / VIDEO TARGET POP-UP ─────────────
    fun isDreamPopupsEnabled(): Boolean = prefs.getBoolean("dream_popups_enabled", true)
    fun setDreamPopupsEnabled(v: Boolean) = prefs.edit().putBoolean("dream_popups_enabled", v).apply()
    fun getDreamPopupTimes(): List<String> {
        val def = "09:00,11:30,14:00,16:30,19:30,22:00"
        val raw = prefs.getString("dream_popup_times_v6", def) ?: def
        val parts = raw.split(",").map { it.trim() }.filter { it.matches(Regex("^\\d{2}:\\d{2}$")) }
        return if (parts.isNotEmpty()) parts.take(6) else listOf("09:00", "11:30", "14:00", "16:30", "19:30", "22:00")
    }
    fun setDreamPopupTimes(times: List<String>) {
        val clean = times.filter { it.matches(Regex("^\\d{2}:\\d{2}$")) }.take(6)
        if (clean.isNotEmpty()) {
            prefs.edit().putString("dream_popup_times_v6", clean.joinToString(",")).apply()
        }
    }
    fun getDreamPopupMessage(): String = prefs.getString(
        "dream_popup_msg_v6",
        "AMAN, TUI KI BHABE TIME WASTE KORISH?!\nEkbar chokh bondho kore tor Maa-er mukh-ta bhab...\n\nTor Maa emon ekta poribare biye hoye eshechilo jekhane bakider obostha bhalo chilo, kintu Papa kichu korte chayni. Manush amader gorib bhabto, purono jama-kapor dito, keu bhalo kore kotha bolto na — sobai nichu chokhe dekhto.\n\nAaj Maa-er boyosh hoye geche, sorir-ta ar tanchhe na... tobuo oi klanto sorir niye Maa ASHA-r chakri kore ghor chalachhe! Tor Maa nijer shokh, aram, jibon — sob bisorjon diyeche shudhu tor jonno.\n\nEkhon VIP sajbar, baire ghure berabar, ba ke ki bhablo seta dekhar somoy noy. Tui ja achis, jeta achis, seta accept kor — ar ei goribi-r circle-ta tor haat diyei bhangte hobe!\n\nPhone rakh. Taka income kor, save kor, daily video ar kaaj complete kor. Toke ekta EMPIRE banate hobe, Aman — ar TUI PARBI!\nMaa-er kosto-ta tor shokti bana. Ekhuni kaaj start kor!"
    ) ?: ""
    fun setDreamPopupMessage(msg: String) {
        if (msg.isNotBlank()) prefs.edit().putString("dream_popup_msg_v6", msg.trim()).apply()
    }

    // ── COMPLETE GYM & FITNESS TRACKING SYSTEM ───────────────────────────────
    fun getCurrentWeightKg(): Float = prefs.getFloat("gym_weight_kg", 45.0f)
    fun setCurrentWeightKg(kg: Float) = prefs.edit().putFloat("gym_weight_kg", kg.coerceIn(30f, 120f)).apply()

    // Dedicated Gym Days Completed Tracker (Target: 130 workout days in 6 months = 5 days/week)
    fun getGymCompletedDates(): MutableSet<String> {
        return (prefs.getStringSet("gym_completed_dates", emptySet()) ?: emptySet()).toMutableSet()
    }
    fun isTodayGymCompleted(): Boolean = getGymCompletedDates().contains(todayKey())
    fun setTodayGymCompleted(done: Boolean) {
        val set = getGymCompletedDates()
        if (done) set.add(todayKey()) else set.remove(todayKey())
        prefs.edit().putStringSet("gym_completed_dates", set).apply()
    }
    fun getTotalGymDaysDone(): Int = getGymCompletedDates().size
    fun getGymConsistencyPct(): Int = ((getTotalGymDaysDone() * 100) / 130).coerceIn(0, 100)
    fun getWeightProgressPct(): Int {
        val cur = getCurrentWeightKg()
        return (((cur - 45.0f) / (53.0f - 45.0f)) * 100f).toInt().coerceIn(0, 100)
    }

    fun getGymCheckedSet(dayTag: String): MutableSet<String> {
        ensureInitializedAndRollover()
        val key = "gym_done_${todayKey()}_$dayTag"
        return (prefs.getStringSet(key, emptySet()) ?: emptySet()).toMutableSet()
    }
    fun toggleGymExercise(dayTag: String, exId: String): Boolean {
        val set = getGymCheckedSet(dayTag)
        val nowChecked = if (set.contains(exId)) { set.remove(exId); false } else { set.add(exId); true }
        prefs.edit().putStringSet("gym_done_${todayKey()}_$dayTag", set).apply()
        return nowChecked
    }

    fun getDietCheckedSet(): MutableSet<String> {
        ensureInitializedAndRollover()
        return (prefs.getStringSet("gym_diet_${todayKey()}", emptySet()) ?: emptySet()).toMutableSet()
    }
    fun toggleDietMeal(mealId: String): Boolean {
        val set = getDietCheckedSet()
        val nowChecked = if (set.contains(mealId)) { set.remove(mealId); false } else { set.add(mealId); true }
        prefs.edit().putStringSet("gym_diet_${todayKey()}", set).apply()
        return nowChecked
    }
    fun getTodayProteinGrams(): Int {
        val set = getDietCheckedSet()
        var g = 0
        if (set.contains("m1")) g += 15 // Breakfast: 60g Sattu + Bananas
        if (set.contains("m2")) g += 22 // Brunch: Rice + Dal + 2 Eggs/Chicken
        if (set.contains("m3")) g += 15 // Lunch: Rice + Dal + Dahi
        if (set.contains("m4")) g += 4  // Pre-Workout: Boiled Potatoes / Banana
        if (set.contains("m5")) g += 26 // Post-Workout: 50g Soya Chunks
        if (set.contains("m6")) g += 20 // Dinner: Rice + 2 Eggs/Chicken
        return g
    }


    // ── RETENTION: LOW ENERGY MODE (MVD) & WEEKLY STREAK FREEZE ──────────────
    fun isLowEnergyModeToday(): Boolean {
        ensureInitializedAndRollover()
        return prefs.getBoolean("mvd_mode_${todayKey()}", false)
    }
    fun setLowEnergyModeToday(on: Boolean) {
        ensureInitializedAndRollover()
        prefs.edit().putBoolean("mvd_mode_${todayKey()}", on).apply()
    }
    fun isStreakFreezeUsedThisWeek(): Boolean {
        return prefs.getBoolean("streak_freeze_${currentWeekKey()}", false)
    }
    fun activateStreakFreezeToday(): Boolean {
        ensureInitializedAndRollover()
        if (isStreakFreezeUsedThisWeek()) return false
        prefs.edit()
            .putBoolean("streak_freeze_${currentWeekKey()}", true)
            .putBoolean("streak_frozen_${todayKey()}", true)
            .apply()
        saveDayScoreHistory(todayKey(), 100)
        return true
    }
    fun isTodayStreakFrozen(): Boolean = prefs.getBoolean("streak_frozen_${todayKey()}", false)


    // ── TIMEZONE & MIDNIGHT-SAFE STREAK ENGINE (LocalDate.toEpochDay + Never Miss Twice) ─
    data class StreakState(val count: Int, val isRecoveryWindowActive: Boolean)

    private fun todayEpochDay(): Long = LocalDate.now(ZoneId.systemDefault()).toEpochDay()

    fun evaluateStreakStatus(): StreakState {
        val lastDay = prefs.getLong("streak_last_epoch_day", -1L)
        val current = prefs.getInt("streak_safe_count", 0)
        if (lastDay == -1L) return StreakState(current, false)
        val diff = todayEpochDay() - lastDay
        return when {
            diff <= 1L -> StreakState(current, false)
            diff == 2L -> StreakState(current, true) // 24-hour "Never Miss Twice" recovery window
            else -> {
                prefs.edit().putInt("streak_safe_count", 0).apply()
                StreakState(0, false)
            }
        }
    }

    fun recordDailyStreakCompletion(): Int {
        val today = todayEpochDay()
        val lastDay = prefs.getLong("streak_last_epoch_day", -1L)
        val current = prefs.getInt("streak_safe_count", 0)
        if (lastDay >= today) return current // Same-day duplicate or backward clock shift guard
        val diff = if (lastDay == -1L) 1L else today - lastDay
        val next = when {
            diff == 1L -> current + 1
            diff == 2L -> current + 1 // Never Miss Twice recovery
            else -> 1
        }
        prefs.edit().putInt("streak_safe_count", next).putLong("streak_last_epoch_day", today).apply()
        return next
    }

    fun startHardcoreMode(minutes: Int) {
        setHardcoreUntil(System.currentTimeMillis() + minutes * 60_000L)
    }

    fun stopHardcoreMode() {
        setHardcoreUntil(0L)
    }

    fun getPrefs(): SharedPreferences = prefs


    // ── SELF VIDEO RECORDING CHECK-IN (DEFAULT 6x/DAY, CUSTOMIZABLE) ─────────
    fun isSelfVideoEnabled(): Boolean = prefs.getBoolean("self_video_enabled", true)
    fun setSelfVideoEnabled(v: Boolean) = prefs.edit().putBoolean("self_video_enabled", v).apply()

    fun getSelfVideoTimes(): List<String> {
        val def = "09:15,12:00,14:30,17:00,20:00,22:30"
        val raw = prefs.getString("self_video_times", def) ?: def
        val parts = raw.split(",").map { it.trim() }.filter { it.matches(Regex("^\\d{2}:\\d{2}$")) }
        return if (parts.isNotEmpty()) parts.take(12) else listOf("09:15", "12:00", "14:30", "17:00", "20:00", "22:30")
    }

    fun setSelfVideoTimes(times: List<String>) {
        val clean = times.map { it.trim() }.filter { it.matches(Regex("^\\d{2}:\\d{2}$")) }.take(12)
        if (clean.isNotEmpty()) {
            prefs.edit().putString("self_video_times", clean.joinToString(",")).apply()
        }
    }

    fun getSelfVideoPrompt(): String = prefs.getString(
        "self_video_prompt",
        "Camera-r samne bolo Aman: Ekhon porjonto sara din ki korle? Kothay time waste korle, ar porer 2 ghontay ki complete korbe?"
    ) ?: ""

    fun setSelfVideoPrompt(msg: String) {
        if (msg.isNotBlank()) prefs.edit().putString("self_video_prompt", msg.trim()).apply()
    }

    fun getSelfVideoRecords(): JSONArray {
        val raw = prefs.getString("self_video_logs_json", "[]") ?: "[]"
        return try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
    }

    fun addSelfVideoRecord(filePath: String, slot: String) {
        val arr = getSelfVideoRecords()
        val nowTime = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        val obj = JSONObject().apply {
            put("date", todayKey())
            put("time", nowTime)
            put("day", getChallengeDay())
            put("slot", slot)
            put("path", filePath)
        }
        val next = JSONArray()
        next.put(obj)
        val limit = arr.length().coerceAtMost(199)
        for (i in 0 until limit) next.put(arr.getJSONObject(i))
        prefs.edit().putString("self_video_logs_json", next.toString()).apply()
    }

    fun getSelfVideosTodayCount(): Int {
        val today = todayKey()
        val arr = getSelfVideoRecords()
        var cnt = 0
        for (i in 0 until arr.length()) {
            if (arr.optJSONObject(i)?.optString("date") == today) cnt++
        }
        return cnt
    }

    // ── Idea Vault & Smart Sparks (Auto-Rotating Notification Alerts) ───────
    fun getIdeas(): List<IdeaItem> {
        val raw = prefs.getString("idea_vault_json", "[]") ?: "[]"
        val out = mutableListOf<IdeaItem>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    IdeaItem(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        title = o.optString("title", ""),
                        details = o.optString("details", ""),
                        category = o.optString("category", "CONTENT"),
                        priority = o.optInt("priority", 1),
                        nextStep = o.optString("nextStep", ""),
                        status = o.optString("status", "ACTIVE"),
                        createdDate = o.optString("createdDate", todayKey()),
                        lastRemindedTs = o.optLong("lastRemindedTs", 0L)
                    )
                )
            }
        } catch (_: Exception) {}
        return out
    }

    fun saveIdeas(list: List<IdeaItem>) {
        val arr = JSONArray()
        list.forEach { it ->
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("title", it.title)
                put("details", it.details)
                put("category", it.category)
                put("priority", it.priority)
                put("nextStep", it.nextStep)
                put("status", it.status)
                put("createdDate", it.createdDate)
                put("lastRemindedTs", it.lastRemindedTs)
            })
        }
        prefs.edit().putString("idea_vault_json", arr.toString()).apply()
    }

    fun addIdea(
        title: String,
        details: String = "",
        category: String = "CONTENT",
        priority: Int = 1,
        nextStep: String = ""
    ): IdeaItem {
        val item = IdeaItem(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            details = details.trim(),
            category = category.trim().uppercase(Locale.US).ifEmpty { "CONTENT" },
            priority = priority.coerceIn(1, 2),
            nextStep = nextStep.trim(),
            status = "ACTIVE",
            createdDate = todayKey(),
            lastRemindedTs = 0L
        )
        val list = getIdeas().toMutableList()
        list.add(0, item)
        saveIdeas(list)
        if (getLastIdeaAlertTs() == 0L) {
            setLastIdeaAlertTs(System.currentTimeMillis())
        }
        return item
    }

    fun updateIdea(updated: IdeaItem) {
        saveIdeas(getIdeas().map { if (it.id == updated.id) updated else it })
    }

    fun toggleIdeaDone(id: String) {
        saveIdeas(getIdeas().map {
            if (it.id == id) it.copy(status = if (it.status == "DONE") "ACTIVE" else "DONE") else it
        })
    }

    fun markIdeaDone(id: String) {
        saveIdeas(getIdeas().map { if (it.id == id) it.copy(status = "DONE") else it })
    }

    fun deleteIdea(id: String) {
        saveIdeas(getIdeas().filterNot { it.id == id })
    }

    fun pickNextIdeaForAlert(excludeId: String = ""): IdeaItem? {
        val all = getIdeas()
        val active = all.filter { it.status != "DONE" && it.title.isNotBlank() }
        if (active.isEmpty()) return null
        val pool = if (active.size > 1 && excludeId.isNotBlank()) active.filterNot { it.id == excludeId } else active
        val chosen = pool.sortedWith(
            compareBy<IdeaItem> { it.lastRemindedTs }.thenByDescending { it.priority }
        ).firstOrNull() ?: return null
        val now = System.currentTimeMillis()
        saveIdeas(all.map { if (it.id == chosen.id) it.copy(lastRemindedTs = now) else it })
        return chosen.copy(lastRemindedTs = now)
    }

    fun isIdeaAlertsEnabled(): Boolean = prefs.getBoolean("idea_alerts_enabled", true)
    fun setIdeaAlertsEnabled(v: Boolean) = prefs.edit().putBoolean("idea_alerts_enabled", v).apply()
    fun getIdeaAlertIntervalMin(): Int = prefs.getInt("idea_alert_interval_min", 240).coerceIn(30, 720)
    fun setIdeaAlertIntervalMin(m: Int) = prefs.edit().putInt("idea_alert_interval_min", m.coerceIn(30, 720)).apply()
    fun getLastIdeaAlertTs(): Long = prefs.getLong("last_idea_alert_ts", 0L)
    fun setLastIdeaAlertTs(ts: Long) = prefs.edit().putLong("last_idea_alert_ts", ts).apply()
    fun isWithinIdeaActiveHours(): Boolean {
        val cal = Calendar.getInstance()
        val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return mins in (9 * 60)..(22 * 60 + 30)
    }

    // ── Safe 1-Click OTA Update Window & Anti-Uninstall State ───────────────
    fun markOtaUpdateWindow(durationMs: Long = 60_000L) {
        prefs.edit().putLong("ota_update_until", System.currentTimeMillis() + durationMs).apply()
    }
    fun isInOtaUpdateWindow(): Boolean = System.currentTimeMillis() < prefs.getLong("ota_update_until", 0L)
    fun markDeviceAdminWasEverEnabled() {
        prefs.edit().putBoolean("admin_ever_enabled", true).apply()
    }
    fun wasDeviceAdminEverEnabled(): Boolean = prefs.getBoolean("admin_ever_enabled", false)

    // ── Triggers & API Keys (Gemini + ElevenLabs) ───────────────────────────
    fun hasTriggerFired(tag: String): Boolean { ensureInitializedAndRollover(); return (prefs.getStringSet("fired_triggers", emptySet()) ?: emptySet()).contains(tag) }
    fun markTriggerFired(tag: String) {
        ensureInitializedAndRollover()
        val s = (prefs.getStringSet("fired_triggers", emptySet()) ?: emptySet()).toMutableSet(); s.add(tag)
        prefs.edit().putStringSet("fired_triggers", s).apply()
    }

    fun getGeminiKey(): String = prefs.getString("gemini_api_key", "") ?: ""
    fun setGeminiKey(k: String) = prefs.edit().putString("gemini_api_key", k.trim()).apply()

    fun getElevenLabsKey(): String = prefs.getString("elevenlabs_api_key", "") ?: ""
    fun setElevenLabsKey(k: String) = prefs.edit().putString("elevenlabs_api_key", k.trim()).apply()
    // Default popular free premade voice ("Adam" = pNInz6obpgDQGcFmaJgB) — user can paste their own Voice ID!
    fun getElevenLabsVoiceId(): String = prefs.getString("elevenlabs_voice_id", "pNInz6obpgDQGcFmaJgB") ?: "pNInz6obpgDQGcFmaJgB"
    fun setElevenLabsVoiceId(v: String) = prefs.edit().putString("elevenlabs_voice_id", v.trim().ifEmpty { "pNInz6obpgDQGcFmaJgB" }).apply()
}
