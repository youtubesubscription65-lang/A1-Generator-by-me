package com.a1.generator

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File

class Generator(
    private val ctx: Context,
    private val log: (String) -> Unit,
    private val progress: (Int) -> Unit
) {
    private val fadePaint = Paint().apply { color = Color.BLACK }

    fun run(script: String, format: String, pexelsKey: String?): Uri {
        val scenes = ScriptParser.parse(script)
        require(scenes.isNotEmpty()) { "Script khali hai" }
        val cartoon = format == "cartoon"

        val work = File(ctx.cacheDir, "work")
        work.deleteRecursively()
        work.mkdirs()

        // 1) Voice
        log("Awaaz taiyar ho rahi hai...")
        val tts = Tts(ctx)
        if (!tts.init()) {
            throw IllegalStateException(
                "Hindi awaaz nahi mili. Phone Settings > Text-to-speech me Google TTS kholo aur Hindi voice install karo."
            )
        }
        val padSamples = (PAD_SEC * SAMPLE_RATE).toInt()
        for ((i, s) in scenes.withIndex()) {
            log("Awaaz ban rahi hai ${i + 1}/${scenes.size}")
            val wav = File(work, "s$i.wav")
            if (!tts.synth(s.text, s.emotion, wav)) {
                tts.shutdown()
                throw IllegalStateException("Scene ${i + 1} ki awaaz nahi bani")
            }
            s.pcm = Pcm.readWav(wav) + ShortArray(padSamples)
            wav.delete()
        }
        tts.shutdown()

        // 2) Video frames
        val totalSec = scenes.sumOf { it.pcm.size.toDouble() / SAMPLE_RATE }
        val totalFrames = Math.round(totalSec * FPS).coerceAtLeast(1)
        val vfile = File(work, "v.mp4")
        val vw = VideoWriter(vfile)
        vw.start()
        var cum = 0.0
        var done = 0L
        for ((i, s) in scenes.withIndex()) {
            log("Video ban rahi hai: scene ${i + 1}/${scenes.size}")
            val dur = s.pcm.size.toDouble() / SAMPLE_RATE
            val f0 = Math.round(cum * FPS)
            cum += dur
            val f1 = Math.round(cum * FPS)
            val n = (f1 - f0).toInt()
            val audioDur = (dur - PAD_SEC).toFloat().coerceAtLeast(0.1f)
            val sentences = Captions.sentences(s.text)
            val env = if (cartoon) CartoonRenderer.envelope(s.pcm, FPS) else null
            val bmp = if (cartoon) null else DocumentaryRenderer.loadImage(s.img, pexelsKey, s.text)
            for (k in 0 until n) {
                val t = k / FPS.toFloat()
                vw.drawFrame { c ->
                    if (cartoon) {
                        val amp = if (t > audioDur) 0f else env!![minOf(k, env.size - 1)]
                        CartoonRenderer.draw(c, t, amp, s.emotion)
                    } else {
                        DocumentaryRenderer.draw(c, bmp!!, t, dur.toFloat(), i)
                    }
                    Captions.draw(c, Captions.pick(sentences, (t / audioDur).coerceIn(0f, 1f)))
                    if (!cartoon) fade(c, t, dur.toFloat())
                }
                done++
                if (done % 12L == 0L) progress((done * 90 / totalFrames).toInt().coerceAtMost(90))
            }
            bmp?.recycle()
        }
        vw.finish()

        // 3) Audio
        log("Awaaz jodi ja rahi hai...")
        progress(92)
        val total = scenes.sumOf { it.pcm.size }
        val all = ShortArray(total)
        var pos = 0
        for (s in scenes) {
            System.arraycopy(s.pcm, 0, all, pos, s.pcm.size)
            pos += s.pcm.size
        }
        val afile = File(work, "a.mp4")
        AudioWriter.write(all, afile)

        // 4) Merge + save to Movies
        log("Video tayar ho rahi hai...")
        progress(97)
        val finalFile = File(work, "final.mp4")
        Mux.merge(vfile, afile, finalFile)
        val uri = saveToMovies(finalFile, "A1_" + System.currentTimeMillis() + ".mp4")
        work.deleteRecursively()
        progress(100)
        return uri
    }

    private fun fade(c: Canvas, t: Float, dur: Float) {
        val a = minOf(t / 0.3f, (dur - t) / 0.3f, 1f).coerceAtLeast(0f)
        if (a < 1f) {
            fadePaint.alpha = ((1f - a) * 255).toInt()
            c.drawRect(0f, 0f, VW.toFloat(), VH.toFloat(), fadePaint)
        }
    }

    private fun saveToMovies(src: File, name: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/A1Generator")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Video save nahi ho payi")
        ctx.contentResolver.openOutputStream(uri)!!.use { o ->
            src.inputStream().use { it.copyTo(o) }
        }
        return uri
    }
}
