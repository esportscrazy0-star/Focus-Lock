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

data class ContentDayPlan(
    val dayKey: String,         // MON..SUN
    val dayName: String,        // Monday..Sunday
    val uploadTimeIst: String,  // 6:30 PM IST, 6:00 PM IST, No Upload
    val title: String,
    val platforms: String,
    val isUploadDay: Boolean,
    val isShortDay: Boolean,
    val needsRelatedLink: Boolean,
    val relatedLongHint: String
)

class TransformStore(context: Context) {
    private val prefs = context.getSharedPreferences("transform_os_6month_v1", Context.MODE_PRIVATE)

    companion object {
        const val INSTA_DEFAULT_LIMIT_MIN = 45
        const val INSTA_HARD_MAX_MIN = 60 // NEVER allowed above 1 hour!
        const val INSTA_MIN_LIMIT_MIN = 0
        const val GLASS_ML = 250
        const val CHALLENGE_DAYS = 180
        const val NOFAP_TARGET_DAYS = 30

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
                .putStringSet("fired_triggers", emptySet())
                .putStringSet("past_excuses", emptySet())
                .putLong("morning_dua_snooze_until", 0L)
                .putLong("sleep_dua_snooze_until", 0L)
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
        if (!isTomorrowRoutineFixedToday() && getTomorrowRoutineTasksRaw().isNotEmpty()) {
            saveTomorrowRoutineTasks(list.map { it.copy(done = false) })
        }
    }

    fun updateRoutineTask(id: String, title: String, pillar: String, timeSlot: String = "", details: String = "") {
        val list = getRoutineTasks().map {
            if (it.id == id) it.copy(
                title = title.trim(),
                pillar = pillar.uppercase(Locale.US),
                timeSlot = timeSlot.trim(),
                details = details.trim()
            ) else it
        }
        saveRoutineTasks(list)
        if (!isTomorrowRoutineFixedToday() && getTomorrowRoutineTasksRaw().isNotEmpty()) {
            saveTomorrowRoutineTasks(list.map { it.copy(done = false) })
        }
    }

    // Persistent Reusable Routine: automatically pre-loads your saved tasks so you NEVER rewrite daily!
    fun getOrInitTomorrowRoutineTasks(): MutableList<RoutineTask> {
        ensureInitializedAndRollover()
        val existing = getTomorrowRoutineTasksRaw()
        if (existing.isNotEmpty()) return existing
        val baseList = getRoutineTasksRaw().map { it.copy(done = false) }.toMutableList()
        if (baseList.isNotEmpty()) {
            saveTomorrowRoutineTasks(baseList)
        }
        return baseList
    }

    fun getTomorrowRoutineTasks(): MutableList<RoutineTask> = getOrInitTomorrowRoutineTasks()

    fun saveTomorrowRoutineTasks(list: List<RoutineTask>) {
        prefs.edit().putString("tomorrow_routine_json", serializeRoutineList(list)).apply()
    }

    fun addTomorrowRoutineTask(title: String, pillar: String, timeSlot: String = "", details: String = "") {
        val list = getOrInitTomorrowRoutineTasks()
        list.add(RoutineTask(UUID.randomUUID().toString(), title.trim(), pillar.uppercase(Locale.US), false, timeSlot.trim(), details.trim()))
        saveTomorrowRoutineTasks(list)
    }

    fun updateTomorrowRoutineTask(id: String, title: String, pillar: String, timeSlot: String = "", details: String = "") {
        val list = getOrInitTomorrowRoutineTasks().map {
            if (it.id == id) it.copy(
                title = title.trim(),
                pillar = pillar.uppercase(Locale.US),
                timeSlot = timeSlot.trim(),
                details = details.trim()
            ) else it
        }
        saveTomorrowRoutineTasks(list)
    }

    fun deleteTomorrowRoutineTask(id: String) {
        val list = getOrInitTomorrowRoutineTasks().filterNot { it.id == id }
        saveTomorrowRoutineTasks(list)
    }

