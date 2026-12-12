package com.personal.transformos

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

class HeatmapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // Array of 180 entries: -1 = future, 0..100 = day score %
    private var scores: IntArray = IntArray(180) { -1 }
    private var currentDayIndex: Int = 0

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.parseColor("#00E5FF")
    }
    private val rect = RectF()

    fun setHeatmapData(dayScores: IntArray, todayIdx: Int) {
        scores = if (dayScores.size == 180) dayScores else IntArray(180) { -1 }
        currentDayIndex = todayIdx.coerceIn(0, 179)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cols = 18
        val rows = 10
        val gap = 6f
        val availW = width - paddingLeft - paddingRight - gap * (cols - 1)
        val availH = height - paddingTop - paddingBottom - gap * (rows - 1)
        val cell = minOf(availW / cols, availH / rows)
        if (cell <= 2f) return

        val totalW = cell * cols + gap * (cols - 1)
        val startX = paddingLeft + (width - paddingLeft - paddingRight - totalW) / 2f
        val startY = paddingTop.toFloat()

        for (i in 0 until 180) {
            val r = i / cols
            val c = i % cols
            val x = startX + c * (cell + gap)
            val y = startY + r * (cell + gap)
            rect.set(x, y, x + cell, y + cell)

            val sc = scores[i]
            fillPaint.color = when {
                sc < 0 -> Color.parseColor("#162036")      // Future
                sc >= 80 -> Color.parseColor("#10B981")    // Green: Beast Day (80%+)
                sc >= 40 -> Color.parseColor("#F59E0B")    // Yellow: Average (40-79%)
                else -> Color.parseColor("#F43F5E")        // Red: Missed / Low (<40%)
            }
            canvas.drawRoundRect(rect, 5f, 5f, fillPaint)
            if (i == currentDayIndex) {
                canvas.drawRoundRect(rect, 5f, 5f, borderPaint)
            }
        }
    }

    data class WeeklyIdentityScorecard(val avgPct: Int, val greenDays: Int, val tier: String)

    fun computeWeeklyScorecard(scores: List<Int>): WeeklyIdentityScorecard {
        val last7 = scores.takeLast(7)
        if (last7.isEmpty()) return WeeklyIdentityScorecard(0, 0, "INITIATE")
        val avg = last7.average().toInt()
        val greens = last7.count { it >= 80 }
        val tier = when {
            greens >= 6 && avg >= 85 -> "ELITE OPERATOR"
            greens >= 4 && avg >= 70 -> "LOCKED IN"
            greens >= 2 -> "BUILDING MOMENTUM"
            else -> "RESET & RECOMMIT"
        }
        return WeeklyIdentityScorecard(avg, greens, tier)
    }
}
