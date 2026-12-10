package com.personal.transformos

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class WaterAlertActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private val vibPulse = object : Runnable {
        override fun run() {
            VibrationHelper.waterPulse(this@WaterAlertActivity)
            handler.postDelayed(this, 3500L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_water_alert)
        val store = TransformStore(this)

        val drunk = store.getWaterGlassesToday()
        val total = store.getWaterTargetGlasses()
        val targetL = String.format("%.1f", store.getWaterTargetMl() / 1000.0)
        val drunkL = String.format("%.2f", store.getWaterMlToday() / 1000.0)

        findViewById<TextView>(R.id.tvWaterGlassBig).text = "GLASS ${drunk + 1} / $total"
        findViewById<TextView>(R.id.tvWaterSub).text = "Today: ${drunkL}L / ${targetL}L  •  Drink 1 Glass (250ml) Now!"
        findViewById<ProgressBar>(R.id.pbWaterPopup).progress = store.getWaterProgressPct()

        handler.post(vibPulse)

        findViewById<Button>(R.id.btnWaterDrank).setOnClickListener {
            handler.removeCallbacks(vibPulse)
            store.addWaterGlass(1)
            VibrationHelper.success(this)
            Toast.makeText(this, "💧 +250ml Logged! (${store.getWaterGlassesToday()}/$total glasses)", Toast.LENGTH_SHORT).show()
            finish()
        }
        findViewById<Button>(R.id.btnWaterSnooze).setOnClickListener {
            handler.removeCallbacks(vibPulse)
            // Snooze 15 minutes
            store.setLastWaterAlertTs(System.currentTimeMillis() - (store.getWaterIntervalMin() - 15).coerceAtLeast(0) * 60_000L)
            finish()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(vibPulse)
        super.onDestroy()
    }
}