    // ── 11:00 PM Mandatory 4-Step Night Ritual (Clean -> Content -> Money -> Routine) ──
    fun isNightCleanDoneToday(): Boolean = prefs.getString("night_clean_done_date", "") == todayKey()
    fun markNightCleanDoneToday() = prefs.edit().putString("night_clean_done_date", todayKey()).apply()
    fun isNightContentDoneToday(): Boolean = prefs.getString("night_content_done_date", "") == todayKey()
    fun markNightContentDoneToday() = prefs.edit().putString("night_content_done_date", todayKey()).apply()
    fun isNightMoneyDoneToday(): Boolean = prefs.getString("night_money_done_date", "") == todayKey()
    fun markNightMoneyDoneToday() = prefs.edit().putString("night_money_done_date", todayKey()).apply()
    fun isTomorrowRoutineFixedToday(): Boolean = prefs.getString("tomorrow_routine_fixed_date", "") == todayKey()
    fun markTomorrowRoutineFixedToday() = prefs.edit().putString("tomorrow_routine_fixed_date", todayKey()).apply()
    fun isNightRitualCompleteToday(): Boolean =
        isNightCleanDoneToday() && isNightContentDoneToday() && isNightMoneyDoneToday() && isTomorrowRoutineFixedToday()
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
        if (!isTomorrowRoutineFixedToday() && getTomorrowRoutineTasksRaw().isNotEmpty()) {
            saveTomorrowRoutineTasks(list.map { it.copy(done = false) })
        }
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

    // ── 🔥 30-DAY NO-MASTURBATION CLEAN CHALLENGE ENGINE ────────────────────
    fun getNoFapStreakDays(): Int = prefs.getInt("nofap_streak_days", 0).coerceAtLeast(0)
    fun getNoFapBestStreak(): Int = prefs.getInt("nofap_best_streak", 0).coerceAtLeast(getNoFapStreakDays())
    fun getNoFapUrgesSurvived(): Int = prefs.getInt("nofap_urges_survived", 0).coerceAtLeast(0)
    fun isNoFapCheckedInToday(): Boolean = prefs.getString("nofap_last_clean_date", "") == todayKey()
    fun wasNoFapRelapsedToday(): Boolean = prefs.getString("nofap_last_relapse_date", "") == todayKey()

    fun getNoFapRank(days: Int = getNoFapStreakDays()): String = when {
        days >= 30 -> "🏆 30-DAY CHAMPION"
        days >= 21 -> "🦁 BEAST MODE"
        days >= 14 -> "🔥 WARRIOR"
        days >= 7 -> "⚔️ IRON MIND"
        days >= 3 -> "🛡️ FIGHTER"
        else -> "⚡ SPARK"
    }

    fun getNoFapNextMilestone(days: Int = getNoFapStreakDays()): String = when {
        days < 3 -> "Next Milestone: Day 3 (Urge Wave Peak Pass)"
        days < 7 -> "Next Milestone: Day 7 (1 Week Iron Mind)"
        days < 14 -> "Next Milestone: Day 14 (2 Weeks Dopamine Reset)"
        days < 21 -> "Next Milestone: Day 21 (New Habit Locked)"
        days < 30 -> "Next Milestone: Day 30 (CHAMPION 🏆)"
        else -> "🏆 30-Day Goal Crushed! Keep Going Strong!"
    }

    fun markNoFapCleanToday(): Int {
        ensureInitializedAndRollover()
        val tk = todayKey()
        if (prefs.getString("nofap_last_clean_date", "") == tk) {
            markNightCleanDoneToday()
            return getNoFapStreakDays()
        }
        val next = getNoFapStreakDays() + 1
        val best = maxOf(getNoFapBestStreak(), next)
        prefs.edit()
            .putInt("nofap_streak_days", next)
            .putInt("nofap_best_streak", best)
            .putString("nofap_last_clean_date", tk)
            .putString("night_clean_done_date", tk)
            .apply()
        return next
    }

    fun logNoFapRelapse(triggerNote: String) {
        ensureInitializedAndRollover()
        val tk = todayKey()
        val nowTime = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
        val prevStreak = getNoFapStreakDays()
        val cleanTrigger = triggerNote.trim().ifBlank { "Trigger not specified" }
        val arr = getNoFapTriggersJson()
        val nextArr = JSONArray()
        nextArr.put(JSONObject().apply {
            put("date", tk)
            put("time", nowTime)
            put("lost_days", prevStreak)
            put("trigger", cleanTrigger)
        })
        for (i in 0 until arr.length().coerceAtMost(49)) {
            nextArr.put(arr.getJSONObject(i))
        }
        prefs.edit()
            .putInt("nofap_streak_days", 0)
            .putString("nofap_last_relapse_date", tk)
            .putString("nofap_last_clean_date", "")
            .putString("nofap_triggers_json", nextArr.toString())
            .putString("night_clean_done_date", tk)
            .apply()
    }

