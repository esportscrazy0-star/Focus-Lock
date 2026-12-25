package com.personal.transformos

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale

class NightRitualPopupActivity : AppCompatActivity() {

    companion object {
        @Volatile var isVisible: Boolean = false
        private const val MIN_TOMORROW_TASKS = 1
    }

    private lateinit var store: TransformStore
    private lateinit var tvTitle: TextView
    private lateinit var tvSub: TextView
    private lateinit var boxStep1: LinearLayout
    private lateinit var boxStep2Content: LinearLayout
    private lateinit var boxStep3Money: LinearLayout
    private lateinit var boxStep4: LinearLayout

    // Step 1: 30-Day Clean Challenge Check-In
    private lateinit var tvNightCleanStreak: TextView
    private lateinit var pbNightClean: ProgressBar
    private lateinit var tvNightCleanMeta: TextView
    private lateinit var tvNightCleanPledge: TextView
    private lateinit var boxNightRelapseForm: LinearLayout
    private lateinit var etNightRelapseTrigger: EditText

    // Step 2: Content Creation Manager Check-In
    private lateinit var tvNightContentHeader: TextView
    private lateinit var tvNightContentTitle: TextView
    private lateinit var tvNightContentPlatform: TextView
    private lateinit var tvNightContentRules: TextView
    private lateinit var tvNightContentStatusBadge: TextView
    private lateinit var btnNightContentYes: Button
    private lateinit var boxNightContentMissForm: LinearLayout
    private lateinit var etNightContentMissReason: EditText

    // Step 3: Money Target Check-In
    private lateinit var tvNightMoneyStats: TextView
    private lateinit var pbNightMoney: ProgressBar
    private lateinit var tvNightMoneyMeta: TextView
    private lateinit var etNightMoneyAmount: EditText
    private lateinit var etNightMoneyNote: EditText

    // Step 4: Tomorrow Routine
    private lateinit var btnPickTime: Button
    private lateinit var btnPickPillar: Button
    private lateinit var etTaskTitle: EditText
    private lateinit var etTaskDetail: EditText
    private lateinit var tvTomorrowCount: TextView
    private lateinit var tomorrowContainer: LinearLayout

