package com.personal.transformos

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class TransformAccessibilityService : AccessibilityService() {

    private lateinit var store: TransformStore
    private val handler = Handler(Looper.getMainLooper())
    private var lastKickTs = 0L
    private var overlayView: View? = null
    @Volatile private var lastForegroundPkg: String = ""

    private val browserPackages = setOf(
        "com.android.chrome", "com.brave.browser", "org.mozilla.firefox",
        "com.microsoft.emmx", "com.opera.browser", "com.opera.mini.native",
        "com.sec.android.app.sbrowser", "com.duckduckgo.mobile.android",
        "com.UCMobile.intl", "com.mi.globalbrowser", "com.heytap.browser"
    )

    private val adultKeywords = listOf(
        "pornhub", "xvideos", "xnxx", "xhamster", "redtube", "youporn",
        "spankbang", "brazzers", "chaturbate", "onlyfans", "eporner",
        "hqporner", "beeg.com", "tube8", "tnaflix", "porn.com", "sex.com",
        "xxxvideo", "xxxvideos", "desi sex", "desisex", "antarvasna",
        "freesex", "livejasmin", "stripchat", "hentaihaven", "nhentai",
        "rule34", "porntrex", "daftsex", "txxx", "vporn", "fuq.com",
        "ixxx", "thumbzilla", "drtuber", "sunporno", "porndoe",
        "watch porn", "free porn", "hd porn", "indian porn", "bengali sex",
        "mms leak", "nude video", "hot xxx", "sexy video xxx"
    )

    private val settingsPackages = setOf(
        "com.android.settings", "com.google.android.packageinstaller",
        "com.android.packageinstaller", "com.miui.securitycenter",
        "com.coloros.safecenter", "com.oplus.safecenter"
    )

    private fun isIgnoredPkg(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return true
        return pkg == packageName || pkg == "com.android.systemui" || pkg.contains("inputmethod") || pkg.contains("honeyboard")
    }

    /**
     * Finds the true foreground application package, ignoring our own Floating Top Pill overlay
     * and SystemUI/Keyboard windows (critical on Samsung OneUI & Android 13/14).
     */
    private fun detectForegroundAppPkg(eventPkg: String? = null): String {
        try {
            val winList = windows
            if (!winList.isNullOrEmpty()) {
                // First pass: active TYPE_APPLICATION window (most accurate on Samsung/OneUI)
                for (w in winList) {
                    if (w.type == AccessibilityWindowInfo.TYPE_APPLICATION && w.isActive) {
                        val p = w.root?.packageName?.toString()
                        if (!isIgnoredPkg(p)) return p!!
                    }
                }
                // Second pass: any non-ignored TYPE_APPLICATION window
                for (w in winList) {
                    if (w.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                        val p = w.root?.packageName?.toString()
                        if (!isIgnoredPkg(p)) return p!!
                    }
                }
            }
        } catch (_: Exception) {}

        val rootPkg = try { rootInActiveWindow?.packageName?.toString() } catch (_: Exception) { null }
        if (!isIgnoredPkg(rootPkg)) return rootPkg!!
        if (!isIgnoredPkg(eventPkg)) return eventPkg!!
        if (!isIgnoredPkg(lastForegroundPkg)) return lastForegroundPkg
        return ""
    }

    // 2-Second Reliable Watchdog: tracks Instagram seconds & enforces lock even if overlay is active!
    private val watchdog = object : Runnable {
        override fun run() {
            try {
                if (::store.isInitialized) {
                    val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                    val screenOn = pm?.isInteractive ?: true
                    if (screenOn) {
                        val activePkg = detectForegroundAppPkg()
                        if (activePkg.isNotBlank()) {
                            lastForegroundPkg = activePkg
                            if (store.isInstagramPkg(activePkg)) {
                                if (!store.isHardcoreActive() && !store.isInstaLockedBefore1PM() && !store.isInstaLimitReached()) {
                                    store.addInstaUsedSec(2)
                                }
                            }
                            enforcePackage(activePkg)
                        }
                    }
                }
            } catch (_: Exception) {}
            handler.postDelayed(this, 2000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        store = TransformStore(this)
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, 2000L)
    }

    override fun onDestroy() {
        handler.removeCallbacks(watchdog)
        removeOverlay()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!::store.isInitialized) store = TransformStore(this)
        val evPkg = event.packageName?.toString()
        if (!isIgnoredPkg(evPkg)) {
            lastForegroundPkg = evPkg!!
        }

        val pkg = detectForegroundAppPkg(evPkg)
        if (pkg.isBlank()) return
        enforcePackage(pkg)
    }

    private fun enforcePackage(pkg: String) {
        // 1. PERMANENT PORN BLOCKER (No OFF switch ever!)
        if (browserPackages.contains(pkg)) {
            val root = rootInActiveWindow
            if (root != null && hasAdultContent(root, 0)) {
                store.incPornBlocks()
                VibrationHelper.strongAlert(this)
                kickHome("Permanent Porn Blocker: Adult content blocked!")
                return
            }
        }

        // 2. SETTINGS BUG FIXED: Normal Settings stays OPEN! Only tamper/uninstall of THIS app is blocked!
        if (settingsPackages.contains(pkg)) {
            val root = rootInActiveWindow
            if (root != null && isTamperingWithThisApp(root)) {
                VibrationHelper.strongAlert(this)
                kickHome("Transformation OS Anti-Uninstall Guard Active!")
            }
            return
        }

        if (TransformStore.ESSENTIAL_PACKAGES.contains(pkg) || pkg.contains("launcher") || pkg.contains("inputmethod")) return

        val blockedApps = store.getBlockedApps()

        // 3. INSTAGRAM PERMANENT 1:00 PM LOCK + 45m/60m DAILY CAP + EMERGENCY AI UNLOCK
        if (store.isInstagramPkg(pkg)) {
            if (store.isHardcoreActive()) {
                triggerShield(pkg, "HARDCORE MODE ACTIVE", "Zero bypass until Hardcore timer finishes!", gateMode = null)
                return
            }
            if (store.isInstaEmergencyUnlocked()) {
                return
            }
            if (store.isInstaLockedBefore1PM()) {
                triggerShield(
                    pkg,
                    "INSTAGRAM LOCKED UNTIL 1:00 PM",
                    "Permanent Rule: Dupur 1:00 PM-er age Instagram khulbe na (unchangeable).\nEmergency kaj thakle AI Gatekeeper diye 5-min Emergency Unlock nao.",
                    gateMode = "EMERGENCY_INSTA"
                )
                return
            }
            if (store.isInstaLimitReached()) {
                val lim = store.getInstaDailyLimitMin()
                triggerShield(
                    pkg,
                    "INSTAGRAM LIMIT REACHED ($lim/$lim min)",
                    "Aajker Instagram quota shesh! Kaal 1:00 PM-er por abar khulbe.\nSotti emergency thakle AI Gatekeeper diye 5-min Emergency Unlock nao.",
                    gateMode = "EMERGENCY_INSTA"
                )
                return
            }
            return
        }

        // 4. MASTER APP BLOCKER (Social Media & Selected Apps) + HARDCORE MODE
        if (!blockedApps.contains(pkg)) return

        if (store.isHardcoreActive()) {
            triggerShield(pkg, "HARDCORE MODE ACTIVE", "No AI bypass! Stay locked in on your 6-Month Transformation.", gateMode = null)
            return
        }

        if (!store.isAppTempUnlocked(pkg)) {
            triggerShield(pkg, "MASTER APP SHIELD", "App locked by Transformation OS. Answer AI Gatekeeper to unlock temporarily.", gateMode = "UNLOCK")
        }
    }

    private fun triggerShield(pkg: String, title: String, subtitle: String, gateMode: String?) {
        val now = System.currentTimeMillis()
        if (now - lastKickTs < 900L) return
        lastForegroundPkg = ""
        lastKickTs = now

        VibrationHelper.strongAlert(this)
        performGlobalAction(GLOBAL_ACTION_HOME)

        if (Settings.canDrawOverlays(this)) {
            handler.post { showOverlayShield(pkg, title, subtitle, gateMode) }
        } else {
            Toast.makeText(this, "$title — Enable 'Display over other apps' in Shield tab!", Toast.LENGTH_SHORT).show()
            if (gateMode != null) launchUnlockGate(pkg, gateMode)
        }
    }

    private fun showOverlayShield(pkg: String, title: String, subtitle: String, gateMode: String?) {
        removeOverlay()
        try {
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(Color.parseColor("#F505070E"))
                setPadding(64, 64, 64, 64)
            }
            val tvTop = TextView(this).apply {
                text = "6-MONTH PERSONAL TRANSFORMATION"
                setTextColor(Color.parseColor("#F59E0B"))
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 12)
            }
            val tvTitle = TextView(this).apply {
                text = "🛡 $title"
                setTextColor(Color.parseColor("#00E5FF"))
                textSize = 20f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 18)
            }
            val tvSub = TextView(this).apply {
                text = subtitle
                setTextColor(Color.parseColor("#CBD5E1"))
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 38)
            }
            root.addView(tvTop); root.addView(tvTitle); root.addView(tvSub)

            if (gateMode != null) {
                val btnAi = Button(this).apply {
                    text = if (gateMode == "EMERGENCY_INSTA") "🚨 EMERGENCY UNLOCK (AI GATEKEEPER)" else "ASK AI GATEKEEPER TO UNLOCK"
                    setBackgroundColor(Color.parseColor("#F59E0B"))
                    setTextColor(Color.parseColor("#05070E"))
                    textSize = 14f
                    setOnClickListener {
                        removeOverlay()
                        launchUnlockGate(pkg, gateMode)
                    }
                }
                root.addView(btnAi, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }

            val btnClose = Button(this).apply {
                text = "STAY LOCKED IN (CLOSE)"
                setBackgroundColor(Color.parseColor("#151E33"))
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 13f
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 22 }
                layoutParams = lp
                setOnClickListener { removeOverlay() }
            }
            root.addView(btnClose)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            wm.addView(root, params)
            overlayView = root
        } catch (_: Exception) {
            if (gateMode != null) launchUnlockGate(pkg, gateMode)
        }
    }

    private fun removeOverlay() {
        val v = overlayView ?: return
        overlayView = null
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(v) } catch (_: Exception) {}
    }

    private fun launchUnlockGate(pkg: String, gateMode: String) {
        try {
            startActivity(Intent(this, UnlockGateActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("mode", gateMode)
                putExtra("target_pkg", pkg)
            })
        } catch (_: Exception) {}
    }

    private fun hasAdultContent(node: AccessibilityNodeInfo?, depth: Int): Boolean {
        if (node == null || depth > 12) return false
        val t = node.text?.toString()?.lowercase() ?: ""
        val d = node.contentDescription?.toString()?.lowercase() ?: ""
        if (t.isNotEmpty() && adultKeywords.any { t.contains(it) }) return true
        if (d.isNotEmpty() && adultKeywords.any { d.contains(it) }) return true
        for (i in 0 until node.childCount) if (hasAdultContent(node.getChild(i), depth + 1)) return true
        return false
    }

    private fun isTamperingWithThisApp(root: AccessibilityNodeInfo): Boolean {
        val texts = mutableListOf<String>()
        collectTexts(root, 0, texts)
        val joined = texts.joinToString(" ")
        val mentionsApp = joined.contains("transformation os") || joined.contains("com.personal.transformos")
        if (!mentionsApp) return false
        val dangerWords = listOf("uninstall", "force stop", "deactivate", "turn off", "disable", "clear storage", "clear data", "remove active")
        return dangerWords.any { joined.contains(it) }
    }

    private fun collectTexts(node: AccessibilityNodeInfo?, depth: Int, out: MutableList<String>) {
        if (node == null || depth > 10 || out.size > 110) return
        node.text?.toString()?.lowercase()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        node.contentDescription?.toString()?.lowercase()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        for (i in 0 until node.childCount) collectTexts(node.getChild(i), depth + 1, out)
    }

    private fun kickHome(msg: String) {
        val now = System.currentTimeMillis()
        if (now - lastKickTs > 1500L) {
            lastKickTs = now
            performGlobalAction(GLOBAL_ACTION_HOME)
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onInterrupt() {}
}