    fun incNoFapUrgeSurvived(): Int {
        val next = getNoFapUrgesSurvived() + 1
        prefs.edit().putInt("nofap_urges_survived", next).apply()
        return next
    }

    fun getNoFapTriggersJson(): JSONArray {
        val raw = prefs.getString("nofap_triggers_json", "[]") ?: "[]"
        return try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
    }

    fun getNoFapLastTriggerWarning(): String {
        val arr = getNoFapTriggersJson()
        if (arr.length() == 0) return ""
        val o = arr.optJSONObject(0) ?: return ""
        return "⚠️ Last Trap (${o.optString("date")} ${o.optString("time")}): ${o.optString("trigger")}"
    }

    fun getNoFapPledge(): String = prefs.getString(
        "nofap_pledge_text",
        "30-DAY PROMISE: Jai hoye jak, ami 10 second-er cheap pleasure-er jonno amar energy, confidence, Maa-er sopno ar 6-Month Transformation nosto korbo na! Urge aslei phone rakhbo, thanda jol khabo, ar kaaje lagbo."
    ) ?: ""

    fun setNoFapPledge(msg: String) {
        if (msg.isNotBlank()) prefs.edit().putString("nofap_pledge_text", msg.trim()).apply()
    }

    fun isNoFapGuardEnabled(): Boolean = prefs.getBoolean("nofap_guard_enabled", true)
    fun setNoFapGuardEnabled(v: Boolean) = prefs.edit().putBoolean("nofap_guard_enabled", v).apply()

    fun getNoFapGuardTimes(): List<String> {
        val def = "09:30,22:15,00:15"
        val raw = prefs.getString("nofap_guard_times", def) ?: def
        val parts = raw.split(",").map { it.trim() }.filter { it.matches(Regex("^\\d{2}:\\d{2}$")) }
        return if (parts.isNotEmpty()) parts.take(6) else listOf("09:30", "22:15", "00:15")
    }

