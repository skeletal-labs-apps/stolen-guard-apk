package app.stolenguard.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import app.stolenguard.R

class GuardRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private var animatedProgress: Float = 0f
    private var animator: ValueAnimator? = null

    var readyCount: Int = 0
        set(value) {
            val clamped = value.coerceIn(0, 7)
            if (field == clamped && animator == null && animatedProgress > 0f) return
            field = clamped
            val target = clamped / 7f
            val dur = context.motionDuration(520L)
            animator?.cancel()
            if (dur == 0L) {
                animatedProgress = target
                invalidate()
            } else {
                animator = ValueAnimator.ofFloat(animatedProgress, target).apply {
                    duration = dur
                    interpolator = LuxuryEase
                    addUpdateListener {
                        animatedProgress = it.animatedValue as Float
                        invalidate()
                    }
                    start()
                }
            }
        }

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val pctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    private val tierPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        letterSpacing = 0.18f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val accentColor = context.getColor(if (readyCount == 7) R.color.safe else R.color.gold)
        val left = 2f * density
        val right = width - 2f * density
        val barTop = height - 31f * density
        val barBottom = height - 13f * density
        val radius = 9f * density
        trackPaint.color = context.getColor(R.color.ink_soft)
        canvas.drawRoundRect(RectF(left, barTop, right, barBottom), radius, radius, trackPaint)
        val progressRight = left + (right - left) * animatedProgress
        if (progressRight > left) {
            progressPaint.color = accentColor
            canvas.drawRoundRect(RectF(left, barTop, progressRight, barBottom), radius, radius, progressPaint)
        }
        progressPaint.color = context.getColor(R.color.ink_raised)
        val gap = 3f * density
        for (index in 1 until 7) {
            val x = left + (right - left) * index / 7f
            canvas.drawRect(x - gap / 2f, barTop, x + gap / 2f, barBottom, progressPaint)
        }

        val pct = (animatedProgress * 100f).toInt().coerceIn(0, 100)
        pctPaint.color = context.getColor(R.color.paper)
        pctPaint.textSize = 28f * scaledDensity
        pctPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("$pct%", right, 31f * density, pctPaint)

        val tier = when {
            readyCount >= 7 -> "FORTRESS"
            readyCount >= 5 -> "STRONG"
            readyCount >= 2 -> "BASIC"
            else -> "SETUP"
        }
        tierPaint.color = accentColor
        tierPaint.textSize = 11f * scaledDensity
        tierPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(tier, left, 29f * density, tierPaint)
    }
}
