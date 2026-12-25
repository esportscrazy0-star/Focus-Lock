package com.personal.transformos

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class DreamPopupActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_dream_popup)

        // Immediate strong alarm vibration when Dream / Maa-er Sopno pop-up opens
        VibrationHelper.strongAlert(this)

        val store = TransformStore(this)
        val slot = intent.getStringExtra("slot") ?: "DREAM & TARGET CHECK"
        findViewById<TextView>(R.id.tvDreamSlot).text = "🔥 $slot • DAY ${store.getChallengeDay()}/180"
        findViewById<TextView>(R.id.tvDreamMessage).text = store.getDreamPopupMessage()
        val cPlan = store.getTodayContentPlan()
        val cStatus = when (store.getContentDayStatus(cPlan.dayKey)) {
            "DONE" -> "✅ DONE"
            "MISSED" -> "❌ MISSED"
            else -> "⏳ PENDING"
        }
        findViewById<TextView>(R.id.tvDreamVideoStatus).text =
            "🎬 Today (${cPlan.dayKey} • ${cPlan.uploadTimeIst}): ${cPlan.title} [$cStatus] • Week ${store.getWeeklyContentDoneCount()}/7"
        findViewById<TextView>(R.id.tvDreamAstagStatus).text =
            "📿 Astagfirullah Today: ${store.getAstagToday()} / 1000"
        findViewById<Button>(R.id.btnDreamLockIn).setOnClickListener {
            VibrationHelper.success(this)
            finish()
        }
    }
}
