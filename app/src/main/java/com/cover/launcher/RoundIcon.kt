package com.cover.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat

/** Biến mọi icon app thành hình tròn. App work profile có huy hiệu cặp táp tự vẽ. */
object RoundIcon {
    const val SIZE = 192
    private val PLATE = Color.rgb(58, 58, 60)

    fun make(ctx: Context, src: Drawable, work: Boolean, dual: Boolean = false): Drawable {
        val s = SIZE.toFloat()
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val circle = Path()
        circle.addCircle(s / 2f, s / 2f, s / 2f, Path.Direction.CW)
        c.save()
        c.clipPath(circle)
        c.drawColor(PLATE)

        if (src is AdaptiveIconDrawable) {
            // Layer rộng 108dp, vùng nhìn thấy là 72dp ở giữa nên layer lớn gấp 1.5 lần vùng nhìn thấy.
            val off = (-s * 0.25f).toInt()
            val end = (s * 1.25f).toInt()
            val bg = src.background
            if (bg != null) {
                bg.setBounds(off, off, end, end)
                bg.draw(c)
            }
            val fg = src.foreground
            if (fg != null) {
                fg.setBounds(off, off, end, end)
                fg.draw(c)
            }
        } else {
            src.setBounds(0, 0, SIZE, SIZE)
            src.draw(c)
        }
        c.restore()

        if (dual) drawDualBadge(c, s) else if (work) drawWorkBadge(ctx, c, s)
        return BitmapDrawable(ctx.resources, bmp)
    }

    /** App trong Dual Messenger: huy hiệu cam có số 2, khác huy hiệu xanh cặp táp của work profile. */
    private fun drawDualBadge(c: Canvas, s: Float) {
        val r = s * 0.21f
        val cx = s - r
        val cy = s - r
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.WHITE
        c.drawCircle(cx, cy, r, p)
        p.color = Color.rgb(245, 124, 0)
        c.drawCircle(cx, cy, r - s * 0.025f, p)
        p.color = Color.WHITE
        p.textAlign = Paint.Align.CENTER
        p.isFakeBoldText = true
        p.textSize = r * 1.25f
        val y = cy - (p.descent() + p.ascent()) / 2f
        c.drawText("2", cx, y, p)
    }

    private fun drawWorkBadge(ctx: Context, c: Canvas, s: Float) {
        val r = s * 0.21f
        val cx = s - r
        val cy = s - r
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.WHITE
        c.drawCircle(cx, cy, r, p)
        p.color = Color.rgb(26, 115, 232)
        c.drawCircle(cx, cy, r - s * 0.025f, p)

        val glyph = ContextCompat.getDrawable(ctx, R.drawable.ic_work)?.mutate() ?: return
        glyph.setTint(Color.WHITE)
        val half = r * 0.55f
        val box = RectF(cx - half, cy - half, cx + half, cy + half)
        glyph.setBounds(box.left.toInt(), box.top.toInt(), box.right.toInt(), box.bottom.toInt())
        glyph.draw(c)
    }
}
