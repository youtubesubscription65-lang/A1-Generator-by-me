package com.a1.generator

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.sin
import kotlin.math.sqrt

object CartoonRenderer {
    private val bg = mapOf(
        "normal" to 0xFFDCE6F5.toInt(),
        "khush" to 0xFFFFEC99.toInt(),
        "gussa" to 0xFFFFAAA0.toInt(),
        "udaas" to 0xFFAABEDC.toInt(),
        "hairan" to 0xFFC8F0C8.toInt()
    )
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    /** Loudness per video frame (0..1). The mouth follows this = lip sync. */
    fun envelope(pcm: ShortArray, fps: Int): FloatArray {
        val hop = SAMPLE_RATE / fps
        val n = maxOf(1, pcm.size / hop)
        val env = FloatArray(n)
        for (i in 0 until n) {
            var s = 0.0
            val end = minOf((i + 1) * hop, pcm.size)
            for (j in i * hop until end) {
                val v = pcm[j] / 32768.0
                s += v * v
            }
            env[i] = sqrt(s / hop).toFloat()
        }
        var mx = 1e-9f
        for (v in env) if (v > mx) mx = v
        for (i in env.indices) env[i] /= mx
        return FloatArray(n) { i ->
            (env[maxOf(0, i - 1)] + env[i] + env[minOf(n - 1, i + 1)]) / 3f
        }
    }

    fun draw(c: Canvas, t: Float, amp: Float, emotion: String) {
        c.drawColor(bg[emotion] ?: bg["normal"]!!)
        val bob = (6 * sin(t * 3.0)).toFloat()
        val shake = if (emotion == "gussa") (5 * sin(t * 40.0)).toFloat() else 0f
        val cx = VW / 2f + shake
        val cy = VH / 2f - 20f + bob

        // body
        fill.color = 0xFF3C5AC8.toInt()
        c.drawRoundRect(cx - 120, cy + 150, cx + 120, VH + 60f, 40f, 40f, fill)
        // head
        fill.color = 0xFFFFD6AA.toInt()
        c.drawOval(cx - 150, cy - 170, cx + 150, cy + 150, fill)
        line.color = 0xFF281E14.toInt()
        line.strokeWidth = 6f
        c.drawOval(cx - 150, cy - 170, cx + 150, cy + 150, line)

        // eyes (blink every ~3 seconds)
        val eyeY = cy - 30f
        val blink = (t % 3.2f) < 0.12f
        for (ex in floatArrayOf(cx - 60, cx + 60)) {
            if (blink) {
                line.color = Color.BLACK
                line.strokeWidth = 6f
                c.drawLine(ex - 18, eyeY, ex + 18, eyeY, line)
            } else {
                val r = if (emotion == "hairan") 26f else 18f
                fill.color = Color.WHITE
                c.drawCircle(ex, eyeY, r, fill)
                line.color = Color.BLACK
                line.strokeWidth = 4f
                c.drawCircle(ex, eyeY, r, line)
                fill.color = Color.BLACK
                c.drawCircle(ex, eyeY, 8f, fill)
            }
        }

        // eyebrows by emotion
        line.color = Color.BLACK
        line.strokeWidth = 8f
        val by = eyeY - 45f
        when (emotion) {
            "gussa" -> {
                c.drawLine(cx - 90, by - 10, cx - 30, by + 12, line)
                c.drawLine(cx + 30, by + 12, cx + 90, by - 10, line)
            }
            "udaas" -> {
                c.drawLine(cx - 90, by + 10, cx - 30, by - 8, line)
                c.drawLine(cx + 30, by - 8, cx + 90, by + 10, line)
            }
            "hairan" -> {
                c.drawLine(cx - 90, by - 18, cx - 30, by - 18, line)
                c.drawLine(cx + 30, by - 18, cx + 90, by - 18, line)
            }
            else -> {
                c.drawLine(cx - 90, by, cx - 30, by, line)
                c.drawLine(cx + 30, by, cx + 90, by, line)
            }
        }

        // mouth opens with voice loudness
        val my = cy + 60f
        if (amp < 0.08f) {
            line.color = Color.BLACK
            line.strokeWidth = 6f
            when (emotion) {
                "khush" -> c.drawArc(cx - 50, my - 30, cx + 50, my + 30, 20f, 140f, false, line)
                "udaas" -> c.drawArc(cx - 50, my, cx + 50, my + 60, 200f, 140f, false, line)
                else -> c.drawLine(cx - 35, my, cx + 35, my, line)
            }
        } else {
            val h = 10f + amp * 60f
            fill.color = 0xFF78141E.toInt()
            c.drawOval(cx - 38, my - h / 2, cx + 38, my + h / 2, fill)
            line.color = Color.BLACK
            line.strokeWidth = 5f
            c.drawOval(cx - 38, my - h / 2, cx + 38, my + h / 2, line)
        }
    }
}
