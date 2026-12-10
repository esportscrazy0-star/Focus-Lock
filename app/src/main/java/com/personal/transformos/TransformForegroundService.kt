package com.personal.transformos

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class TransformForegroundService : Service() {

    private lateinit var store: TransformStore
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        const val CHANNEL_ID = "transform_os_6m_channel"
        const val ALERT_CHANNEL_ID = "transform_os_alerts_high"
        const val NOTIF_ID = 8001
    }

    private val ticker = object : Runnable {
        override fun run() {
            try {
                checkAllSchedules()
                val mgr = getSystemService(NotificationManager::class.java)
                mgr.notify(NOTIF_ID, buildNotification())
            } catch (_: Exception) {}
            handler.postDelayed(this, 20_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = TransformStore(this)
        val mgr = getSystemService(NotificationManager::class.java)
        mgr.createNotificationChannel(NotificationChannel(CHANNEL_ID, "6-Month Transformation OS", NotificationManager.IMPORTANCE_LOW))
        val alertCh = NotificationChannel(ALERT_CHANNEL_ID, "Water, Challenge & Media Pop-Ups", NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        mgr.createNotificationChannel(alertCh)

        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        handler.post(ticker)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onDestroy() { handler.removeCallbacks(ticker); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification {
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val instaState = if (store.isInstaLockedBefore1PM()) "Locked <1PM" else "${store.getInstaUsedMin()}/${store.getInstaDailyLimitMin()}m"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("6-Month Transformation • Day ${store.getChallengeDay()}/180")
            .setContentText("Daily ${store.getDailyProgressPct()}% • Water ${store.getWaterGlassesToday()}/${store.getWaterTargetGlasses()} • Insta $instaState")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    private fun fireReliablePopup(intent: Intent, notifId: Int, title: String, body: String) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        val pi = PendingIntent.getActivity(this, notifId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val alertNotif = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()
        try {
            val mgr = getSystemService(NotificationManager::class.java)
            mgr.notify(notifId, alertNotif)
        } catch (_: Exception) {}
        try {
            startActivity(intent)
        } catch (_: Exception) {}
    }

    private fun checkAllSchedules() {
        val nowHM = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)

        // 1. MANDATORY 6-MONTH CHALLENGE POP-UP AT 10:00 AM & 6:00 PM EVERY DAY!
        if (store.isChallengePopupEnabled()) {
            if (nowHM == "10:00" && !store.hasTriggerFired("challenge_1000")) {
                store.markTriggerFired("challenge_1000")
                VibrationHelper.strongAlert(this)
                val i = Intent(this, ChallengePopupActivity::class.java).putExtra("slot", "10:00 AM MORNING CHECK")
                fireReliablePopup(i, 9001, "⚡ 6-Month Challenge (10:00 AM)", "Day ${store.getChallengeDay()}/180 — Tap to Lock In!")
                return
            }
            if (nowHM == "18:00" && !store.hasTriggerFired("challenge_1800")) {
                store.markTriggerFired("challenge_1800")
                VibrationHelper.strongAlert(this)
                val i = Intent(this, ChallengePopupActivity::class.java).putExtra("slot", "6:00 PM EVENING CHECK")
                fireReliablePopup(i, 9002, "⚡ 6-Month Challenge (6:00 PM)", "Day ${store.getChallengeDay()}/180 — Evening Review!")
                return
            }
        }

        // 2. CUSTOM MEDIA REMINDER VAULT (Video / Photo / Text at Exact Scheduled Time!)
        for (rem in store.getMediaReminders()) {
            if (!rem.enabled) continue
            val tag = "mrem_${rem.id}_${rem.timeHHMM}"
            if (rem.timeHHMM == nowHM && !store.hasTriggerFired(tag)) {
                store.markTriggerFired(tag)
                if (!rem.repeatDaily) store.toggleMediaReminder(rem.id, false)
                VibrationHelper.strongAlert(this)
                val i = Intent(this, MediaReminderPopupActivity::class.java).apply {
                    putExtra("title", rem.title)
                    putExtra("note", rem.textNote)
                    putExtra("media_type", rem.mediaType)
                    putExtra("media_uri", rem.mediaUri)
                }
                fireReliablePopup(i, 9100 + (rem.id.hashCode() and 0xFF), "🔔 ${rem.title}", rem.textNote.ifBlank { "Scheduled Media Reminder" })
                return
            }
        }

        // 3. WATER TRACKING FULL-SCREEN POP-UP + VIBRATION (7:00 AM to 10:30 PM, glass-wise interval)
        if (store.isWaterAlertsEnabled() && hour in 7..22 && store.getWaterGlassesToday() < store.getWaterTargetGlasses()) {
            val intervalMs = store.getWaterIntervalMin() * 60_000L
            val lastTs = store.getLastWaterAlertTs()
            val nowMs = System.currentTimeMillis()
            if (lastTs == 0L) {
                store.setLastWaterAlertTs(nowMs)
            } else if (nowMs - lastTs >= intervalMs) {
                store.setLastWaterAlertTs(nowMs)
                VibrationHelper.waterPulse(this)
                val i = Intent(this, WaterAlertActivity::class.java)
                val g = store.getWaterGlassesToday() + 1
                val tot = store.getWaterTargetGlasses()
                fireReliablePopup(i, 9003, "💧 Drink Water — Glass $g/$tot", "Drink 1 glass (${store.getWaterGlassMl()}ml) now!")
            }
        }
    }
}
