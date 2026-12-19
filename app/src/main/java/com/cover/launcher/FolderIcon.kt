package com.cover.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable

/** Icon folder tròn: nền mờ + tối đa 4 icon app thu nhỏ xếp 2x2. */
object FolderIcon {
    fun make(ctx: Context, icons: List<Drawable>): Drawable {
        val size = RoundIcon.SIZE
        val s = size.toFloat()
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        bg.color = Color.argb(90, 255, 255, 255)
        c.drawCircle(s / 2f, s / 2f, s / 2f, bg)

        val pad = s * 0.17f
        val gap = s * 0.05f
        val cell = (s - 2 * pad - gap) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val dst = RectF()
        for ((i, d) in icons.take(4).withIndex()) {
            val b = (d as? BitmapDrawable)?.bitmap ?: continue
            val col = i % 2
            val row = i / 2
            val left = pad + col * (cell + gap)
            val top = pad + row * (cell + gap)
            dst.set(left, top, left + cell, top + cell)
            c.drawBitmap(b, null, dst, paint)
        }
        return BitmapDrawable(ctx.resources, bmp)
    }
}