    fun setNoFapGuardTimes(times: List<String>) {
        val clean = times.map { it.trim() }.filter { it.matches(Regex("^\\d{2}:\\d{2}$")) }.take(6)
        if (clean.isNotEmpty()) {
            prefs.edit().putString("nofap_guard_times", clean.joinToString(",")).apply()
        }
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

    // ── 🌅 MANDATORY MORNING WAKE-UP DUA + TASBIH + 1K ASTAGFIRULLAH ─────────
    fun isMorningDuaEnabled(): Boolean = prefs.getBoolean("morning_dua_enabled", true)
    fun setMorningDuaEnabled(v: Boolean) = prefs.edit().putBoolean("morning_dua_enabled", v).apply()
    fun getMorningDuaStartHour(): Int = prefs.getInt("morning_dua_start_hour", 7).coerceIn(4, 12)
    fun setMorningDuaStartHour(h: Int) = prefs.edit().putInt("morning_dua_start_hour", h.coerceIn(4, 12)).apply()
    fun getMorningDuaStartMin(): Int = prefs.getInt("morning_dua_start_min", 0).coerceIn(0, 59)
    fun setMorningDuaStartTime(h: Int, m: Int) {
        prefs.edit()
            .putInt("morning_dua_start_hour", h.coerceIn(4, 12))
            .putInt("morning_dua_start_min", m.coerceIn(0, 59))
            .apply()
    }

    fun isMorningDuaDoneToday(): Boolean = prefs.getString("morning_dua_done_date", "") == todayKey()
    fun markMorningDuaDoneToday() {
        prefs.edit()
            .putString("morning_dua_done_date", todayKey())
            .putLong("morning_dua_snooze_until", 0L)
            .apply()
    }

    fun isMorningWakeDuaReadToday(): Boolean = prefs.getBoolean("morning_wake_dua_${todayKey()}", false)
    fun setMorningWakeDuaReadToday(v: Boolean) = prefs.edit().putBoolean("morning_wake_dua_${todayKey()}", v).apply()

    fun getMorningTasbihSubhan(): Int = prefs.getInt("morning_tasbih_subhan_${todayKey()}", 0).coerceIn(0, 33)
    fun addMorningTasbihSubhan(delta: Int): Int {
        val next = (getMorningTasbihSubhan() + delta).coerceIn(0, 33)
        prefs.edit().putInt("morning_tasbih_subhan_${todayKey()}", next).apply()
        return next
    }

    fun getMorningTasbihAlhamd(): Int = prefs.getInt("morning_tasbih_alhamd_${todayKey()}", 0).coerceIn(0, 33)
    fun addMorningTasbihAlhamd(delta: Int): Int {
        val next = (getMorningTasbihAlhamd() + delta).coerceIn(0, 33)
        prefs.edit().putInt("morning_tasbih_alhamd_${todayKey()}", next).apply()
        return next
    }

    fun getMorningTasbihAllahu(): Int = prefs.getInt("morning_tasbih_allahu_${todayKey()}", 0).coerceIn(0, 34)
    fun addMorningTasbihAllahu(delta: Int): Int {
        val next = (getMorningTasbihAllahu() + delta).coerceIn(0, 34)
        prefs.edit().putInt("morning_tasbih_allahu_${todayKey()}", next).apply()
        return next
    }

    fun getMorningTasbihSubhanBihamdihi(): Int = prefs.getInt("morning_tasbih_bihamdihi_${todayKey()}", 0).coerceIn(0, 100)
    fun addMorningTasbihSubhanBihamdihi(delta: Int): Int {
        val next = (getMorningTasbihSubhanBihamdihi() + delta).coerceIn(0, 100)
        prefs.edit().putInt("morning_tasbih_bihamdihi_${todayKey()}", next).apply()
        return next
    }

    fun isMorningTasbihCompleteToday(): Boolean =
        getMorningTasbihSubhan() >= 33 &&
            getMorningTasbihAlhamd() >= 33 &&
            getMorningTasbihAllahu() >= 34 &&
            getMorningTasbihSubhanBihamdihi() >= 100

    fun isMorningAllRequirementsCompleteToday(): Boolean =
        isMorningWakeDuaReadToday() && isMorningTasbihCompleteToday() && getAstagToday() >= 1000

    fun getMorningDuaSnoozeUntil(): Long = prefs.getLong("morning_dua_snooze_until", 0L)
    fun setMorningDuaSnoozeUntil(ts: Long) = prefs.edit().putLong("morning_dua_snooze_until", ts).apply()

    fun getMorningDuaStatusLabel(): String {
        if (isMorningDuaDoneToday()) return "✅ Done"
        val sn = getMorningDuaSnoozeUntil()
        if (sn > System.currentTimeMillis()) {
            val fmt = SimpleDateFormat("hh:mm a", Locale.US).format(Date(sn))
            return "⏰ $fmt"
        }
        return "⏳ Pending"
    }

    fun isMorningDuaMandatoryNow(): Boolean {
        if (!isMorningDuaEnabled()) return false
        ensureInitializedAndRollover()
        if (isMorningDuaDoneToday()) return false
        val now = System.currentTimeMillis()
        val snooze = getMorningDuaSnoozeUntil()
        if (snooze > now) return false
        val cal = Calendar.getInstance()
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val m = cal.get(Calendar.MINUTE)
        if (h >= 23) return false // 11:00 PM Night Ritual owns 23:00-23:59
        val startTotal = getMorningDuaStartHour() * 60 + getMorningDuaStartMin()
        val nowTotal = h * 60 + m
        return nowTotal >= startTotal
    }

    // ── 🌙 MANDATORY NIGHT SLEEP DUA (1:00 AM DEFAULT + CUSTOM RESCHEDULE) ──
    fun isSleepDuaEnabled(): Boolean = prefs.getBoolean("sleep_dua_enabled", true)
    fun setSleepDuaEnabled(v: Boolean) = prefs.edit().putBoolean("sleep_dua_enabled", v).apply()
    fun getSleepDuaStartHour(): Int = prefs.getInt("sleep_dua_start_hour", 1).coerceIn(0, 23)
    fun getSleepDuaStartMin(): Int = prefs.getInt("sleep_dua_start_min", 0).coerceIn(0, 59)
    fun setSleepDuaStartTime(h: Int, m: Int) {
        prefs.edit()
            .putInt("sleep_dua_start_hour", h.coerceIn(0, 23))
            .putInt("sleep_dua_start_min", m.coerceIn(0, 59))
            .apply()
    }

    fun isSleepDuaDoneToday(): Boolean = prefs.getString("sleep_dua_done_date", "") == todayKey()
    fun markSleepDuaDoneToday() {
        prefs.edit()
            .putString("sleep_dua_done_date", todayKey())
            .putLong("sleep_dua_snooze_until", 0L)
            .apply()
    }

    fun getSleepDuaCheck(idx: Int): Boolean = prefs.getBoolean("sleep_dua_chk_${idx}_${todayKey()}", false)
    fun setSleepDuaCheck(idx: Int, v: Boolean) = prefs.edit().putBoolean("sleep_dua_chk_${idx}_${todayKey()}", v).apply()
    fun areAllSleepDuasCheckedToday(): Boolean =
        getSleepDuaCheck(0) && getSleepDuaCheck(1) && getSleepDuaCheck(2) && getSleepDuaCheck(3)

    fun getSleepDuaSnoozeUntil(): Long = prefs.getLong("sleep_dua_snooze_until", 0L)
    fun setSleepDuaSnoozeUntil(ts: Long) = prefs.edit().putLong("sleep_dua_snooze_until", ts).apply()

    fun isSleepDuaMandatoryNow(): Boolean {
        if (!isSleepDuaEnabled()) return false
        ensureInitializedAndRollover()
        if (isSleepDuaDoneToday()) return false
        val now = System.currentTimeMillis()
        val snooze = getSleepDuaSnoozeUntil()
        if (snooze > now) return false
        val cal = Calendar.getInstance()
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val m = cal.get(Calendar.MINUTE)
        // If user rescheduled sleep dua to a specific time and it has arrived (between 00:00 and 05:59 or 21:00-23:59)
        if (snooze > 0L && now >= snooze && (h in 0..5 || h >= 21)) return true
        val sh = getSleepDuaStartHour()
        val sm = getSleepDuaStartMin()
        val nowTotal = h * 60 + m
        val startTotal = sh * 60 + sm
        return if (sh in 0..4) {
            h in 0..4 && nowTotal >= startTotal
        } else {
            // Custom pre-midnight bedtime (e.g., 22:30 or 23:30)
            (h >= 21 && nowTotal >= startTotal) || h in 0..4
        }
    }

    // ── 🎬 FULL-TIME CONTENT CREATION MANAGER — FIXED WEEKLY CALENDAR (IST) ──
    private fun currentWeekKey(): String {
        val cal = Calendar.getInstance(Locale.US).apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
        }
        return "${cal.get(Calendar.YEAR)}_W${cal.get(Calendar.WEEK_OF_YEAR)}"
    }

