package com.personal.transformos

import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale

class UrgePanicActivity : AppCompatActivity() {

    companion object {
        @Volatile var isVisible: Boolean = false
    }

    private lateinit var store: TransformStore
    private lateinit var tvBadge: TextView
    private lateinit var tvStreakBig: TextView
    private lateinit var tvSub: TextView
    private lateinit var boxTimer: LinearLayout
    private lateinit var tvTimer: TextView
    private lateinit var tvBreath: TextView
    private lateinit var tvPledge: TextView
    private lateinit var tvLastTrap: TextView
    private lateinit var boxChecks: LinearLayout
    private lateinit var cb1: CheckBox
    private lateinit var cb2: CheckBox
    private lateinit var cb3: CheckBox
    private lateinit var btnGuardStartPanic: Button
    private lateinit var btnFinish: Button

    private var isGuardMode: Boolean = false
    private var timerDone: Boolean = false
    private var timer: CountDownTimer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_urge_panic)

        store = TransformStore(this)
        isGuardMode = (intent.getStringExtra("mode") ?: "PANIC") == "GUARD"
        val slotLabel = intent.getStringExtra("slot") ?: "HIGH-RISK GUARD"

        VibrationHelper.strongAlert(this)

        tvBadge = findViewById(R.id.tvPanicBadge)
        tvStreakBig = findViewById(R.id.tvPanicStreakBig)
        tvSub = findViewById(R.id.tvPanicSub)
        boxTimer = findViewById(R.id.boxPanicTimer)
        tvTimer = findViewById(R.id.tvPanicTimer)
        tvBreath = findViewById(R.id.tvPanicBreath)
        tvPledge = findViewById(R.id.tvPanicPledge)
        tvLastTrap = findViewById(R.id.tvPanicLastTrap)
        boxChecks = findViewById(R.id.boxPanicChecks)
        cb1 = findViewById(R.id.cbPanicAct1)
        cb2 = findViewById(R.id.cbPanicAct2)
        cb3 = findViewById(R.id.cbPanicAct3)
        btnGuardStartPanic = findViewById(R.id.btnGuardStartPanic)
        btnFinish = findViewById(R.id.btnPanicFinish)

        val days = store.getNoFapStreakDays()
        tvStreakBig.text = "🔥 DAY $days / 30 CLEAN (${store.getNoFapRank(days)})"
        tvPledge.text = store.getNoFapPledge()

        val lastTrap = store.getNoFapLastTriggerWarning()
        if (lastTrap.isNotBlank()) {
            tvLastTrap.visibility = View.VISIBLE
            tvLastTrap.text = lastTrap
        }

        findViewById<Button>(R.id.btnPanicLock30m).setOnClickListener { activateHardcoreLock(30) }
        findViewById<Button>(R.id.btnPanicLock1h).setOnClickListener { activateHardcoreLock(60) }

        val checkListener = { _: Any?, _: Boolean -> refreshFinishButton() }
        cb1.setOnCheckedChangeListener(checkListener)
        cb2.setOnCheckedChangeListener(checkListener)
        cb3.setOnCheckedChangeListener(checkListener)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isGuardMode || (timerDone && allChecked())) {
                    finish()
                } else {
                    VibrationHelper.strongAlert(this@UrgePanicActivity)
                    Toast.makeText(
                        this@UrgePanicActivity,
                        "🛡️ 3-minute wave pass hote dao ar 3-te action tick koro — ekhon exit kora jabe na!",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        })

        btnGuardStartPanic.setOnClickListener {
            isGuardMode = false
            enterPanicMode()
        }

        btnFinish.setOnClickListener {
            if (isGuardMode) {
                VibrationHelper.success(this)
                Toast.makeText(this, "🛡️ Stay Clean! Day $days/30 protected.", Toast.LENGTH_SHORT).show()
                finish()
            } else {
                if (!timerDone || !allChecked()) {
                    VibrationHelper.strongAlert(this)
                    Toast.makeText(this, "3-min timer complete koro ar sob 3-te action tick koro!", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val totalBeat = store.incNoFapUrgeSurvived()
                VibrationHelper.success(this)
                Toast.makeText(this, "💪 URGE DEFEATED! Total Urges Survived: $totalBeat", Toast.LENGTH_LONG).show()
                finish()
            }
        }

        if (isGuardMode) {
            tvBadge.text = "🛡️ 30-DAY CLEAN GUARD — $slotLabel"
            tvSub.text = "Danger time reminder: Jai hoye jak aaj 100% clean thakbe. Phone rakh, kaaje focus kor!"
            boxTimer.visibility = View.GONE
            boxChecks.visibility = View.GONE
            btnGuardStartPanic.visibility = View.VISIBLE
            btnFinish.text = "🛡️ I PROMISE — STAYING 100% CLEAN (DAY $days/30)"
        } else {
            enterPanicMode()
        }
    }

    private fun enterPanicMode() {
        val days = store.getNoFapStreakDays()
        tvBadge.text = "🚨 URGE PANIC SHIELD — DO NOT RELAPSE"
        tvSub.text = if (days > 0) {
            "Tor $days-day streak 10 second-er bhul-e nosto korbi na! Shudhu 3 minute hold kor!"
        } else {
            "Aaj thekei 30-Day Clean Streak shuru kor! Ei 3 minute hold korlei urge neme jabe!"
        }
        boxTimer.visibility = View.VISIBLE
        boxChecks.visibility = View.VISIBLE
        btnGuardStartPanic.visibility = View.GONE
        timerDone = false
        refreshFinishButton()

        timer?.cancel()
        timer = object : CountDownTimer(180_000L, 1000L) {
            override fun onTick(ms: Long) {
                val secLeft = (ms / 1000L).toInt()
                tvTimer.text = String.format(Locale.US, "%02d:%02d", secLeft / 60, secLeft % 60)
                val cycle = (180 - secLeft) % 14
                tvBreath.text = when {
                    cycle < 4 -> "🌬️ INHALE DEEPLY (${4 - cycle}s)"
                    cycle < 8 -> "⏸️ HOLD BREATH (${8 - cycle}s)"
                    else -> "💨 EXHALE SLOWLY (${14 - cycle}s) — Urge is fading..."
                }
                if (secLeft > 0) {
                    btnFinish.text = "⏳ Hold ${String.format(Locale.US, "%02d:%02d", secLeft / 60, secLeft % 60)} & Tick 3 Actions"
                }
            }

            override fun onFinish() {
                timerDone = true
                tvTimer.text = "00:00"
                tvBreath.text = "✅ 3-MINUTE WAVE SURVIVED! Now finish the 3 actions."
                VibrationHelper.success(this@UrgePanicActivity)
                refreshFinishButton()
            }
        }.start()
    }

    private fun allChecked(): Boolean = cb1.isChecked && cb2.isChecked && cb3.isChecked

    private fun refreshFinishButton() {
        if (isGuardMode) return
        if (timerDone && allChecked()) {
            btnFinish.text = "💪 URGE DEFEATED! (+1 SURVIVED — BACK TO WORK)"
        } else if (timerDone) {
            btnFinish.text = "☝️ Tick all 3 physical actions above to finish"
        }
    }

    private fun activateHardcoreLock(mins: Int) {
        val targetUntil = System.currentTimeMillis() + mins * 60_000L
        if (targetUntil > store.getHardcoreUntil()) {
            store.setHardcoreUntil(targetUntil)
        }
        VibrationHelper.success(this)
        Toast.makeText(this, "🔥 HARDCORE LOCK ACTIVE ($mins min) — All distracting apps blocked!", Toast.LENGTH_LONG).show()
    }

    override fun onResume() {
        super.onResume()
        isVisible = true
    }

    override fun onPause() {
        isVisible = false
        super.onPause()
    }

    override fun onDestroy() {
        timer?.cancel()
        super.onDestroy()
    }
}
