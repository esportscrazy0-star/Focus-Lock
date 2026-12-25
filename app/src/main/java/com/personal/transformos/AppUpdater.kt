package com.personal.transformos

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object AppUpdater {

    private const val GITHUB_REPO = "esportscrazy0-star/Focus-Lock"
    private const val RELEASES_WEB_URL = "https://github.com/$GITHUB_REPO/releases"
    private const val DIRECT_APK_URL = "https://github.com/$GITHUB_REPO/releases/download/latest/TransformationOS-latest.apk"
    private const val RELEASE_API_URL = "https://api.github.com/repos/$GITHUB_REPO/releases/tags/latest"

    fun ensureInstallPermission(activity: Activity): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(activity)
                .setTitle("Allow 1-Click App Updates")
                .setMessage("Phone Settings mein 'Install unknown apps' ON karo (sirf 1 baar), uske baad har update 1 click mein install hoga.")
                .setPositiveButton("Open Settings") { _, _ ->
                    // Prevent Accessibility Guard from kicking out "Install unknown apps" screen!
                    TransformStore(activity).markOtaUpdateWindow(120_000L)
                    val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
                    activity.startActivity(i)
                }
                .setNegativeButton("Cancel", null)
                .show()
            return false
        }
        return true
    }

    fun installLocalApkUri(activity: Activity, uri: Uri) {
        if (!ensureInstallPermission(activity)) return
        val dlg = AlertDialog.Builder(activity)
            .setTitle("📦 Preparing APK...")
            .setMessage("Copying APK for installation...")
            .setCancelable(false)
            .create()
        dlg.show()
        Thread {
            try {
                val outFile = File(activity.cacheDir, "TransformationOS-local-update.apk")
                if (outFile.exists()) outFile.delete()
                activity.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output, 8192)
                    }
                } ?: throw Exception("Cannot read selected APK file.")
                if (outFile.length() < 500_000L) {
                    throw Exception("Selected file valid APK nahi hai (${outFile.length() / 1024} KB).")
                }
                activity.runOnUiThread {
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    dlg.dismiss()
                    launchApkInstaller(activity, outFile)
                }
            } catch (e: Exception) {
                activity.runOnUiThread {
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    dlg.dismiss()
                    Toast.makeText(activity, "❌ APK Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun launchApkInstaller(activity: Activity, apkFile: File) {
        val apkUri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", apkFile)
        TransformStore(activity).markOtaUpdateWindow(120_000L)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activity.startActivity(installIntent)
    }

    fun checkAndInstallUpdate(activity: Activity, onPickLocalApk: (() -> Unit)? = null) {
        if (!ensureInstallPermission(activity)) return

        val dlg = AlertDialog.Builder(activity)
            .setTitle("🔄 Checking Latest Update...")
            .setMessage("Connecting to GitHub ($GITHUB_REPO)...")
            .setCancelable(false)
            .create()
        dlg.show()

        Thread {
            try {
                var downloadUrl = DIRECT_APK_URL
                var releaseInfo = "Latest Build"

                try {
                    val conn = (URL(RELEASE_API_URL).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 8000
                        readTimeout = 10000
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("User-Agent", "TransformationOS-Updater")
                    }
                    if (conn.responseCode in 200..299) {
                        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        releaseInfo = json.optString("body", "Latest Build").take(80)
                        val assets = json.optJSONArray("assets")
                        if (assets != null) {
                            for (idx in 0 until assets.length()) {
                                val a = assets.getJSONObject(idx)
                                if (a.optString("name").endsWith(".apk")) {
                                    downloadUrl = a.optString("browser_download_url", DIRECT_APK_URL)
                                    break
                                }
                            }
                        }
                    }
                    conn.disconnect()
                } catch (_: Exception) {}

                activity.runOnUiThread {
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        dlg.setTitle("⬇️ Downloading Update...")
                        dlg.setMessage("$releaseInfo\nDownloading APK...")
                    }
                }

                val outFile = File(activity.cacheDir, "TransformationOS-update.apk")
                if (outFile.exists()) outFile.delete()

                var currentUrl = downloadUrl
                var redirects = 0
                var dlConn: HttpURLConnection
                while (true) {
                    dlConn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 12000
                        readTimeout = 30000
                        setRequestProperty("User-Agent", "TransformationOS-Updater")
                    }
                    val code = dlConn.responseCode
                    if (code in 300..399 && redirects < 6) {
                        val loc = dlConn.getHeaderField("Location") ?: break
                        dlConn.disconnect()
                        currentUrl = loc
                        redirects++
                    } else break
                }

                val code = dlConn.responseCode
                if (code !in 200..299) {
                    dlConn.disconnect()
                    throw Exception("GitHub APK download failed (HTTP $code). Agar repo Private hai ya build pending hai, toh browser se download karke 'Install Local APK' use karein.")
                }

                val totalBytes = dlConn.contentLengthLong
                BufferedInputStream(dlConn.inputStream).use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buf = ByteArray(8192)
                        var downloaded = 0L
                        var lastPct = -1
                        while (true) {
                            val r = input.read(buf)
                            if (r == -1) break
                            output.write(buf, 0, r)
                            downloaded += r
                            if (totalBytes > 0) {
                                val pct = ((downloaded * 100) / totalBytes).toInt()
                                if (pct != lastPct && pct % 10 == 0) {
                                    lastPct = pct
                                    activity.runOnUiThread {
                                        if (!activity.isFinishing && !activity.isDestroyed) {
                                            dlg.setMessage("$releaseInfo\nDownloading: $pct%")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                dlConn.disconnect()

                activity.runOnUiThread {
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    dlg.dismiss()
                    launchApkInstaller(activity, outFile)
                }
            } catch (e: Exception) {
                activity.runOnUiThread {
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    dlg.dismiss()
                    val b = AlertDialog.Builder(activity)
                        .setTitle("⚠️ Direct Update Failed")
                        .setMessage("${e.message}\n\nOption 1: Browser mein GitHub Releases kholkar APK download karein.\nOption 2: Downloads se APK select karke yahin se install karein.")
                        .setPositiveButton("🌐 Open GitHub") { _, _ ->
                            try {
                                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_WEB_URL)))
                            } catch (_: Exception) {}
                        }
                        .setNegativeButton("Close", null)
                    if (onPickLocalApk != null) {
                        b.setNeutralButton("📂 Install Local APK") { _, _ -> onPickLocalApk.invoke() }
                    }
                    b.show()
                }
            }
        }.start()
    }
}