    fun getContentWeekSchedule(): List<ContentDayPlan> = listOf(
        ContentDayPlan(
            dayKey = "MON",
            dayName = "Monday",
            uploadTimeIst = "6:30 PM IST",
            title = "Short #1 (Standalone trending/gaming news)",
            platforms = "YouTube Shorts + Instagram Reels",
            isUploadDay = true,
            isShortDay = true,
            needsRelatedLink = false,
            relatedLongHint = ""
        ),
        ContentDayPlan(
            dayKey = "TUE",
            dayName = "Tuesday",
            uploadTimeIst = "6:00 PM IST",
            title = "Long Video #1 (8–12 min)",
            platforms = "YouTube",
            isUploadDay = true,
            isShortDay = false,
            needsRelatedLink = false,
            relatedLongHint = ""
        ),
        ContentDayPlan(
            dayKey = "WED",
            dayName = "Wednesday",
            uploadTimeIst = "6:30 PM IST",
            title = "Short #2 (Best clip repurposed from Long Video #1)",
            platforms = "YouTube Shorts + Instagram Reels",
            isUploadDay = true,
            isShortDay = true,
            needsRelatedLink = true,
            relatedLongHint = "Link Tuesday's Long Video #1 in YouTube's \"Related Video\" section"
        ),
        ContentDayPlan(
            dayKey = "THU",
            dayName = "Thursday",
            uploadTimeIst = "6:30 PM IST",
            title = "Short #3 (Standalone hot take/detail)",
            platforms = "YouTube Shorts + Instagram Reels",
            isUploadDay = true,
            isShortDay = true,
            needsRelatedLink = false,
            relatedLongHint = ""
        ),
        ContentDayPlan(
            dayKey = "FRI",
            dayName = "Friday",
            uploadTimeIst = "6:00 PM IST",
            title = "Long Video #2 (8–12 min)",
            platforms = "YouTube",
            isUploadDay = true,
            isShortDay = false,
            needsRelatedLink = false,
            relatedLongHint = ""
        ),
        ContentDayPlan(
            dayKey = "SAT",
            dayName = "Saturday",
            uploadTimeIst = "6:30 PM IST",
            title = "Short #4 (Best clip repurposed from Long Video #2)",
            platforms = "YouTube Shorts + Instagram Reels",
            isUploadDay = true,
            isShortDay = true,
            needsRelatedLink = true,
            relatedLongHint = "Link Friday's Long Video #2 in YouTube's \"Related Video\" section"
        ),
        ContentDayPlan(
            dayKey = "SUN",
            dayName = "Sunday",
            uploadTimeIst = "No Upload",
            title = "Next week's topic research, scripting & analytics review",
            platforms = "Planning & Strategy",
            isUploadDay = false,
            isShortDay = false,
            needsRelatedLink = false,
            relatedLongHint = ""
        )
    )

