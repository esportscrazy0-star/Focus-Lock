package com.personal.transformos

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SelfVideoPopupActivity : AppCompatActivity() {

    private lateinit var store: TransformStore
    private lateinit var tvProgress: TextView
    private lateinit var btnStartCam: Button
    private lateinit var btnPlayLast: Button
    private var currentVideoFile: File? = null
    private var currentSlot: String = "CHECK-IN"

    private val videoCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val file = currentVideoFile
        if (result.resultCode == Activity.RESULT_OK && file != null && file.exists() && file.length() > 0L) {
            store.addSelfVideoRecord(file.absolutePath, currentSlot)
            copyVideoToGallery(file)
            VibrationHelper.success(this)
            val done = store.getSelfVideosTodayCount()
            val target = store.getSelfVideoTimes().size
            tvProgress.text = "✅ VIDEO SAVED! Recorded Today: $done / $target\n(Saved in Gallery -> Movies/TransformationOS_Diary)"
            btnStartCam.text = "🎥 RECORD ANOTHER VIDEO"
            btnPlayLast.visibility = View.VISIBLE
            Toast.makeText(this, "✅ Self-Video Saved ($done/$target today)!", Toast.LENGTH_LONG).show()
        } else {
            if (file != null && file.exists() && file.length() == 0L) file.delete()
            Toast.makeText(this, "Recording cancelled.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_self_video_popup)

        store = TransformStore(this)
        currentSlot = intent.getStringExtra("slot") ?: "SELF VIDEO CHECK-IN"

        // Immediate strong vibration if triggered by schedule (skip if user tapped Record Now directly)
        if (!intent.getBooleanExtra("manual_launch", false)) {
            VibrationHelper.strongAlert(this)
        }

        val tvSlot = findViewById<TextView>(R.id.tvSelfVidSlot)
        val tvPrompt = findViewById<TextView>(R.id.tvSelfVidPrompt)
        tvProgress = findViewById(R.id.tvSelfVidProgress)
        btnStartCam = findViewById(R.id.btnStartSelfVideoCam)
        btnPlayLast = findViewById(R.id.btnPlayLastSelfVideo)
        val btnClose = findViewById<Button>(R.id.btnCloseSelfVideoPopup)

        tvSlot.text = "🎥 $currentSlot • DAY ${store.getChallengeDay()}/180"
        tvPrompt.text = store.getSelfVideoPrompt()
        val done = store.getSelfVideosTodayCount()
        val target = store.getSelfVideoTimes().size
        tvProgress.text = "📹 Recorded Today: $done / $target"

        btnStartCam.setOnClickListener { launchDirectVideoCamera() }
        btnPlayLast.setOnClickListener {
            val f = currentVideoFile
            if (f != null && f.exists()) {
                try {
                    val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", f)
                    val playIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "video/mp4")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(playIntent)
                } catch (_: Exception) {
                    Toast.makeText(this, "No video player found.", Toast.LENGTH_SHORT).show()
                }
            }
        }
        btnClose.setOnClickListener { finish() }
    }

    private fun launchDirectVideoCamera() {
        try {
            val dir = File(getExternalFilesDir(Environment.DIRECTORY_MOVIES), "SelfVideoDiary")
            if (!dir.exists()) dir.mkdirs()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(dir, "Day${store.getChallengeDay()}_$stamp.mp4")
            currentVideoFile = outFile

            val outUri: Uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", outFile)
            val camIntent = Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, outUri)
                putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 1)
                // Front camera hints for OEM camera apps
                putExtra("android.intent.extras.CAMERA_FACING", 1)
                putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            videoCaptureLauncher.launch(camIntent)
        } catch (e: Exception) {
            Toast.makeText(this, "Camera launch error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun copyVideoToGallery(srcFile: File) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        Thread {
            try {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, srcFile.name)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/TransformationOS_Diary")
                }
                val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@Thread
                contentResolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(srcFile).use { inp -> inp.copyTo(out) }
                }
            } catch (_: Exception) {}
        }.start()
    }
}
