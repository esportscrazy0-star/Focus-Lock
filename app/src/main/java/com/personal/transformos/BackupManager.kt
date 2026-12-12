package com.personal.transformos

import android.content.Context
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
            val editor = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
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
}
