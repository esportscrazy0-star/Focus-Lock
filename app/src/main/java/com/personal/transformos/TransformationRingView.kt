package com.personal.transformos

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View

class TransformationRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var dailyPct = 0f
    private var sixMonthPct = 1f
    private var dayNum = 1

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#182238")
    }
    private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#F59E0B")
    }
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#00E5FF")
    }
    private val bigTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FBBF24")
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val microTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        textAlign = Paint.Align.CENTER
    }

    private val outerRect = RectF()
    private val innerRect = RectF()

    fun setProgress(dailyPercent: Int, sixMonthPercent: Int, currentDay: Int) {
        dailyPct = dailyPercent.coerceIn(0, 100).toFloat()
        sixMonthPct = sixMonthPercent.coerceIn(0, 100).toFloat()
        dayNum = currentDay.coerceIn(1, 180)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(cx, cy) - 20f
        if (radius <= 20f) return

        val outerStroke = radius * 0.13f
        val innerStroke = radius * 0.11f

        // Outer Ring: 6-Month Gold Arc
        trackPaint.strokeWidth = outerStroke
        outerPaint.strokeWidth = outerStroke
        outerRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(outerRect, -90f, 360f, false, trackPaint)
        outerPaint.shader = SweepGradient(
            cx, cy,
            intArrayOf(Color.parseColor("#D97706"), Color.parseColor("#FBBF24"), Color.parseColor("#F59E0B")),
            null
        )
        canvas.drawArc(outerRect, -90f, maxOf(6f, 360f * (sixMonthPct / 100f)), false, outerPaint)

        // Inner Ring: Daily Routine Neon Cyan Arc
        val innerR = radius - outerStroke * 1.45f
        trackPaint.strokeWidth = innerStroke
        innerPaint.strokeWidth = innerStroke
        innerRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
        canvas.drawArc(innerRect, -90f, 360f, false, trackPaint)
        innerPaint.shader = SweepGradient(
            cx, cy,
            intArrayOf(Color.parseColor("#0284C7"), Color.parseColor("#00E5FF"), Color.parseColor("#34D399")),
            null
        )
        canvas.drawArc(innerRect, -90f, maxOf(4f, 360f * (dailyPct / 100f)), false, innerPaint)

        // Center Telemetry
        bigTextPaint.textSize = radius * 0.36f
        subTextPaint.textSize = radius * 0.145f
        microTextPaint.textSize = radius * 0.115f

        canvas.drawText("${dailyPct.toInt()}%", cx, cy + (bigTextPaint.textSize * 0.15f), bigTextPaint)
        canvas.drawText("DAY $dayNum / 180", cx, cy - (bigTextPaint.textSize * 0.85f), subTextPaint)
        canvas.drawText("TODAY'S POWER", cx, cy + (bigTextPaint.textSize * 0.56f), microTextPaint)
    }
}
