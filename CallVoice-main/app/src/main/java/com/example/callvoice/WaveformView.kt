package com.example.callvoice

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.provider.Settings
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.abs
import kotlin.math.sin

/**
 * نوار صوتی: وقتی سرویس روشن است، میله‌ها نفس می‌کشند (یعنی «دارم گوش می‌دهم»)،
 * وقتی خاموش است فقط نقطه‌های ساکن دیده می‌شوند.
 */
class WaveformView(ctx: Context) : View(ctx) {

    private val bars = 11
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rect = RectF()
    private var phase = 0f
    private var active = false
    private var animator: ValueAnimator? = null

    fun setActive(on: Boolean) {
        if (on == active) return
        active = on
        if (on) start() else stop()
        invalidate()
    }

    private fun reducedMotion(): Boolean = try {
        Settings.Global.getFloat(
            context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        ) == 0f
    } catch (_: Exception) { false }

    private fun start() {
        if (animator != null) return
        if (reducedMotion()) {
            phase = 1.2f
            return
        }
        animator = ValueAnimator.ofFloat(0f, (Math.PI * 2).toFloat()).apply {
            duration = 1700
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stop() {
        animator?.cancel()
        animator = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (active) start()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val unit = w / (bars * 2 - 1)
        val mid = (bars - 1) / 2f
        paint.color = if (active) Palette.ACCENT else Palette.TEXT_FAINT

        for (i in 0 until bars) {
            val envelope = 1f - abs(i - mid) / (mid + 1f)
            val wave = 0.5f + 0.5f * sin(phase * 1f + i * 0.75f)
            val barH = if (active) unit + (h - unit) * envelope * (0.25f + 0.75f * wave) else unit
            val left = i * unit * 2
            rect.set(left, (h - barH) / 2f, left + unit, (h + barH) / 2f)
            canvas.drawRoundRect(rect, unit / 2f, unit / 2f, paint)
        }
    }
}
