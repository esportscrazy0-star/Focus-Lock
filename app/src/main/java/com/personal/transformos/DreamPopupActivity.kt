package com.personal.transformos

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class DreamPopupActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dream_popup)
        val store = TransformStore(this)
        val slot = intent.getStringExtra("slot") ?: "DREAM & TARGET CHECK"
        findViewById<TextView>(R.id.tvDreamSlot).text = "🔥 $slot • DAY ${store.getChallengeDay()}/180"
        findViewById<TextView>(R.id.tvDreamMessage).text = store.getDreamPopupMessage()
        findViewById<TextView>(R.id.tvDreamVideoStatus).text =
            "🎬 Weekly Video Target: Long ${store.getWeeklyLongDone()}/${store.getWeeklyLongTarget()}  •  Short ${store.getWeeklyShortDone()}/${store.getWeeklyShortTarget()}"
        findViewById<TextView>(R.id.tvDreamAstagStatus).text =
            "📿 Astagfirullah Today: ${store.getAstagToday()} / 1000"
        findViewById<Button>(R.id.btnDreamLockIn).setOnClickListener {
            VibrationHelper.success(this)
            finish()
        }
    }
}
