package com.dhikr.audio.ui.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.dhikr.audio.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Smooth animated Qibla compass view.
 * Rotates smoothly with device azimuth and highlights in emerald + gold when aligned within ±5° of Kaaba.
 */
class QiblaCompassView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var deviceAzimuthDeg: Float = 0f
    private var qiblaBearingDeg: Float = 136f

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.5f)
        color = ContextCompat.getColor(context, R.color.card_stroke)
    }

    private val innerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.card_surface)
    }

    private val alignedGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(6f)
        color = ContextCompat.getColor(context, R.color.brand_primary)
    }

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
        color = ContextCompat.getColor(context, R.color.text_secondary)
    }

    private val cardinalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = sp(13f)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        color = ContextCompat.getColor(context, R.color.text_primary)
    }

    private val northPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = sp(14f)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        color = ContextCompat.getColor(context, R.color.danger_icon)
    }

    private val qiblaArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.brand_accent_gold)
    }

    private val kaabaBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#1A1A1A")
    }

    private val kaabaBandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        color = ContextCompat.getColor(context, R.color.brand_accent_gold)
    }

    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.brand_primary)
    }

    private val arrowPath = Path()

    fun updateAngles(azimuthDeg: Float, qiblaDeg: Float) {
        deviceAzimuthDeg = azimuthDeg
        qiblaBearingDeg = qiblaDeg
        invalidate()
    }

    fun isAlignedToQibla(): Boolean {
        val delta = shortestAngleDelta(deviceAzimuthDeg, qiblaBearingDeg)
        return abs(delta) <= 5f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(cx, cy) - dp(12f)
        if (radius <= 0f) return

        val aligned = isAlignedToQibla()

        // Outer dial background
        canvas.drawCircle(cx, cy, radius, innerFillPaint)
        canvas.drawCircle(cx, cy, radius, if (aligned) alignedGlowPaint else ringPaint)

        // Fixed top phone-heading marker
        val markerY = cy - radius - dp(4f)
        canvas.drawCircle(cx, markerY, dp(4f), if (aligned) centerDotPaint else qiblaArrowPaint)

        // Rotating compass dial (counter-rotated by device azimuth)
        canvas.save()
        canvas.rotate(-deviceAzimuthDeg, cx, cy)

        // Degree ticks
        for (deg in 0 until 360 step 15) {
            val rad = Math.toRadians(deg.toDouble() - 90.0)
            val isMajor = deg % 90 == 0
            val len = if (isMajor) dp(12f) else dp(6f)
            val x1 = cx + (radius - dp(6f)) * cos(rad).toFloat()
            val y1 = cy + (radius - dp(6f)) * sin(rad).toFloat()
            val x2 = cx + (radius - dp(6f) - len) * cos(rad).toFloat()
            val y2 = cy + (radius - dp(6f) - len) * sin(rad).toFloat()
            canvas.drawLine(x1, y1, x2, y2, tickPaint)
        }

        // Cardinal letters
        val labelRadius = radius - dp(29f)
        canvas.drawText("N", cx, cy - labelRadius + dp(5f), northPaint)
        canvas.drawText("E", cx + labelRadius, cy + dp(5f), cardinalPaint)
        canvas.drawText("S", cx, cy + labelRadius + dp(5f), cardinalPaint)
        canvas.drawText("W", cx - labelRadius, cy + dp(5f), cardinalPaint)

        // Qibla needle rotated to exact Qibla bearing relative to North
        canvas.save()
        canvas.rotate(qiblaBearingDeg, cx, cy)

        qiblaArrowPaint.color = if (aligned) {
            ContextCompat.getColor(context, R.color.brand_primary)
        } else {
            ContextCompat.getColor(context, R.color.brand_accent_gold)
        }

        arrowPath.reset()
        arrowPath.moveTo(cx, cy - radius * 0.72f)
        arrowPath.lineTo(cx - dp(10f), cy + dp(10f))
        arrowPath.lineTo(cx, cy - dp(2f))
        arrowPath.lineTo(cx + dp(10f), cy + dp(10f))
        arrowPath.close()
        canvas.drawPath(arrowPath, qiblaArrowPaint)

        // Tiny Kaaba emblem near tip of Qibla arrow
        val kSize = dp(14f)
        val kLeft = cx - kSize / 2f
        val kTop = cy - radius * 0.85f
        canvas.drawRoundRect(kLeft, kTop, kLeft + kSize, kTop + kSize, dp(2f), dp(2f), kaabaBoxPaint)
        canvas.drawLine(kLeft + dp(1f), kTop + kSize * 0.34f, kLeft + kSize - dp(1f), kTop + kSize * 0.34f, kaabaBandPaint)

        canvas.restore()
        canvas.restore()

        // Center pivot dot
        canvas.drawCircle(cx, cy, dp(6f), centerDotPaint)
    }

    private fun shortestAngleDelta(from: Float, to: Float): Float {
        var diff = (to - from) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return diff
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
    private fun sp(v: Float): Float = v * resources.displayMetrics.scaledDensity
}
