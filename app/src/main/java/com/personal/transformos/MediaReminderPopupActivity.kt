package com.personal.transformos

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.appcompat.app.AppCompatActivity

class MediaReminderPopupActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_media_reminder)
        VibrationHelper.strongAlert(this)

        val title = intent.getStringExtra("title") ?: "SCHEDULED REMINDER"
        val note = intent.getStringExtra("note") ?: ""
        val mediaType = intent.getStringExtra("media_type") ?: "TEXT"
        val uriStr = intent.getStringExtra("media_uri") ?: ""

        findViewById<TextView>(R.id.tvRemPopupTitle).text = "🔔 $title"
        val tvNote = findViewById<TextView>(R.id.tvRemPopupNote)
        val ivPhoto = findViewById<ImageView>(R.id.ivRemPopupPhoto)
        val vvVideo = findViewById<VideoView>(R.id.vvRemPopupVideo)

        if (note.isNotBlank()) {
            tvNote.text = note
            tvNote.visibility = View.VISIBLE
        } else {
            tvNote.visibility = View.GONE
        }

        if (mediaType == "PHOTO" && uriStr.isNotBlank()) {
            ivPhoto.visibility = View.VISIBLE
            try { ivPhoto.setImageURI(Uri.parse(uriStr)) } catch (_: Exception) {
                Toast.makeText(this, "Photo file moved or unavailable.", Toast.LENGTH_SHORT).show()
            }
        } else if (mediaType == "VIDEO" && uriStr.isNotBlank()) {
            vvVideo.visibility = View.VISIBLE
            try {
                vvVideo.setVideoURI(Uri.parse(uriStr))
                vvVideo.setOnPreparedListener { mp -> mp.isLooping = true; vvVideo.start() }
            } catch (_: Exception) {
                Toast.makeText(this, "Video file moved or unavailable.", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btnRemPopupDone).setOnClickListener {
            try { vvVideo.stopPlayback() } catch (_: Exception) {}
            VibrationHelper.success(this)
            finish()
        }
    }
}
