package com.personal.transformos

import android.accessibilityservice.AccessibilityService
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Process
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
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
    private var lastServiceReviveTs = 0L
    private var overlayView: View? = null
    private var tamperOverlayView: View? = null
    @Volatile private var lastForegroundPkg: String = ""
    @Volatile private var lastTouchedOurAppTs: Long = 0L

    private val browserPackages = setOf(
        "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
        "com.brave.browser", "org.mozilla.firefox", "com.microsoft.emmx",
        "com.opera.browser", "com.opera.mini.native", "com.sec.android.app.sbrowser",
        "com.duckduckgo.mobile.android", "com.UCMobile.intl", "com.mi.globalbrowser",
        "com.heytap.browser", "com.coloros.browser", "com.oplus.browser",
        "com.kiwibrowser.browser", "mark.via.gp", "com.yandex.browser"
    )

    private val adultKeywords = listOf(
        "pornhub", "xvideos", "xnxx", "xhamster", "redtube", "youporn",
        "spankbang", "brazzers", "chaturbate", "onlyfans", "eporner",
        "hqporner", "beeg.com", "tube8", "tnaflix", "porn.com", "sex.com",
        "xxxvideo", "xxxvideos", "desi sex", "desisex", "antarvasna",
        "freesex", "livejasmin", "stripchat", "hentaihaven", "nhentai",
        "rule34", "porntrex", "daftsex", "txxx", "vporn", "fuq.com",
        "ixxx", "thumbzilla", "drtuber", "sunporno", "porndoe", "redwap",
        "fsiblog", "kamababa", "indianpornvideos", "desipapa", "masahub",
        "watch porn", "free porn", "hd porn", "indian porn", "bengali sex",
        "mms leak", "nude video", "hot xxx", "sexy video xxx", "bhabhi sex",
        "sex video", "blue film", "chudai", "hot sex", "nude girl", "nude girls",
        "boobs", "pussy", "blowjob", "handjob", "milf", "nsfw", "erotic",
        "xhamster19", "xhamster42", "xnxx2", "xnxx3", "xvideos2", "xvideos3",
        "porn", "xxx", "hentai"
    )

    private val settingsPackages = setOf(
        "com.android.settings", "com.google.android.packageinstaller",
        "com.android.packageinstaller", "com.miui.securitycenter",
        "com.coloros.safecenter", "com.oplus.safecenter",
        "com.oplus.wirelesssettings", "com.oplus.appmanager",
        "com.coloros.appmanager", "com.oplus.appdetail", "com.coloros.appdetail",
        "com.oplus.installer", "com.coloros.installer",
        "com.oplus.phonemanager", "com.coloros.phonemanager",
        "com.oplus.athena", "com.oplus.appplatform",
        "com.oplus.battery", "com.coloros.battery",
        "com.coloros.securitypermission", "com.oplus.securitypermission",
        "com.android.permissioncontroller", "com.google.android.permissioncontroller"
    )

    private fun isSettingsOrAdminPkg(pkg: String): Boolean {
        val p = pkg.lowercase()
        return settingsPackages.contains(p) ||
            p.contains("settings") ||
            p.contains("packageinstaller") ||
            p.contains("appdetail") ||
            p.contains("installer") ||
            p.contains("phonemanager") ||
            p.contains("securitycenter") ||
            p.contains("safecenter") ||
            p.contains("permissioncontroller") ||
            p.contains("securitypermission") ||
            p.contains("appmanager")
    }

    private fun isDeviceAdminActive(): Boolean {
        return try {
            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
            dpm.isAdminActive(ComponentName(this, TransformDeviceAdminReceiver::class.java))
        } catch (_: Exception) { false }
    }

    private fun hasUsageAccessPerm(): Boolean {
        return try {
            val appOps = getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) { false }
    }

    private fun isBatteryUnrestrictedPerm(): Boolean {
        return try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
            pm.isIgnoringBatteryOptimizations(packageName)
        } catch (_: Exception) { false }
    }

    private fun isBrowserPkg(pkg: String): Boolean {
        val p = pkg.lowercase()
        return browserPackages.contains(p) || p.contains("browser") || p.contains("chrome") || p.contains("firefox") || p.contains("opera") || p.contains("brave")
    }

    private fun isIgnoredPkg(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return true
        return pkg == packageName || pkg == "com.android.systemui" || pkg.contains("inputmethod") || pkg.contains("honeyboard") || pkg.contains("gboard")
    }

    /**
     * Returns Pair(packageName, AccessibilityNodeInfo?) for the true foreground application window,
     * completely ignoring our own Floating Top Pill overlay & keyboards.
     */
    private fun detectForegroundAppAndRoot(eventPkg: String? = null): Pair<String, AccessibilityNodeInfo?> {
        try {
            val winList = windows
            if (!winList.isNullOrEmpty()) {
                for (w in winList) {
                    if (w.type == AccessibilityWindowInfo.TYPE_APPLICATION && w.isActive) {
                        val r = w.root
                        val p = r?.packageName?.toString()
                        if (!isIgnoredPkg(p)) return p!! to r
                    }
                }
                for (w in winList) {
                    if (w.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                        val r = w.root
                        val p = r?.packageName?.toString()
                        if (!isIgnoredPkg(p)) return p!! to r
                    }
                }
            }
        } catch (_: Exception) {}

        val root = try { rootInActiveWindow } catch (_: Exception) { null }
        val rootPkg = root?.packageName?.toString()
        if (!isIgnoredPkg(rootPkg)) return rootPkg!! to root
        if (!isIgnoredPkg(eventPkg)) return eventPkg!! to null
        if (!isIgnoredPkg(lastForegroundPkg)) return lastForegroundPkg to null
        return "" to null
    }

    private fun ensureForegroundServiceAlive() {
        val now = System.currentTimeMillis()
        if (now - lastServiceReviveTs < 15_000L) return
        lastServiceReviveTs = now
        try {
            val i = Intent(this, TransformForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i) else startService(i)
        } catch (_: Exception) {}
    }

    // 700ms Unkillable Watchdog: enforces Insta/App Lock & Porn Block even if ForegroundService was swiped from Recents!
    private val watchdog = object : Runnable {
        override fun run() {
            try {
                if (::store.isInitialized) {
                    val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                    if (pm?.isInteractive != false) {
                        val (activePkg, activeRoot) = detectForegroundAppAndRoot()
                        if (activePkg.isNotBlank()) {
                            lastForegroundPkg = activePkg
                            enforcePackage(activePkg, activeRoot)
                        }
                    }
                }
            } catch (_: Exception) {}
            val fast = isSettingsOrAdminPkg(lastForegroundPkg) || lastForegroundPkg.lowercase().contains("launcher")
            handler.postDelayed(this, if (fast) 250L else 650L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        store = TransformStore(this)
        ensureForegroundServiceAlive()
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, 700L)
    }

    override fun onDestroy() {
        handler.removeCallbacks(watchdog)
        removeOverlay()
        removeTamperOverlay()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!::store.isInitialized) store = TransformStore(this)
        val evPkg = event.packageName?.toString()
        if (!isIgnoredPkg(evPkg)) {
            lastForegroundPkg = evPkg!!
        }

        // INSTANT <10ms EVENT-LEVEL ANTI-UNINSTALL & SHIELD TAMPER CATCH (Realme Launcher + Settings + AppDetail)
        if (!evPkg.isNullOrBlank() && !isIgnoredPkg(evPkg)) {
            val srcText = try { event.source?.text?.toString() ?: "" } catch (_: Exception) { "" }
            val srcDesc = try { event.source?.contentDescription?.toString() ?: "" } catch (_: Exception) { "" }
            val fastEv = ((event.text?.joinToString(" ") ?: "") + " " + (event.contentDescription ?: "") + " " + srcText + " " + srcDesc).lowercase()
            if (fastEv.isNotBlank()) {
                if (fastEv.contains("transformation os") || fastEv.contains("com.personal.transformos")) {
                    lastTouchedOurAppTs = System.currentTimeMillis()
                }
                if (evPkg.lowercase().contains("launcher")) {
                    if (isLauncherUninstallPrompt(fastEv, tokenCount = 5)) {
                        kickTamperNow("🔒 FORTRESS ANTI-UNINSTALL ACTIVE! Cannot uninstall Transformation OS.")
                        return
                    }
                } else if (isSettingsOrAdminPkg(evPkg)) {
                    if (isTamperingWithJoinedText(fastEv)) {
                        kickTamperNow("🔒 FORTRESS SHIELD LOCK ACTIVE! Cannot uninstall or disable.")
                        return
                    }
                }
            }
        }

        // UNIVERSAL INSTANT TYPING / SEARCH CATCH (ALL Apps: Google, Chrome, X, Reddit, Telegram, Insta, etc.)
        if (!evPkg.isNullOrBlank() && !isIgnoredPkg(evPkg) && !isSettingsOrAdminPkg(evPkg)) {
            val srcText = try { event.source?.text?.toString() ?: "" } catch (_: Exception) { "" }
            val srcDesc = try { event.source?.contentDescription?.toString() ?: "" } catch (_: Exception) { "" }
            val evText = ((event.text?.joinToString(" ") ?: "") + " " + (event.contentDescription ?: "") + " " + srcText + " " + srcDesc).lowercase()
            if (evText.isNotBlank() && adultKeywords.any { evText.contains(it) }) {
                blockPornNow()
                return
            }
        }

        val (pkg, root) = detectForegroundAppAndRoot(evPkg)
        if (pkg.isBlank()) return
        enforcePackage(pkg, root)
    }

    private fun isPrivateDnsDisabled(): Boolean {
        return try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && cm != null) {
                val lp = cm.getLinkProperties(cm.activeNetwork)
                val dnsHost = (lp?.privateDnsServerName ?: "").lowercase()
                if (lp?.isPrivateDnsActive == true && (dnsHost.contains("cloudflare") || dnsHost.contains("adguard"))) {
                    return false
                }
            }
            val mode = Settings.Global.getString(contentResolver, "private_dns_mode")?.lowercase() ?: ""
            val host = Settings.Global.getString(contentResolver, "private_dns_specifier")?.lowercase() ?: ""
            if (mode == "hostname" && (host.contains("cloudflare") || host.contains("adguard"))) return false
            true
        } catch (_: Exception) {
            true
        }
    }

    private fun enforcePackage(pkg: String, activeRoot: AccessibilityNodeInfo?) {
        // 0. UNBREAKABLE PRIVATE DNS ENFORCER (Checks Android System Settings.Global directly!)
        if (store.isDnsGuardLocked() && isPrivateDnsDisabled()) {
            val pLow = pkg.lowercase()
            val isWebOrSearch = isBrowserPkg(pkg) || pLow.contains("googlequicksearchbox") || pLow.contains("reddit") || pLow.contains("twitter") || pLow.contains("telegram")
            if (isWebOrSearch) {
                triggerShield(
                    pkg,
                    "PRIVATE DNS TURNED OFF!",
                    "Browser & Search LOCKED!\nSettings -> Private DNS-e 'family.cloudflare-dns.com' abar ON korlei browser khulbe.",
                    gateMode = null
                )
                return
            }
        }

        // 1. UNIVERSAL PERMANENT PORN BLOCKER (ALL Apps + Browsers + Incognito + Google Search + Social Apps!)
        if (!isIgnoredPkg(pkg) && !isSettingsOrAdminPkg(pkg) && !pkg.contains("launcher")) {
            val rootsToScan = mutableListOf<AccessibilityNodeInfo>()
            if (activeRoot != null) rootsToScan.add(activeRoot)
            try {
                windows?.forEach { w ->
                    if (w.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                        val r = w.root
                        val rp = r?.packageName?.toString() ?: ""
                        if (r != null && !isIgnoredPkg(rp) && !isSettingsOrAdminPkg(rp) && !rp.contains("launcher")) {
                            rootsToScan.add(r)
                        }
                    }
                }
            } catch (_: Exception) {}
            for (r in rootsToScan) {
                if ((isBrowserPkg(pkg) && hasAdultUrlBar(r, pkg)) || hasAdultContent(r, 0)) {
                    blockPornNow()
                    return
                }
            }
        }

        // 2. ZERO-TAMPER SHIELD GUARD + ANTI-UNINSTALL + PRIVATE DNS LOCK (Scans ALL Windows!)
        if (isSettingsOrAdminPkg(pkg)) {
            val sRoots = mutableListOf<AccessibilityNodeInfo>()
            if (activeRoot != null) sRoots.add(activeRoot)
            try { rootInActiveWindow?.let { if (!sRoots.contains(it)) sRoots.add(it) } } catch (_: Exception) {}
            try {
                windows?.forEach { w ->
                    w.root?.let { r -> if (!sRoots.contains(r)) sRoots.add(r) }
                }
            } catch (_: Exception) {}

            val allSettingsTexts = mutableListOf<String>()
            for (r in sRoots) {
                collectTexts(r, 0, allSettingsTexts)
            }
            val joinedSettings = allSettingsTexts.joinToString(" ")
            if (isTamperingWithJoinedText(joinedSettings)) {
                kickTamperNow("🔒 Anti-Uninstall & Shield Lock Active! Cannot uninstall or turn off.")
            } else if (store.isDnsGuardLocked() && isOpeningPrivateDnsJoined(joinedSettings)) {
                kickTamperNow("🔒 Private DNS Locked by Transformation OS! Cannot disable DNS.")
            }
            return
        }

        // 2B. LAUNCHER UNINSTALL POPUP / BOTTOM-SHEET GUARD (Realme ColorOS Home Screen Uninstall Fix!)
        if (pkg.lowercase().contains("launcher")) {
            val lRoots = mutableListOf<AccessibilityNodeInfo>()
            if (activeRoot != null) lRoots.add(activeRoot)
            try { rootInActiveWindow?.let { if (!lRoots.contains(it)) lRoots.add(it) } } catch (_: Exception) {}
            try {
                windows?.forEach { w ->
                    w.root?.let { r -> if (!lRoots.contains(r)) lRoots.add(r) }
                }
            } catch (_: Exception) {}
            for (r in lRoots) {
                val wTexts = mutableListOf<String>()
                collectTexts(r, 0, wTexts)
                val wJoined = wTexts.joinToString(" ")
                if (isLauncherUninstallPrompt(wJoined, wTexts.size)) {
                    kickTamperNow("🔒 Anti-Uninstall Guard Active! Transformation OS cannot be uninstalled.")
                    return
                }
            }
            // Even if user presses Home to escape a mandatory Dua/Ritual popup, bring it back!
            enforceMandatoryPopupIfDue()
            return
        }

        if (TransformStore.ESSENTIAL_PACKAGES.contains(pkg) || pkg.contains("inputmethod")) return

        // 2C. MANDATORY POPUPS ENFORCER (11 PM Night Ritual / Sleep Dua / Morning Dua + 1K Astag + Tasbih)
        if (enforceMandatoryPopupIfDue()) return

        val blockedApps = store.getBlockedApps()

        // 3. INSTAGRAM SCHEDULE + DAILY CAP + HARDCORE (Only when Instagram blocker toggle is ON!)
        if (store.isInstagramPkg(pkg)) {
            if (!blockedApps.contains(pkg)) return
            ensureForegroundServiceAlive()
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
                    "Schedule Rule: Dupur 1:00 PM-er age Instagram locked (Wed & Sat 8:00–10:30 AM chara).\nEmergency kaj thakle AI Gatekeeper diye 5-min Emergency Unlock nao.",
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

        // 4. MASTER APP BLOCKER + HARDCORE MODE
        if (!blockedApps.contains(pkg)) return
        ensureForegroundServiceAlive()

        if (store.isHardcoreActive()) {
            triggerShield(pkg, "HARDCORE MODE ACTIVE", "No AI bypass! Stay locked in on your 6-Month Transformation.", gateMode = null)
            return
        }

        if (!store.isAppTempUnlocked(pkg)) {
            triggerShield(pkg, "MASTER APP SHIELD", "App locked by Transformation OS. Answer AI Gatekeeper to unlock temporarily.", gateMode = "UNLOCK")
        }
    }

    private fun enforceMandatoryPopupIfDue(): Boolean {
        if (store.isInOtaUpdateWindow()) return false
        val anyOpen = NightRitualPopupActivity.isVisible ||
            MorningDuaPopupActivity.isVisible ||
            SleepDuaPopupActivity.isVisible ||
            UrgePanicActivity.isVisible
        if (anyOpen) return false
        val cls = when {
            store.isNightRitualMandatoryWindow() -> NightRitualPopupActivity::class.java
            store.isSleepDuaMandatoryNow() -> SleepDuaPopupActivity::class.java
            store.isMorningDuaMandatoryNow() -> MorningDuaPopupActivity::class.java
            else -> null
        } ?: return false

        val nowMs = System.currentTimeMillis()
        if (nowMs - lastKickTs >= 3500L) {
            lastKickTs = nowMs
            try {
                startActivity(Intent(this, cls).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra("mandatory", true)
                })
            } catch (_: Exception) {}
        }
        return true
    }

    private fun triggerShield(pkg: String, title: String, subtitle: String, gateMode: String?) {
        val now = System.currentTimeMillis()
        if (now - lastKickTs < 450L) return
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
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                    Intent.FLAG_ACTIVITY_NO_HISTORY
                )
                putExtra("mode", gateMode)
                putExtra("target_pkg", pkg)
            })
        } catch (_: Exception) {}
    }

    private fun hasAdultUrlBar(root: AccessibilityNodeInfo, pkg: String): Boolean {
        val urlIds = listOf(
            "$pkg:id/url_bar",
            "$pkg:id/mozac_browser_toolbar_url_view",
            "$pkg:id/location_bar_edit_text",
            "$pkg:id/search_box_text"
        )
        for (id in urlIds) {
            try {
                val nodes = root.findAccessibilityNodeInfosByViewId(id)
                if (!nodes.isNullOrEmpty()) {
                    for (n in nodes) {
                        val txt = n.text?.toString()?.lowercase() ?: ""
                        if (txt.isNotEmpty() && adultKeywords.any { txt.contains(it) }) return true
                    }
                }
            } catch (_: Exception) {}
        }
        return false
    }

    private fun hasAdultContent(node: AccessibilityNodeInfo?, depth: Int): Boolean {
        if (node == null || depth > 28) return false
        val t = node.text?.toString()?.lowercase() ?: ""
        val d = node.contentDescription?.toString()?.lowercase() ?: ""
        val h = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) (node.hintText?.toString()?.lowercase() ?: "") else ""
        val p = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) (node.paneTitle?.toString()?.lowercase() ?: "") else ""
        if (t.isNotEmpty() && adultKeywords.any { t.contains(it) }) return true
        if (d.isNotEmpty() && adultKeywords.any { d.contains(it) }) return true
        if (h.isNotEmpty() && adultKeywords.any { h.contains(it) }) return true
        if (p.isNotEmpty() && adultKeywords.any { p.contains(it) }) return true
        for (i in 0 until node.childCount) {
            if (hasAdultContent(node.getChild(i), depth + 1)) return true
        }
        return false
    }

    private fun isOpeningPrivateDnsJoined(joined: String): Boolean {
        return joined.contains("private dns") || joined.contains("dns provider") || joined.contains("designated private dns")
    }

    private fun isLauncherUninstallPrompt(joined: String, tokenCount: Int): Boolean {
        if (joined.isBlank()) return false
        val mentionsApp = joined.contains("transformation os") || joined.contains("com.personal.transformos")
        if (mentionsApp) {
            lastTouchedOurAppTs = System.currentTimeMillis()
        }
        val exactPhrases = listOf(
            "uninstall transformation os",
            "uninstall \"transformation os\"",
            "uninstall 'transformation os'",
            "delete transformation os",
            "remove transformation os",
            "transformation os will be uninstalled"
        )
        if (exactPhrases.any { joined.contains(it) }) return true

        val recentlyTouched = (System.currentTimeMillis() - lastTouchedOurAppTs) <= 6_000L
        val hasUninstallOrInfo = joined.contains("uninstall") || joined.contains("delete app") ||
            joined.contains("remove app") || joined.contains("app info")
        if (mentionsApp && hasUninstallOrInfo && tokenCount <= 22) return true
        // Catch Realme bottom-sheet ("Uninstall this app?" / "App info" / "Uninstall") right after touching our icon
        if (recentlyTouched && hasUninstallOrInfo && tokenCount <= 14) return true
        return false
    }

    private fun isTamperingWithJoinedText(joined: String): Boolean {
        if (joined.isBlank()) return false

        // NEVER block 1-Click OTA Update, Local APK Install, or "Install unknown apps" permission screen!
        val hasUninstallOrKill = joined.contains("uninstall") ||
            joined.contains("deactivate") ||
            joined.contains("force stop") ||
            joined.contains("clear data") ||
            joined.contains("clear storage")
        val isInstallOrUpdateUi = store.isInOtaUpdateWindow() ||
            joined.contains("update this app") ||
            joined.contains("install an update") ||
            joined.contains("do you want to update") ||
            joined.contains("do you want to install") ||
            joined.contains("continue installing") ||
            joined.contains("install unknown apps") ||
            joined.contains("allow from this source") ||
            joined.contains("staging app") ||
            joined.contains("app installed") ||
            joined.contains("security check") ||
            (joined.contains("package installer") && !hasUninstallOrKill)
        if (isInstallOrUpdateUi && !hasUninstallOrKill) return false

        val adminOn = isDeviceAdminActive()

        // 1. GLOBAL DEVICE ADMIN LIST & DEACTIVATE DIALOG LOCKDOWN (even if app name is omitted by ColorOS!)
        if (adminOn) {
            val adminDeactPhrases = listOf(
                "deactivate this device admin",
                "deactivate and uninstall",
                "deactivate & uninstall",
                "device admin apps",
                "device administrators",
                "remove active administrator"
            )
            if (adminDeactPhrases.any { joined.contains(it) }) return true
        }

        // 2. DIRECT APP-NAME TAMPER PHRASES
        if (joined.contains("use transformation os") ||
            joined.contains("stop transformation os") ||
            joined.contains("turn off transformation os") ||
            joined.contains("disable transformation os") ||
            joined.contains("uninstall transformation os")
        ) return true

        val mentionsApp = joined.contains("transformation os") || joined.contains("com.personal.transformos")
        if (mentionsApp) {
            lastTouchedOurAppTs = System.currentTimeMillis()
        }
        val recentlyTouched = (System.currentTimeMillis() - lastTouchedOurAppTs) <= 6_000L

        // Allow ACTIVATING Device Admin if it is currently OFF; block DEACTIVATING once ON!
        if (!adminOn && (joined.contains("activate") || joined.contains("allow")) &&
            !joined.contains("deactivate") && !joined.contains("uninstall") && !joined.contains("force stop")
        ) {
            return false
        }

        // 3. REALME COLOROS DIALOG FIX: Popup dialogs ("Uninstall this app?", "Force stop?", "Stop?") often omit app name!
        if (!mentionsApp) {
            if (!recentlyTouched) return false
            val dialogDanger = listOf(
                "uninstall this app", "do you want to uninstall", "uninstall",
                "force stop", "deactivate", "clear data", "clear storage",
                "stop service", "turn off", "disable"
            )
            return dialogDanger.any { joined.contains(it) }
        }

        val alwaysDanger = mutableListOf(
            "uninstall", "force stop", "deactivate", "turn off", "disable",
            "clear storage", "clear data", "remove active", "accessibility",
            "delete app", "uninstall this app", "app info", "storage usage",
            "manage space", "uninstall updates"
        )
        if (adminOn) {
            alwaysDanger.add("device admin")
            alwaysDanger.add("device administrator")
            alwaysDanger.add("admin app")
        }
        if (Settings.canDrawOverlays(this)) {
            alwaysDanger.add("display over")
            alwaysDanger.add("draw over")
        }
        if (hasUsageAccessPerm()) {
            alwaysDanger.add("usage access")
            alwaysDanger.add("permit usage")
        }
        if (isBatteryUnrestrictedPerm()) {
            alwaysDanger.add("battery usage")
            alwaysDanger.add("background activity")
            alwaysDanger.add("optimize")
        }
        return alwaysDanger.any { joined.contains(it) }
    }

    private fun collectTexts(node: AccessibilityNodeInfo?, depth: Int, out: MutableList<String>) {
        if (node == null || depth > 22 || out.size > 260) return
        node.text?.toString()?.lowercase()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        node.contentDescription?.toString()?.lowercase()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        for (i in 0 until node.childCount) collectTexts(node.getChild(i), depth + 1, out)
    }

    private fun blockPornNow() {
        val now = System.currentTimeMillis()
        if (now - lastKickTs < 600L) return
        lastKickTs = now
        store.incPornBlocks()
        VibrationHelper.strongAlert(this)
        performGlobalAction(GLOBAL_ACTION_BACK)
        performGlobalAction(GLOBAL_ACTION_HOME)
        if (Settings.canDrawOverlays(this)) {
            handler.post {
                showOverlayShield(
                    "porn_block",
                    "PERMANENT PORN BLOCKER",
                    "Incognito / Browser adult content blocked immediately.\nProtect your mind & 6-Month Transformation!",
                    gateMode = null
                )
            }
        } else {
            Toast.makeText(this, "🔞 Permanent Porn Blocker: Adult content blocked!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun kickTamperNow(msg: String) {
        val now = System.currentTimeMillis()
        if (now - lastKickTs > 180L) {
            lastKickTs = now
            VibrationHelper.strongAlert(this)
            if (Settings.canDrawOverlays(this)) {
                handler.post { showTamperSlamOverlay(msg) }
            }
            performGlobalAction(GLOBAL_ACTION_BACK)
            performGlobalAction(GLOBAL_ACTION_HOME)
            handler.postDelayed({
                performGlobalAction(GLOBAL_ACTION_BACK)
                performGlobalAction(GLOBAL_ACTION_HOME)
            }, 110L)
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showTamperSlamOverlay(msg: String) {
        removeTamperOverlay()
        try {
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(Color.parseColor("#FA08020A"))
                setPadding(64, 64, 64, 64)
                isClickable = true
                isFocusable = true
            }
            val tvBadge = TextView(this).apply {
                text = "🛡️ FORTRESS ANTI-UNINSTALL LOCK"
                setTextColor(Color.parseColor("#F59E0B"))
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 16)
            }
            val tvMain = TextView(this).apply {
                text = "UNINSTALL / DISABLE BLOCKED!"
                setTextColor(Color.parseColor("#FB7185"))
                textSize = 22f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 16)
            }
            val tvBody = TextView(this).apply {
                text = "$msg\n\nUrge 10 minute thake — 6-Month Transformation ar Maa-er sopno bhangbe na. Phone side-e rekhe jol khao!"
                setTextColor(Color.parseColor("#E2E8F0"))
                textSize = 14f
                gravity = Gravity.CENTER
            }
            root.addView(tvBadge)
            root.addView(tvMain)
            root.addView(tvBody)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            wm.addView(root, params)
            tamperOverlayView = root
            handler.postDelayed({ removeTamperOverlay() }, 2200L)
        } catch (_: Exception) {}
    }

    private fun removeTamperOverlay() {
        val v = tamperOverlayView ?: return
        tamperOverlayView = null
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(v) } catch (_: Exception) {}
    }

    private fun kickHome(msg: String) {
        val now = System.currentTimeMillis()
        if (now - lastKickTs > 900L) {
            lastKickTs = now
            performGlobalAction(GLOBAL_ACTION_HOME)
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onInterrupt() {}
}