    fun getTodayContentDayIndex(): Int {
        return when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            else -> 6
        }
    }

    fun getTodayContentDayKey(): String = getContentWeekSchedule()[getTodayContentDayIndex()].dayKey

    fun getContentPlanForDay(dayKey: String): ContentDayPlan =
        getContentWeekSchedule().firstOrNull { it.dayKey == dayKey } ?: getContentWeekSchedule()[getTodayContentDayIndex()]

    fun getTodayContentPlan(): ContentDayPlan = getContentWeekSchedule()[getTodayContentDayIndex()]

    fun getCurrentWeekDayNumbers(): List<Int> {
        val cal = Calendar.getInstance()
        val idx = getTodayContentDayIndex() // 0 = Mon .. 6 = Sun
        cal.add(Calendar.DAY_OF_YEAR, -idx)
        val nums = mutableListOf<Int>()
        for (i in 0 until 7) {
            nums.add(cal.get(Calendar.DAY_OF_MONTH))
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return nums
    }

    fun getStrictRulesForPlan(plan: ContentDayPlan): List<String> {
        val rules = mutableListOf<String>()
        if (plan.isUploadDay) {
            rules.add("⏰ Schedule upload at least 1 hr early (by 5:00 PM IST) so it goes live on time.")
            if (plan.isShortDay) {
                rules.add("🎬 Export clean 9:16 video WITHOUT watermarks & upload separately to YT Shorts + Insta Reels.")
            }
            if (plan.needsRelatedLink && plan.relatedLongHint.isNotBlank()) {
                rules.add("🔗 ${plan.relatedLongHint}.")
            }
        } else {
            rules.add("🧠 Finalize next week's 2 Long + 4 Short topics, scripts & review YouTube + Instagram analytics.")
        }
        return rules
    }

    fun getContentDayStatus(dayKey: String): String =
        prefs.getString("content_cal_${currentWeekKey()}_$dayKey", "") ?: ""

    fun getContentDayMissReason(dayKey: String): String =
        prefs.getString("content_cal_miss_${currentWeekKey()}_$dayKey", "") ?: ""

    fun setContentDayStatus(dayKey: String, status: String, missReason: String = "") {
        val wk = currentWeekKey()
        val ed = prefs.edit().putString("content_cal_${wk}_$dayKey", status)
        if (status == "MISSED" && missReason.isNotBlank()) {
            ed.putString("content_cal_miss_${wk}_$dayKey", missReason.trim())
        } else if (status != "MISSED") {
            ed.remove("content_cal_miss_${wk}_$dayKey")
        }
        if (dayKey == getTodayContentDayKey() && (status == "DONE" || status == "MISSED")) {
            ed.putString("night_content_done_date", todayKey())
        }
        ed.apply()
    }

    fun isTodayContentCompleted(): Boolean = getContentDayStatus(getTodayContentDayKey()) == "DONE"

    fun getWeeklyContentDoneCount(): Int =
        getContentWeekSchedule().count { getContentDayStatus(it.dayKey) == "DONE" }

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


}
