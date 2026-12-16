package com.a1.generator

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

object Captions {
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 40f
    }
    private val bgp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xA5000000.toInt() }
    private var cacheText = ""
    private var cacheLayout: StaticLayout? = null

    fun sentences(text: String): List<String> =
        text.trim().split(Regex("(?<=[।.!?])\\s+")).filter { it.isNotBlank() }

    /** Picks the sentence to show at a given fraction (0..1) of the spoken audio. */
    fun pick(s: List<String>, frac: Float): String {
        if (s.isEmpty()) return ""
        val total = s.sumOf { it.length }.coerceAtLeast(1)
        var acc = 0
        for (x in s) {
            acc += x.length
            if (frac <= acc.toFloat() / total) return x
        }
        return s.last()
    }

    fun draw(c: Canvas, text: String) {
        if (text.isEmpty()) return
        if (text != cacheText) {
            cacheLayout = StaticLayout.Builder.obtain(text, 0, text.length, tp, VW - 220)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            cacheText = text
        }
        val layout = cacheLayout ?: return
        val h = layout.height + 36f
        val top = VH - h - 30f
        c.drawRoundRect(70f, top, VW - 70f, top + h, 22f, 22f, bgp)
        c.save()
        c.translate(110f, top + 18f)
        layout.draw(c)
        c.restore()
    }
}
