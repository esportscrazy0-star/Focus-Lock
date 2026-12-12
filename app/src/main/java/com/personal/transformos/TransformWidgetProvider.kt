package com.personal.transformos

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.widget.RemoteViews

class TransformWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_SHIELD) {
            val store = TransformStore(context)
            if (store.isHardcoreActive()) {
                store.stopHardcoreMode()
            } else {
                store.startHardcoreMode(60)
            }
            updateAll(context)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateOne(context, appWidgetManager, id)
    }

    companion object {
        const val ACTION_TOGGLE_SHIELD = "com.personal.transformos.ACTION_WIDGET_TOGGLE_SHIELD"

        fun updateAll(context: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, TransformWidgetProvider::class.java))
                for (id in ids) updateOne(context, mgr, id)
            } catch (_: Exception) {}
        }

        private fun updateOne(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            val store = TransformStore(context)
            val pct = store.getDailyProgressPct()
            val streak = store.evaluateStreakStatus().count
            val shieldOn = store.isHardcoreActive()

            val views = RemoteViews(context.packageName, R.layout.widget_transform_os)
            views.setImageViewBitmap(R.id.ivWidgetRing, renderRingBitmap(pct))
            views.setTextViewText(R.id.tvWidgetDay, "⚡ DAY ${store.getChallengeDay()}/180 • 🔥 ${streak}d")
            views.setTextViewText(R.id.tvWidgetWater, "💧 Water: ${store.getWaterGlassesToday()}/${store.getWaterTargetGlasses()} gl")
            views.setTextViewText(
                R.id.btnWidgetShieldToggle,
                if (shieldOn) "🛡 Focus Shield: ON" else "🛡 Focus Shield: OFF"
            )
            views.setInt(
                R.id.btnWidgetShieldToggle,
                "setBackgroundResource",
                if (shieldOn) R.drawable.bg_pill_rose else R.drawable.bg_btn_gold
            )

            val toggleIntent = Intent(context, TransformWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_SHIELD
            }
            val togglePi = PendingIntent.getBroadcast(
                context, 701, toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btnWidgetShieldToggle, togglePi)

            val waterPi = PendingIntent.getActivity(
                context, 702, Intent(context, WaterAlertActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.tvWidgetWater, waterPi)

            val mainPi = PendingIntent.getActivity(
                context, 703, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.ivWidgetRing, mainPi)
            mgr.updateAppWidget(widgetId, views)
        }

        private fun renderRingBitmap(progressPct: Int): Bitmap {
            val size = 160
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val stroke = 14f
            val rect = RectF(stroke, stroke, size - stroke, size - stroke)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                color = Color.parseColor("#1E293B")
            }
            val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                color = Color.parseColor(if (progressPct >= 80) "#10B981" else "#F59E0B")
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F8FAFC")
                textSize = 36f
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }

            canvas.drawArc(rect, 0f, 360f, false, bgPaint)
            canvas.drawArc(rect, -90f, progressPct.coerceIn(0, 100) * 3.6f, false, fgPaint)
            val yOff = (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText("$progressPct%", size / 2f, size / 2f - yOff, textPaint)
            return bmp
        }
    }
}
