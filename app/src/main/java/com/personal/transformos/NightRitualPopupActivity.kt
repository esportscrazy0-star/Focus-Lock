package com.personal.transformos

import android.app.TimePickerDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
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
        private const val MIN_JOURNEY_CHARS = 30
        private const val MIN_TOMORROW_TASKS = 3
    }

    private lateinit var store: TransformStore
    private lateinit var tvTitle: TextView
    private lateinit var tvSub: TextView
    private lateinit var boxStep1: LinearLayout
    private lateinit var boxStep2Money: LinearLayout
    private lateinit var boxStep3: LinearLayout
    private lateinit var etJourney: EditText
    private lateinit var tvCharCount: TextView
    private lateinit var cbAiSummary: CheckBox

    // Step 2: Money Target Check-In
    private lateinit var tvNightMoneyStats: TextView
    private lateinit var pbNightMoney: ProgressBar
    private lateinit var tvNightMoneyMeta: TextView
    private lateinit var etNightMoneyAmount: EditText
    private lateinit var etNightMoneyNote: EditText

    // Step 3: Tomorrow Routine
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
            !store.isNightJourneyDoneToday() -> 1
            !store.isNightMoneyDoneToday() -> 2
            !store.isTomorrowRoutineFixedToday() -> 3
            else -> 1
        }
        val startStep = intent.getIntExtra("start_step", autoStep)

        if (mandatoryMode) {
            VibrationHelper.strongAlert(this)
        }

        tvTitle = findViewById(R.id.tvNightRitualTitle)
        tvSub = findViewById(R.id.tvNightRitualSub)
        boxStep1 = findViewById(R.id.boxNightStep1)
        boxStep2Money = findViewById(R.id.boxNightStep2Money)
        boxStep3 = findViewById(R.id.boxNightStep3)
        etJourney = findViewById(R.id.etNightJourney)
        tvCharCount = findViewById(R.id.tvNightCharCount)
        cbAiSummary = findViewById(R.id.cbNightAiSummary)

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
                        "🔒 Pehle Full-Day Journey + Money Log + Kal ka Routine complete karein!",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        })

        // STEP 1: Journey
        val existingLog = store.getTodayWorkLog()
        if (existingLog.isNotBlank()) etJourney.setText(existingLog)
        updateCharCounter(etJourney.text.toString())
        etJourney.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {
                updateCharCounter(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        findViewById<Button>(R.id.btnNightNextStep).setOnClickListener {
            val txt = etJourney.text.toString().trim()
            if (txt.length < MIN_JOURNEY_CHARS) {
                VibrationHelper.strongAlert(this)
                Toast.makeText(this, "Full day journey detail mein likho (minimum $MIN_JOURNEY_CHARS characters)!", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            store.setTodayWorkLog(txt)
            val prevSum = store.getTodayJournalSummary()
            store.saveDailyJournalEntry(store.todayKey(), txt, prevSum)
            store.markNightJourneyDoneToday()
            VibrationHelper.success(this)

            if (cbAiSummary.isChecked && store.getGeminiKey().isNotBlank()) {
                val todayK = store.todayKey()
                val mistakes = store.formatTodayMistakes()
                Thread {
                    val (ok, summary) = AiGatekeeperEngine.summarizeFullDayJournal(txt, mistakes, store)
                    if (ok) store.saveDailyJournalEntry(todayK, txt, summary)
                }.start()
            }

            Toast.makeText(this, "✅ Step 1 Saved! Ab Step 2: Today's Money Check-In.", Toast.LENGTH_SHORT).show()
            showStep(2)
        }

        // STEP 2: Money Target Check-In
        findViewById<Button>(R.id.btnNightMoneyZero).setOnClickListener { etNightMoneyAmount.setText("0") }
        findViewById<Button>(R.id.btnNightMoney200).setOnClickListener { etNightMoneyAmount.setText("200") }
        findViewById<Button>(R.id.btnNightMoney500).setOnClickListener { etNightMoneyAmount.setText("500") }
        findViewById<Button>(R.id.btnNightMoney1000).setOnClickListener { etNightMoneyAmount.setText("1000") }

        findViewById<Button>(R.id.btnNightMoneyNext).setOnClickListener {
            val rawAmt = etNightMoneyAmount.text.toString().trim()
            val alreadyToday = store.getTodayMoneyEarned()
            if (rawAmt.isEmpty() && alreadyToday <= 0L) {
                VibrationHelper.strongAlert(this)
                Toast.makeText(this, "Aaj ka earning likho (agar kuch nahi aaya toh 0 likho)!", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            if (rawAmt.isNotEmpty()) {
                val parsed = store.parseMoneyAmount(rawAmt)
                if (parsed == null || parsed < 0L) {
                    VibrationHelper.strongAlert(this)
                    Toast.makeText(this, "Valid amount likho (jaise 0, 500, 1.5K, 2500)!", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val note = etNightMoneyNote.text.toString().trim().ifBlank { if (parsed == 0L) "Night Check-In (₹0)" else "Night Check-In" }
                if (parsed > 0L || alreadyToday == 0L) {
                    store.addMoneyEntry(parsed, note)
                }
            }
            store.markNightMoneyDoneToday()
            VibrationHelper.success(this)
            Toast.makeText(this, "💰 Step 2 Saved! Ab Step 3: Kal ka Routine Fix Karein.", Toast.LENGTH_SHORT).show()
            showStep(3)
        }

        // STEP 3: Tomorrow Routine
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
                Toast.makeText(this, "Kal ke kaam ka naam likho!", Toast.LENGTH_SHORT).show()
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
            val core = listOf(
                Triple("5 Waqt Namaj (Fajr, Zuhr, Asr, Maghrib, Isha)", "DEEN", "All Day"),
                Triple("Home Workout + High Protein Diet (85g+)", "BODY", "05:30 PM"),
                Triple("Content Creation / Thumbnail / Business Work", "CONTENT", "10:00 AM")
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
                Toast.makeText(this, "Kam se kam $MIN_TOMORROW_TASKS detailed tasks add karein kal ke liye!", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            store.markTomorrowRoutineFixedToday()
            VibrationHelper.success(this)
            Toast.makeText(this, "✅ Night Ritual Complete! Kal subah routine auto-load ho jayega.", Toast.LENGTH_LONG).show()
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

    private fun updateCharCounter(txt: String) {
        val len = txt.trim().length
        tvCharCount.text = if (len >= MIN_JOURNEY_CHARS) {
            "✅ $len characters (Ready to save!)"
        } else {
            "$len / $MIN_JOURNEY_CHARS characters required"
        }
        tvCharCount.setTextColor(Color.parseColor(if (len >= MIN_JOURNEY_CHARS) "#34D399" else "#FBBF24"))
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
        boxStep2Money.visibility = if (step == 2) View.VISIBLE else View.GONE
        boxStep3.visibility = if (step == 3) View.VISIBLE else View.GONE
        when (step) {
            1 -> {
                tvTitle.text = "STEP 1/3: DAILY FULL-DAY JOURNEY"
                tvSub.text = "Aaj subah se raat tak full day kya kiya detail mein likho. Complete na karne tak popup nahi jayega!"
            }
            2 -> {
                tvTitle.text = "STEP 2/3: TODAY'S MONEY TARGET LOG"
                tvSub.text = "Aaj total kitna income hua update karein — daily accountability hi 100K+ target hit karwayegi!"
                renderMoneyStep()
            }
            else -> {
                tvTitle.text = "STEP 3/3: FIX TOMORROW'S ROUTINE"
                tvSub.text = "Kal subah se raat tak kya-kya karna hai time & detail ke saath setup karein (min $MIN_TOMORROW_TASKS tasks)."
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
                text = "Abhi tak koi task add nahi hua. Upar se kal ke kaam add karein!"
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
            val btnDel = TextView(this).apply {
                text = "✕"
                setTextColor(Color.parseColor("#FDA4AF"))
                textSize = 16f
                setPadding(22, 8, 10, 8)
                setOnClickListener {
                    store.deleteTomorrowRoutineTask(item.id)
                    renderTomorrowList()
                }
            }
            row.addView(left)
            row.addView(btnDel)
            tomorrowContainer.addView(row)
        }
    }
}
