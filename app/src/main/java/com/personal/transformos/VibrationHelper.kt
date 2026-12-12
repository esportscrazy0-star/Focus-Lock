package com.personal.transformos

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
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

    private fun vibrateAlarm(context: Context, effect: VibrationEffect) {
        try {
            val vib = getVibrator(context) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_ALARM)
                    .build()
                vib.vibrate(effect, attrs)
            } else {
                vib.vibrate(effect)
            }
        } catch (_: Exception) {}
    }

    fun tap(context: Context) {
        try { getVibrator(context)?.vibrate(VibrationEffect.createOneShot(28L, VibrationEffect.DEFAULT_AMPLITUDE)) } catch (_: Exception) {}
    }
    fun success(context: Context) {
        vibrateAlarm(context, VibrationEffect.createWaveform(longArrayOf(0, 60, 50, 110), -1))
    }
    fun strongAlert(context: Context) {
        vibrateAlarm(context, VibrationEffect.createWaveform(longArrayOf(0, 350, 120, 350, 120, 500), -1))
    }
    fun waterPulse(context: Context) {
        vibrateAlarm(context, VibrationEffect.createWaveform(longArrayOf(0, 250, 140, 250, 140, 250, 140, 400), -1))
    }
}
