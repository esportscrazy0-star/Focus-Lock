package com.personal.transformos

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED &&
            intent?.action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        // Cancel any stale PendingIntent alarms before rescheduling to eliminate duplicates
        try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val i = Intent(context, ExactAlarmReceiver::class.java).apply {
                action = TransformForegroundService.ACTION_ALARM_TICK
            }
            val existing = PendingIntent.getBroadcast(
                context, 8801, i, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (existing != null) {
                am.cancel(existing)
                existing.cancel()
            }
        } catch (_: Exception) {}

        try {
            ContextCompat.startForegroundService(context, Intent(context, TransformForegroundService::class.java))
        } catch (_: Exception) {}
    }
}
