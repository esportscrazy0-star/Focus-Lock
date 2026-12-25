package com.personal.transformos

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class SleepDuaPopupActivity : AppCompatActivity() {

    companion object {
        @Volatile var isVisible: Boolean = false
    }

    private lateinit var store: TransformStore
    private lateinit var cb0: CheckBox
    private lateinit var cb1: CheckBox
    private lateinit var cb2: CheckBox
    private lateinit var cb3: CheckBox
    private lateinit var btnDone: Button
    private var mandatoryMode: Boolean = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_sleep_dua_popup)

        store = TransformStore(this)
        mandatoryMode = intent.getBooleanExtra("mandatory", true)
        if (mandatoryMode) VibrationHelper.strongAlert(this)

        cb0 = findViewById(R.id.cbSleepMainDua)
        cb1 = findViewById(R.id.cbSleepAyatul)
        cb2 = findViewById(R.id.cbSleepThreeQul)
        cb3 = findViewById(R.id.cbSleepTasbih)
        btnDone = findViewById(R.id.btnSleepDuaDone)

        val btnManualClose = findViewById<Button>(R.id.btnSleepCloseManual)
        if (!mandatoryMode) {
            btnManualClose.visibility = View.VISIBLE
            btnManualClose.setOnClickListener { finish() }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!mandatoryMode || store.isSleepDuaDoneToday()) {
                    finish()
                } else {
                    VibrationHelper.strongAlert(this@SleepDuaPopupActivity)
                    Toast.makeText(
                        this@SleepDuaPopupActivity,
                        "🔒 Sob sleep dua pore tick koro, noyto 'Set New Time' diye porer somoy fix koro!",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        })

        val boxes = listOf(cb0, cb1, cb2, cb3)
        boxes.forEachIndexed { idx, cb ->
            cb.isChecked = store.getSleepDuaCheck(idx)
            cb.setOnCheckedChangeListener { _, chk ->
                store.setSleepDuaCheck(idx, chk)
                if (chk) VibrationHelper.tap(this)
                refreshButton()
            }
        }

        btnDone.setOnClickListener {
            if (!store.areAllSleepDuasCheckedToday()) {
                VibrationHelper.strongAlert(this)
                Toast.makeText(this, "⏳ Age sob 4-te Sunnah Dua pore tick koro!", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            store.markSleepDuaDoneToday()
            VibrationHelper.success(this)
            Toast.makeText(this, "🤲 Shab-ba-khair Aman! Phone rekhe ghumiye poro.", Toast.LENGTH_LONG).show()
            finish()
        }

        findViewById<Button>(R.id.btnSleepDuaReschedule).setOnClickListener {
            showRescheduleDialog()
        }

        refreshButton()
    }

    override fun onResume() {
        super.onResume()
        isVisible = true
    }

    override fun onPause() {
        isVisible = false
        super.onPause()
    }

    private fun refreshButton() {
        val cnt = listOf(0, 1, 2, 3).count { store.getSleepDuaCheck(it) }
        if (cnt == 4) {
            btnDone.setBackgroundResource(R.drawable.bg_btn_emerald)
            btnDone.text = "🤲 SOB DUA PORECHI — EKHON GHUMATE JACCHI ✓"
        } else {
            btnDone.setBackgroundResource(R.drawable.bg_btn_surface)
            btnDone.text = "🔒 Tick All 4 Duas to Finish ($cnt / 4)"
        }
    }

    private fun showRescheduleDialog() {
        val options = arrayOf(
            "⏰ +15 Minutes por korbo",
            "⏰ +30 Minutes por korbo",
            "⏰ +1 Hour por korbo",
            "🕒 Custom Exact Time Pick Koro..."
        )
        AlertDialog.Builder(this)
            .setTitle("⏰ Pore Ghumabe? Set New Time")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> applySnooze(System.currentTimeMillis() + 15L * 60_000L)
                    1 -> applySnooze(System.currentTimeMillis() + 30L * 60_000L)
                    2 -> applySnooze(System.currentTimeMillis() + 60L * 60_000L)
                    3 -> {
                        val cal = Calendar.getInstance()
                        TimePickerDialog(this, { _, hr, min ->
                            val target = Calendar.getInstance().apply {
                                set(Calendar.HOUR_OF_DAY, hr)
                                set(Calendar.MINUTE, min)
                                set(Calendar.SECOND, 0)
                            }
                            if (target.timeInMillis <= System.currentTimeMillis() + 60_000L) {
                                target.add(Calendar.DAY_OF_YEAR, 1)
                            }
                            applySnooze(target.timeInMillis)
                        }, cal.get(Calendar.HOUR_OF_DAY), (cal.get(Calendar.MINUTE) + 20) % 60, false).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun applySnooze(targetTs: Long) {
        store.setSleepDuaSnoozeUntil(targetTs)
        val label = SimpleDateFormat("hh:mm a", Locale.US).format(Date(targetTs))
        VibrationHelper.tap(this)
        Toast.makeText(this, "⏰ Sleep Dua set to $label! Oi somoy abar popup ashbe.", Toast.LENGTH_LONG).show()
        finish()
    }
}
