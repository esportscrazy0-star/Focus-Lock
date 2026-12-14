package com.personal.transformos

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BackupManager {
    private const val PREF_NAME = "transform_os_6month_v1"

    fun exportBackupJson(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val dataObj = JSONObject()
        val typesObj = JSONObject()

        val sensitiveKeys = setOf("gemini_api_key", "elevenlabs_api_key")
        for ((k, v) in prefs.all) {
            if (k in sensitiveKeys) continue
            when (v) {
                is String -> { dataObj.put(k, v); typesObj.put(k, "S") }
                is Int -> { dataObj.put(k, v); typesObj.put(k, "I") }
                is Long -> { dataObj.put(k, v); typesObj.put(k, "L") }
                is Boolean -> { dataObj.put(k, v); typesObj.put(k, "B") }
                is Float -> { dataObj.put(k, v.toDouble()); typesObj.put(k, "F") }
                is Set<*> -> {
                    val arr = JSONArray()
                    v.forEach { if (it != null) arr.put(it.toString()) }
                    dataObj.put(k, arr)
                    typesObj.put(k, "SS")
                }
            }
        }

        val root = JSONObject().apply {
            put("app", "TransformationOS")
            put("version", 3)
            put("exported_at", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            put("types", typesObj)
            put("data", dataObj)
        }
        return root.toString(2)
    }

    fun importBackupJson(context: Context, jsonStr: String): Pair<Boolean, String> {
        return try {
            val root = JSONObject(jsonStr)
            if (root.optString("app") != "TransformationOS") {
                return false to "Invalid backup file (Transformation OS backup nahi hai)."
            }
            val dataObj = root.getJSONObject("data")
            val typesObj = root.getJSONObject("types")
            val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val prevDnsLocked = sp.getBoolean("dns_guard_locked", false)
            val prevBlockedApps = sp.getStringSet("blocked_apps_set", emptySet())?.toSet() ?: emptySet()
            val editor = sp.edit()
            editor.clear()

            val keys = dataObj.keys()
            var count = 0
            while (keys.hasNext()) {
                val k = keys.next()
                when (typesObj.optString(k, "S")) {
                    "S" -> editor.putString(k, dataObj.optString(k))
                    "I" -> editor.putInt(k, dataObj.optInt(k))
                    "L" -> editor.putLong(k, dataObj.optLong(k))
                    "B" -> editor.putBoolean(k, dataObj.optBoolean(k))
                    "F" -> editor.putFloat(k, dataObj.optDouble(k).toFloat())
                    "SS" -> {
                        val arr = dataObj.optJSONArray(k) ?: JSONArray()
                        val set = mutableSetOf<String>()
                        for (i in 0 until arr.length()) set.add(arr.optString(i))
                        editor.putStringSet(k, set)
                    }
                }
                count++
            }
            if (prevDnsLocked) editor.putBoolean("dns_guard_locked", true)
            if (prevBlockedApps.isNotEmpty()) {
                val restoredSet = dataObj.optJSONArray("blocked_apps_set")?.let { arr ->
                    (0 until arr.length()).map { arr.optString(it) }.toMutableSet()
                } ?: mutableSetOf()
                restoredSet.addAll(prevBlockedApps)
                editor.putStringSet("blocked_apps_set", restoredSet)
            }
            editor.apply()
            val dt = root.optString("exported_at", "saved backup")
            true to "✅ Backup Restored! ($count items from $dt)"
        } catch (e: Exception) {
            false to "❌ Restore Failed: ${e.message}"
        }
    }

    private fun deriveAesKey(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, 65_536, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    fun exportEncryptedBackupJson(context: Context, password: String): String {
        val plain = exportBackupJson(context).toByteArray(Charsets.UTF_8)
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveAesKey(password.toCharArray(), salt), GCMParameterSpec(128, iv))
        val enc = cipher.doFinal(plain)
        return JSONObject().apply {
            put("app", "TransformationOS")
            put("enc", "AES-256-GCM")
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("payload", Base64.encodeToString(enc, Base64.NO_WRAP))
        }.toString(2)
    }

    fun importEncryptedBackupJson(context: Context, encryptedJson: String, password: String): Pair<Boolean, String> {
        return try {
            val env = JSONObject(encryptedJson)
            if (env.optString("enc") != "AES-256-GCM") {
                return importBackupJson(context, encryptedJson)
            }
            val salt = Base64.decode(env.getString("salt"), Base64.NO_WRAP)
            val iv = Base64.decode(env.getString("iv"), Base64.NO_WRAP)
            val payload = Base64.decode(env.getString("payload"), Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveAesKey(password.toCharArray(), salt), GCMParameterSpec(128, iv))
            val plain = String(cipher.doFinal(payload), Charsets.UTF_8)
            importBackupJson(context, plain)
        } catch (_: Exception) {
            false to "Wrong password or corrupted encrypted backup."
        }
    }

    private const val AUTO_BACKUP_FILENAME = "TransformationOS_AutoBackup_Latest.json"

    fun getLastAutoBackupLabel(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val ts = prefs.getString("last_auto_backup_ts", "") ?: ""
        return if (ts.isBlank()) "Pending (runs today)" else ts
    }

    /**
     * Runs silently once per day. Dynamically backs up ALL current and future TransformStore keys
     * into Downloads/TransformationOS_AutoBackup_Latest.json (overwrites 1 file -> zero storage bloat, survives uninstall).
     */
    fun runDailyAutoBackupIfNeeded(context: Context, force: Boolean = false): Boolean {
        return try {
            val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val lastDate = prefs.getString("last_auto_backup_date", "") ?: ""
            if (!force && lastDate == today) return false

            val json = exportBackupJson(context)
            val ok = writeAutoBackupToDownloads(context, json)
            if (ok) {
                val nowTs = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
                prefs.edit()
                    .putString("last_auto_backup_date", today)
                    .putString("last_auto_backup_ts", nowTs)
                    .apply()
            }
            ok
        } catch (_: Exception) {
            false
        }
    }

    private fun writeAutoBackupToDownloads(context: Context, jsonContent: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                // Delete previous auto-backup owned by this app so only 1 clean latest file exists
                try {
                    resolver.delete(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        "${MediaStore.Downloads.DISPLAY_NAME} = ?",
                        arrayOf(AUTO_BACKUP_FILENAME)
                    )
                } catch (_: Exception) {}

                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, AUTO_BACKUP_FILENAME)
                    put(MediaStore.Downloads.MIME_TYPE, "application/json")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(jsonContent.toByteArray(Charsets.UTF_8))
                }
                true
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
                val f = File(dir, AUTO_BACKUP_FILENAME)
                f.writeText(jsonContent, Charsets.UTF_8)
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}
