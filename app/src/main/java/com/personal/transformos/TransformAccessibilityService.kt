package com.personal.transformos

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class TransformAccessibilityService : AccessibilityService() {

    private lateinit var store: TransformStore
    private val handler = Handler(Looper.getMainLooper())
    private var lastKickTs = 0L
    private var overlayView: View? = null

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

    // 2-Second Active Watchdog: tracks exact Instagram seconds & auto-kicks mid-scroll!
    private val watchdog = object : Runnable {
        override fun run() {
            try {
                if (::store.isInitialized) {
                    val fgPkg = rootInActiveWindow?.packageName?.toString()
                    if (!fgPkg.isNullOrBlank() && fgPkg != packageName) {
                        if (store.isInstagramPkg(fgPkg)) {
                            if (!store.isHardcoreActive() && !store.isInstaLimitReached()) {
                                store.addInstaUsedSec(2)
                            }
                        }
                        enforcePackage(fgPkg)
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
        val rootPkg = rootInActiveWindow?.packageName?.toString()
        val evPkg = event.packageName?.toString()
        val pkg = when {
            !rootPkg.isNullOrBlank() && rootPkg != "com.android.systemui" -> rootPkg
            !evPkg.isNullOrBlank() -> evPkg
            else -> return
        }
        if (pkg == packageName) return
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

        // 2. SETTINGS BUG 100% FIXED: Normal Settings stays OPEN! Only tamper/uninstall of THIS app is blocked!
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

        // 3. INSTAGRAM SMART DAILY LIMIT (45m default, HARD CAP 60m, lowerable anytime!)
        if (store.isInstagramPkg(pkg)) {
            if (store.isHardcoreActive()) {
                triggerShield(pkg, "HARDCORE MODE ACTIVE", "Zero bypass until Hardcore timer finishes!", allowAi = false)
                return
            }
            if (store.isInstaLimitReached()) {
                val lim = store.getInstaDailyLimitMin()
                triggerShield(pkg, "INSTAGRAM LIMIT REACHED ($lim/$lim min)", "Aajker Instagram quota shesh! Kaal abar khulbe. 6-Month Challenge > Scrolling.", allowAi = false)
                return
            }
            // Within daily Instagram limit -> allow smoothly while watchdog counts exact seconds!
            return
        }

        // 4. MASTER APP BLOCKER (Social Media & Selected Apps) + HARDCORE MODE
        if (!blockedApps.contains(pkg)) return

        if (store.isHardcoreActive()) {
            triggerShield(pkg, "HARDCORE MODE ACTIVE", "No AI bypass! Stay locked in on your 6-Month Transformation.", allowAi = false)
            return
        }

        if (!store.isAppTempUnlocked(pkg)) {
            triggerShield(pkg, "MASTER APP SHIELD", "App locked by Transformation OS. Answer AI Gatekeeper to unlock temporarily.", allowAi = true)
        }
    }

    private fun triggerShield(pkg: String, title: String, subtitle: String, allowAi: Boolean) {
        val now = System.currentTimeMillis()
        if (now - lastKickTs < 1300L) return
        lastKickTs = now

        VibrationHelper.strongAlert(this)
        performGlobalAction(GLOBAL_ACTION_HOME)

        if (Settings.canDrawOverlays(this)) {
            handler.post { showOverlayShield(pkg, title, subtitle, allowAi) }
        } else {
            Toast.makeText(this, "$title — Enable 'Display over other apps' in Shield tab!", Toast.LENGTH_SHORT).show()
            if (allowAi) launchUnlockGate(pkg)
        }
    }

    private fun showOverlayShield(pkg: String, title: String, subtitle: String, allowAi: Boolean) {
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
                textSize = 21f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 18)
            }
            val tvSub = TextView(this).apply {
                text = subtitle
                setTextColor(Color.parseColor("#CBD5E1"))
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 40)
            }
            root.addView(tvTop); root.addView(tvTitle); root.addView(tvSub)

            if (allowAi) {
                val btnAi = Button(this).apply {
                    text = "ASK AI GATEKEEPER TO UNLOCK"
                    setBackgroundColor(Color.parseColor("#F59E0B"))
                    setTextColor(Color.parseColor("#05070E"))
                    textSize = 14f
                    setOnClickListener {
                        removeOverlay()
                        launchUnlockGate(pkg)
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
            if (allowAi) launchUnlockGate(pkg)
        }
    }

    private fun removeOverlay() {
        val v = overlayView ?: return
        overlayView = null
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(v) } catch (_: Exception) {}
    }

    private fun launchUnlockGate(pkg: String) {
        try {
            startActivity(Intent(this, UnlockGateActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("mode", "UNLOCK")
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