    private var mandatoryMode: Boolean = true
    private var selectedTimeSlot: String = ""
    private val pillars = arrayOf("CONTENT", "BUSINESS", "BODY", "STUDY", "DEEN", "MONEY", "LOOK", "SKILL", "DISCIPLINE")
    private var pillarIdx = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_night_ritual_popup)

        store = TransformStore(this)
        mandatoryMode = intent.getBooleanExtra("mandatory", true)
        val autoStep = when {
            !store.isNightCleanDoneToday() -> 1
            !store.isNightContentDoneToday() -> 2
            !store.isNightMoneyDoneToday() -> 3
            !store.isTomorrowRoutineFixedToday() -> 4
            else -> 1
        }
        val startStep = intent.getIntExtra("start_step", autoStep)

        if (mandatoryMode) {
            VibrationHelper.strongAlert(this)
        }

        tvTitle = findViewById(R.id.tvNightRitualTitle)
        tvSub = findViewById(R.id.tvNightRitualSub)
        boxStep1 = findViewById(R.id.boxNightStep1)
        boxStep2Content = findViewById(R.id.boxNightStep2Content)
        boxStep3Money = findViewById(R.id.boxNightStep3Money)
        boxStep4 = findViewById(R.id.boxNightStep4)

        tvNightCleanStreak = findViewById(R.id.tvNightCleanStreak)
        pbNightClean = findViewById(R.id.pbNightClean)
        tvNightCleanMeta = findViewById(R.id.tvNightCleanMeta)
        tvNightCleanPledge = findViewById(R.id.tvNightCleanPledge)
        boxNightRelapseForm = findViewById(R.id.boxNightRelapseForm)
        etNightRelapseTrigger = findViewById(R.id.etNightRelapseTrigger)

        tvNightContentHeader = findViewById(R.id.tvNightContentHeader)
        tvNightContentTitle = findViewById(R.id.tvNightContentTitle)
        tvNightContentPlatform = findViewById(R.id.tvNightContentPlatform)
        tvNightContentRules = findViewById(R.id.tvNightContentRules)
        tvNightContentStatusBadge = findViewById(R.id.tvNightContentStatusBadge)
        btnNightContentYes = findViewById(R.id.btnNightContentYes)
        boxNightContentMissForm = findViewById(R.id.boxNightContentMissForm)
        etNightContentMissReason = findViewById(R.id.etNightContentMissReason)

        tvNightMoneyStats = findViewById(R.id.tvNightMoneyStats)
        pbNightMoney = findViewById(R.id.pbNightMoney)
        tvNightMoneyMeta = findViewById(R.id.tvNightMoneyMeta)
        etNightMoneyAmount = findViewById(R.id.etNightMoneyAmount)
        etNightMoneyNote = findViewById(R.id.etNightMoneyNote)

        btnPickTime = findViewById(R.id.btnNightPickTime)
        btnPickPillar = findViewById(R.id.btnNightPickPillar)
        etTaskTitle = findViewById(R.id.etNightTaskTitle)
        etTaskDetail = findViewById(R.id.etNightTaskDetail)
        tvTomorrowCount = findViewById(R.id.tvNightTomorrowCount)
        tomorrowContainer = findViewById(R.id.nightTomorrowListContainer)

        val btnCancelManual = findViewById<Button>(R.id.btnNightCancelManual)
        if (!mandatoryMode) {
            btnCancelManual.visibility = View.VISIBLE
            btnCancelManual.setOnClickListener { finish() }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!mandatoryMode || store.isNightRitualCompleteToday()) {
                    finish()
                } else {
                    VibrationHelper.strongAlert(this@NightRitualPopupActivity)
                    Toast.makeText(
                        this@NightRitualPopupActivity,
                        "🔒 Age 4-te Night Check (Clean → Content → Money → Routine) complete koro!",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        })

        // STEP 1: 30-Day Clean Check-In
        findViewById<Button>(R.id.btnNightCleanYes).setOnClickListener {
            val newStreak = store.markNoFapCleanToday()
            VibrationHelper.success(this)
            Toast.makeText(this, "🔥 LEGEND! Day $newStreak / 30 Clean Locked In!", Toast.LENGTH_SHORT).show()
            showStep(2)
        }

        findViewById<Button>(R.id.btnNightCleanRelapseToggle).setOnClickListener {
            boxNightRelapseForm.visibility = if (boxNightRelapseForm.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        findViewById<Button>(R.id.btnNightConfirmRelapse).setOnClickListener {
            val trig = etNightRelapseTrigger.text.toString().trim()
            if (trig.length < 5) {
                VibrationHelper.strongAlert(this)
                Toast.makeText(this, "Trigger-ta likho (kiser jonno holo?) jate kal same bhul na hoy!", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            store.logNoFapRelapse(trig)
            VibrationHelper.strongAlert(this)
            Toast.makeText(this, "Trigger saved. Kal notun kore Day 1 shuru koro!", Toast.LENGTH_SHORT).show()
            showStep(2)
        }

        // STEP 2: Content Creation Manager Check-In
        btnNightContentYes.setOnClickListener {
            val plan = store.getTodayContentPlan()
            store.setContentDayStatus(plan.dayKey, "DONE")
            store.markNightContentDoneToday()
            VibrationHelper.success(this)
            Toast.makeText(this, "🎬 ${plan.dayName} Content Marked COMPLETE! (${store.getWeeklyContentDoneCount()}/7)", Toast.LENGTH_SHORT).show()
            showStep(3)
        }

        findViewById<Button>(R.id.btnNightContentMissToggle).setOnClickListener {
            boxNightContentMissForm.visibility = if (boxNightContentMissForm.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        findViewById<Button>(R.id.btnNightConfirmContentMiss).setOnClickListener {
            val reason = etNightContentMissReason.text.toString().trim()
            if (reason.length < 4) {
                VibrationHelper.strongAlert(this)
                Toast.makeText(this, "Keno miss holo seta chhoto kore likho!", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val plan = store.getTodayContentPlan()
            store.setContentDayStatus(plan.dayKey, "MISSED", reason)
            store.markNightContentDoneToday()
            VibrationHelper.strongAlert(this)
            Toast.makeText(this, "Logged as Missed. Kal 5:00 PM IST-er age schedule korbe!", Toast.LENGTH_SHORT).show()
            showStep(3)
        }

        // STEP 3: Money Target Check-In
        findViewById<Button>(R.id.btnNightMoneyZero).setOnClickListener { etNightMoneyAmount.setText("0") }
        findViewById<Button>(R.id.btnNightMoney200).setOnClickListener { etNightMoneyAmount.setText("200") }
        findViewById<Button>(R.id.btnNightMoney500).setOnClickListener { etNightMoneyAmount.setText("500") }
        findViewById<Button>(R.id.btnNightMoney1000).setOnClickListener { etNightMoneyAmount.setText("1000") }

        findViewById<Button>(R.id.btnNightMoneyNext).setOnClickListener {
            val rawAmt = etNightMoneyAmount.text.toString().trim()
            val alreadyToday = store.getTodayMoneyEarned()
            if (rawAmt.isEmpty() && alreadyToday <= 0L) {
                VibrationHelper.strongAlert(this)
                Toast.makeText(this, "Aajker earning likho (jodi kichu na hoy 0 likho)!", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            if (rawAmt.isNotEmpty()) {
                val parsed = store.parseMoneyAmount(rawAmt)
                if (parsed == null || parsed < 0L) {
                    VibrationHelper.strongAlert(this)
                    Toast.makeText(this, "Valid amount likho (e.g. 0, 500, 1.5K, 2500)!", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val note = etNightMoneyNote.text.toString().trim().ifBlank { if (parsed == 0L) "Night Check-In (₹0)" else "Night Check-In" }
                if (parsed > 0L || alreadyToday == 0L) {
                    store.addMoneyEntry(parsed, note)
                }
            }
            store.markNightMoneyDoneToday()
            VibrationHelper.success(this)
            Toast.makeText(this, "💰 Step 3 Saved! Ebar Step 4: Kal-er Routine Fix Koro.", Toast.LENGTH_SHORT).show()
            showStep(4)
        }

        // STEP 4: Tomorrow Routine
        btnPickTime.setOnClickListener {
            TimePickerDialog(this, { _, hr, min ->
                val amPm = if (hr < 12) "AM" else "PM"
                val h12 = when { hr == 0 -> 12; hr > 12 -> hr - 12; else -> hr }
                selectedTimeSlot = String.format(Locale.US, "%02d:%02d %s", h12, min, amPm)
                btnPickTime.text = "⏰ $selectedTimeSlot"
            }, 9, 0, false).show()
        }

        btnPickPillar.setOnClickListener {
            pillarIdx = (pillarIdx + 1) % pillars.size
            btnPickPillar.text = "Pillar: ${pillars[pillarIdx]} (Tap)"
        }

        findViewById<Button>(R.id.btnNightAddTask).setOnClickListener {
            val title = etTaskTitle.text.toString().trim()
            if (title.isBlank()) {
                Toast.makeText(this, "Kal-er kajer naam likho!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val det = etTaskDetail.text.toString().trim()
            store.addTomorrowRoutineTask(title, pillars[pillarIdx], selectedTimeSlot, det)
            etTaskTitle.setText("")
            etTaskDetail.setText("")
            selectedTimeSlot = ""
            btnPickTime.text = "⏰ Time"
            VibrationHelper.tap(this)
            renderTomorrowList()
        }

        findViewById<Button>(R.id.btnNightLoadCore).setOnClickListener {
            val cur = store.getTomorrowRoutineTasks()
            val existingTitles = cur.map { it.title.lowercase() }.toSet()
            val tomorrowIdx = (store.getTodayContentDayIndex() + 1) % 7
            val tomPlan = store.getContentWeekSchedule()[tomorrowIdx]
            val core = listOf(
                Triple("5 Waqt Namaj (Fajr, Zuhr, Asr, Maghrib, Isha)", "DEEN", "All Day"),
                Triple("Home Workout + High Protein Diet (85g+)", "BODY", "07:00 PM"),
                Triple("🎬 ${tomPlan.title} (${tomPlan.uploadTimeIst})", "CONTENT", if (tomPlan.isUploadDay) "05:00 PM" else "11:00 AM")
            )
            var added = 0
            for ((t, p, tm) in core) {
                if (!existingTitles.contains(t.lowercase())) {
                    store.addTomorrowRoutineTask(t, p, tm, "")
                    added++
                }
            }
            if (added > 0) {
                VibrationHelper.tap(this)
                Toast.makeText(this, "+$added Core Habits added for tomorrow!", Toast.LENGTH_SHORT).show()
                renderTomorrowList()
            } else {
                Toast.makeText(this, "Core habits already in list!", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btnNightLockTomorrow).setOnClickListener {
            val list = store.getTomorrowRoutineTasks()
            if (list.size < MIN_TOMORROW_TASKS) {
                VibrationHelper.strongAlert(this)
                Toast.makeText(this, "Kom-pokkhe $MIN_TOMORROW_TASKS detailed tasks add koro kal-er jonno!", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            store.markTomorrowRoutineFixedToday()
            VibrationHelper.success(this)
            Toast.makeText(this, "✅ All 4 Night Ritual Steps Complete! Kal sokale routine auto-load hobe.", Toast.LENGTH_LONG).show()
            finish()
        }

        showStep(startStep)
    }

    override fun onResume() {
        super.onResume()
        isVisible = true
    }

    override fun onPause() {
        isVisible = false
        super.onPause()
    }

    private fun renderCleanStep() {
        val d = store.getNoFapStreakDays()
        tvNightCleanStreak.text = "🔥 DAY $d / 30 CLEAN  •  ${store.getNoFapRank(d)}"
        pbNightClean.progress = d.coerceAtMost(30)
        val trap = store.getNoFapLastTriggerWarning()
        tvNightCleanMeta.text = "Best: ${store.getNoFapBestStreak()}d  •  Urges Survived: ${store.getNoFapUrgesSurvived()}" +
            if (trap.isNotBlank()) "\n$trap" else ""
        tvNightCleanPledge.text = store.getNoFapPledge()
    }

    private fun renderContentStep() {
        val plan = store.getTodayContentPlan()
        val doneCount = store.getWeeklyContentDoneCount()
        val curStatus = store.getContentDayStatus(plan.dayKey)
        tvNightContentHeader.text = "📅 ${plan.dayName.uppercase(Locale.US)}  •  ⏰ ${plan.uploadTimeIst}  •  Week $doneCount/7"
        tvNightContentTitle.text = "🎬 ${plan.title}"
        tvNightContentPlatform.text = "📺 Platform: ${plan.platforms}"
        tvNightContentRules.text = store.getStrictRulesForPlan(plan).joinToString("\n\n")
        if (curStatus == "DONE") {
            tvNightContentStatusBadge.text = "✅ Already marked COMPLETE earlier today! Tap button below to continue."
            tvNightContentStatusBadge.setTextColor(Color.parseColor("#34D399"))
            btnNightContentYes.text = "✅ CONFIRMED COMPLETE — NEXT: MONEY TARGET →"
        } else {
            tvNightContentStatusBadge.text = "Aajker fixed ${plan.dayName} content routine ki complete hoyeche?"
            tvNightContentStatusBadge.setTextColor(Color.parseColor("#FDE68A"))
            btnNightContentYes.text = "✅ YES — COMPLETE HOYECHE! → NEXT"
        }
    }

    private fun renderMoneyStep() {
        val earned = store.getTotalMoneyEarned()
        val tgt = store.getMoneyTargetRupees()
        val pct = store.getMoneyProgressPct()
        val todayEarned = store.getTodayMoneyEarned()
        val daysLeft = store.getMoneyDaysLeft()
        val dailyNeed = store.getRequiredDailyMoney()
        tvNightMoneyStats.text = "💰 ${store.formatInr(earned)} / ${store.formatInr(tgt)} ($pct%)"
        pbNightMoney.progress = pct
        tvNightMoneyMeta.text = "Today Logged: ${store.formatInr(todayEarned)}  •  Deadline: ${store.getMoneyDeadlinePretty()} (${daysLeft}d left)\n🎯 Daily Need: ${store.formatInr(dailyNeed)} / day"
        if (todayEarned > 0L && etNightMoneyAmount.text.isNullOrBlank()) {
            etNightMoneyAmount.hint = "Already logged ${store.formatInr(todayEarned)} today (add extra or leave blank)"
        }
    }

    private fun showStep(step: Int) {
        boxStep1.visibility = if (step == 1) View.VISIBLE else View.GONE
        boxStep2Content.visibility = if (step == 2) View.VISIBLE else View.GONE
        boxStep3Money.visibility = if (step == 3) View.VISIBLE else View.GONE
        boxStep4.visibility = if (step == 4) View.VISIBLE else View.GONE
        when (step) {
            1 -> {
                tvTitle.text = "STEP 1/4: 30-DAY CLEAN CHECK-IN"
                tvSub.text = "Nijer kache 100% honest thako — aaj pura din ki 100% clean chile?"
                renderCleanStep()
            }
            2 -> {
                tvTitle.text = "STEP 2/4: CONTENT UPLOAD CHECK-IN"
                tvSub.text = "Full-Time Content Manager check: Aajker fixed upload/research complete hoyeche ki na?"
                renderContentStep()
            }
            3 -> {
                tvTitle.text = "STEP 3/4: TODAY'S MONEY TARGET LOG"
                tvSub.text = "Aaj total koto income holo update koro — daily accountability-i 100K+ target hit korabe!"
                renderMoneyStep()
            }
            else -> {
                tvTitle.text = "STEP 4/4: FIX TOMORROW'S ROUTINE"
                tvSub.text = "Tomar saved routine-ta already load kora ache! Change na thakle direct Lock In koro, ba tap kore edit/add/remove koro."
                renderTomorrowList()
            }
        }
    }

    private fun renderTomorrowList() {
        val list = store.getTomorrowRoutineTasks()
        tvTomorrowCount.text = "📋 TOMORROW'S PLANNED TASKS (${list.size} / min $MIN_TOMORROW_TASKS required)"
        tvTomorrowCount.setTextColor(Color.parseColor(if (list.size >= MIN_TOMORROW_TASKS) "#34D399" else "#FBBF24"))
        tomorrowContainer.removeAllViews()
        if (list.isEmpty()) {
            val tvEmpty = TextView(this).apply {
                text = "Ekhono kono task add hoyni. Upor theke kal-er kaj add koro!"
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 12f
                setPadding(10, 12, 10, 12)
            }
            tomorrowContainer.addView(tvEmpty)
            return
        }
        list.forEachIndexed { idx, item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(24, 18, 20, 18)
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.bottomMargin = 12
                layoutParams = lp
            }
            val left = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvMeta = TextView(this).apply {
                val tm = if (item.timeSlot.isNotBlank()) "⏰ ${item.timeSlot}  •  " else ""
                text = "#${idx + 1}  $tm${item.pillar}"
                setTextColor(Color.parseColor("#FBBF24"))
                textSize = 10f
                setTypeface(null, Typeface.BOLD)
            }
            val tvT = TextView(this).apply {
                text = item.title
                setTextColor(Color.WHITE)
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 4, 0, 2)
            }
            left.addView(tvMeta)
            left.addView(tvT)
            if (item.details.isNotBlank()) {
                val tvD = TextView(this).apply {
                    text = item.details
                    setTextColor(Color.parseColor("#94A3B8"))
                    textSize = 11f
                }
                left.addView(tvD)
            }
            val btnEdit = TextView(this).apply {
                text = "✏"
                setTextColor(Color.parseColor("#38BDF8"))
                textSize = 15f
                setPadding(16, 8, 12, 8)
                setOnClickListener { showEditTomorrowTaskDialog(item) }
            }
            val btnDel = TextView(this).apply {
                text = "✕"
                setTextColor(Color.parseColor("#FDA4AF"))
                textSize = 16f
                setPadding(12, 8, 8, 8)
                setOnClickListener {
                    store.deleteTomorrowRoutineTask(item.id)
                    renderTomorrowList()
                }
            }
            left.setOnClickListener { showEditTomorrowTaskDialog(item) }
            row.addView(left)
            row.addView(btnEdit)
            row.addView(btnDel)
            tomorrowContainer.addView(row)
        }
    }

    private fun showEditTomorrowTaskDialog(item: RoutineTask) {
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 24, 44, 10) }
        var editTime = item.timeSlot
        val btnT = Button(this).apply { text = if (editTime.isNotBlank()) "⏰ $editTime (Tap to change)" else "⏰ Pick Time (Optional)" }
        btnT.setOnClickListener {
            TimePickerDialog(this, { _, hr, min ->
                val amPm = if (hr < 12) "AM" else "PM"
                val h12 = when { hr == 0 -> 12; hr > 12 -> hr - 12; else -> hr }
                editTime = String.format(Locale.US, "%02d:%02d %s", h12, min, amPm)
                btnT.text = "⏰ $editTime"
            }, 9, 0, false).show()
        }
        val etT = EditText(this).apply { hint = "Task Title"; setText(item.title) }
        val etD = EditText(this).apply { hint = "Details / Notes (optional)"; setText(item.details) }
        var pI = pillars.indexOf(item.pillar).coerceAtLeast(0)
        val btnP = Button(this).apply { text = "Pillar: ${pillars[pI]} (Tap to switch)" }
        btnP.setOnClickListener { pI = (pI + 1) % pillars.size; btnP.text = "Pillar: ${pillars[pI]} (Tap to switch)" }
        lay.addView(btnT); lay.addView(etT); lay.addView(etD); lay.addView(btnP)

        AlertDialog.Builder(this)
            .setTitle("✏ Customize Routine Task")
            .setView(lay)
            .setPositiveButton("SAVE") { _, _ ->
                val newTitle = etT.text.toString().trim()
                if (newTitle.isNotBlank()) {
                    store.updateTomorrowRoutineTask(item.id, newTitle, pillars[pI], editTime, etD.text.toString().trim())
                    VibrationHelper.success(this)
                    renderTomorrowList()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
