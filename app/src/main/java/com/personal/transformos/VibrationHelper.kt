package com.personal.transformos

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object VibrationHelper {
    private fun getVibrator(context: Context): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) { null }

    fun tap(context: Context) {
        try { getVibrator(context)?.vibrate(VibrationEffect.createOneShot(28L, VibrationEffect.DEFAULT_AMPLITUDE)) } catch (_: Exception) {}
    }
    fun success(context: Context) {
        try { getVibrator(context)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 60, 50, 110), -1)) } catch (_: Exception) {}
    }
    fun strongAlert(context: Context) {
        try { getVibrator(context)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 120, 300, 120, 420), -1)) } catch (_: Exception) {}
    }
    fun waterPulse(context: Context) {
        try { getVibrator(context)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 220, 140, 220, 140, 220, 140, 360), -1)) } catch (_: Exception) {}
    }
}
