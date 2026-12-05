package com.medicineapp.ui.common

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import com.medicineapp.R

/** Circular progress ring (today's doses). Animates when the value changes. */
class ProgressRingView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var stroke = resources.displayMetrics.density * 10f

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        color = ContextCompat.getColor(context, R.color.ring_track)
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        color = ContextCompat.getColor(context, R.color.primary)
    }
    private val oval = RectF()
    private var shown = 0f
    private var animator: ValueAnimator? = null

    fun setThicknessDp(dp: Float) {
        stroke = resources.displayMetrics.density * dp
        trackPaint.strokeWidth = stroke
        progressPaint.strokeWidth = stroke
        invalidate()
    }

    /** 0f..1f */
    fun setProgress(value: Float, animate: Boolean = true) {
        val target = value.coerceIn(0f, 1f)
        animator?.cancel()
        if (!animate) { shown = target; invalidate(); return }
        animator = ValueAnimator.ofFloat(shown, target).apply {
            duration = 700
            interpolator = DecelerateInterpolator()
            addUpdateListener { shown = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val half = stroke / 2
        oval.set(half, half, width - half, height - half)
        canvas.drawArc(oval, 0f, 360f, false, trackPaint)
        if (shown > 0f) {
            // Arabic (RTL) fills counter-clockwise
            val sweep = 360f * shown * if (layoutDirection == LAYOUT_DIRECTION_RTL) -1 else 1
            canvas.drawArc(oval, -90f, sweep, false, progressPaint)
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
