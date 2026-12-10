package com.personal.transformos

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class TransformWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateOne(context, appWidgetManager, id)
        }
    }

    companion object {
        fun updateAll(context: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, TransformWidgetProvider::class.java))
                for (id in ids) updateOne(context, mgr, id)
            } catch (_: Exception) {}
        }

        private fun updateOne(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            val store = TransformStore(context)
            val views = RemoteViews(context.packageName, R.layout.widget_transform_os)
            views.setTextViewText(R.id.tvWidgetDay, "⚡ DAY ${store.getChallengeDay()} / 180")
            views.setTextViewText(R.id.tvWidgetToday, "Today: ${store.getDailyProgressPct()}%  •  6M: ${store.getSixMonthProgressPct()}%")
            views.setTextViewText(R.id.tvWidgetWater, "💧 ${store.getWaterGlassesToday()} / ${store.getWaterTargetGlasses()} gl")
            val instaTxt = if (store.isInstaLockedBefore1PM()) "Insta: 🔒 <1PM" else "Insta: ${store.getInstaUsedMin()}/${store.getInstaDailyLimitMin()}m"
            views.setTextViewText(R.id.tvWidgetInsta, instaTxt)

            val pi = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widgetRoot, pi)
            mgr.updateAppWidget(widgetId, views)
        }
    }
}
