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
    private lateinit var boxStep2: LinearLayout
    private lateinit var etJourney: EditText
    private lateinit var tvCharCount: TextView
    private lateinit var cbAiSummary: CheckBox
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
        val startStep = intent.getIntExtra("start_step", if (store.isNightJourneyDoneToday() && !store.isTomorrowRoutineFixedToday()) 2 else 1)

        if (mandatoryMode) {
            VibrationHelper.strongAlert(this)
        }

        tvTitle = findViewById(R.id.tvNightRitualTitle)
        tvSub = findViewById(R.id.tvNightRitualSub)
        boxStep1 = findViewById(R.id.boxNightStep1)
        boxStep2 = findViewById(R.id.boxNightStep2)
        etJourney = findViewById(R.id.etNightJourney)
        tvCharCount = findViewById(R.id.tvNightCharCount)
        cbAiSummary = findViewById(R.id.cbNightAiSummary)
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
                        "🔒 Age Full-Day Journey + Kal-er Routine complete koro, tarpor-i popup jabe!",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        })

        // Pre-fill today's journey if already started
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
                Toast.makeText(this, "Full day journey detail-e likho (minimum $MIN_JOURNEY_CHARS characters)!", Toast.LENGTH_LONG).show()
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

            Toast.makeText(this, "✅ Step 1 Saved! Ebar Step 2: Kal-er Routine Fix Koro.", Toast.LENGTH_SHORT).show()
            showStep(2)
        }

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
                Toast.makeText(this, "Kom-pokkhe $MIN_TOMORROW_TASKS-te detailed task add koro kal-er jonno!", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            store.markTomorrowRoutineFixedToday()
            VibrationHelper.success(this)
            Toast.makeText(this, "✅ Tomorrow's Routine (${list.size} tasks) Locked In! Kal sokale auto-load hobe.", Toast.LENGTH_LONG).show()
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

    private fun showStep(step: Int) {
        if (step == 1) {
            tvTitle.text = "STEP 1/2: DAILY FULL-DAY JOURNEY"
            tvSub.text = "Aaj sokal theke raat porjonto full day ki korle detail-e likho. Complete na korle popup jabe na!"
            boxStep1.visibility = View.VISIBLE
            boxStep2.visibility = View.GONE
        } else {
            tvTitle.text = "STEP 2/2: FIX TOMORROW'S ROUTINE"
            tvSub.text = "Kal sokal theke raat porjonto alada-alada kon kaj korbe time & detail soho setup koro (min $MIN_TOMORROW_TASKS tasks)."
            boxStep1.visibility = View.GONE
            boxStep2.visibility = View.VISIBLE
            renderTomorrowList()
        }
    }

    private fun renderTomorrowList() {
        val list = store.getTomorrowRoutineTasks()
        tvTomorrowCount.text = "📋 TOMORROW'S PLANNED TASKS (${list.size} / min $MIN_TOMORROW_TASKS required)"
        tvTomorrowCount.setTextColor(Color.parseColor(if (list.size >= MIN_TOMORROW_TASKS) "#34D399" else "#FBBF24"))
        tomorrowContainer.removeAllViews()
        if (list.isEmpty()) {
            val tvEmpty = TextView(this).apply {
                text = "Ekhono kono task add kora hoyni. Upor theke kal-er kajgulo add koro!"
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
