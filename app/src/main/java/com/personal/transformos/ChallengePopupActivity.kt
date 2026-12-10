package com.personal.transformos

import android.os.Bundle
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class ChallengePopupActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_challenge_popup)
        val store = TransformStore(this)
        VibrationHelper.strongAlert(this)

        val slot = intent.getStringExtra("slot") ?: "6-MONTH TRANSFORMATION CHECK"
        val day = store.getChallengeDay()
        val daily = store.getDailyProgressPct()
        val sixM = store.getSixMonthProgressPct()

        findViewById<TextView>(R.id.tvPopupSlot).text = "⚡ $slot"
        findViewById<TextView>(R.id.tvPopupDay).text = "DAY $day OF 180"
        findViewById<TextView>(R.id.tvPopupStats).text =
            "Today's Routine: $daily%  •  6-Month Power: $sixM%\nWater: ${store.getWaterGlassesToday()}/${store.getWaterTargetGlasses()} glasses  •  Insta: ${store.getInstaUsedMin()}/${store.getInstaDailyLimitMin()}m"
        findViewById<ProgressBar>(R.id.pbPopupSixM).progress = sixM
        findViewById<Button>(R.id.btnPopupLockIn).setOnClickListener {
            VibrationHelper.success(this)
            finish()
        }
    }
}
