package com.personal.transformos

import java.util.Calendar

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var store: TransformStore
    private lateinit var dpm: DevicePolicyManager
    private lateinit var adminComponent: ComponentName
    // 5 Main Tabs
    private lateinit var tabHome: ScrollView
    private lateinit var tabShield: LinearLayout
    private lateinit var tabRemind: androidx.core.widget.NestedScrollView
    private lateinit var tabMind: ScrollView
    private lateinit var tabGym: ScrollView
    private lateinit var tvAstagCount: TextView
    private lateinit var pbAstag: ProgressBar
    private lateinit var btnOpenMorningDua: Button
    private lateinit var btnOpenSleepDua: Button
    private lateinit var tvContentWeekScore: TextView
    private lateinit var contentCalStrip: LinearLayout
    private lateinit var tvContentDayMeta: TextView
    private lateinit var tvContentDayTitle: TextView
    private lateinit var tvContentDayPlatform: TextView
    private lateinit var tvContentDayRules: TextView
    private lateinit var btnContentToggleDone: Button
    private var selectedContentDayKey: String = ""
    private lateinit var tvDreamTimesSummary: TextView
    private lateinit var tvTomorrowRoutineStatus: TextView
    private lateinit var tvMoneyMain: TextView
    private lateinit var pbMoneyTarget: ProgressBar
    private lateinit var tvMoneyMeta: TextView
    private lateinit var tvMoneyDailyNeed: TextView
    private lateinit var btnMoneyHistory: Button
    private lateinit var tvGymWeightStatus: TextView
    private lateinit var tvGymDaysProgress: TextView
    private lateinit var pbGymDays: ProgressBar
    private lateinit var btnMarkGymDone: Button
    private lateinit var tvGymWeightPct: TextView
    private lateinit var pbGymWeight: ProgressBar
    private lateinit var tvTodayWorkoutPct: TextView
    private lateinit var pbTodayWorkout: ProgressBar
    private lateinit var tvGymWorkoutTitle: TextView
    private lateinit var gymExercisesContainer: LinearLayout
    private lateinit var tvGymProtein: TextView
    private lateinit var pbGymProtein: ProgressBar
    private lateinit var gymDietContainer: LinearLayout
    private lateinit var etGymCoachInput: EditText
    private lateinit var tvGymCoachReply: TextView
    private lateinit var cardSetupBanner: LinearLayout
    private lateinit var tvSetupBanner: TextView
    private lateinit var btnStreakFreeze: Button
    private var selectedGymDay: String = "MON" 
    private lateinit var navButtons: List<Button>

    // Header
    private lateinit var tvHeaderDay: TextView

    // TAB 1: HOME
    private lateinit var ringView: TransformationRingView
    private lateinit var heatmapView: HeatmapView
    private lateinit var btnWaterStartHr: Button
    private lateinit var btnWaterEndHr: Button
    private lateinit var tvHeroSubtitle: TextView
    private lateinit var pbDaily: ProgressBar
    private lateinit var tvDailyPct: TextView
    private lateinit var pbWeekly: ProgressBar
    private lateinit var tvWeeklyPct: TextView
    private lateinit var pbSixMonth: ProgressBar
    private lateinit var tvSixMonthPct: TextView
    private lateinit var pbMissed: ProgressBar
    private lateinit var tvMissedPct: TextView
    private lateinit var tvWaterQuick: TextView
    private lateinit var pbWaterQuick: ProgressBar
    private lateinit var rvRoutine: RecyclerView
    private lateinit var routineAdapter: RoutineAdapter

    // TAB 2: SHIELD
    private lateinit var tvShieldHealth: TextView
    private lateinit var btnFixBlocker: Button
    private lateinit var btnToggleDnsLock: Button
    private lateinit var tvInstaStats: TextView
    private lateinit var sbInstaLimit: SeekBar
    private lateinit var tvHardcoreStatus: TextView
    private lateinit var tvPornCount: TextView
    private lateinit var etSearchApps: EditText
    private lateinit var rvApps: RecyclerView
    private lateinit var appAdapter: AppShieldAdapter
    private var allApps: List<ShieldAppRow> = emptyList()

    // TAB 3: REMIND (Custom Media Reminders + Water Schedule + 10AM/6PM Challenge)
    private lateinit var swChallengePopups: SwitchCompat
    private lateinit var swWaterAlerts: SwitchCompat
    private lateinit var tvWaterSchedInfo: TextView
    private lateinit var tvTargetGlassCount: TextView

    private lateinit var tvMediaCount: TextView
    private lateinit var rvReminders: RecyclerView
    private lateinit var reminderAdapter: MediaReminderAdapter

    // 🔥 30-DAY CLEAN CHALLENGE VIEWS (Home + Mind)
    private lateinit var tvNoFapMain: TextView
    private lateinit var pbNoFap30: ProgressBar
    private lateinit var tvNoFapMeta: TextView
    private lateinit var noFapGridContainer: LinearLayout
    private lateinit var btnNoFapMarkClean: Button
    private lateinit var tvMindNoFapPledge: TextView
    private lateinit var tvMindNoFapLastTrap: TextView
    private lateinit var btnViewNoFapTriggers: Button
    private lateinit var tvIdeaVaultSub: TextView
    private lateinit var etQuickIdea: EditText
    private lateinit var ideaListContainer: LinearLayout
    private lateinit var btnIdeaFilterActive: Button
    private lateinit var btnIdeaFilterHigh: Button
    private lateinit var btnIdeaFilterDone: Button
    private var ideaFilterMode: String = "ACTIVE" // ACTIVE, HIGH, DONE



    // Media Picker Callback for New Media Reminder Dialog
    private var pendingMediaCallback: ((Uri, String) -> Unit)? = null
    private var pendingMediaType = "PHOTO"

    private val mediaPickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            pendingMediaCallback?.invoke(uri, pendingMediaType)
        }
    }

    private val localApkPickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            AppUpdater.installLocalApkUri(this, uri)
        }
    }

    private val unlockGateLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        loadApps(); refreshUI()
    }

    private val exportBackupLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            try {
                val json = BackupManager.exportBackupJson(this)
                contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                VibrationHelper.success(this)
                Toast.makeText(this, "✅ 6-Month Backup Saved Successfully!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "❌ Export Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val importBackupLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val json = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                val (ok, msg) = BackupManager.importBackupJson(this, json)
                if (ok) {
                    VibrationHelper.success(this)
                    loadApps()
                    refreshUI()
        Thread { BackupManager.runDailyAutoBackupIfNeeded(this) }.start()
                }
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "❌ Restore Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        store = TransformStore(this)
        store.ensureInitializedAndRollover()
        dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        adminComponent = ComponentName(this, TransformDeviceAdminReceiver::class.java)

        bindViews()
        setupListeners()
        requestBasicPermissions()
        startBackgroundService()
        loadApps()

        val reqTab = intent?.getIntExtra("open_tab", 0) ?: 0
        switchTab(if (reqTab in 0..4) reqTab else 0)
        refreshUI()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val reqTab = intent.getIntExtra("open_tab", -1)
        if (reqTab in 0..4) {
            switchTab(reqTab)
            refreshUI()
        }
    }

    override fun onResume() {
        super.onResume()
        if (dpm.isAdminActive(adminComponent)) store.markDeviceAdminWasEverEnabled()
        TransformDeviceAdminReceiver.enforceDeviceOwnerLockIfAvailable(this)
        refreshUI()
    }

    private fun bindViews() {
        tvHeaderDay = findViewById(R.id.tvHeaderDay)
        tabHome = findViewById(R.id.tabHome)
        tabShield = findViewById(R.id.tabShield)
        tabRemind = findViewById(R.id.tabRemind)
        tabMind = findViewById(R.id.tabMind)
        tabGym = findViewById(R.id.tabGym)
        tvAstagCount = findViewById(R.id.tvAstagCount)
        pbAstag = findViewById(R.id.pbAstag)
        btnOpenMorningDua = findViewById(R.id.btnOpenMorningDua)
        btnOpenSleepDua = findViewById(R.id.btnOpenSleepDua)
        tvContentWeekScore = findViewById(R.id.tvContentWeekScore)
        contentCalStrip = findViewById(R.id.contentCalStrip)
        tvContentDayMeta = findViewById(R.id.tvContentDayMeta)
        tvContentDayTitle = findViewById(R.id.tvContentDayTitle)
        tvContentDayPlatform = findViewById(R.id.tvContentDayPlatform)
        tvContentDayRules = findViewById(R.id.tvContentDayRules)
        btnContentToggleDone = findViewById(R.id.btnContentToggleDone)
        selectedContentDayKey = store.getTodayContentDayKey()
        tvDreamTimesSummary = findViewById(R.id.tvDreamTimesSummary)
        tvTomorrowRoutineStatus = findViewById(R.id.tvTomorrowRoutineStatus)
        tvMoneyMain = findViewById(R.id.tvMoneyMain)
        pbMoneyTarget = findViewById(R.id.pbMoneyTarget)
        tvMoneyMeta = findViewById(R.id.tvMoneyMeta)
        tvMoneyDailyNeed = findViewById(R.id.tvMoneyDailyNeed)
        btnMoneyHistory = findViewById(R.id.btnMoneyHistory)
        tvGymWeightStatus = findViewById(R.id.tvGymWeightStatus)
        tvGymDaysProgress = findViewById(R.id.tvGymDaysProgress)
        pbGymDays = findViewById(R.id.pbGymDays)
        btnMarkGymDone = findViewById(R.id.btnMarkGymDone)
        tvGymWeightPct = findViewById(R.id.tvGymWeightPct)
        pbGymWeight = findViewById(R.id.pbGymWeight)
        tvTodayWorkoutPct = findViewById(R.id.tvTodayWorkoutPct)
        pbTodayWorkout = findViewById(R.id.pbTodayWorkout)
        tvGymWorkoutTitle = findViewById(R.id.tvGymWorkoutTitle)
        gymExercisesContainer = findViewById(R.id.gymExercisesContainer)
        tvGymProtein = findViewById(R.id.tvGymProtein)
        pbGymProtein = findViewById(R.id.pbGymProtein)
        gymDietContainer = findViewById(R.id.gymDietContainer)
        etGymCoachInput = findViewById(R.id.etGymCoachInput)
        tvGymCoachReply = findViewById(R.id.tvGymCoachReply)
        cardSetupBanner = findViewById(R.id.cardSetupBanner)
        tvSetupBanner = findViewById(R.id.tvSetupBanner)
        btnStreakFreeze = findViewById(R.id.btnStreakFreeze)
        navButtons = listOf(
            findViewById(R.id.btnNavHome),
            findViewById(R.id.btnNavShield),
            findViewById(R.id.btnNavRemind),
            findViewById(R.id.btnNavMind),
            findViewById(R.id.btnNavGym)
        )

        ringView = findViewById(R.id.ringView)
        heatmapView = findViewById(R.id.heatmapView)
        btnWaterStartHr = findViewById(R.id.btnWaterStartHr)
        btnWaterEndHr = findViewById(R.id.btnWaterEndHr)
        tvHeroSubtitle = findViewById(R.id.tvHeroSubtitle)
        pbDaily = findViewById(R.id.pbDaily)
        tvDailyPct = findViewById(R.id.tvDailyPct)
        pbWeekly = findViewById(R.id.pbWeekly)
        tvWeeklyPct = findViewById(R.id.tvWeeklyPct)
        pbSixMonth = findViewById(R.id.pbSixMonth)
        tvSixMonthPct = findViewById(R.id.tvSixMonthPct)
        pbMissed = findViewById(R.id.pbMissed)
        tvMissedPct = findViewById(R.id.tvMissedPct)
        tvWaterQuick = findViewById(R.id.tvWaterQuick)
        pbWaterQuick = findViewById(R.id.pbWaterQuick)
        rvRoutine = findViewById(R.id.rvRoutine)

        tvShieldHealth = findViewById(R.id.tvShieldHealth)
        btnFixBlocker = findViewById(R.id.btnFixBlocker)
        btnToggleDnsLock = findViewById(R.id.btnToggleDnsLock)
        tvInstaStats = findViewById(R.id.tvInstaStats)
        sbInstaLimit = findViewById(R.id.sbInstaLimit)
        tvHardcoreStatus = findViewById(R.id.tvHardcoreStatus)
        tvPornCount = findViewById(R.id.tvPornCount)
        etSearchApps = findViewById(R.id.etSearchApps)
        rvApps = findViewById(R.id.rvApps)

        swChallengePopups = findViewById(R.id.swChallengePopups)
        swWaterAlerts = findViewById(R.id.swWaterAlerts)
        tvWaterSchedInfo = findViewById(R.id.tvWaterSchedInfo)
        tvTargetGlassCount = findViewById(R.id.tvTargetGlassCount)

        tvMediaCount = findViewById(R.id.tvMediaCount)
        rvReminders = findViewById(R.id.rvReminders)

        tvNoFapMain = findViewById(R.id.tvNoFapMain)
        pbNoFap30 = findViewById(R.id.pbNoFap30)
        tvNoFapMeta = findViewById(R.id.tvNoFapMeta)
        noFapGridContainer = findViewById(R.id.noFapGridContainer)
        btnNoFapMarkClean = findViewById(R.id.btnNoFapMarkClean)
        tvMindNoFapPledge = findViewById(R.id.tvMindNoFapPledge)
        tvMindNoFapLastTrap = findViewById(R.id.tvMindNoFapLastTrap)
        btnViewNoFapTriggers = findViewById(R.id.btnViewNoFapTriggers)
        tvIdeaVaultSub = findViewById(R.id.tvIdeaVaultSub)
        etQuickIdea = findViewById(R.id.etQuickIdea)
        ideaListContainer = findViewById(R.id.ideaListContainer)
        btnIdeaFilterActive = findViewById(R.id.btnIdeaFilterActive)
        btnIdeaFilterHigh = findViewById(R.id.btnIdeaFilterHigh)
        btnIdeaFilterDone = findViewById(R.id.btnIdeaFilterDone)


    }

    private fun setupListeners() {
        navButtons.forEachIndexed { idx, btn -> btn.setOnClickListener { switchTab(idx) } }

        findViewById<Button>(R.id.btnTopSettings).setOnClickListener { showApiAndSettingsDialog() }

        // ── TAB 1: HOME (Routine, 4 Progress Bars, Water Quick) ──────────────
        findViewById<LinearLayout>(R.id.rowMissedClick).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Missed Tasks Breakdown")
                .setMessage(store.getMissedTasksSummary())
                .setPositiveButton("OK", null)
                .show()
        }

        findViewById<Button>(R.id.btnAddRoutine).setOnClickListener { showAddRoutineDialog() }
        findViewById<Button>(R.id.btnSubGlassHome).setOnClickListener {
            store.addWaterGlass(-1)
            VibrationHelper.tap(this)
            refreshUI()
        }
        findViewById<Button>(R.id.btnDrinkGlassHome).setOnClickListener {
            store.addWaterGlass(1)
            store.setLastWaterAlertTs(System.currentTimeMillis())
            VibrationHelper.success(this)
            refreshUI()
        }

        rvRoutine.layoutManager = LinearLayoutManager(this)
        rvRoutine.isNestedScrollingEnabled = false
        routineAdapter = RoutineAdapter(
            emptyList(),
            onToggle = { task, done ->
                store.toggleRoutineTask(task.id, done)
                if (done) VibrationHelper.tap(this)
                refreshUI()
            },
            onEdit = { task -> showEditRoutineDialog(task) },
            onDelete = { task ->
                AlertDialog.Builder(this)
                    .setTitle("Remove Routine Task?")
                    .setMessage("Delete '${task.title}'?")
                    .setPositiveButton("Remove") { _, _ -> store.deleteRoutineTask(task.id); refreshUI() }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        )
        rvRoutine.adapter = routineAdapter

        // ── TAB 2: SHIELD (Instagram 45m/60m Cap, Hardcore, App Blocker) ─────
        btnFixBlocker.setOnClickListener { showPermissionsWizard() }
        btnToggleDnsLock.setOnClickListener {
            if (!store.isDnsGuardLocked()) {
                AlertDialog.Builder(this)
                    .setTitle("🔒 Lock Private DNS Settings?")
                    .setMessage("Age phone-er Settings -> Private DNS-e 'family.cloudflare-dns.com' save kore nao.\n\nLock ON korle tumi ar kokhono Private DNS screen khule DNS bondho korte parbe na!")
                    .setPositiveButton("🔒 LOCK PRIVATE DNS") { _, _ ->
                        store.setDnsGuardLocked(true)
                        VibrationHelper.success(this)
                        Toast.makeText(this, "🔒 Private DNS Settings LOCKED! Ar bondho kora jabe na.", Toast.LENGTH_LONG).show()
                        refreshUI()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            } else {
                Toast.makeText(this, "🔒 Private DNS Lock is PERMANENTLY ACTIVE! (Zero Bypass)", Toast.LENGTH_SHORT).show()
            }
        }

        // SeekBar 5..60 minutes (HARD MAX 60m — NEVER above 1 Hour!)
        sbInstaLimit.max = TransformStore.INSTA_HARD_MAX_MIN - TransformStore.INSTA_MIN_LIMIT_MIN
        sbInstaLimit.progress = store.getInstaDailyLimitMin() - TransformStore.INSTA_MIN_LIMIT_MIN
        sbInstaLimit.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, prog: Int, fromUser: Boolean) {
                val mins = (prog + TransformStore.INSTA_MIN_LIMIT_MIN).coerceIn(5, 60)
                if (fromUser) {
                    val cur = store.getInstaDailyLimitMin()
                    if (mins > cur) {
                        sbInstaLimit.progress = cur - TransformStore.INSTA_MIN_LIMIT_MIN
                        Toast.makeText(this@MainActivity, "🔒 Cannot increase Instagram limit mid-day! (Locked at ${cur}m)", Toast.LENGTH_SHORT).show()
                        return
                    }
                    store.setInstaDailyLimitMin(mins)
                    tvInstaStats.text = "Instagram Today: ${store.getInstaUsedMin()} / $mins min (Hard Max: 60m)"
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                Toast.makeText(this@MainActivity, "Instagram Limit set to ${store.getInstaDailyLimitMin()} min/day (Max 60m)", Toast.LENGTH_SHORT).show()
            }
        })

        findViewById<Button>(R.id.btnInsta0).setOnClickListener { setInstaPreset(0) }
        findViewById<Button>(R.id.btnInsta20).setOnClickListener { setInstaPreset(20) }
        findViewById<Button>(R.id.btnInsta30).setOnClickListener { setInstaPreset(30) }
        findViewById<Button>(R.id.btnInsta45).setOnClickListener { setInstaPreset(45) }
        findViewById<Button>(R.id.btnInsta60).setOnClickListener { setInstaPreset(60) }

        findViewById<Button>(R.id.btnHard1h).setOnClickListener { startHardcore(60) }
        findViewById<Button>(R.id.btnHard2h).setOnClickListener { startHardcore(120) }
        findViewById<Button>(R.id.btnHard3h).setOnClickListener { startHardcore(180) }

        rvApps.layoutManager = LinearLayoutManager(this)
        appAdapter = AppShieldAdapter(emptyList()) { row, wantBlock ->
            if (wantBlock) {
                store.addBlockedApp(row.pkg)
                row.blocked = true
                Toast.makeText(this, "🛡 ${row.name} LOCKED!", Toast.LENGTH_SHORT).show()
            } else {
                appAdapter.notifyDataSetChanged()
                val pLow = row.pkg.lowercase()
                val isBrowser = pLow.contains("chrome") || pLow.contains("browser") || pLow.contains("firefox") || pLow.contains("opera") || pLow.contains("brave") || pLow.contains("duckduckgo") || pLow.contains("ucmobile")
                if (store.isHardcoreActive()) {
                    Toast.makeText(this, "🔥 Hardcore Mode Active — Cannot unlock ${row.name}!", Toast.LENGTH_SHORT).show()
                    return@AppShieldAdapter
                }
                if (isBrowser) {
                    Toast.makeText(this, "🔒 Browser Shield Locked — Cannot remove ${row.name}!", Toast.LENGTH_SHORT).show()
                    return@AppShieldAdapter
                }
                unlockGateLauncher.launch(Intent(this, UnlockGateActivity::class.java).apply {
                    putExtra("mode", "REMOVE_APP")
                    putExtra("target_pkg", row.pkg)
                    putExtra("target_name", row.name)
                })
            }
        }
        rvApps.adapter = appAdapter

        etSearchApps.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { filterApps(s?.toString() ?: "") }
            override fun afterTextChanged(s: Editable?) {}
        })

        // ── TAB 3: REMIND (10AM/6PM Challenge + Water + Media Reminders) ─────
        swChallengePopups.setOnCheckedChangeListener { _, checked -> store.setChallengePopupEnabled(checked) }
        findViewById<Button>(R.id.btnPreviewChallenge).setOnClickListener {
            startActivity(Intent(this, ChallengePopupActivity::class.java).putExtra("slot", "10:00 AM / 6:00 PM PREVIEW"))
        }

        swWaterAlerts.setOnCheckedChangeListener { _, checked -> store.setWaterAlertsEnabled(checked) }
        findViewById<Button>(R.id.btnTargetGlassMinus).setOnClickListener { store.adjustWaterTargetGlasses(-1); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnTargetGlassPlus).setOnClickListener { store.adjustWaterTargetGlasses(1); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnGlass250).setOnClickListener { store.setWaterGlassMl(250); refreshUI() }
        findViewById<Button>(R.id.btnGlass300).setOnClickListener { store.setWaterGlassMl(300); refreshUI() }
        findViewById<Button>(R.id.btnGlass350).setOnClickListener { store.setWaterGlassMl(350); refreshUI() }
        findViewById<Button>(R.id.btnGlass500).setOnClickListener { store.setWaterGlassMl(500); refreshUI() }
        btnWaterStartHr.setOnClickListener {
            val next = if (store.getWaterStartHour() >= 11) 6 else store.getWaterStartHour() + 1
            store.setWaterStartHour(next); refreshUI()
        }
        btnWaterEndHr.setOnClickListener {
            val next = if (store.getWaterEndHour() >= 24) 19 else store.getWaterEndHour() + 1
            store.setWaterEndHour(next); refreshUI()
        }
        findViewById<Button>(R.id.btnIntAuto).setOnClickListener { store.setWaterCustomIntervalMin(0); refreshUI() }
        findViewById<Button>(R.id.btnInt60).setOnClickListener { store.setWaterCustomIntervalMin(60); refreshUI() }
        findViewById<Button>(R.id.btnInt90).setOnClickListener { store.setWaterCustomIntervalMin(90); refreshUI() }
        findViewById<Button>(R.id.btnInt120).setOnClickListener { store.setWaterCustomIntervalMin(120); refreshUI() }
        findViewById<Button>(R.id.btnWater3L).setOnClickListener { store.setWaterTargetMl(3000); refreshUI() }
        findViewById<Button>(R.id.btnWater35L).setOnClickListener { store.setWaterTargetMl(3500); refreshUI() }
        findViewById<Button>(R.id.btnWater4L).setOnClickListener { store.setWaterTargetMl(4000); refreshUI() }
        findViewById<Button>(R.id.btnTestWaterPopup).setOnClickListener {
            startActivity(Intent(this, WaterAlertActivity::class.java))
        }

        findViewById<Button>(R.id.btnAddMediaReminder).setOnClickListener { showAddMediaReminderDialog() }
        rvReminders.layoutManager = LinearLayoutManager(this)
        rvReminders.isNestedScrollingEnabled = false
        reminderAdapter = MediaReminderAdapter(
            emptyList(),
            onPreview = { rem ->
                startActivity(Intent(this, MediaReminderPopupActivity::class.java).apply {
                    putExtra("title", rem.title); putExtra("note", rem.textNote)
                    putExtra("media_type", rem.mediaType); putExtra("media_uri", rem.mediaUri)
                })
            },
            onToggle = { rem, on -> store.toggleMediaReminder(rem.id, on); refreshUI() },
            onDelete = { rem -> store.deleteMediaReminder(rem.id); refreshUI() }
        )
        rvReminders.adapter = reminderAdapter

        // ── 🔥 30-DAY NO-MASTURBATION CHALLENGE LISTENERS (Home + Mind) ──────
        findViewById<Button>(R.id.btnUrgePanicHome).setOnClickListener { openUrgePanic() }
        findViewById<Button>(R.id.btnPanicFromMind).setOnClickListener { openUrgePanic() }
        findViewById<Button>(R.id.btnNoFapGuardSettings).setOnClickListener { showNoFapGuardDialog() }
        btnNoFapMarkClean.setOnClickListener {
            if (store.isNoFapCheckedInToday()) {
                Toast.makeText(this, "✅ Aaj already Clean marked (Day ${store.getNoFapStreakDays()}/30)!", Toast.LENGTH_SHORT).show()
            } else {
                val d = store.markNoFapCleanToday()
                VibrationHelper.success(this)
                Toast.makeText(this, "🔥 LEGEND! Day $d / 30 Clean Locked In!", Toast.LENGTH_LONG).show()
                refreshUI()
            }
        }
        findViewById<Button>(R.id.btnNoFapRelapseHome).setOnClickListener { showNoFapRelapseDialog() }
        findViewById<Button>(R.id.btnEditNoFapPledge).setOnClickListener { showEditNoFapPledgeDialog() }
        btnViewNoFapTriggers.setOnClickListener { showNoFapTriggersDialog() }

        // 💡 Idea Vault & Smart Sparks Listeners
        findViewById<Button>(R.id.btnQuickSaveIdea).setOnClickListener {
            val txt = etQuickIdea.text.toString().trim()
            if (txt.isEmpty()) {
                showAddOrEditIdeaDialog(null)
            } else {
                store.addIdea(title = txt, category = "CONTENT", priority = 1)
                etQuickIdea.setText("")
                VibrationHelper.success(this)
                Toast.makeText(this, "💡 Idea Saved! App will spark alerts automatically.", Toast.LENGTH_SHORT).show()
                renderIdeaVault()
            }
        }
        findViewById<Button>(R.id.btnAddDetailedIdea).setOnClickListener {
            showAddOrEditIdeaDialog(null, prefillTitle = etQuickIdea.text.toString().trim())
        }
        findViewById<Button>(R.id.btnIdeaAlertSettings).setOnClickListener { showIdeaAlertSettingsDialog() }
        findViewById<Button>(R.id.btnTestIdeaAlert).setOnClickListener { triggerIdeaAlertNow("") }
        btnIdeaFilterActive.setOnClickListener { ideaFilterMode = "ACTIVE"; renderIdeaVault() }
        btnIdeaFilterHigh.setOnClickListener { ideaFilterMode = "HIGH"; renderIdeaVault() }
        btnIdeaFilterDone.setOnClickListener { ideaFilterMode = "DONE"; renderIdeaVault() }

        // 1-Tap Guided Setup Banner + MVD + Streak Freeze + Mind/Voice Switcher
        findViewById<Button>(R.id.btnQuickFixPerms).setOnClickListener { showPermissionsWizard() }
        btnStreakFreeze.setOnClickListener {
            if (store.isTodayStreakFrozen()) {
                Toast.makeText(this, "❄️ Today's streak is already protected!", Toast.LENGTH_SHORT).show()
            } else if (store.isStreakFreezeUsedThisWeek()) {
                Toast.makeText(this, "❄️ Weekly Streak Freeze already used this week. Next pass unlocks Monday!", Toast.LENGTH_SHORT).show()
            } else {
                AlertDialog.Builder(this)
                    .setTitle("❄️ Activate Weekly Streak Freeze?")
                    .setMessage("Sick ya exam day ke liye 1-time weekly pass: aaj ka streak 100% safe rahega.")
                    .setPositiveButton("Activate") { _, _ ->
                        store.activateStreakFreezeToday()
                        VibrationHelper.success(this)
                        Toast.makeText(this, "❄️ Streak Freeze Activated for Today!", Toast.LENGTH_SHORT).show()
                        refreshUI()
                    }
                    .setNegativeButton("Cancel", null).show()
            }
        }
        // Astagfirullah 1000x Daily Counter
        findViewById<Button>(R.id.btnAstag1).setOnClickListener { store.addAstag(1); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnAstag10).setOnClickListener { store.addAstag(10); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnAstag33).setOnClickListener { store.addAstag(33); VibrationHelper.tap(this); refreshUI() }
        findViewById<Button>(R.id.btnAstag100).setOnClickListener { store.addAstag(100); VibrationHelper.success(this); refreshUI() }
        findViewById<Button>(R.id.btnAstagReset).setOnClickListener { store.resetAstagToday(); refreshUI() }
        btnOpenMorningDua.setOnClickListener {
            startActivity(Intent(this, MorningDuaPopupActivity::class.java).putExtra("mandatory", false))
        }
        btnOpenSleepDua.setOnClickListener {
            startActivity(Intent(this, SleepDuaPopupActivity::class.java).putExtra("mandatory", false))
        }

        // 🎬 Full-Time Content Creation Manager Calendar Listeners
        btnContentToggleDone.setOnClickListener {
            val dayK = selectedContentDayKey.ifBlank { store.getTodayContentDayKey() }
            val plan = store.getContentPlanForDay(dayK)
            val cur = store.getContentDayStatus(dayK)
            if (cur == "DONE") {
                store.setContentDayStatus(dayK, "")
                Toast.makeText(this, "↺ ${plan.dayName} set back to Pending.", Toast.LENGTH_SHORT).show()
            } else {
                store.setContentDayStatus(dayK, "DONE")
                VibrationHelper.success(this)
                Toast.makeText(this, "✅ ${plan.dayName} Content Complete! (${store.getWeeklyContentDoneCount()}/7)", Toast.LENGTH_LONG).show()
            }
            refreshUI()
        }
        findViewById<Button>(R.id.btnContentFullWeek).setOnClickListener { showFullContentScheduleDialog() }
        findViewById<Button>(R.id.btnEditDreamPopups).setOnClickListener { showDreamPopupCustomizerDialog() }
        findViewById<Button>(R.id.btnTestDreamPopup).setOnClickListener {
            startActivity(Intent(this, DreamPopupActivity::class.java).putExtra("slot", "TEST DREAM CHECK"))
        }

        // 💰 Money Target Listeners
        findViewById<Button>(R.id.btnSetMoneyGoal).setOnClickListener { showSetMoneyGoalDialog() }
        findViewById<Button>(R.id.btnAddMoneyToday).setOnClickListener { showAddMoneyDialog() }
        btnMoneyHistory.setOnClickListener { showMoneyHistoryDialog() }

        // Plan Tomorrow's Routine / Preview 11 PM Night Ritual (Step 4)
        findViewById<Button>(R.id.btnPlanTomorrowRoutine).setOnClickListener {
            startActivity(Intent(this, NightRitualPopupActivity::class.java).apply {
                putExtra("mandatory", false)
                putExtra("start_step", 4)
            })
        }

        // Gym Section: Default to today's day of week
        selectedGymDay = when (java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK)) {
            java.util.Calendar.MONDAY -> "MON"
            java.util.Calendar.TUESDAY -> "TUE"
            java.util.Calendar.WEDNESDAY -> "WED"
            java.util.Calendar.THURSDAY -> "THU"
            java.util.Calendar.FRIDAY -> "FRI"
            java.util.Calendar.SATURDAY -> "SAT"
            else -> "SUN"
        }
        findViewById<Button>(R.id.btnDayMon).setOnClickListener { selectedGymDay = "MON"; renderGymTab() }
        findViewById<Button>(R.id.btnDayTue).setOnClickListener { selectedGymDay = "TUE"; renderGymTab() }
        findViewById<Button>(R.id.btnDayWed).setOnClickListener { selectedGymDay = "WED"; renderGymTab() }
        findViewById<Button>(R.id.btnDayThu).setOnClickListener { selectedGymDay = "THU"; renderGymTab() }
        findViewById<Button>(R.id.btnDayFri).setOnClickListener { selectedGymDay = "FRI"; renderGymTab() }
        findViewById<Button>(R.id.btnDaySat).setOnClickListener { selectedGymDay = "SAT"; renderGymTab() }
        findViewById<Button>(R.id.btnDaySun).setOnClickListener { selectedGymDay = "SUN"; renderGymTab() }

        btnMarkGymDone.setOnClickListener {
            val next = !store.isTodayGymCompleted()
            store.setTodayGymCompleted(next)
            if (next) VibrationHelper.success(this) else VibrationHelper.tap(this)
            val pCount = listOf(isAccessibilityOn(), Settings.canDrawOverlays(this), isBatteryUnrestricted(), dpm.isAdminActive(adminComponent), hasUsageStatsPermission()).count { it }
        if (pCount < 5) {
            cardSetupBanner.visibility = View.VISIBLE
            tvSetupBanner.text = "⚠ Shield Setup: $pCount/5 Permissions Active — Tap Fix Now for 100% Insta Lock & Alerts"
        } else {
            cardSetupBanner.visibility = View.GONE
        }
        btnStreakFreeze.text = when {
            store.isTodayStreakFrozen() -> "❄️ Streak Frozen ✓"
            store.isStreakFreezeUsedThisWeek() -> "❄️ Freeze Used (0/1)"
            else -> "❄️ Streak Freeze (1/wk)"
        }
        renderGymTab()
        }

        findViewById<Button>(R.id.btnLogWeight).setOnClickListener {
            val et = EditText(this).apply {
                setText(String.format(Locale.US, "%.1f", store.getCurrentWeightKg()))
                inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            }
            AlertDialog.Builder(this)
                .setTitle("Log Current Weight (kg)")
                .setView(et)
                .setPositiveButton("Save") { _, _ ->
                    val w = et.text.toString().toFloatOrNull()
                    if (w != null) { store.setCurrentWeightKg(w); refreshUI() }
                }
                .setNegativeButton("Cancel", null).show()
        }

        findViewById<Button>(R.id.btnAskGymCoach).setOnClickListener {
            val q = etGymCoachInput.text.toString().trim().ifBlank {
                "Weekly Sunday Check-in: Analyze my current progress and tell me what to focus on next week."
            }
            tvGymCoachReply.visibility = View.VISIBLE
            tvGymCoachReply.text = "🤖 Fitness Coach analyzing..."
            Thread {
                val (ok, rep) = AiGatekeeperEngine.askFitnessCoach(q, store)
                runOnUiThread { if (isFinishing || isDestroyed) return@runOnUiThread;
                    tvGymCoachReply.text = if (ok) "🏋️ COACH:\n$rep" else "❌ $rep"
                }
            }.start()
        }


    }

    private fun setInstaPreset(min: Int) {
        val cur = store.getInstaDailyLimitMin()
        if (min > cur) {
            Toast.makeText(this, "🔒 Cannot increase Instagram limit mid-day! (Currently locked at ${cur}m)", Toast.LENGTH_SHORT).show()
            return
        }
        store.setInstaDailyLimitMin(min)
        sbInstaLimit.progress = store.getInstaDailyLimitMin() - TransformStore.INSTA_MIN_LIMIT_MIN
        refreshUI()
        Toast.makeText(this, "Instagram Daily Limit: $min min", Toast.LENGTH_SHORT).show()
    }

    private fun startHardcore(mins: Int) {
        AlertDialog.Builder(this)
            .setTitle("🔥 Activate Hardcore Mode ($mins min)")
            .setMessage("Zero AI bypass! Timer shesh na hole kono blocked app ba Instagram khulbe na.")
            .setPositiveButton("LOCK IN") { _, _ ->
                store.setHardcoreUntil(System.currentTimeMillis() + mins * 60_000L)
                VibrationHelper.strongAlert(this)
                refreshUI()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEditRoutineDialog(task: RoutineTask) {
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 12) }
        var pickedTimeSlot = task.timeSlot
        val btnTime = Button(this).apply {
            text = if (pickedTimeSlot.isNotBlank()) "⏰ $pickedTimeSlot (Tap to change)" else "⏰ Pick Time (Optional)"
        }
        btnTime.setOnClickListener {
            TimePickerDialog(this, { _, hr, min ->
                pickedTimeSlot = format12HourAmPm(hr, min)
                btnTime.text = "⏰ $pickedTimeSlot"
            }, 9, 0, false).show()
        }
        val etTask = EditText(this).apply { hint = "Task Title"; setText(task.title) }
        val etDetails = EditText(this).apply { hint = "Details / Notes (optional)"; setText(task.details) }
        val pillars = arrayOf("CONTENT", "BUSINESS", "BODY", "STUDY", "DEEN", "MONEY", "LOOK", "SKILL", "MIND", "DISCIPLINE")
        var pIdx = pillars.indexOf(task.pillar).coerceAtLeast(0)
        val btnPillar = Button(this).apply { text = "Preset Pillar: ${pillars[pIdx]} (Tap to change)" }
        btnPillar.setOnClickListener { pIdx = (pIdx + 1) % pillars.size; btnPillar.text = "Preset Pillar: ${pillars[pIdx]}" }
        val etCustomPillar = EditText(this).apply { hint = "Or type ANY custom pillar" }
        lay.addView(btnTime); lay.addView(etTask); lay.addView(etDetails); lay.addView(btnPillar); lay.addView(etCustomPillar)

        AlertDialog.Builder(this)
            .setTitle("✏ Customize Routine Task")
            .setView(ScrollView(this).apply { addView(lay) })
            .setPositiveButton("SAVE") { _, _ ->
                val t = etTask.text.toString().trim()
                val det = etDetails.text.toString().trim()
                val customP = etCustomPillar.text.toString().trim().uppercase(Locale.US)
                val finalPillar = if (customP.isNotEmpty()) customP else pillars[pIdx]
                if (t.isNotEmpty()) {
                    store.updateRoutineTask(task.id, t, finalPillar, pickedTimeSlot, det)
                    VibrationHelper.success(this)
                    refreshUI()
                }
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showAddRoutineDialog() {
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 12) }
        var pickedTimeSlot = ""
        val btnTime = Button(this).apply { text = "⏰ Pick Time (Optional)" }
        btnTime.setOnClickListener {
            TimePickerDialog(this, { _, hr, min ->
                pickedTimeSlot = format12HourAmPm(hr, min)
                btnTime.text = "⏰ $pickedTimeSlot"
            }, 9, 0, false).show()
        }
        val etTask = EditText(this).apply { hint = "Task Title (e.g. GTA 6 video script, 50 Pushups)" }
        val etDetails = EditText(this).apply { hint = "Details / Notes (optional — exact target)" }
        val pillars = arrayOf("CONTENT", "BUSINESS", "BODY", "STUDY", "DEEN", "MONEY", "LOOK", "SKILL", "MIND", "DISCIPLINE")
        var pIdx = 0
        val btnPillar = Button(this).apply { text = "Preset Pillar: ${pillars[pIdx]} (Tap to change)" }
        btnPillar.setOnClickListener { pIdx = (pIdx + 1) % pillars.size; btnPillar.text = "Preset Pillar: ${pillars[pIdx]}" }
        val etCustomPillar = EditText(this).apply { hint = "Or type ANY custom pillar (e.g. EDITING, THUMBNAIL)" }
        lay.addView(btnTime); lay.addView(etTask); lay.addView(etDetails); lay.addView(btnPillar); lay.addView(etCustomPillar)

        AlertDialog.Builder(this)
            .setTitle("+ Add Today's Detailed Task")
            .setView(ScrollView(this).apply { addView(lay) })
            .setPositiveButton("ADD") { _, _ ->
                val t = etTask.text.toString().trim()
                val det = etDetails.text.toString().trim()
                val customP = etCustomPillar.text.toString().trim().uppercase(Locale.US)
                val finalPillar = if (customP.isNotEmpty()) customP else pillars[pIdx]
                if (t.isNotEmpty()) { store.addRoutineTask(t, finalPillar, pickedTimeSlot, det); refreshUI() }
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun format12HourAmPm(hour24: Int, minute: Int): String {
        val amPm = if (hour24 < 12) "AM" else "PM"
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%02d:%02d %s", h12, minute, amPm)
    }

    private fun showAddMediaReminderDialog() {
        val nowCal = Calendar.getInstance()
        var pickedHour = nowCal.get(Calendar.HOUR_OF_DAY)
        var pickedMinute = nowCal.get(Calendar.MINUTE)
        var pickedTime = String.format(Locale.US, "%02d:%02d", pickedHour, pickedMinute)
        var pickedType = "TEXT"
        var pickedUri = ""
        var repeatDaily = true

        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 20, 48, 12) }
        val etTitle = EditText(this).apply { hint = "Reminder Title (e.g. Call Client / Motivation Clip)" }
        val etNote = EditText(this).apply { hint = "Message / Text to show in pop-up..." }
        val tvAttached = TextView(this).apply { text = "Attachment: Text Only"; setPadding(0, 10, 0, 10) }
        val btnPhoto = Button(this).apply { text = "🖼 Attach Photo (Optional)" }
        val btnVideo = Button(this).apply { text = "🎬 Attach Video .mp4 (Optional)" }
        val btnTime = Button(this).apply { text = "⏰ Time: ${format12HourAmPm(pickedHour, pickedMinute)} (Tap to change)" }
        val btnAmPm = Button(this).apply { text = if (pickedHour < 12) "☀️ Currently: AM (Tap to switch PM)" else "🌙 Currently: PM (Tap to switch AM)" }
        val btnRepeat = Button(this).apply { text = "🔁 Repeat: Daily (Tap to toggle)" }

        fun updateTimeLabels() {
            pickedTime = String.format(Locale.US, "%02d:%02d", pickedHour, pickedMinute)
            btnTime.text = "⏰ Time: ${format12HourAmPm(pickedHour, pickedMinute)} (Tap to change)"
            btnAmPm.text = if (pickedHour < 12) "☀️ Currently: AM (Tap to switch PM)" else "🌙 Currently: PM (Tap to switch AM)"
        }

        btnPhoto.setOnClickListener {
            pendingMediaType = "PHOTO"
            pendingMediaCallback = { uri, type ->
                pickedType = type; pickedUri = uri.toString()
                tvAttached.text = "Attached PHOTO ✓"
            }
            mediaPickerLauncher.launch(arrayOf("image/*"))
        }
        btnVideo.setOnClickListener {
            pendingMediaType = "VIDEO"
            pendingMediaCallback = { uri, type ->
                pickedType = type; pickedUri = uri.toString()
                tvAttached.text = "Attached VIDEO ✓"
            }
            mediaPickerLauncher.launch(arrayOf("video/*"))
        }
        btnTime.setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                pickedHour = h
                pickedMinute = m
                updateTimeLabels()
            }, pickedHour, pickedMinute, false).show()
        }
        btnAmPm.setOnClickListener {
            pickedHour = (pickedHour + 12) % 24
            updateTimeLabels()
        }
        btnRepeat.setOnClickListener {
            repeatDaily = !repeatDaily
            btnRepeat.text = if (repeatDaily) "🔁 Repeat: Daily" else "🔁 Repeat: Once Only"
        }

        lay.addView(etTitle); lay.addView(etNote); lay.addView(tvAttached)
        lay.addView(btnPhoto); lay.addView(btnVideo); lay.addView(btnTime); lay.addView(btnAmPm); lay.addView(btnRepeat)

        AlertDialog.Builder(this)
            .setTitle("+ New Scheduled Media Reminder")
            .setView(lay)
            .setPositiveButton("SAVE REMINDER") { _, _ ->
                store.addMediaReminder(etTitle.text.toString(), etNote.text.toString(), pickedType, pickedUri, pickedTime, repeatDaily)
                VibrationHelper.success(this)
                Toast.makeText(this, "✅ Reminder set for ${format12HourAmPm(pickedHour, pickedMinute)}!", Toast.LENGTH_SHORT).show()
                refreshUI()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun renderMoneyCard() {
        val earned = store.getTotalMoneyEarned()
        val tgt = store.getMoneyTargetRupees()
        val pct = store.getMoneyProgressPct()
        val today = store.getTodayMoneyEarned()
        val rem = store.getMoneyRemaining()
        val daysLeft = store.getMoneyDaysLeft()
        val dailyNeed = store.getRequiredDailyMoney()
        val entriesCount = store.getMoneyEntries().size

        tvMoneyMain.text = "${store.formatInr(earned)} / ${store.formatInr(tgt)}  ($pct%)"
        pbMoneyTarget.progress = pct
        tvMoneyMeta.text = "Today: ${store.formatInr(today)}  •  Left: ${store.formatInr(rem)}  •  By ${store.getMoneyDeadlinePretty()} (${daysLeft}d left)"
        tvMoneyDailyNeed.text = if (rem <= 0L) {
            "🏆 TARGET ACHIEVED! Set a bigger next goal!"
        } else {
            "🎯 Daily Need: ${store.formatInr(dailyNeed)} / day to hit ${store.formatInr(tgt)}"
        }
        btnMoneyHistory.text = "📊 History ($entriesCount)"
    }

    private fun showSetMoneyGoalDialog() {
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 24, 44, 12) }
        val tv1 = TextView(this).apply { text = "Custom Money Target (e.g. 50K, 100K, 1.5L, 250000):" }
        val etTarget = EditText(this).apply {
            hint = "100K or 100000"
            setText(store.getMoneyTargetRupees().toString())
        }

        val quickRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("25K" to 25_000L, "50K" to 50_000L, "100K" to 100_000L, "2L" to 200_000L).forEach { (lbl, amt) ->
            val b = Button(this).apply {
                text = lbl
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { etTarget.setText(amt.toString()) }
            }
            quickRow.addView(b)
        }

        var chosenDate = store.getMoneyDeadlineDate()
        val tv2 = TextView(this).apply { text = "\nKab tak achieve karna hai? (Target Deadline Date):" }
        val btnDate = Button(this).apply { text = "📅 Deadline: ${store.getMoneyDeadlinePretty()} ($chosenDate)" }
        btnDate.setOnClickListener {
            val parts = chosenDate.split("-")
            val cal = Calendar.getInstance()
            val y = parts.getOrNull(0)?.toIntOrNull() ?: cal.get(Calendar.YEAR)
            val m = (parts.getOrNull(1)?.toIntOrNull() ?: (cal.get(Calendar.MONTH) + 1)) - 1
            val d = parts.getOrNull(2)?.toIntOrNull() ?: cal.get(Calendar.DAY_OF_MONTH)
            DatePickerDialog(this, { _, yy, mm, dd ->
                chosenDate = String.format(Locale.US, "%04d-%02d-%02d", yy, mm + 1, dd)
                btnDate.text = "📅 Deadline: $chosenDate"
            }, y, m, d).show()
        }

        lay.addView(tv1); lay.addView(etTarget); lay.addView(quickRow); lay.addView(tv2); lay.addView(btnDate)

        AlertDialog.Builder(this)
            .setTitle("💰 Set Custom Money Target & Deadline")
            .setView(ScrollView(this).apply { addView(lay) })
            .setPositiveButton("SAVE TARGET") { _, _ ->
                val parsed = store.parseMoneyAmount(etTarget.text.toString())
                if (parsed == null || parsed < 100L) {
                    Toast.makeText(this, "Valid target likho (jaise 100K ya 100000)!", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                store.setMoneyTargetRupees(parsed)
                store.setMoneyDeadlineDate(chosenDate)
                VibrationHelper.success(this)
                Toast.makeText(this, "💰 Target set: ${store.formatInr(parsed)} by $chosenDate!", Toast.LENGTH_LONG).show()
                refreshUI()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddMoneyDialog() {
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 24, 44, 12) }
        val tv1 = TextView(this).apply { text = "Aaj kitna earning aaya? (Custom amount ₹ mein, e.g. 170, 500, 2.5K):" }
        val etAmt = EditText(this).apply { hint = "e.g. 500 or 1.5K" }
        val quickRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("+170" to "170", "+500" to "500", "+1K" to "1000", "+5K" to "5000").forEach { (lbl, valStr) ->
            val b = Button(this).apply {
                text = lbl
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { etAmt.setText(valStr) }
            }
            quickRow.addView(b)
        }
        val tv2 = TextView(this).apply { text = "\nSource / Note (Optional):" }
        val etNote = EditText(this).apply { hint = "e.g. KRYPTYY Thumbnail, NFC Card, YT, Client" }
        lay.addView(tv1); lay.addView(etAmt); lay.addView(quickRow); lay.addView(tv2); lay.addView(etNote)

        AlertDialog.Builder(this)
            .setTitle("💵 Add Today's Earning")
            .setView(ScrollView(this).apply { addView(lay) })
            .setPositiveButton("ADD EARNING") { _, _ ->
                val parsed = store.parseMoneyAmount(etAmt.text.toString())
                if (parsed == null || parsed <= 0L) {
                    Toast.makeText(this, "Valid earning amount likho!", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                store.addMoneyEntry(parsed, etNote.text.toString())
                VibrationHelper.success(this)
                Toast.makeText(this, "✅ Added ${store.formatInr(parsed)}! Total: ${store.formatInr(store.getTotalMoneyEarned())}", Toast.LENGTH_LONG).show()
                refreshUI()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showMoneyHistoryDialog() {
        val list = store.getMoneyEntries()
        if (list.isEmpty()) {
            Toast.makeText(this, "Abhi tak koi earning log nahi hua. '+ ₹ Add Today's Earning' tap karein!", Toast.LENGTH_LONG).show()
            return
        }
        val labels = list.map { e ->
            val noteTag = if (e.note.isNotBlank()) " — ${e.note}" else ""
            "💵 ${e.date}: ${store.formatInr(e.amount)}$noteTag"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("📊 Earnings History (${store.formatInr(store.getTotalMoneyEarned())} total)")
            .setItems(labels) { _, idx ->
                val item = list[idx]
                AlertDialog.Builder(this)
                    .setTitle("Delete Entry?")
                    .setMessage("${item.date}: ${store.formatInr(item.amount)} (${item.note.ifBlank { "No note" }})")
                    .setPositiveButton("Delete") { _, _ ->
                        store.deleteMoneyEntry(item.id)
                        Toast.makeText(this, "Entry deleted.", Toast.LENGTH_SHORT).show()
                        refreshUI()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun renderContentCalendar() {
        val schedule = store.getContentWeekSchedule()
        val todayIdx = store.getTodayContentDayIndex()
        val todayKey = schedule[todayIdx].dayKey
        if (selectedContentDayKey.isBlank()) selectedContentDayKey = todayKey
        val dayNums = store.getCurrentWeekDayNumbers()
        val doneCount = store.getWeeklyContentDoneCount()
        tvContentWeekScore.text = "Week: $doneCount/7 ✓"

        contentCalStrip.removeAllViews()
        schedule.forEachIndexed { idx, plan ->
            val st = store.getContentDayStatus(plan.dayKey)
            val isToday = idx == todayIdx
            val isSelected = plan.dayKey == selectedContentDayKey
            val isPast = idx < todayIdx

            val statusIcon = when {
                st == "DONE" -> "✓"
                st == "MISSED" -> "✕"
                isPast -> "!"
                isToday -> "●"
                else -> "·"
            }

            val bgHex = when {
                isSelected -> "#F59E0B"
                st == "DONE" -> "#064E3B"
                st == "MISSED" || (isPast && st.isEmpty()) -> "#4C0519"
                isToday -> "#1E3A8A"
                else -> "#0F172A"
            }
            val textHex = when {
                isSelected -> "#05070E"
                st == "DONE" -> "#34D399"
                st == "MISSED" || (isPast && st.isEmpty()) -> "#FDA4AF"
                isToday -> "#93C5FD"
                else -> "#94A3B8"
            }

            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                setPadding(4, 12, 4, 12)
                val bg = android.graphics.drawable.GradientDrawable().apply {
                    setColor(android.graphics.Color.parseColor(bgHex))
                    cornerRadius = 18f
                    if (isToday && !isSelected) setStroke(3, android.graphics.Color.parseColor("#FBBF24"))
                }
                background = bg
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                if (idx < 6) lp.marginEnd = 5
                layoutParams = lp
                setOnClickListener {
                    selectedContentDayKey = plan.dayKey
                    VibrationHelper.tap(this@MainActivity)
                    renderContentCalendar()
                }
            }

            val tvDow = TextView(this).apply {
                text = plan.dayKey
                gravity = android.view.Gravity.CENTER
                textSize = 9f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(android.graphics.Color.parseColor(textHex))
            }
            val tvDateNum = TextView(this).apply {
                text = dayNums.getOrElse(idx) { idx + 1 }.toString()
                gravity = android.view.Gravity.CENTER
                textSize = 13f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(android.graphics.Color.parseColor(if (isSelected) "#05070E" else "#FFFFFF"))
            }
            val tvMark = TextView(this).apply {
                text = statusIcon
                gravity = android.view.Gravity.CENTER
                textSize = 10f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(android.graphics.Color.parseColor(textHex))
            }
            tile.addView(tvDow)
            tile.addView(tvDateNum)
            tile.addView(tvMark)
            contentCalStrip.addView(tile)
        }

        val selPlan = store.getContentPlanForDay(selectedContentDayKey)
        val selStatus = store.getContentDayStatus(selPlan.dayKey)
        val todayTag = if (selPlan.dayKey == todayKey) " (TODAY)" else ""
        val statusTag = when (selStatus) {
            "DONE" -> "  •  ✅ DONE"
            "MISSED" -> "  •  ❌ MISSED"
            else -> "  •  ⏳ PENDING"
        }
        tvContentDayMeta.text = "📅 ${selPlan.dayName.uppercase(Locale.US)}$todayTag  •  ⏰ ${selPlan.uploadTimeIst}$statusTag"
        tvContentDayTitle.text = "🎬 ${selPlan.title}"
        tvContentDayPlatform.text = "📺 ${selPlan.platforms}"

        val missNote = store.getContentDayMissReason(selPlan.dayKey)
        val rulesText = store.getStrictRulesForPlan(selPlan).joinToString("\n")
        tvContentDayRules.text = if (selStatus == "MISSED" && missNote.isNotBlank()) {
            "$rulesText\n⚠️ Missed Reason: $missNote"
        } else {
            rulesText
        }

        if (selStatus == "DONE") {
            btnContentToggleDone.setBackgroundResource(R.drawable.bg_btn_surface)
            btnContentToggleDone.setTextColor(android.graphics.Color.parseColor("#34D399"))
            btnContentToggleDone.text = "✅ ${selPlan.dayName} Complete ✓ (Tap to Undo)"
        } else {
            btnContentToggleDone.setBackgroundResource(R.drawable.bg_btn_emerald)
            btnContentToggleDone.setTextColor(android.graphics.Color.parseColor("#04101B"))
            btnContentToggleDone.text = if (selPlan.isUploadDay) "✅ Mark ${selPlan.dayName} Upload Complete" else "✅ Mark Sunday Research Complete"
        }
    }

    private fun showFullContentScheduleDialog() {
        val sb = StringBuilder()
        sb.append("FIXED WEEKLY UPLOAD ROUTINE (IST)\n")
        sb.append("──────────────────────────\n")
        store.getContentWeekSchedule().forEach { p ->
            val st = when (store.getContentDayStatus(p.dayKey)) {
                "DONE" -> "✅"
                "MISSED" -> "❌"
                else -> "⏳"
            }
            sb.append("$st ${p.dayName} | ${p.uploadTimeIst}\n")
            sb.append("   ${p.title}\n")
            sb.append("   📺 ${p.platforms}\n\n")
        }
        sb.append("STRICT RULES:\n")
        sb.append("1. Schedule every upload at least 1 hour early (by 5:00 PM IST) so it goes live on time.\n")
        sb.append("2. Export clean 9:16 videos without watermarks & upload separately to YouTube Shorts + Instagram Reels.\n")
        sb.append("3. On Wednesday & Saturday, link Tuesday's and Friday's Long Videos in YouTube's \"Related Video\" section.")

        AlertDialog.Builder(this)
            .setTitle("🎬 Full-Time Content Manager Plan")
            .setMessage(sb.toString())
            .setPositiveButton("Got It", null)
            .show()
    }

    private fun showDreamPopupCustomizerDialog() {
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 24, 44, 10) }
        val etTimes = EditText(this).apply {
            hint = "6 Pop-up Times (HH:mm, comma separated)"
            setText(store.getDreamPopupTimes().joinToString(","))
        }
        val etMsg = EditText(this).apply {
            hint = "Maa-er kosto / sopno message"
            minLines = 5
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            setText(store.getDreamPopupMessage())
        }
        val cbOn = CheckBox(this).apply {
            text = "Enable 6x Daily Maa-er Kosto Pop-ups"
            isChecked = store.isDreamPopupsEnabled()
        }
        lay.addView(TextView(this).apply { text = "6 Daily Pop-up Times (24h HH:mm):" }); lay.addView(etTimes)
        lay.addView(TextView(this).apply { text = "Aman's Emotional Maa-er Kosto Message:" }); lay.addView(etMsg)
        lay.addView(cbOn)

        val scroll = ScrollView(this).apply { addView(lay) }
        AlertDialog.Builder(this)
            .setTitle("💔 Customize 6x Maa-er Kosto Pop-ups")
            .setView(scroll)
            .setPositiveButton("Save") { _, _ ->
                val parsed = etTimes.text.toString().split(",").map { it.trim() }.filter { it.matches(Regex("^\\d{2}:\\d{2}$")) }
                if (parsed.isNotEmpty()) store.setDreamPopupTimes(parsed.take(6))
                store.setDreamPopupMessage(etMsg.text.toString())
                store.setDreamPopupsEnabled(cbOn.isChecked)
                Toast.makeText(this, "✅ 6x Maa-er Kosto Pop-ups Saved!", Toast.LENGTH_SHORT).show()
                refreshUI()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun renderGymTab() {
        tvGymWeightStatus.text = "Current: ${String.format(Locale.US, "%.1f", store.getCurrentWeightKg())} kg  →  Goal: 52–55 kg"
        val gDays = store.getTotalGymDaysDone()
        val gPct = store.getGymConsistencyPct()
        tvGymDaysProgress.text = "🔥 Gym Days Done: $gDays / 130 ($gPct%)"
        pbGymDays.progress = gPct
        val todayDone = store.isTodayGymCompleted()
        btnMarkGymDone.text = if (todayDone) "✅ Today Done" else "✓ Mark Gym Done"
        val wPct = store.getWeightProgressPct()
        tvGymWeightPct.text = "⚖️ Weight Gain Progress (45 → 53 kg): $wPct%"
        pbGymWeight.progress = wPct

        val workouts: Map<String, Pair<String, List<Pair<String, String>>>> = mapOf(
            "MON" to ("MONDAY: Push (Chest, Shoulders, Triceps)" to listOf(
                "w0" to "Warm-up (5–7m): Arm circles, wrist mobility, 15 squats, 10 incline push-ups",
                "m1" to "1. Push-up Bar Regular Push-ups: 4 x 8–15 (90s rest)",
                "m2" to "2. Decline Push-ups: 3 x 8–12 (90s rest)",
                "m3" to "3. Dumbbell Shoulder Press (3kg): 4 x 15–20 (60s rest)",
                "m4" to "4. Dumbbell Lateral Raises (3kg): 4 x 15–20 (60s rest)",
                "m5" to "5. Chair/Bed Tricep Dips: 3 x 10–15 (60s rest)",
                "m6" to "6. Dumbbell Overhead Tricep Ext (3kg): 3 x 15–20 (60s rest)"
            )),
            "TUE" to ("TUESDAY: Pull (Back, Biceps, Rear Delts)" to listOf(
                "w0" to "Warm-up (5–7m): Arm circles, shoulder mobility, 15 squats",
                "t1" to "1. Backpack/DB Bent-Over Rows: 4 x 12–15 (90s rest)",
                "t2" to "2. Towel/Doorway Rows (or Superman Hold): 3 x 12–15 (60s rest)",
                "t3" to "3. Dumbbell Rear Delt Fly (3kg): 3 x 15–20 (60s rest)",
                "t4" to "4. Dumbbell Bicep Curls (3s slow): 4 x 15–20 (60s rest)",
                "t5" to "5. Dumbbell Hammer Curls: 3 x 15–20 (60s rest)",
                "t6" to "6. Concentration Curls (3kg): 3 x 12–15 (45s rest)"
            )),
            "WED" to ("WEDNESDAY: Active Rest & Recovery" to listOf(
                "r1" to "Light walk (5,000–6,000 steps) + Full-body stretching (15m)",
                "r2" to "Hit 80–95g Protein + 3.5L Water + Afternoon Power Nap"
            )),
            "THU" to ("THURSDAY: Legs & Core" to listOf(
                "w0" to "Warm-up (5–7m): Hip circles, 15 bodyweight squats, ankle mobility",
                "th1" to "1. Bodyweight / Backpack Squats: 4 x 15–20 (90s rest)",
                "th2" to "2. Bulgarian Split Squats: 3 x 10–12/leg (90s rest)",
                "th3" to "3. Dumbbell Romanian Deadlifts (RDL): 3 x 15–20 (60s rest)",
                "th4" to "4. Single-Leg Standing Calf Raises: 4 x 20–25 (45s rest)",
                "th5" to "5. Lying Leg Raises: 3 x 12–15 (45s rest)",
                "th6" to "6. Forearm Plank: 3 x 45–60 sec (60s rest)"
            )),
            "FRI" to ("FRIDAY: Upper Body (Aesthetic Focus)" to listOf(
                "w0" to "Warm-up (5–7m): Arm circles, wrist mobility, 10 incline push-ups",
                "f1" to "1. Wide-Grip Push-up Bar Push-ups: 4 x 10–15 (90s rest)",
                "f2" to "2. Pike Push-ups: 3 x 8–12 (90s rest)",
                "f3" to "3. Single-Arm Backpack Rows: 4 x 12–15 (60s rest)",
                "f4" to "4. Dumbbell Lateral Raises (3kg): 4 x 15–20 (60s rest)",
                "f5" to "5. Diamond / Close-Grip Push-ups: 3 x 8–12 (60s rest)",
                "f6" to "6. Dumbbell Zottman Curls: 3 x 12–15 (60s rest)"
            )),
            "SAT" to ("SATURDAY: Active Rest & Recovery" to listOf(
                "r1" to "Light walk (5,000–6,000 steps) + Stretching",
                "r2" to "Hit 80–95g Protein + Sleep Discipline (1:00 AM)"
            )),
            "SUN" to ("SUNDAY: Full Body + Weak Points" to listOf(
                "w0" to "Warm-up (5–7m): Full mobility + 15 squats + 10 push-ups",
                "s1" to "1. Slow-Tempo Push-up Bar Push-ups (3s down): 3 x 10–15 (90s rest)",
                "s2" to "2. Backpack Lunges: 3 x 12/leg (90s rest)",
                "s3" to "3. Backpack Rows: 3 x 15 (60s rest)",
                "s4" to "4. Lateral Raises + Front Raises: 3 x 15 each (60s rest)",
                "s5" to "5. Bicep Curls + Tricep Dips (Superset): 3 x 12–15 (60s rest)",
                "s6" to "6. Bicycle Crunches: 3 x 20 (45s rest)"
            ))
        )

        val (title, exList) = workouts[selectedGymDay] ?: workouts["MON"]!!
        tvGymWorkoutTitle.text = "🔥 $title"
        gymExercisesContainer.removeAllViews()
        val doneSet = store.getGymCheckedSet(selectedGymDay)
        for ((exId, label) in exList) {
            val cb = CheckBox(this).apply {
                text = label
                setTextColor(android.graphics.Color.parseColor("#E2E8F0"))
                textSize = 12f
                isChecked = doneSet.contains(exId)
                setPadding(6, 8, 6, 8)
                setOnClickListener {
                    store.toggleGymExercise(selectedGymDay, exId)
                    VibrationHelper.tap(this@MainActivity)
                    val checkedCnt = store.getGymCheckedSet(selectedGymDay).size
                    if (checkedCnt >= 3 && !store.isTodayGymCompleted()) {
                        store.setTodayGymCompleted(true)
                    }
                    renderGymTab()
                }
            }
            gymExercisesContainer.addView(cb)
        }

        val exTotal = exList.size.coerceAtLeast(1)
        val exDone = doneSet.size.coerceAtMost(exTotal)
        val exPct = (exDone * 100) / exTotal
        tvTodayWorkoutPct.text = "Today's Workout ($selectedGymDay): $exDone / $exTotal Exercises ($exPct%)"
        pbTodayWorkout.progress = exPct

        // Diet & Protein Checklist
        val meals = listOf(
            "m1" to "9:00 AM Breakfast: 60g Sattu + 1–2 Bananas (~15g protein)",
            "m2" to "12:00 PM Brunch: 1.5 katori Rice + Dal + Sabzi + 2 Eggs/Chicken (~22g)",
            "m3" to "2:30 PM Lunch: 2 katori Rice + Dal/Sabzi + 1 katori Dahi (~15g)",
            "m4" to "6:00 PM Pre-Workout: 1–2 Boiled Potatoes or 1 Banana (~4g)",
            "m5" to "8:15 PM Post-Workout: 50g Soya Chunks boiled & sautéed (~26g)",
            "m6" to "9:30 PM Dinner: 1.5–2 katori Rice + 2 Eggs/Chicken + Sabzi (~20g)"
        )
        gymDietContainer.removeAllViews()
        val dietDone = store.getDietCheckedSet()
        for ((mId, mLabel) in meals) {
            val cb = CheckBox(this).apply {
                text = mLabel
                setTextColor(android.graphics.Color.parseColor("#D1FAE5"))
                textSize = 12f
                isChecked = dietDone.contains(mId)
                setPadding(6, 7, 6, 7)
                setOnClickListener {
                    store.toggleDietMeal(mId)
                    VibrationHelper.tap(this@MainActivity)
                    refreshGymProteinHeader()
                }
            }
            gymDietContainer.addView(cb)
        }
        refreshGymProteinHeader()
    }

    private fun refreshGymProteinHeader() {
        val prot = store.getTodayProteinGrams()
        tvGymProtein.text = "$prot / 90g Protein"
        pbGymProtein.progress = prot.coerceAtMost(95)
    }

    private fun triggerIdeaAlertNow(specificId: String) {
        try {
            val i = Intent(this, TransformForegroundService::class.java).apply {
                action = TransformForegroundService.ACTION_TEST_IDEA_ALERT
                if (specificId.isNotBlank()) putExtra("specific_idea_id", specificId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i) else startService(i)
            Toast.makeText(this, "💡 Idea Spark Notification Sent!", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Alert error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderIdeaVault() {
        val all = store.getIdeas()
        val activeList = all.filter { it.status != "DONE" }
        val highList = activeList.filter { it.priority >= 2 }
        val doneList = all.filter { it.status == "DONE" }

        val alertStatus = if (store.isIdeaAlertsEnabled()) {
            val hrs = store.getIdeaAlertIntervalMin() / 60
            val remMin = store.getIdeaAlertIntervalMin() % 60
            val ivLabel = if (hrs > 0 && remMin == 0) "Every ${hrs}h" else "Every ${store.getIdeaAlertIntervalMin()}m"
            "🔔 Alerts ON ($ivLabel • 9AM–10:30PM)"
        } else {
            "🔕 Alerts OFF"
        }
        tvIdeaVaultSub.text = "Active: ${activeList.size} • Done: ${doneList.size}  •  $alertStatus"

        btnIdeaFilterActive.text = "Active (${activeList.size})"
        btnIdeaFilterHigh.text = "🔥 High (${highList.size})"
        btnIdeaFilterDone.text = "✅ Done (${doneList.size})"

        fun styleFilter(b: Button, selected: Boolean) {
            b.setBackgroundResource(if (selected) R.drawable.bg_btn_gold else R.drawable.bg_btn_surface)
            b.setTextColor(android.graphics.Color.parseColor(if (selected) "#05070E" else "#CBD5E1"))
        }
        styleFilter(btnIdeaFilterActive, ideaFilterMode == "ACTIVE")
        styleFilter(btnIdeaFilterHigh, ideaFilterMode == "HIGH")
        styleFilter(btnIdeaFilterDone, ideaFilterMode == "DONE")

        val shown = when (ideaFilterMode) {
            "HIGH" -> highList
            "DONE" -> doneList
            else -> activeList
        }.sortedWith(compareByDescending<IdeaItem> { it.priority })

        ideaListContainer.removeAllViews()
        if (shown.isEmpty()) {
            val emptyTv = TextView(this).apply {
                text = when (ideaFilterMode) {
                    "HIGH" -> "Kono 🔥 High-priority idea nei. Important idea-te 🔥 High set kore rakho!"
                    "DONE" -> "Ekhono kono idea complete kora hoyni — ekta pick kore aaj shuru koro!"
                    else -> "Kono idea nei ekhono! Uporer box-e notun idea likhe Quick Save tap koro."
                }
                setTextColor(android.graphics.Color.parseColor("#94A3B8"))
                textSize = 12f
                setPadding(12, 16, 12, 12)
            }
            ideaListContainer.addView(emptyTv)
            return
        }

        shown.forEach { idea ->
            val catEmoji = when (idea.category) {
                "CONTENT" -> "🎬"
                "BUSINESS" -> "💰"
                "DESIGN" -> "🎨"
                "APP" -> "📱"
                else -> "🧠"
            }
            val prioBadge = if (idea.priority >= 2) "🔥 HIGH" else "⚡ NORMAL"
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(if (idea.status == "DONE") R.drawable.bg_card_emerald else if (idea.priority >= 2) R.drawable.bg_card_cyan else R.drawable.bg_card)
                setPadding(28, 22, 28, 22)
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.bottomMargin = 16
                layoutParams = lp
                setOnClickListener { showIdeaDetailSheet(idea) }
            }
            val tvMeta = TextView(this).apply {
                text = "$catEmoji ${idea.category}  •  $prioBadge  •  ${idea.createdDate}"
                setTextColor(android.graphics.Color.parseColor("#FBBF24"))
                textSize = 10f
            }
            val tvTitle = TextView(this).apply {
                text = if (idea.status == "DONE") "✅ ${idea.title}" else "💡 ${idea.title}"
                setTextColor(android.graphics.Color.WHITE)
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, 6, 0, 4)
            }
            card.addView(tvMeta)
            card.addView(tvTitle)
            if (idea.details.isNotBlank()) {
                val tvDet = TextView(this).apply {
                    text = idea.details.take(120) + if (idea.details.length > 120) "..." else ""
                    setTextColor(android.graphics.Color.parseColor("#CBD5E1"))
                    textSize = 12f
                }
                card.addView(tvDet)
            }
            if (idea.nextStep.isNotBlank()) {
                val tvStep = TextView(this).apply {
                    text = "▶ Plan: ${idea.nextStep.replace("\n", " ").take(110)}" + if (idea.nextStep.length > 110) "..." else ""
                    setTextColor(android.graphics.Color.parseColor("#38BDF8"))
                    textSize = 11f
                    setPadding(0, 6, 0, 0)
                }
                card.addView(tvStep)
            }
            ideaListContainer.addView(card)
        }
    }

    private fun showAddOrEditIdeaDialog(existing: IdeaItem?, prefillTitle: String = "") {
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 24, 44, 10) }
        val etTitle = EditText(this).apply {
            hint = "Idea Title (e.g. GTA 6 map breakdown video)"
            setText(existing?.title ?: prefillTitle)
        }
        val categories = arrayOf("CONTENT", "BUSINESS", "DESIGN", "APP", "LIFE")
        var catIdx = categories.indexOf(existing?.category ?: "CONTENT").coerceAtLeast(0)
        val btnCat = Button(this).apply { text = "Category: ${categories[catIdx]} (Tap to switch)" }
        btnCat.setOnClickListener {
            catIdx = (catIdx + 1) % categories.size
            btnCat.text = "Category: ${categories[catIdx]} (Tap to switch)"
        }
        var prio = existing?.priority ?: 1
        val btnPrio = Button(this).apply { text = if (prio >= 2) "Priority: 🔥 HIGH (Tap to toggle)" else "Priority: ⚡ NORMAL (Tap to toggle)" }
        btnPrio.setOnClickListener {
            prio = if (prio >= 2) 1 else 2
            btnPrio.text = if (prio >= 2) "Priority: 🔥 HIGH (Tap to toggle)" else "Priority: ⚡ NORMAL (Tap to toggle)"
        }
        val etDetails = EditText(this).apply {
            hint = "Details / Notes (optional)"
            minLines = 2
            setText(existing?.details ?: "")
        }
        val etNext = EditText(this).apply {
            hint = "First Action Step / Plan (optional — or use AI Better Plan later)"
            minLines = 2
            setText(existing?.nextStep ?: "")
        }
        lay.addView(etTitle); lay.addView(btnCat); lay.addView(btnPrio); lay.addView(etDetails); lay.addView(etNext)

        AlertDialog.Builder(this)
            .setTitle(if (existing == null) "💡 Add New Idea" else "✏ Edit Idea")
            .setView(ScrollView(this).apply { addView(lay) })
            .setPositiveButton("SAVE IDEA") { _, _ ->
                val t = etTitle.text.toString().trim()
                if (t.isBlank()) {
                    Toast.makeText(this, "Idea title likho!", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (existing == null) {
                    store.addIdea(t, etDetails.text.toString(), categories[catIdx], prio, etNext.text.toString())
                    etQuickIdea.setText("")
                    Toast.makeText(this, "💡 Idea Saved to Vault!", Toast.LENGTH_SHORT).show()
                } else {
                    store.updateIdea(
                        existing.copy(
                            title = t,
                            details = etDetails.text.toString().trim(),
                            category = categories[catIdx],
                            priority = prio,
                            nextStep = etNext.text.toString().trim()
                        )
                    )
                    Toast.makeText(this, "✅ Idea Updated!", Toast.LENGTH_SHORT).show()
                }
                VibrationHelper.success(this)
                renderIdeaVault()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showIdeaDetailSheet(idea: IdeaItem) {
        val sb = StringBuilder()
        sb.append("Category: ${idea.category}  |  Priority: ${if (idea.priority >= 2) "🔥 HIGH" else "⚡ NORMAL"}\n")
        sb.append("Added: ${idea.createdDate}  |  Status: ${idea.status}\n\n")
        if (idea.details.isNotBlank()) sb.append("📝 Details:\n${idea.details}\n\n")
        if (idea.nextStep.isNotBlank()) sb.append("▶ Action Plan:\n${idea.nextStep}\n")
        else sb.append("▶ Action Plan: (Tap '✨ AI Better Plan' to build a step-by-step plan!)")

        val options = arrayOf(
            "✨ Generate AI Better Plan (Gemini)",
            if (idea.status == "DONE") "↩ Reopen Idea (Active)" else "✅ Mark as Done",
            if (idea.priority >= 2) "⚡ Change to Normal Priority" else "🔥 Mark as High Priority",
            "✏ Edit Idea & Notes",
            "🔔 Send Notification Alert Now",
            "🗑 Delete Idea"
        )
        AlertDialog.Builder(this)
            .setTitle("💡 ${idea.title}")
            .setMessage(sb.toString())
            .setPositiveButton("Actions") { _, _ ->
                AlertDialog.Builder(this)
                    .setTitle("Choose Action")
                    .setItems(options) { _, which ->
                        when (which) {
                            0 -> {
                                Toast.makeText(this, "✨ Gemini building step-by-step plan...", Toast.LENGTH_SHORT).show()
                                Thread {
                                    val (ok, plan) = AiGatekeeperEngine.expandIdeaToActionPlan(idea, store)
                                    runOnUiThread {
                                        if (isFinishing || isDestroyed) return@runOnUiThread
                                        if (ok) {
                                            val updated = idea.copy(nextStep = plan)
                                            store.updateIdea(updated)
                                            VibrationHelper.success(this)
                                            renderIdeaVault()
                                            AlertDialog.Builder(this)
                                                .setTitle("✨ AI Better Plan Saved!")
                                                .setMessage(plan)
                                                .setPositiveButton("Awesome", null)
                                                .show()
                                        } else {
                                            Toast.makeText(this, plan, Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }.start()
                            }
                            1 -> {
                                store.toggleIdeaDone(idea.id)
                                VibrationHelper.success(this)
                                renderIdeaVault()
                            }
                            2 -> {
                                store.updateIdea(idea.copy(priority = if (idea.priority >= 2) 1 else 2))
                                VibrationHelper.tap(this)
                                renderIdeaVault()
                            }
                            3 -> showAddOrEditIdeaDialog(idea)
                            4 -> triggerIdeaAlertNow(idea.id)
                            5 -> {
                                store.deleteIdea(idea.id)
                                Toast.makeText(this, "🗑 Idea deleted.", Toast.LENGTH_SHORT).show()
                                renderIdeaVault()
                            }
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
            .setNeutralButton(if (idea.status == "DONE") "Reopen" else "✅ Done") { _, _ ->
                store.toggleIdeaDone(idea.id)
                VibrationHelper.success(this)
                renderIdeaVault()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showIdeaAlertSettingsDialog() {
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 24, 44, 12) }
        val cbEnable = CheckBox(this).apply {
            text = "Enable Auto Idea Spark Notifications (9:00 AM – 10:30 PM)"
            isChecked = store.isIdeaAlertsEnabled()
        }
        val intervals = listOf(120 to "Every 2 Hours", 180 to "Every 3 Hours", 240 to "Every 4 Hours (Best)", 360 to "Every 6 Hours")
        var selectedMin = store.getIdeaAlertIntervalMin()
        val tvInt = TextView(this).apply {
            text = "\nAlert Frequency: Every ${selectedMin / 60}h (${selectedMin} min)"
            setPadding(0, 10, 0, 8)
        }
        lay.addView(cbEnable)
        lay.addView(tvInt)
        intervals.forEach { (mins, label) ->
            val b = Button(this).apply {
                text = if (selectedMin == mins) "✓ $label" else label
                setOnClickListener {
                    selectedMin = mins
                    tvInt.text = "\nAlert Frequency: $label"
                    Toast.makeText(this@MainActivity, "Selected: $label", Toast.LENGTH_SHORT).show()
                }
            }
            lay.addView(b)
        }
        val btnTest = Button(this).apply {
            text = "⚡ Send Test Idea Notification Now"
            setOnClickListener { triggerIdeaAlertNow("") }
        }
        lay.addView(btnTest)

        AlertDialog.Builder(this)
            .setTitle("🔔 Idea Spark Alert Plan")
            .setView(ScrollView(this).apply { addView(lay) })
            .setPositiveButton("SAVE") { _, _ ->
                store.setIdeaAlertsEnabled(cbEnable.isChecked)
                store.setIdeaAlertIntervalMin(selectedMin)
                VibrationHelper.success(this)
                Toast.makeText(this, "✅ Idea Alert Settings Saved!", Toast.LENGTH_SHORT).show()
                renderIdeaVault()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun openUrgePanic() {
        startActivity(Intent(this, UrgePanicActivity::class.java).putExtra("mode", "PANIC"))
    }

    private fun renderNoFapSection() {
        val d = store.getNoFapStreakDays()
        val best = store.getNoFapBestStreak()
        val urges = store.getNoFapUrgesSurvived()
        val rank = store.getNoFapRank(d)
        val checkedToday = store.isNoFapCheckedInToday()

        tvNoFapMain.text = "DAY $d / 30 CLEAN  •  $rank"
        pbNoFap30.progress = d.coerceAtMost(30)
        tvNoFapMeta.text = "Best: ${best}d  •  Urges Beat: $urges  •  ${store.getNoFapNextMilestone(d)}"
        btnNoFapMarkClean.text = if (checkedToday) "✅ Today Clean Done ✓" else "✅ Mark Today Clean"

        noFapGridContainer.removeAllViews()
        val filled = d.coerceIn(0, 30)
        for (rowIdx in 0 until 2) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.bottomMargin = if (rowIdx == 0) 6 else 0
                layoutParams = lp
            }
            for (col in 0 until 15) {
                val dayNum = rowIdx * 15 + col + 1
                val cell = TextView(this).apply {
                    text = if (dayNum <= filled) "✓" else "$dayNum"
                    gravity = android.view.Gravity.CENTER
                    textSize = 8f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    val bgColor = when {
                        dayNum <= filled -> "#10B981"
                        dayNum == filled + 1 -> "#F59E0B"
                        else -> "#1E293B"
                    }
                    val txtColor = if (dayNum <= filled + 1) "#04101B" else "#64748B"
                    setBackgroundColor(android.graphics.Color.parseColor(bgColor))
                    setTextColor(android.graphics.Color.parseColor(txtColor))
                    val lp = LinearLayout.LayoutParams(0, 34, 1f)
                    if (col < 14) lp.marginEnd = 4
                    layoutParams = lp
                }
                row.addView(cell)
            }
            noFapGridContainer.addView(row)
        }

        tvMindNoFapPledge.text = store.getNoFapPledge()
        val trap = store.getNoFapLastTriggerWarning()
        tvMindNoFapLastTrap.text = if (trap.isNotBlank()) trap else "🛡️ Zero relapses logged — keep the chain unbroken!"
        val trigCount = store.getNoFapTriggersJson().length()
        btnViewNoFapTriggers.text = "📋 Triggers ($trigCount)"
    }

    private fun showNoFapRelapseDialog() {
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 24, 44, 10) }
        val tv = TextView(this).apply {
            text = "Honest accountability: Streak reset hoye Day 0 hobe (Best: ${store.getNoFapBestStreak()}d safe thakbe).\n\nKon somoy ar kiser jonno trigger holo likho jate same trap-e ar na poro:"
        }
        val etTrig = EditText(this).apply {
            hint = "e.g. Raat 12tay eka Reels / stress / boredom"
            minLines = 2
        }
        lay.addView(tv); lay.addView(etTrig)
        AlertDialog.Builder(this)
            .setTitle("↺ Honest Relapse & Trigger Log")
            .setView(lay)
            .setPositiveButton("LOG & RESET TO DAY 0") { _, _ ->
                val trig = etTrig.text.toString().trim()
                if (trig.length < 4) {
                    Toast.makeText(this, "Trigger-ta likho age!", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                store.logNoFapRelapse(trig)
                VibrationHelper.strongAlert(this)
                Toast.makeText(this, "Trigger saved. Notun kore Day 1 start koro!", Toast.LENGTH_LONG).show()
                refreshUI()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEditNoFapPledgeDialog() {
        val et = EditText(this).apply {
            setText(store.getNoFapPledge())
            minLines = 4
            setPadding(36, 24, 36, 24)
        }
        AlertDialog.Builder(this)
            .setTitle("✏ Edit Your 30-Day Clean Pledge")
            .setView(et)
            .setPositiveButton("SAVE PLEDGE") { _, _ ->
                store.setNoFapPledge(et.text.toString())
                VibrationHelper.success(this)
                Toast.makeText(this, "✅ Pledge Updated!", Toast.LENGTH_SHORT).show()
                refreshUI()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showNoFapTriggersDialog() {
        val arr = store.getNoFapTriggersJson()
        if (arr.length() == 0) {
            Toast.makeText(this, "🛡️ Kono relapse trigger log nei! Keep staying clean!", Toast.LENGTH_LONG).show()
            return
        }
        val items = Array(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            "⚠️ ${o.optString("date")} ${o.optString("time")} (Lost ${o.optInt("lost_days")}d)\n→ ${o.optString("trigger")}"
        }
        AlertDialog.Builder(this)
            .setTitle("📋 Past Trigger Traps (${arr.length()})")
            .setItems(items, null)
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showNoFapGuardDialog() {
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 24, 44, 10) }
        val cb = CheckBox(this).apply {
            text = "Enable Auto High-Risk Clean Guard Alerts"
            isChecked = store.isNoFapGuardEnabled()
        }
        val tv = TextView(this).apply { text = "\nGuard Pop-up Times (24h HH:mm, comma-separated):" }
        val etTimes = EditText(this).apply {
            hint = "09:30,22:15,00:15"
            setText(store.getNoFapGuardTimes().joinToString(","))
        }
        val btnTestGuard = Button(this).apply {
            text = "▶ Test Guard Alert Now"
            setOnClickListener {
                startActivity(Intent(this@MainActivity, UrgePanicActivity::class.java).apply {
                    putExtra("mode", "GUARD")
                    putExtra("slot", "TEST GUARD")
                })
            }
        }
        lay.addView(cb); lay.addView(tv); lay.addView(etTimes); lay.addView(btnTestGuard)
        AlertDialog.Builder(this)
            .setTitle("🔔 30-Day Clean Guard Schedule")
            .setView(ScrollView(this).apply { addView(lay) })
            .setPositiveButton("SAVE") { _, _ ->
                store.setNoFapGuardEnabled(cb.isChecked)
                val parsed = etTimes.text.toString().split(",").map { it.trim() }.filter { it.matches(Regex("^\\d{2}:\\d{2}$")) }
                if (parsed.isNotEmpty()) store.setNoFapGuardTimes(parsed)
                VibrationHelper.success(this)
                Toast.makeText(this, "✅ Clean Guard Schedule Saved!", Toast.LENGTH_SHORT).show()
                refreshUI()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDuaScheduleDialog() {
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 24, 44, 12) }
        val cbM = CheckBox(this).apply {
            text = "Enable Mandatory Morning Wake-Up Dua + Tasbih + 1K Astag"
            isChecked = store.isMorningDuaEnabled()
        }
        var mH = store.getMorningDuaStartHour()
        var mM = store.getMorningDuaStartMin()
        val btnMTime = Button(this).apply { text = "🌅 Morning Start: ${format12HourAmPm(mH, mM)} (Tap to change)" }
        btnMTime.setOnClickListener {
            TimePickerDialog(this, { _, hr, min ->
                mH = hr.coerceIn(4, 12); mM = min
                btnMTime.text = "🌅 Morning Start: ${format12HourAmPm(mH, mM)}"
            }, mH, mM, false).show()
        }

        val cbS = CheckBox(this).apply {
            text = "Enable Mandatory Night Sleep Dua Popup"
            isChecked = store.isSleepDuaEnabled()
        }
        var sH = store.getSleepDuaStartHour()
        var sM = store.getSleepDuaStartMin()
        val btnSTime = Button(this).apply { text = "🌙 Sleep Dua Time: ${format12HourAmPm(sH, sM)} (Tap to change)" }
        btnSTime.setOnClickListener {
            TimePickerDialog(this, { _, hr, min ->
                sH = hr; sM = min
                btnSTime.text = "🌙 Sleep Dua Time: ${format12HourAmPm(sH, sM)}"
            }, sH, sM, false).show()
        }

        val btnTestM = Button(this).apply {
            text = "▶ Preview Morning Dua + 1K Astag Popup"
            setOnClickListener { startActivity(Intent(this@MainActivity, MorningDuaPopupActivity::class.java).putExtra("mandatory", false)) }
        }
        val btnTestS = Button(this).apply {
            text = "▶ Preview Night Sleep Dua Popup"
            setOnClickListener { startActivity(Intent(this@MainActivity, SleepDuaPopupActivity::class.java).putExtra("mandatory", false)) }
        }
        lay.addView(cbM); lay.addView(btnMTime); lay.addView(cbS); lay.addView(btnSTime); lay.addView(btnTestM); lay.addView(btnTestS)

        AlertDialog.Builder(this)
            .setTitle("🤲 Mandatory Morning & Sleep Dua Times")
            .setView(ScrollView(this).apply { addView(lay) })
            .setPositiveButton("SAVE") { _, _ ->
                store.setMorningDuaEnabled(cbM.isChecked)
                store.setMorningDuaStartTime(mH, mM)
                store.setSleepDuaEnabled(cbS.isChecked)
                store.setSleepDuaStartTime(sH, sM)
                VibrationHelper.success(this)
                Toast.makeText(this, "✅ Mandatory Dua Times Saved!", Toast.LENGTH_SHORT).show()
                refreshUI()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showApiAndSettingsDialog() {
        val lay = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 20, 48, 12) }
        val tv1 = TextView(this).apply { text = "AI API Key (Gemini / Groq / OpenRouter):" }
        val etGem = EditText(this).apply { setText(store.getGeminiKey()); hint = "AIzaSy..." }

        val btnTestGem = Button(this).apply { text = "⚡ Test Gemini API Key" }
        btnTestGem.setOnClickListener {
            val k = etGem.text.toString().trim()
            store.setGeminiKey(k)
            Toast.makeText(this, "Testing Gemini API...", Toast.LENGTH_SHORT).show()
            Thread {
                val (_, msg) = AiGatekeeperEngine.testGeminiApi(k)
                runOnUiThread { if (isFinishing || isDestroyed) return@runOnUiThread; Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
            }.start()
        }
        val btnExport = Button(this).apply { text = "💾 1-Tap Export Backup (Save 6-Month Data)" }
        btnExport.setOnClickListener {
            exportBackupLauncher.launch("TransformationOS_Day${store.getChallengeDay()}_Backup.json")
        }
        val btnImport = Button(this).apply { text = "📂 1-Tap Restore Backup (Load Saved Data)" }
        btnImport.setOnClickListener {
            importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }
        val btnTogglePill = Button(this).apply {
            text = if (store.isFloatingPillEnabled()) "📌 Floating Top Pill: ON (Tap to Hide)" else "📌 Floating Top Pill: OFF (Tap to Show)"
        }
        btnTogglePill.setOnClickListener {
            val next = !store.isFloatingPillEnabled()
            store.setFloatingPillEnabled(next)
            btnTogglePill.text = if (next) "📌 Floating Top Pill: ON (Tap to Hide)" else "📌 Floating Top Pill: OFF (Tap to Show)"
            notifyHudService()
        }
        val btnToggleStatusIcon = Button(this).apply {
            text = if (store.getStatusBarIconMode() == "PCT") "🔢 Status Bar Icon: Today % (Tap for Day)" else "🔢 Status Bar Icon: Day D# (Tap for %)"
        }
        btnToggleStatusIcon.setOnClickListener {
            val next = if (store.getStatusBarIconMode() == "DAY") "PCT" else "DAY"
            store.setStatusBarIconMode(next)
            btnToggleStatusIcon.text = if (next == "PCT") "🔢 Status Bar Icon: Today % (Tap for Day)" else "🔢 Status Bar Icon: Day D# (Tap for %)"
            notifyHudService()
        }
        val btnPerm = Button(this).apply { text = "🛡 Open 5-Check Shield Permissions Wizard" }
        btnPerm.setOnClickListener { showPermissionsWizard() }
        val btnOtaUpdate = Button(this).apply { text = "🔄 1-CLICK UPDATE APP (AUTO-DOWNLOAD)" }
        btnOtaUpdate.setOnClickListener {
            AppUpdater.checkAndInstallUpdate(this) {
                localApkPickerLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
            }
        }
        val btnLocalApk = Button(this).apply { text = "📂 INSTALL DOWNLOADED APK (FROM FILES)" }
        btnLocalApk.setOnClickListener {
            localApkPickerLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
        }

        val tvAutoBk = TextView(this).apply {
            text = "🛡️ Daily Auto-Backup: ON (Downloads)\nLast Auto-Backup: ${BackupManager.getLastAutoBackupLabel(this@MainActivity)}"
            setPadding(8, 12, 8, 12)
            textSize = 12f
        }
        val btnNuclear = Button(this).apply {
            val isOwner = dpm.isDeviceOwnerApp(packageName)
            text = if (isOwner) "☢️ Nuclear OS Uninstall Lock: ACTIVE (100% Unbreakable ✓)" else "☢️ Nuclear OS Uninstall Lock (Optional 1-Line Laptop ADB)"
        }
        btnNuclear.setOnClickListener { showNuclearLockGuideDialog() }
        val btnDuaSched = Button(this).apply {
            val mh = format12HourAmPm(store.getMorningDuaStartHour(), store.getMorningDuaStartMin())
            val sh = format12HourAmPm(store.getSleepDuaStartHour(), store.getSleepDuaStartMin())
            text = "🌅 Morning ($mh) & 🌙 Sleep ($sh) Mandatory Dua Times"
        }
        btnDuaSched.setOnClickListener { showDuaScheduleDialog() }
        val btnTestNight = Button(this).apply { text = "🌙 Test 11:00 PM Night Ritual (Clean → Content → Money → Routine)" }
        btnTestNight.setOnClickListener {
            startActivity(Intent(this, NightRitualPopupActivity::class.java).apply {
                putExtra("mandatory", false)
                putExtra("start_step", 1)
            })
        }
        lay.addView(btnOtaUpdate); lay.addView(btnLocalApk); lay.addView(tvAutoBk); lay.addView(btnExport); lay.addView(btnImport); lay.addView(btnTogglePill); lay.addView(btnToggleStatusIcon); lay.addView(btnNuclear); lay.addView(btnDuaSched); lay.addView(btnTestNight); lay.addView(tv1); lay.addView(etGem); lay.addView(btnTestGem); lay.addView(btnPerm)

        val scrollWrap = ScrollView(this).apply { addView(lay) }
        AlertDialog.Builder(this)
            .setTitle("⚙ Transformation OS Settings")
            .setView(scrollWrap)
            .setPositiveButton("SAVE") { _, _ ->
                store.setGeminiKey(etGem.text.toString())
                Toast.makeText(this, "API Keys & Settings Saved!", Toast.LENGTH_SHORT).show()
                refreshUI()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun hasUsageStatsPermission(): Boolean {
        return try {
            val appOps = getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
            val mode = appOps.unsafeCheckOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
            mode == android.app.AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) { false }
    }

    private fun showNuclearLockGuideDialog() {
        val isOwner = dpm.isDeviceOwnerApp(packageName)
        val cmd = "adb shell dpm set-device-owner com.personal.transformos/.TransformDeviceAdminReceiver"
        val msg = if (isOwner) {
            "☢️ NUCLEAR OS UNINSTALL LOCK IS ACTIVE!\n\nAndroid OS-er PackageManager level-e Transformation OS-er Uninstall permanently BLOCKED kora ache. Safe Mode ba Settings thekeo uninstall hobe na."
        } else {
            "Fortress Lock (Accessibility + Device Admin Screen-Lock) already ON ache.\n\nTobe 100% OS Kernel-level lock chaile (jekhane Safe Mode-eo uninstall hobe na):\n\n1. Phone-er Settings -> Users & Accounts theke sob Google/WhatsApp account temporarily remove koro (backup niye).\n2. Laptop-e USB connect kore USB Debugging ON koro.\n3. Laptop terminal-e ei 1 line run koro:\n\n$cmd\n\n4. Tarpor Google account abar login kore nao — Android OS nijei uninstall button permanently disable kore debe!"
        }
        AlertDialog.Builder(this)
            .setTitle("☢️ Nuclear OS Uninstall Lock")
            .setMessage(msg)
            .setPositiveButton("📋 Copy ADB Command") { _, _ ->
                val cb = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cb.setPrimaryClip(android.content.ClipData.newPlainText("ADB Device Owner Command", cmd))
                Toast.makeText(this, "📋 ADB command copied!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showPermissionsWizard() {
        val acc = isAccessibilityOn()
        val ov = Settings.canDrawOverlays(this)
        val bat = isBatteryUnrestricted()
        val adm = dpm.isAdminActive(adminComponent)
        val usg = hasUsageStatsPermission()
        val items = arrayOf(
            "${if (acc) "🔒" else "❌"} 1. Accessibility Service (${if (acc) "LOCKED ON" else "Tap to Enable"})",
            "${if (ov) "🔒" else "❌"} 2. Display Over Other Apps (${if (ov) "LOCKED ON" else "Tap to Enable"})",
            "${if (bat) "🔒" else "❌"} 3. Battery Unrestricted (${if (bat) "LOCKED ON" else "Tap to Enable"})",
            "${if (adm) "🔒" else "❌"} 4. Device Admin Anti-Uninstall (${if (adm) "LOCKED ON" else "Tap to Enable"})",
            "${if (usg) "🔒" else "❌"} 5. Usage Data Access (${if (usg) "LOCKED ON" else "Tap to Enable"})"
        )
        AlertDialog.Builder(this).setTitle("5-Check Shield Lock Status").setItems(items) { _, w ->
            val alreadyOn = when (w) { 0 -> acc; 1 -> ov; 2 -> bat; 3 -> adm; 4 -> usg; else -> false }
            if (alreadyOn) {
                Toast.makeText(this, "🔒 Already LOCKED ON! Cannot open settings to disable.", Toast.LENGTH_SHORT).show()
                return@setItems
            }
            when (w) {
                0 -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                1 -> startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                2 -> try {
                    startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                } catch (_: Exception) { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                3 -> startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                    putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Protects Transformation OS during your 6-Month Challenge.")
                })
                4 -> startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        }.show()
    }

    private fun switchTab(idx: Int) {
        tabHome.visibility = if (idx == 0) View.VISIBLE else View.GONE
        tabShield.visibility = if (idx == 1) View.VISIBLE else View.GONE
        tabRemind.visibility = if (idx == 2) View.VISIBLE else View.GONE
        tabMind.visibility = if (idx == 3) View.VISIBLE else View.GONE
        tabGym.visibility = if (idx == 4) View.VISIBLE else View.GONE
        navButtons.forEachIndexed { i, b ->
            b.setBackgroundResource(if (i == idx) R.drawable.bg_nav_active else android.R.color.transparent)
            b.setTextColor(ContextCompat.getColor(this, if (i == idx) android.R.color.white else android.R.color.darker_gray))
        }
    }

    private fun loadApps() {
        Thread {
            val pm = packageManager
            val blocked = store.getBlockedApps()
            val list = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .mapNotNull { ri ->
                    val pkg = ri.activityInfo.packageName
                    if (pkg == packageName) null else ShieldAppRow(ri.loadLabel(pm).toString(), pkg, ri.loadIcon(pm), blocked.contains(pkg))
                }.distinctBy { it.pkg }
                .sortedWith(compareByDescending<ShieldAppRow> { it.blocked }.thenBy { it.name.lowercase() })
            runOnUiThread { if (isFinishing || isDestroyed) return@runOnUiThread; allApps = list; filterApps(etSearchApps.text?.toString() ?: "") }
        }.start()
    }

    private fun filterApps(q: String) {
        val low = q.trim().lowercase()
        appAdapter.update(if (low.isEmpty()) allApps else allApps.filter { it.name.lowercase().contains(low) || it.pkg.lowercase().contains(low) })
    }

    private fun refreshUI() {
        val day = store.getChallengeDay()
        val daily = store.getDailyProgressPct()
        val weekly = store.getWeeklyProgressPct()
        val sixM = store.getSixMonthProgressPct()
        val missed = store.getMissedProgressPct()

        tvHeaderDay.text = "DAY $day / 180"
        ringView.setProgress(daily, sixM, day)
        val (hmScores, hmToday) = store.getHeatmapScores()
        heatmapView.setHeatmapData(hmScores, hmToday)
        val astag = store.getAstagToday()
        tvAstagCount.text = "$astag / 1000"
        pbAstag.progress = astag.coerceAtMost(1000)
        btnOpenMorningDua.text = "🌅 Morning Dua (${store.getMorningDuaStatusLabel()})"
        val sleepLbl = if (store.isSleepDuaDoneToday()) "✅ Done" else format12HourAmPm(store.getSleepDuaStartHour(), store.getSleepDuaStartMin())
        btnOpenSleepDua.text = "🌙 Sleep Dua ($sleepLbl)"
        renderContentCalendar()
        tvDreamTimesSummary.text = "6x Maa-er Kosto Pop-ups: ${store.getDreamPopupTimes().joinToString(", ")} (${if (store.isDreamPopupsEnabled()) "ON" else "OFF"})"
        val savedCount = store.getOrInitTomorrowRoutineTasks().size
        tvTomorrowRoutineStatus.text = "🔁 $savedCount Reusable Tasks Saved (Tap any task to edit • Auto-carries to tomorrow)"
        renderMoneyCard()
        renderGymTab()
        TransformWidgetProvider.updateAll(this)
        notifyHudService()
        tvHeroSubtitle.text = "LOOK • BODY • MONEY • POWER • 5 WAQT NAMAJ • BUSINESS"

        pbDaily.progress = daily; tvDailyPct.text = "$daily%"
        pbWeekly.progress = weekly; tvWeeklyPct.text = "$weekly%"
        pbSixMonth.progress = sixM; tvSixMonthPct.text = "$sixM%"
        pbMissed.progress = missed; tvMissedPct.text = "$missed% (Tap)"

        val wDrunk = store.getWaterGlassesToday()
        val wTarget = store.getWaterTargetGlasses()
        val wLiters = String.format(Locale.US, "%.2f / %.1f L", store.getWaterMlToday() / 1000.0, store.getWaterTargetMl() / 1000.0)
        tvWaterQuick.text = "💧 $wDrunk / $wTarget Glasses (${store.getWaterGlassMl()}ml • $wLiters)"
        tvTargetGlassCount.text = "$wTarget gl"
        pbWaterQuick.progress = store.getWaterProgressPct()

        routineAdapter.update(store.getRoutineTasks())

        // Tab 2: Shield
        val acc = isAccessibilityOn(); val ov = Settings.canDrawOverlays(this)
        val bat = isBatteryUnrestricted(); val adm = dpm.isAdminActive(adminComponent)
        val okCnt = listOf(acc, ov, bat, adm).count { it }
        val isOwner = dpm.isDeviceOwnerApp(packageName)
        val adminLabel = when { isOwner -> "OS-OWNER✓"; adm -> "LOCKED✓"; else -> "✗" }
        tvShieldHealth.text = "Shield: $okCnt/4 • Acc:${if (acc) "✓" else "✗"} • Ov:${if (ov) "✓" else "✗"} • Bat:${if (bat) "✓" else "✗"} • Admin:$adminLabel"
        btnFixBlocker.text = if (okCnt == 4) "All 4 Shields Active ✓" else "FIX BLOCKER ($okCnt/4) →"
        btnToggleDnsLock.text = if (store.isDnsGuardLocked()) "🔒 Private DNS Lock: ACTIVE (Zero Bypass ✓)" else "🔓 Lock Private DNS Settings (Set Cloudflare First)"

        val instaLim = store.getInstaDailyLimitMin()
        val lockTag = when { !store.isAnyInstaBlocked() -> "🔓 UNBLOCKED (Toggle OFF)"; store.isInstaLockedBefore1PM() -> "🔒 LOCKED <1PM"; store.isWedSatMorningWindow() -> "OPEN (WED/SAT 8–10:30)"; else -> "OPEN" }
        tvInstaStats.text = "Instagram [$lockTag]: ${store.getInstaUsedMin()} / $instaLim min (Hard Max: 60m)"
        sbInstaLimit.progress = instaLim - TransformStore.INSTA_MIN_LIMIT_MIN
        tvHardcoreStatus.text = if (store.isHardcoreActive()) {
            "🔥 HARDCORE LOCK ACTIVE (${((store.getHardcoreUntil() - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1)}m left)"
        } else "Hardcore Mode: Ready (Zero Bypass)"
        tvPornCount.text = "🔒 Permanent Porn Blocker: ALWAYS ON  •  Blocked Today: ${store.getPornBlocksToday()}"

        // Tab 3: Remind
        swChallengePopups.isChecked = store.isChallengePopupEnabled()
        swWaterAlerts.isChecked = store.isWaterAlertsEnabled()
        val sh = store.getWaterStartHour()
        val eh = store.getWaterEndHour()
        val shLabel = if (sh < 12) "$sh:00 AM" else "${if (sh == 12) 12 else sh - 12}:00 PM"
        val ehLabel = when (eh) { 24 -> "12:00 AM"; 12 -> "12:00 PM"; else -> "${eh - 12}:00 PM" }
        btnWaterStartHr.text = "Start: $shLabel"
        btnWaterEndHr.text = "Stop: $ehLabel (Quiet Night)"
        val intTag = if (store.getWaterCustomIntervalMin() == 0) "Auto (${store.getWaterIntervalMin()}m)" else "${store.getWaterCustomIntervalMin()}m"
        tvWaterSchedInfo.text = "Target: ${String.format(Locale.US, "%.2f", store.getWaterTargetMl() / 1000.0)}L ($wTarget × ${store.getWaterGlassMl()}ml) • Every $intTag • Active $shLabel–$ehLabel"
        val rems = store.getMediaReminders()
        tvMediaCount.text = "Scheduled Media Reminders (${rems.size})"
        reminderAdapter.update(rems)

        // Tab 4: Mind & 30-Day Clean Warrior
        renderNoFapSection()
        renderIdeaVault() 


    }

    private fun isAccessibilityOn(): Boolean {
        val am = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
    }

    private fun isBatteryUnrestricted(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun notifyHudService() {
        try {
            startService(Intent(this, TransformForegroundService::class.java).apply {
                action = TransformForegroundService.ACTION_REFRESH_HUD
            })
        } catch (_: Exception) {}
    }

    private fun startBackgroundService() {
        try { ContextCompat.startForegroundService(this, Intent(this, TransformForegroundService::class.java)) } catch (_: Exception) {}
    }

    private fun requestBasicPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
        }
    }
}
