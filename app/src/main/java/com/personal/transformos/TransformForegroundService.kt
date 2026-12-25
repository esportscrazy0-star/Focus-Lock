package com.personal.transformos

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.PowerManager
import android.os.Process
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class TransformForegroundService : Service() {

    private lateinit var store: TransformStore
    private val handler = Handler(Looper.getMainLooper())
    private var pillView: TextView? = null

    companion object {
        const val CHANNEL_ID = "transform_os_6m_channel"
        const val ALERT_CHANNEL_ID = "transform_os_alerts_high"
        const val NOTIF_ID = 8001
        const val ACTION_ADD_WATER = "com.personal.transformos.ACTION_ADD_WATER"
        const val ACTION_REFRESH_HUD = "com.personal.transformos.ACTION_REFRESH_HUD"
        const val ACTION_ALARM_TICK = "com.personal.transformos.ACTION_ALARM_TICK"
        const val IDEA_CHANNEL_ID = "transform_os_idea_sparks"
        const val IDEA_NOTIF_ID = 9450
        const val ACTION_TEST_IDEA_ALERT = "com.personal.transformos.ACTION_TEST_IDEA_ALERT"
        const val ACTION_IDEA_NEXT = "com.personal.transformos.ACTION_IDEA_NEXT"
        const val ACTION_IDEA_DONE = "com.personal.transformos.ACTION_IDEA_DONE"
    }

    private var lastUsageKickTs = 0L
    private var lastUsagePkg = ""
    private var lastInstaTickMs = 0L
    private var lastInstaSyncMs = 0L

    private val ticker = object : Runnable {
        override fun run() {
            try {
                checkAllSchedules()
                refreshAllTimeHud()
            } catch (_: Exception) {}
            handler.postDelayed(this, 20_000L)
        }
    }

    // ENGINE 2: UsageStatsManager 1.5-sec Watchdog (Works even if Samsung freezes Accessibility!)
    private val usageEnforcer = object : Runnable {
        override fun run() {
            try {
                if (::store.isInitialized && hasUsageAccess()) {
                    val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                    if (pm?.isInteractive != false) {
                        val fgPkg = queryForegroundAppUsage()
                        if (fgPkg.isNotBlank() && fgPkg != packageName) {
                            enforceViaUsageEngine(fgPkg)
                        }
                    }
                }
            } catch (_: Exception) {}
            val pollMs = if (isAccessibilityRunning()) 1200L else 600L
            handler.postDelayed(this, pollMs)
        }
    }

    private fun hasUsageAccess(): Boolean {
        return try {
            val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) { false }
    }

    private fun queryForegroundAppUsage(): String {
        return try {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - 60_000L, now)
            val ev = UsageEvents.Event()
            var latest = ""
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                if (ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED || ev.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                    val p = ev.packageName ?: ""
                    if (p.isNotBlank() && p != "com.android.systemui" && !p.contains("inputmethod") && !p.contains("honeyboard")) {
                        latest = p
                    }
                }
            }
            if (latest.isNotBlank()) lastUsagePkg = latest
            lastUsagePkg
        } catch (_: Exception) { "" }
    }

    private fun syncExactDailyInstaUsage(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastInstaSyncMs < 5_000L) return
        lastInstaSyncMs = now
        try {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startOfDay = cal.timeInMillis
            val events = usm.queryEvents(startOfDay, now) ?: return
            val ev = UsageEvents.Event()
            var totalMs = 0L
            var sessionStart = 0L
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                val p = ev.packageName ?: continue
                if (!store.isInstagramPkg(p)) continue
                @Suppress("DEPRECATION")
                when (ev.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED, UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                        if (sessionStart == 0L) sessionStart = ev.timeStamp
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                        if (sessionStart > 0L && ev.timeStamp >= sessionStart) {
                            totalMs += (ev.timeStamp - sessionStart)
                        }
                        sessionStart = 0L
                    }
                }
            }
            if (sessionStart > 0L && now >= sessionStart) {
                totalMs += (now - sessionStart)
            }
            val exactSec = (totalMs / 1000L).toInt()
            if (exactSec > 0) store.syncInstaUsedSec(exactSec)
        } catch (_: Exception) {}
    }

    private fun isPrivateDnsDisabledFg(): Boolean {
        return try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && cm != null) {
                val lp = cm.getLinkProperties(cm.activeNetwork)
                val dnsHost = (lp?.privateDnsServerName ?: "").lowercase()
                if (lp?.isPrivateDnsActive == true && (dnsHost.contains("cloudflare") || dnsHost.contains("adguard"))) {
                    return false
                }
            }
            val mode = android.provider.Settings.Global.getString(contentResolver, "private_dns_mode")?.lowercase() ?: ""
            val host = android.provider.Settings.Global.getString(contentResolver, "private_dns_specifier")?.lowercase() ?: ""
            if (mode == "hostname" && (host.contains("cloudflare") || host.contains("adguard"))) return false
            true
        } catch (_: Exception) {
            true
        }
    }

    private fun isWebOrSearchPkg(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p.contains("chrome") || p.contains("browser") || p.contains("firefox") || p.contains("opera") ||
            p.contains("brave") || p.contains("emmx") || p.contains("duckduckgo") || p.contains("ucmobile") ||
            p.contains("googlequicksearchbox") || p.contains("reddit") || p.contains("twitter") || p.contains("telegram")
    }

    private fun enforceViaUsageEngine(pkg: String) {
        if (TransformStore.ESSENTIAL_PACKAGES.contains(pkg) || pkg.contains("launcher") || pkg.contains("inputmethod")) return

        if (!store.isInOtaUpdateWindow() && !pkg.lowercase().contains("settings") && !isAnyMandatoryPopupOpen()) {
            val mandatoryIntent = getActiveMandatoryPopupIntent()
            if (mandatoryIntent != null) {
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastUsageKickTs >= 4000L) {
                    lastUsageKickTs = nowMs
                    try { startActivity(mandatoryIntent) } catch (_: Exception) {}
                }
                return
            }
        }

        val isInsta = store.isInstagramPkg(pkg)
        val isBlocked = store.getBlockedApps().contains(pkg)

        if (isWebOrSearchPkg(pkg) || (isInsta && isBlocked)) {
            if (!isAccessibilityRunning()) {
                kickViaUsageEngine(pkg, null, "ACCESSIBILITY SHIELD OFF! Turn it back ON in Transformation OS.")
                return
            }
            if (!Settings.canDrawOverlays(this)) {
                kickViaUsageEngine(pkg, null, "OVERLAY SHIELD OFF! Turn 'Display over other apps' back ON.")
                return
            }
            if ((store.isDnsGuardLocked() || store.wasDeviceAdminEverEnabled()) && !isDeviceAdminRunning()) {
                kickViaUsageEngine(pkg, null, "DEVICE ADMIN OFF! Shield tab -> FIX BLOCKER -> Enable Device Admin.")
                return
            }
        }

        if (store.isDnsGuardLocked() && isWebOrSearchPkg(pkg) && isPrivateDnsDisabledFg()) {
            kickViaUsageEngine(pkg, null, "PRIVATE DNS OFF! Turn on family.cloudflare-dns.com")
            return
        }

        if (!isBlocked) return

        if (isInsta) {
            syncExactDailyInstaUsage()
            if (store.isHardcoreActive()) {
                kickViaUsageEngine(pkg, null, "HARDCORE MODE ACTIVE")
                return
            }
            if (store.isInstaEmergencyUnlocked()) return
            if (store.isInstaLockedBefore1PM()) {
                kickViaUsageEngine(pkg, "EMERGENCY_INSTA", "INSTAGRAM LOCKED UNTIL 1:00 PM")
                return
            }
            if (store.isInstaLimitReached()) {
                kickViaUsageEngine(pkg, "EMERGENCY_INSTA", "INSTAGRAM LIMIT REACHED")
                return
            }
            val nowMs = System.currentTimeMillis()
            if (lastInstaTickMs == 0L || nowMs - lastInstaTickMs > 5000L) {
                lastInstaTickMs = nowMs
            } else if (nowMs - lastInstaTickMs >= 1000L) {
                val sec = ((nowMs - lastInstaTickMs) / 1000L).toInt().coerceIn(1, 5)
                store.addInstaUsedSec(sec)
                lastInstaTickMs = nowMs
            }
            return
        }

        if (isBlocked) {
            if (store.isHardcoreActive()) {
                kickViaUsageEngine(pkg, null, "HARDCORE MODE ACTIVE")
            } else if (!store.isAppTempUnlocked(pkg)) {
                kickViaUsageEngine(pkg, "UNLOCK", "APP LOCKED BY TRANSFORMATION OS")
            }
        }
    }

    private fun kickViaUsageEngine(pkg: String, gateMode: String?, toastMsg: String) {
        val now = System.currentTimeMillis()
        if (now - lastUsageKickTs < 800L) return
        lastUsageKickTs = now
        lastUsagePkg = ""
        VibrationHelper.strongAlert(this)
        try {
            if (gateMode != null) {
                val i = Intent(this, UnlockGateActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or Intent.FLAG_ACTIVITY_NO_HISTORY)
                    putExtra("mode", gateMode)
                    putExtra("target_pkg", pkg)
                }
                startActivity(i)
            } else {
                val home = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(home)
                handler.post { Toast.makeText(this, "🛡 $toastMsg", Toast.LENGTH_SHORT).show() }
            }
        } catch (_: Exception) {}
    }

    override fun onCreate() {
        super.onCreate()
        store = TransformStore(this)
        TransformDeviceAdminReceiver.enforceDeviceOwnerLockIfAvailable(this)
        val mgr = getSystemService(NotificationManager::class.java)
        mgr.createNotificationChannel(NotificationChannel(CHANNEL_ID, "6-Month Transformation OS", NotificationManager.IMPORTANCE_LOW))
        val alertCh = NotificationChannel(ALERT_CHANNEL_ID, "Water, Challenge & Media Pop-Ups", NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        mgr.createNotificationChannel(alertCh)
        val ideaCh = NotificationChannel(IDEA_CHANNEL_ID, "Idea Vault Smart Sparks", NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        mgr.createNotificationChannel(ideaCh)

        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        handler.post(ticker)
        handler.postDelayed(usageEnforcer, 450L)
        updateFloatingPill()
        scheduleNextDozeAlarm(60_000L)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!::store.isInitialized) store = TransformStore(this)
        when (intent?.action) {
            ACTION_ADD_WATER -> {
                store.addWaterGlass(1)
                store.setLastWaterAlertTs(System.currentTimeMillis())
                VibrationHelper.tap(this)
                Toast.makeText(this, "💧 +1 Glass (${store.getWaterGlassesToday()}/${store.getWaterTargetGlasses()})", Toast.LENGTH_SHORT).show()
                refreshAllTimeHud()
            }
            ACTION_REFRESH_HUD -> {
                refreshAllTimeHud()
            }
            ACTION_ALARM_TICK -> {
                try {
                    checkAllSchedules()
                    refreshAllTimeHud()
                } catch (_: Exception) {}
                scheduleNextDozeAlarm(60_000L)
            }
            ACTION_TEST_IDEA_ALERT -> {
                val specificId = intent.getStringExtra("specific_idea_id") ?: ""
                fireIdeaSparkNotification(excludeId = "", specificId = specificId, isManual = true)
            }
            ACTION_IDEA_NEXT -> {
                val prevId = intent.getStringExtra("idea_id") ?: ""
                fireIdeaSparkNotification(excludeId = prevId, specificId = "", isManual = true)
            }
            ACTION_IDEA_DONE -> {
                val doneId = intent.getStringExtra("idea_id") ?: ""
                if (doneId.isNotBlank()) {
                    store.markIdeaDone(doneId)
                    VibrationHelper.success(this)
                    try { getSystemService(NotificationManager::class.java).cancel(IDEA_NOTIF_ID) } catch (_: Exception) {}
                    Toast.makeText(this, "✅ Idea marked DONE! Great execution!", Toast.LENGTH_SHORT).show()
                }
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Realme UI / Recents clear protection: immediately schedule 500ms restart so Floating Pill & Blocker stay alive!
        scheduleNextDozeAlarm(300L)
        super.onTaskRemoved(rootIntent)
    }

    private fun scheduleNextDozeAlarm(delayMs: Long) {
        try {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val i = Intent(this, ExactAlarmReceiver::class.java).apply { action = ACTION_ALARM_TICK }
            val pi = PendingIntent.getBroadcast(this, 8801, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val triggerAt = System.currentTimeMillis() + delayMs
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                }
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        handler.removeCallbacks(usageEnforcer)
        removeFloatingPill()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun refreshAllTimeHud() {
        try {
            val mgr = getSystemService(NotificationManager::class.java)
            mgr.notify(NOTIF_ID, buildNotification())
        } catch (_: Exception) {}
        TransformWidgetProvider.updateAll(this)
        updateFloatingPill()
    }

    // ── PLAN 2: Dynamic Status Bar Number Icon (e.g. "D1" or "60%") ──────────
    private fun createStatusBarNumberIcon(label: String): IconCompat {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = if (label.length <= 2) 44f else if (label.length == 3) 34f else 28f
        }
        val fm = paint.fontMetrics
        val y = (size / 2f) - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, size / 2f, y, paint)
        return IconCompat.createWithBitmap(bmp)
    }

    private fun buildNotification(): Notification {
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val addWaterIntent = Intent(this, TransformForegroundService::class.java).apply { action = ACTION_ADD_WATER }
        val addWaterPi = PendingIntent.getService(this, 102, addWaterIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val panicIntent = Intent(this, UrgePanicActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("mode", "PANIC")
        }
        val panicPi = PendingIntent.getActivity(this, 103, panicIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val day = store.getChallengeDay()
        val cleanDays = store.getNoFapStreakDays()
        val pct = store.getDailyProgressPct()
        val instaState = when { !store.isAnyInstaBlocked() -> "Unblocked"; store.isInstaLockedBefore1PM() -> "Locked <1PM"; else -> "${store.getInstaUsedMin()}/${store.getInstaDailyLimitMin()}m" }
        val iconLabel = if (store.getStatusBarIconMode() == "PCT") "$pct%" else "D$day"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(createStatusBarNumberIcon(iconLabel))
            .setContentTitle("Day $day/180 • 🔥 Clean $cleanDays/30")
            .setContentText("Today $pct% • 💧 ${store.getWaterGlassesToday()}/${store.getWaterTargetGlasses()} • Insta $instaState")
            .setContentIntent(pi)
            .addAction(android.R.drawable.ic_input_add, "+1 Glass 💧", addWaterPi)
            .addAction(android.R.drawable.ic_dialog_alert, "🚨 URGE PANIC", panicPi)
            .setOngoing(true)
            .build()
    }

    // ── PLAN 1: Touch-Through Floating Top "Dynamic Pill" ────────────────────
    private fun updateFloatingPill() {
        if (!store.isFloatingPillEnabled() || !Settings.canDrawOverlays(this)) {
            removeFloatingPill()
            return
        }
        val day = store.getChallengeDay()
        val pct = store.getDailyProgressPct()
        val wDone = store.getWaterGlassesToday()
        val wTot = store.getWaterTargetGlasses()
        val cleanDays = store.getNoFapStreakDays()
        val pillText = "⚡ D$day • 🔥C$cleanDays/30 • $pct% • 💧$wDone/$wTot"

        handler.post {
            try {
                if (pillView == null) {
                    val wm = getSystemService(WINDOW_SERVICE) as WindowManager
                    val bg = GradientDrawable().apply {
                        setColor(Color.parseColor("#CC070B14"))
                        cornerRadius = 40f
                        setStroke(2, Color.parseColor("#99F59E0B"))
                    }
                    val tv = TextView(this).apply {
                        text = pillText
                        setTextColor(Color.parseColor("#F8FAFC"))
                        textSize = 11f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        background = bg
                        setPadding(24, 6, 24, 6)
                    }
                    val params = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                        y = 84
                    }
                    wm.addView(tv, params)
                    pillView = tv
                } else {
                    pillView?.text = pillText
                }
            } catch (_: Exception) {}
        }
    }

    private fun removeFloatingPill() {
        val v = pillView ?: return
        pillView = null
        handler.post {
            try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(v) } catch (_: Exception) {}
        }
    }

    private fun fireReliablePopup(intent: Intent, notifId: Int, title: String, body: String) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or Intent.FLAG_ACTIVITY_NO_HISTORY)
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

    private fun isWithinWindow(targetHHMM: String, windowMin: Int = 5): Boolean {
        val parts = targetHHMM.split(":")
        if (parts.size != 2) return false
        val th = parts[0].toIntOrNull() ?: return false
        val tm = parts[1].toIntOrNull() ?: return false
        val targetTotal = th * 60 + tm
        val cal = Calendar.getInstance()
        val nowTotal = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return nowTotal in targetTotal..(targetTotal + windowMin)
    }

    private fun isAnyMandatoryPopupOpen(): Boolean =
        NightRitualPopupActivity.isVisible ||
            MorningDuaPopupActivity.isVisible ||
            SleepDuaPopupActivity.isVisible ||
            UrgePanicActivity.isVisible

    private fun getActiveMandatoryPopupIntent(): Intent? {
        val cls = when {
            store.isNightRitualMandatoryWindow() -> NightRitualPopupActivity::class.java
            store.isSleepDuaMandatoryNow() -> SleepDuaPopupActivity::class.java
            store.isMorningDuaMandatoryNow() -> MorningDuaPopupActivity::class.java
            else -> null
        } ?: return null
        return Intent(this, cls).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("mandatory", true)
        }
    }

    private fun isDeviceAdminRunning(): Boolean {
        return try {
            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
            dpm.isAdminActive(ComponentName(this, TransformDeviceAdminReceiver::class.java))
        } catch (_: Exception) { false }
    }

    private fun isAccessibilityRunning(): Boolean {
        return try {
            val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
            enabled.contains(packageName)
        } catch (_: Exception) { false }
    }

    private fun checkAllSchedules() {
        // 0. DAILY SILENT AUTO-BACKUP (1x/day -> Downloads/TransformationOS_AutoBackup_Latest.json)
        try { BackupManager.runDailyAutoBackupIfNeeded(this) } catch (_: Exception) {}
        val nowHM = SimpleDateFormat("HH:mm", Locale.US).format(Date())

        // 1. MANDATORY 6-MONTH CHALLENGE POP-UP AT 10:00 AM & 6:00 PM EVERY DAY!
        if (store.isChallengePopupEnabled()) {
            if (isWithinWindow("10:00", 5) && !store.hasTriggerFired("challenge_1000")) {
                store.markTriggerFired("challenge_1000")
                VibrationHelper.strongAlert(this)
                val i = Intent(this, ChallengePopupActivity::class.java).putExtra("slot", "10:00 AM MORNING CHECK")
                fireReliablePopup(i, 9001, "⚡ 6-Month Challenge (10:00 AM)", "Day ${store.getChallengeDay()}/180 — Tap to Lock In!")
                return
            }
            if (isWithinWindow("18:00", 5) && !store.hasTriggerFired("challenge_1800")) {
                store.markTriggerFired("challenge_1800")
                VibrationHelper.strongAlert(this)
                val i = Intent(this, ChallengePopupActivity::class.java).putExtra("slot", "6:00 PM EVENING CHECK")
                fireReliablePopup(i, 9002, "⚡ 6-Month Challenge (6:00 PM)", "Day ${store.getChallengeDay()}/180 — Evening Review!")
                return
            }
        }

        // 1B. 6-TIME CUSTOM MAA-ER KOSTO / DREAM / VIDEO TARGET POP-UPS!
        if (store.isDreamPopupsEnabled()) {
            val dTimes = store.getDreamPopupTimes()
            dTimes.forEachIndexed { idx, tStr ->
                val tag = "dream_slot_${idx}_$tStr"
                if (isWithinWindow(tStr, 5) && !store.hasTriggerFired(tag)) {
                    store.markTriggerFired(tag)
                    VibrationHelper.strongAlert(this)
                    val i = Intent(this, DreamPopupActivity::class.java).putExtra("slot", "DREAM CHECK #${idx + 1} ($tStr)")
                    fireReliablePopup(i, 9200 + idx, "💔 Aman — Maa-er Kosto & Video Target ($tStr)", store.getDreamPopupMessage().take(95))
                    return
                }
            }
        }

        // 1C. MANDATORY POPUPS ENFORCER (Priority: 11PM Night Ritual > Sleep Dua > Morning Dua + 1K Astag + Tasbih)
        if (!store.isInOtaUpdateWindow() && !isAnyMandatoryPopupOpen()) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isInteractive != false) {
                if (store.isNightRitualMandatoryWindow()) {
                    val i = Intent(this, NightRitualPopupActivity::class.java).putExtra("mandatory", true)
                    fireReliablePopup(
                        i,
                        9350,
                        "🌙 11:00 PM Night Ritual (Mandatory)",
                        "Step 1: Clean 30d → Step 2: Content Upload Check → Step 3: Money → Step 4: Routine!"
                    )
                    return
                }
                if (store.isSleepDuaMandatoryNow()) {
                    val i = Intent(this, SleepDuaPopupActivity::class.java).putExtra("mandatory", true)
                    fireReliablePopup(
                        i,
                        9360,
                        "🌙 Mandatory Sleep Dua — Ghumanor Age Poro",
                        "Sob 4-te Sunnah Dua poro (ba kaj thakle Set New Time koro)!"
                    )
                    return
                }
                if (store.isMorningDuaMandatoryNow()) {
                    val i = Intent(this, MorningDuaPopupActivity::class.java).putExtra("mandatory", true)
                    fireReliablePopup(
                        i,
                        9365,
                        "🌅 Morning Wake-Up Dua + Tasbih + 1K Astag",
                        "Ghum theke uthar dua, Tasbih ar 1000x Astagfirullah complete koro (ba Set New Time)!"
                    )
                    return
                }
            }
        }

        // 1E. 🔥 30-DAY CLEAN CHALLENGE HIGH-RISK GUARD ALERTS (Morning Pledge + Night Danger Guard)
        if (store.isNoFapGuardEnabled()) {
            val gTimes = store.getNoFapGuardTimes()
            gTimes.forEachIndexed { idx, tStr ->
                val tag = "nofap_guard_${idx}_$tStr"
                if (isWithinWindow(tStr, 5) && !store.hasTriggerFired(tag)) {
                    store.markTriggerFired(tag)
                    VibrationHelper.strongAlert(this)
                    val d = store.getNoFapStreakDays()
                    val i = Intent(this, UrgePanicActivity::class.java).apply {
                        putExtra("mode", "GUARD")
                        putExtra("slot", "GUARD CHECK ($tStr)")
                    }
                    fireReliablePopup(
                        i,
                        9380 + idx,
                        "🔥 30-Day Clean Guard (Day $d/30)",
                        "Danger time alert ($tStr): Jai hoye jak aaj 100% clean thakbe! Urge asle Panic tap koro."
                    )
                    return
                }
            }
        }

        // 1F. 🎬 5:00 PM IST EARLY-SCHEDULE CONTENT MANAGER REMINDER (Rule #1: 1 Hr Early!)
        if (isWithinWindow("17:00", 6) && !store.hasTriggerFired("content_5pm_reminder") && !store.isTodayContentCompleted()) {
            store.markTriggerFired("content_5pm_reminder")
            val plan = store.getTodayContentPlan()
            val rulesLine = store.getStrictRulesForPlan(plan).joinToString("\n")
            val title = if (plan.isUploadDay) {
                "🎬 5:00 PM IST — Schedule Today's Upload (${plan.dayKey})"
            } else {
                "📅 Sunday Content Manager — Research & Scripting"
            }
            val body = "${plan.title} (${plan.uploadTimeIst} • ${plan.platforms})\n\n$rulesLine"
            val openIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("open_tab", 0)
            }
            val openPi = PendingIntent.getActivity(this, 9395, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notif = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_today)
                .setContentTitle(title)
                .setContentText("${plan.title} — Schedule by 5:00 PM IST!")
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setAutoCancel(true)
                .setContentIntent(openPi)
                .build()
            try {
                getSystemService(NotificationManager::class.java).notify(9395, notif)
                VibrationHelper.strongAlert(this)
            } catch (_: Exception) {}
        }

        // 2. CUSTOM MEDIA REMINDER VAULT (Video / Photo / Text at Exact Scheduled Time!)
        for (rem in store.getMediaReminders()) {
            if (!rem.enabled) continue
            val tag = "mrem_${rem.id}_${rem.timeHHMM}"
            if (isWithinWindow(rem.timeHHMM, 5) && !store.hasTriggerFired(tag)) {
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

        // 3. WATER TRACKING FULL-SCREEN POP-UP + VIBRATION (Active Hours Only — Quiet Night!)
        if (store.isWaterAlertsEnabled() && store.isWithinWaterActiveHours() && store.getWaterGlassesToday() < store.getWaterTargetGlasses()) {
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

        // 4. 💡 IDEA VAULT SMART SPARKS (Periodic Auto-Rotating Notification Alerts)
        if (store.isIdeaAlertsEnabled() && store.isWithinIdeaActiveHours()) {
            val activeIdeas = store.getIdeas().filter { it.status != "DONE" && it.title.isNotBlank() }
            if (activeIdeas.isNotEmpty()) {
                val intervalMs = store.getIdeaAlertIntervalMin() * 60_000L
                val lastTs = store.getLastIdeaAlertTs()
                val nowMs = System.currentTimeMillis()
                if (lastTs == 0L) {
                    store.setLastIdeaAlertTs(nowMs)
                } else if (nowMs - lastTs >= intervalMs) {
                    fireIdeaSparkNotification()
                }
            }
        }
    }

    private fun fireIdeaSparkNotification(excludeId: String = "", specificId: String = "", isManual: Boolean = false) {
        val idea = if (specificId.isNotBlank()) {
            store.getIdeas().firstOrNull { it.id == specificId }
        } else {
            store.pickNextIdeaForAlert(excludeId)
        }
        if (idea == null) {
            if (isManual) handler.post { Toast.makeText(this, "💡 Age Mind -> Idea Vault-e ekta active idea save koro!", Toast.LENGTH_SHORT).show() }
            return
        }
        store.setLastIdeaAlertTs(System.currentTimeMillis())

        val catIcon = when (idea.category) {
            "CONTENT" -> "🎬"
            "BUSINESS" -> "💰"
            "DESIGN" -> "🎨"
            "APP" -> "📱"
            else -> "🧠"
        }
        val prioTag = if (idea.priority >= 2) "🔥 " else ""
        val title = "💡 $prioTag[$catIcon ${idea.category}] ${idea.title}"
        val parts = mutableListOf<String>()
        if (idea.details.isNotBlank()) parts.add(idea.details)
        if (idea.nextStep.isNotBlank()) parts.add("▶ Action Plan:\n${idea.nextStep}")
        val body = if (parts.isEmpty()) "Ei idea-ta bhule jeo na — aaj 15 min diye prothom step nao!" else parts.joinToString("\n\n")

        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("open_tab", 3)
        }
        val openPi = PendingIntent.getActivity(this, 9451, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val doneIntent = Intent(this, TransformForegroundService::class.java).apply {
            action = ACTION_IDEA_DONE
            putExtra("idea_id", idea.id)
        }
        val donePi = PendingIntent.getService(this, 9452, doneIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val nextIntent = Intent(this, TransformForegroundService::class.java).apply {
            action = ACTION_IDEA_NEXT
            putExtra("idea_id", idea.id)
        }
        val nextPi = PendingIntent.getService(this, 9453, nextIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val notif = NotificationCompat.Builder(this, IDEA_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.btn_star_big_on)
            .setContentTitle(title)
            .setContentText(body.replace("\n", " "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .addAction(android.R.drawable.checkbox_on_background, "✅ Done", donePi)
            .addAction(android.R.drawable.ic_media_next, "🔄 Next Idea", nextPi)
            .build()

        try {
            getSystemService(NotificationManager::class.java).notify(IDEA_NOTIF_ID, notif)
            VibrationHelper.tap(this)
        } catch (_: Exception) {}
    }
}
