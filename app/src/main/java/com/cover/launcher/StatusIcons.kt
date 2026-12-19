package com.cover.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

internal fun Context.dpF(v: Float): Float = v * resources.displayMetrics.density
internal fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

private val ON = Color.WHITE
private val OFF = Color.argb(90, 255, 255, 255)

/** Cột sóng 4 vạch. level 0..4 */
class SignalBarsView(ctx: Context) : View(ctx) {
    var level: Int = 0
        set(v) {
            field = v.coerceIn(0, 4)
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(context.dp(13), context.dp(10))
    }

    override fun onDraw(canvas: Canvas) {
        val gap = context.dpF(1.5f)
        val bw = (width - gap * 3) / 4f
        for (i in 0 until 4) {
            val bh = height * (0.35f + 0.65f * i / 3f)
            paint.color = if (i < level) ON else OFF
            val left = i * (bw + gap)
            canvas.drawRoundRect(left, height - bh, left + bw, height.toFloat(), 1f, 1f, paint)
        }
    }
}

/** Icon wifi: 1 chấm + 3 cung. level 0..4 */
class WifiView(ctx: Context) : View(ctx) {
    var level: Int = 0
        set(v) {
            field = v.coerceIn(0, 4)
            invalidate()
        }

    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(context.dp(15), context.dp(11))
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val bottom = height.toFloat()
        arc.strokeWidth = context.dpF(1.6f)

        dot.color = if (level >= 1) ON else OFF
        canvas.drawCircle(cx, bottom - context.dpF(1.3f), context.dpF(1.3f), dot)

        val radii = floatArrayOf(4f, 7f, 10f)
        for (i in 0 until 3) {
            arc.color = if (level >= i + 2) ON else OFF
            val r = context.dpF(radii[i])
            rect.set(cx - r, bottom - r, cx + r, bottom + r)
            canvas.drawArc(rect, 225f, 90f, false, arc)
        }
    }
}

/** Pin nằm ngang, tô theo % */
class BatteryView(ctx: Context) : View(ctx) {
    private var percent = 100
    private var charging = false

    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val body = RectF()
    private val inner = RectF()

    fun set(percent: Int, charging: Boolean) {
        this.percent = percent.coerceIn(0, 100)
        this.charging = charging
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(context.dp(22), context.dp(11))
    }

    override fun onDraw(canvas: Canvas) {
        val stroke = context.dpF(1.2f)
        val nub = context.dpF(2f)
        val radius = context.dpF(2.5f)
        val pad = context.dpF(1.8f)

        outline.strokeWidth = stroke
        outline.color = Color.argb(150, 255, 255, 255)
        body.set(stroke / 2, stroke / 2, width - nub - stroke / 2, height - stroke / 2)
        canvas.drawRoundRect(body, radius, radius, outline)

        fill.color = when {
            charging -> Color.rgb(48, 209, 88)
            percent <= 15 -> Color.rgb(255, 69, 58)
            else -> ON
        }
        val maxW = body.width() - 2 * pad
        if (percent > 0 && maxW > 0) {
            inner.set(body.left + pad, body.top + pad, body.left + pad + maxW * percent / 100f, body.bottom - pad)
            canvas.drawRoundRect(inner, 1f, 1f, fill)
        }

        fill.color = Color.argb(150, 255, 255, 255)
        canvas.drawRoundRect(width - nub, height * 0.3f, width.toFloat(), height * 0.7f, 1f, 1f, fill)
    }
}

/** Chấm chỉ trang (kiểu iPhone cũ) */
class DotsView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    private var count = 0
    private var selected = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun setState(count: Int, selected: Int) {
        this.count = count
        this.selected = selected
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            MeasureSpec.getSize(widthMeasureSpec),
            context.dp(16) + paddingBottom
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (count <= 1) return
        val r = context.dpF(3f)
        val maxGap = context.dpF(10f)
        val avail = width - 2 * context.dpF(16f) - count * 2 * r
        val gap = if (count > 1) minOf(maxGap, avail / (count - 1)) else maxGap
        val total = count * 2 * r + (count - 1) * gap
        var x = (width - total) / 2f + r
        val cy = context.dpF(8f)
        for (i in 0 until count) {
            paint.color = if (i == selected) ON else OFF
            canvas.drawCircle(x, cy, r, paint)
            x += 2 * r + gap
        }
    }
}
