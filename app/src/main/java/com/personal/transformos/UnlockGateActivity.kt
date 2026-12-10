package com.personal.transformos

import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale

class UnlockGateActivity : AppCompatActivity() {

    private lateinit var store: TransformStore
    private lateinit var tvTitle: TextView
    private lateinit var tvSub: TextView
    private lateinit var tvAiReply: TextView
    private lateinit var tvTimer: TextView
    private lateinit var etReason: EditText
    private lateinit var btnAsk: Button
    private var mode = "UNLOCK"
    private var targetPkg = ""
    private var targetName = ""
    private var timer: CountDownTimer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_unlock_gate)
        store = TransformStore(this)
        mode = intent.getStringExtra("mode") ?: "UNLOCK"
        targetPkg = intent.getStringExtra("target_pkg") ?: ""
        targetName = intent.getStringExtra("target_name") ?: resolveName(targetPkg)

        tvTitle = findViewById(R.id.tvGateTitle)
        tvSub = findViewById(R.id.tvGateSub)
        tvAiReply = findViewById(R.id.tvGateAiReply)
        tvTimer = findViewById(R.id.tvGateTimer)
        etReason = findViewById(R.id.etGateReason)
        btnAsk = findViewById(R.id.btnGateAsk)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { exitSafely() }
        })

        if (store.isHardcoreActive() && mode != "REMOVE_APP") {
            val rem = ((store.getHardcoreUntil() - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1)
            tvTitle.text = "🔥 HARDCORE MODE ACTIVE"
            tvSub.text = "$targetName locked ($rem min left). Zero bypass possible!"
            etReason.visibility = View.GONE; btnAsk.visibility = View.GONE
        } else if (mode == "EMERGENCY_INSTA") {
            tvTitle.text = "🚨 INSTAGRAM EMERGENCY UNLOCK"
            tvSub.text = "Sotti urgent kajer karon (client/business/emergency) likho. AI approve korle 5 minute-er jonno khulbe."
        } else if (mode == "REMOVE_APP") {
            tvTitle.text = "TURN OFF BLOCKER — $targetName"
            tvSub.text = "Master Blocker theke $targetName remove korte AI-ke sotti karon bojhao."
        } else {
            tvTitle.text = "AI GATEKEEPER — $targetName"
            tvSub.text = "Approve hole 10 minute-er jonno khulbe. Timepass karon reject hobe!"
        }

        findViewById<Button>(R.id.btnGateCancel).setOnClickListener { exitSafely() }
        btnAsk.setOnClickListener {
            val reason = etReason.text.toString().trim()
            btnAsk.isEnabled = false
            tvAiReply.text = "Strict Transformation AI checking your reason..."
            Thread {
                val res = AiGatekeeperEngine.evaluateAppUnlock(mode, targetName, reason, store)
                runOnUiThread {
                    tvAiReply.text = res.reply
                    if (res.approved) {
                        VibrationHelper.success(this)
                        startWaitTimer(res.waitSeconds)
                    } else {
                        VibrationHelper.strongAlert(this)
                        btnAsk.isEnabled = true
                    }
                }
            }.start()
        }
    }

    private fun startWaitTimer(sec: Int) {
        etReason.isEnabled = false
        tvTimer.visibility = View.VISIBLE
        timer?.cancel()
        timer = object : CountDownTimer(sec * 1000L, 1000L) {
            override fun onTick(ms: Long) {
                val s = ms / 1000
                tvTimer.text = String.format(Locale.US, "Hold Focus: %02d:%02d", s / 60, s % 60)
            }
            override fun onFinish() {
                if (mode == "REMOVE_APP") {
                    store.removeBlockedApp(targetPkg)
                    setResult(RESULT_OK)
                    Toast.makeText(this@UnlockGateActivity, "$targetName removed from blocker.", Toast.LENGTH_SHORT).show()
                    finish()
                } else if (mode == "EMERGENCY_INSTA") {
                    store.setInstaEmergencyUnlockUntil(System.currentTimeMillis() + 5 * 60_000L)
                    Toast.makeText(this@UnlockGateActivity, "🚨 Instagram Emergency Unlock: 5 min!", Toast.LENGTH_LONG).show()
                    packageManager.getLaunchIntentForPackage(targetPkg)?.let {
                        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(it)
                    }
                    finish()
                } else {
                    store.setAppTempUnlockUntil(targetPkg, System.currentTimeMillis() + 10 * 60_000L)
                    Toast.makeText(this@UnlockGateActivity, "$targetName unlocked for 10 min.", Toast.LENGTH_LONG).show()
                    packageManager.getLaunchIntentForPackage(targetPkg)?.let {
                        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(it)
                    }
                    finish()
                }
            }
        }.start()
    }

    private fun resolveName(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) { pkg }

    private fun exitSafely() {
        if (mode == "UNLOCK") {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
    }

    override fun onDestroy() { timer?.cancel(); super.onDestroy() }
}
