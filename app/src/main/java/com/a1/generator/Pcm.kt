package com.a1.generator

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

object Pcm {
    /** Reads a 16-bit PCM WAV file, returns mono samples at SAMPLE_RATE. */
    fun readWav(f: File): ShortArray {
        val b = f.readBytes()
        require(b.size > 44 && String(b, 0, 4) == "RIFF") { "TTS ne WAV file nahi banayi" }
        val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var rate = 22050
        var ch = 1
        var bits = 16
        var dataStart = -1
        var dataLen = 0
        while (pos + 8 <= b.size) {
            val id = String(b, pos, 4)
            val len = bb.getInt(pos + 4)
            if (len < 0) break
            if (id == "fmt ") {
                ch = bb.getShort(pos + 10).toInt()
                rate = bb.getInt(pos + 12)
                bits = bb.getShort(pos + 22).toInt()
            } else if (id == "data") {
                dataStart = pos + 8
                dataLen = if (len == 0 || dataStart + len > b.size) b.size - dataStart else len
                break
            }
            pos += 8 + len + (len and 1)
        }
        require(dataStart >= 0 && bits == 16 && ch >= 1) { "WAV format samajh nahi aaya" }
        val n = dataLen / 2 / ch
        val mono = ShortArray(n)
        for (i in 0 until n) {
            var s = 0
            for (c in 0 until ch) s += bb.getShort(dataStart + (i * ch + c) * 2).toInt()
            mono[i] = (s / ch).toShort()
        }
        return resample(mono, rate)
    }

    private fun resample(src: ShortArray, rate: Int): ShortArray {
        if (rate == SAMPLE_RATE || src.isEmpty()) return src
        val n = (src.size.toLong() * SAMPLE_RATE / rate).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val p = i.toDouble() * rate / SAMPLE_RATE
            val i0 = p.toInt().coerceAtMost(src.size - 1)
            val i1 = (i0 + 1).coerceAtMost(src.size - 1)
            val fr = p - i0
            out[i] = (src[i0] * (1 - fr) + src[i1] * fr).toInt().toShort()
        }
        return out
    }
}
