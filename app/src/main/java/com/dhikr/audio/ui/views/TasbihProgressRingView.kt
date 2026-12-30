package com.dhikr.audio.ui.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.dhikr.audio.R
import java.util.Locale
import kotlin.math.min

/**
 * Interactive animated circular Tasbih counter ring for in-app Dhikr counting (0..9999).
 */
class TasbihProgressRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var count: Int = 0
    private var target: Int = 33

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(10f)
        strokeCap = Paint.Cap.ROUND
        color = ContextCompat.getColor(context, R.color.card_stroke)
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(10f)
        strokeCap = Paint.Cap.ROUND
        color = ContextCompat.getColor(context, R.color.brand_primary)
    }

    private val innerCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.card_surface)
    }

    private val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = sp(44f)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        color = ContextCompat.getColor(context, R.color.text_primary)
    }

    private val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = sp(14f)
        color = ContextCompat.getColor(context, R.color.text_secondary)
    }

    private val arcRect = RectF()

    fun setProgress(newCount: Int, newTarget: Int) {
        count = newCount.coerceIn(0, 9999)
        target = newTarget.coerceIn(1, 9999)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val pad = dp(14f)
        val radius = min(cx, cy) - pad
        if (radius <= 0f) return

        canvas.drawCircle(cx, cy, radius - dp(6f), innerCirclePaint)
        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(arcRect, 0f, 360f, false, trackPaint)

        val cycleProgress = if (target <= 0) 0f else {
            val mod = count % target
            if (count > 0 && mod == 0) 1f else mod.toFloat() / target.toFloat()
        }
        val sweep = 360f * cycleProgress.coerceIn(0f, 1f)
        if (sweep > 0f) {
            progressPaint.color = if (count > 0 && count % target == 0) {
                ContextCompat.getColor(context, R.color.brand_accent_gold)
            } else {
                ContextCompat.getColor(context, R.color.brand_primary)
            }
            canvas.drawArc(arcRect, -90f, sweep, false, progressPaint)
        }

        val countText = String.format(Locale.US, "%d", count)
        val targetText = String.format(Locale.US, "/ %d", target)
        canvas.drawText(countText, cx, cy + dp(10f), countPaint)
        canvas.drawText(targetText, cx, cy + dp(34f), targetPaint)
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
    private fun sp(v: Float): Float = v * resources.displayMetrics.scaledDensity
}
