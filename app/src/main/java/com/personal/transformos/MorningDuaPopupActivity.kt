package com.personal.transformos

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MorningDuaPopupActivity : AppCompatActivity() {

    companion object {
        @Volatile var isVisible: Boolean = false
    }

    private lateinit var store: TransformStore
    private lateinit var cbWakeDua: CheckBox
    private lateinit var tvTasbihHeader: TextView
    private lateinit var tvSubhan: TextView
    private lateinit var tvAlhamd: TextView
    private lateinit var tvAllahu: TextView
    private lateinit var tvBihamdihi: TextView
    private lateinit var tvAstagCount: TextView
    private lateinit var pbAstag: ProgressBar
    private lateinit var btnComplete: Button

    private var mandatoryMode: Boolean = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_morning_dua_popup)

        store = TransformStore(this)
        mandatoryMode = intent.getBooleanExtra("mandatory", true)
        if (mandatoryMode) VibrationHelper.strongAlert(this)

        cbWakeDua = findViewById(R.id.cbMorningWakeDua)
        tvTasbihHeader = findViewById(R.id.tvMorningTasbihHeader)
        tvSubhan = findViewById(R.id.tvTasbihSubhan)
        tvAlhamd = findViewById(R.id.tvTasbihAlhamd)
        tvAllahu = findViewById(R.id.tvTasbihAllahu)
        tvBihamdihi = findViewById(R.id.tvTasbihBihamdihi)
        tvAstagCount = findViewById(R.id.tvMorningAstagCount)
        pbAstag = findViewById(R.id.pbMorningAstag)
        btnComplete = findViewById(R.id.btnMorningDuaComplete)

        val btnManualClose = findViewById<Button>(R.id.btnMorningCloseManual)
        if (!mandatoryMode) {
            btnManualClose.visibility = View.VISIBLE
            btnManualClose.setOnClickListener { finish() }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!mandatoryMode || store.isMorningDuaDoneToday()) {
                    finish()
                } else {
                    VibrationHelper.strongAlert(this@MorningDuaPopupActivity)
                    Toast.makeText(
                        this@MorningDuaPopupActivity,
                        "🔒 Sob complete koro, noyto 'Set New Time' diye porer somoy fix koro!",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        })

        cbWakeDua.isChecked = store.isMorningWakeDuaReadToday()
        cbWakeDua.setOnCheckedChangeListener { _, chk ->
            store.setMorningWakeDuaReadToday(chk)
            if (chk) VibrationHelper.tap(this)
            refreshUI()
        }

        findViewById<Button>(R.id.btnSubhan1).setOnClickListener { store.addMorningTasbihSubhan(1); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnSubhan11).setOnClickListener { store.addMorningTasbihSubhan(11); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnSubhanDone).setOnClickListener { store.addMorningTasbihSubhan(33); VibrationHelper.success(this); refreshUI() }

        findViewById<Button>(R.id.btnAlhamd1).setOnClickListener { store.addMorningTasbihAlhamd(1); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnAlhamd11).setOnClickListener { store.addMorningTasbihAlhamd(11); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnAlhamdDone).setOnClickListener { store.addMorningTasbihAlhamd(33); VibrationHelper.success(this); refreshUI() }

        findViewById<Button>(R.id.btnAllahu1).setOnClickListener { store.addMorningTasbihAllahu(1); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnAllahu11).setOnClickListener { store.addMorningTasbihAllahu(11); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnAllahuDone).setOnClickListener { store.addMorningTasbihAllahu(34); VibrationHelper.success(this); refreshUI() }

        findViewById<Button>(R.id.btnBihamdihi1).setOnClickListener { store.addMorningTasbihSubhanBihamdihi(1); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnBihamdihi10).setOnClickListener { store.addMorningTasbihSubhanBihamdihi(10); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnBihamdihi33).setOnClickListener { store.addMorningTasbihSubhanBihamdihi(33); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnBihamdihiDone).setOnClickListener { store.addMorningTasbihSubhanBihamdihi(100); VibrationHelper.success(this); refreshUI() }

        findViewById<Button>(R.id.btnMorningAstag1).setOnClickListener { store.addAstag(1); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnMorningAstag10).setOnClickListener { store.addAstag(10); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnMorningAstag33).setOnClickListener { store.addAstag(33); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnMorningAstag100).setOnClickListener { store.addAstag(100); VibrationHelper.success(this); refreshUI() }

        btnComplete.setOnClickListener {
            if (!store.isMorningAllRequirementsCompleteToday()) {
                VibrationHelper.strongAlert(this)
                val missing = mutableListOf<String>()
                if (!store.isMorningWakeDuaReadToday()) missing.add("Ghum theke uthar dua")
                if (!store.isMorningTasbihCompleteToday()) missing.add("Tasbih (33+33+34 + SubhanAllahi wa bihamdihi 100x)")
                if (store.getAstagToday() < 1000) missing.add("1000x Astagfirullah (${store.getAstagToday()}/1000)")
                Toast.makeText(this, "⏳ Baki ache: ${missing.joinToString(", ")}", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            store.markMorningDuaDoneToday()
            VibrationHelper.success(this)
            Toast.makeText(this, "🤲 Alhamdulillah! Morning Dua, Tasbih & 1K Astagfirullah Complete!", Toast.LENGTH_LONG).show()
            finish()
        }

        findViewById<Button>(R.id.btnMorningDuaReschedule).setOnClickListener {
            showRescheduleDialog()
        }

        refreshUI()
    }

    override fun onResume() {
        super.onResume()
        isVisible = true
        refreshUI()
    }

    override fun onPause() {
        isVisible = false
        super.onPause()
    }

    private fun refreshUI() {
        val s = store.getMorningTasbihSubhan()
        val a = store.getMorningTasbihAlhamd()
        val k = store.getMorningTasbihAllahu()
        val b = store.getMorningTasbihSubhanBihamdihi()
        val astag = store.getAstagToday()

        tvSubhan.text = if (s >= 33) "✅ SubhanAllah (33 / 33)" else "SubhanAllah ($s / 33)"
        tvSubhan.setTextColor(Color.parseColor(if (s >= 33) "#34D399" else "#FFFFFF"))
        tvAlhamd.text = if (a >= 33) "✅ Alhamdulillah (33 / 33)" else "Alhamdulillah ($a / 33)"
        tvAlhamd.setTextColor(Color.parseColor(if (a >= 33) "#34D399" else "#FFFFFF"))
        tvAllahu.text = if (k >= 34) "✅ Allahu Akbar (34 / 34)" else "Allahu Akbar ($k / 34)"
        tvAllahu.setTextColor(Color.parseColor(if (k >= 34) "#34D399" else "#FFFFFF"))
        tvBihamdihi.text = if (b >= 100) "✅ SubhanAllahi wa bihamdihi (100 / 100)" else "SubhanAllahi wa bihamdihi ($b / 100)"
        tvBihamdihi.setTextColor(Color.parseColor(if (b >= 100) "#34D399" else "#FFFFFF"))
        tvTasbihHeader.text = "2️⃣ MORNING TASBIH (${s + a + k + b} / 200)"

        tvAstagCount.text = "$astag / 1000"
        pbAstag.progress = astag.coerceAtMost(1000)

        val allDone = store.isMorningAllRequirementsCompleteToday()
        if (allDone) {
            btnComplete.setBackgroundResource(R.drawable.bg_btn_emerald)
            btnComplete.text = "🤲 SOB COMPLETE — START MY DAY ✓"
        } else {
            btnComplete.setBackgroundResource(R.drawable.bg_btn_surface)
            val remAstag = (1000 - astag).coerceAtLeast(0)
            btnComplete.text = "🔒 Baki: Dua ${if (store.isMorningWakeDuaReadToday()) "✓" else "✗"} • Tasbih ${s + a + k + b}/200 • Astag -$remAstag"
        }
    }

    private fun showRescheduleDialog() {
        val options = arrayOf(
            "⏰ +30 Minutes por korbo",
            "⏰ +1 Hour por korbo",
            "⏰ +2 Hours por korbo",
            "🕒 Custom Exact Time Pick Koro..."
        )
        AlertDialog.Builder(this)
            .setTitle("⏰ Baire Acho / Kaj Ache? Set New Time")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> applySnooze(System.currentTimeMillis() + 30L * 60_000L)
                    1 -> applySnooze(System.currentTimeMillis() + 60L * 60_000L)
                    2 -> applySnooze(System.currentTimeMillis() + 120L * 60_000L)
                    3 -> {
                        val cal = Calendar.getInstance()
                        TimePickerDialog(this, { _, hr, min ->
                            val target = Calendar.getInstance().apply {
                                set(Calendar.HOUR_OF_DAY, hr)
                                set(Calendar.MINUTE, min)
                                set(Calendar.SECOND, 0)
                            }
                            if (target.timeInMillis <= System.currentTimeMillis() + 60_000L) {
                                Toast.makeText(this, "Ekhoner porer ekta future time select koro!", Toast.LENGTH_LONG).show()
                                return@TimePickerDialog
                            }
                            applySnooze(target.timeInMillis)
                        }, cal.get(Calendar.HOUR_OF_DAY), (cal.get(Calendar.MINUTE) + 30) % 60, false).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun applySnooze(targetTs: Long) {
        store.setMorningDuaSnoozeUntil(targetTs)
        val label = SimpleDateFormat("hh:mm a", Locale.US).format(Date(targetTs))
        VibrationHelper.tap(this)
        Toast.makeText(this, "⏰ Set to $label! Oi somoy abar popup ashbe — na porle jabe na.", Toast.LENGTH_LONG).show()
        finish()
    }
}
