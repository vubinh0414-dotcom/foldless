package com.cover.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import kotlin.math.max

private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/**
 * Thanh trạng thái tự vẽ: đồng hồ bên trái; sóng (từng SIM) + wifi + pin bên phải.
 * Chiều cao và lề được tính theo display cutout (camera) để nằm cùng hàng với camera.
 */
class StatusStrip @JvmOverloads constructor(
    ctx: Context,
    attrs: AttributeSet? = null
) : LinearLayout(ctx, attrs) {

    private val clock = TextClock(ctx)
    private val spacer = View(ctx)
    private val simsBox = LinearLayout(ctx)
    private val wifi = WifiView(ctx)
    private val batteryText = TextView(ctx)
    private val battery = BatteryView(ctx)

    private fun dp(v: Int) = context.dp(v)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), 0, dp(10), 0)

        clock.apply {
            format12Hour = "HH:mm"
            format24Hour = "HH:mm"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
        }
        addView(clock, LayoutParams(WRAP, WRAP))

        // spacer giãn ra; minimumWidth được nới khi camera nằm giữa
        addView(spacer, LayoutParams(WRAP, 1, 1f))

        simsBox.orientation = HORIZONTAL
        simsBox.gravity = Gravity.CENTER_VERTICAL
        addView(simsBox, LayoutParams(WRAP, WRAP))

        wifi.visibility = GONE
        addView(wifi, LayoutParams(WRAP, WRAP).apply { marginStart = dp(8) })

        batteryText.apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            includeFontPadding = false
        }
        addView(batteryText, LayoutParams(WRAP, WRAP).apply { marginStart = dp(8) })
        addView(battery, LayoutParams(WRAP, WRAP).apply { marginStart = dp(3) })
    }

    /**
     * rects: bounding rect của display cutout (toạ độ màn hình).
     * Camera bên trái -> đồng hồ lùi sang phải của camera.
     * Camera bên phải -> cụm icon lùi sang trái.
     * Camera giữa -> chừa khoảng trống ở giữa.
     */
    fun applyCutout(rects: List<Rect>, screenW: Int) {
        val top = rects.filter { it.top <= dp(2) }
        var left = 0
        var right = 0
        var mid = 0
        var bottom = 0
        for (r in top) {
            bottom = max(bottom, r.bottom)
            val cx = r.centerX()
            when {
                cx < screenW / 3 -> left = max(left, r.right)
                cx > screenW * 2 / 3 -> right = max(right, screenW - r.left)
                else -> mid = max(mid, r.width())
            }
        }

        val side = dp(10)
        val gap = dp(6)
        setPadding(
            if (left > 0) left + gap else side,
            0,
            if (right > 0) right + gap else side,
            0
        )
        spacer.minimumWidth = if (mid > 0) mid + dp(16) else 0

        val h = if (bottom > 0) max(bottom, dp(20)) else dp(26)
        val lp = layoutParams
        if (lp != null && lp.height != h) {
            lp.height = h
            layoutParams = lp
        }
        requestLayout()
    }

    fun setBattery(percent: Int, charging: Boolean) {
        batteryText.text = "$percent"
        battery.set(percent, charging)
    }

    fun setWifi(connected: Boolean, level: Int) {
        wifi.visibility = if (connected) VISIBLE else GONE
        wifi.level = level
    }

    fun setSims(list: List<SignalMonitor.SimState>) {
        simsBox.removeAllViews()
        for (s in list) {
            val cell = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            cell.addView(TextView(context).apply {
                text = "${s.slot + 1}"
                setTextColor(Color.argb(140, 255, 255, 255))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 8f)
                includeFontPadding = false
            })
            cell.addView(TextView(context).apply {
                text = if (s.inService) s.label else "×"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = Typeface.DEFAULT_BOLD
                includeFontPadding = false
                setPadding(dp(2), 0, dp(2), 0)
            })
            cell.addView(SignalBarsView(context).apply {
                level = if (s.inService) s.level else 0
            })
            simsBox.addView(cell, LayoutParams(WRAP, WRAP).apply { marginStart = dp(6) })
        }
    }
}
