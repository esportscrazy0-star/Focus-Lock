package com.personal.transformos

import android.content.Context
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

        for ((k, v) in prefs.all) {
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
}
