package com.a1.generator

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class Tts(private val ctx: Context) {
    @Volatile
    private var tts: TextToSpeech? = null

    fun init(): Boolean {
        val latch = CountDownLatch(1)
        val ok = AtomicBoolean(false)
        Handler(Looper.getMainLooper()).post {
            tts = TextToSpeech(ctx.applicationContext) { status ->
                ok.set(status == TextToSpeech.SUCCESS)
                latch.countDown()
            }
        }
        if (!latch.await(20, TimeUnit.SECONDS) || !ok.get()) return false
        val r = tts!!.setLanguage(Locale("hi", "IN"))
        return r >= TextToSpeech.LANG_AVAILABLE
    }

    /** Emotion is simulated with pitch + speed. */
    fun synth(text: String, emotion: String, out: File): Boolean {
        val t = tts ?: return false
        val (pitch, rate) = when (emotion) {
            "khush" -> 1.15f to 1.10f
            "gussa" -> 0.95f to 1.15f
            "udaas" -> 0.85f to 0.85f
            "hairan" -> 1.25f to 1.00f
            else -> 1.00f to 1.00f
        }
        t.setPitch(pitch)
        t.setSpeechRate(rate)
        val latch = CountDownLatch(1)
        val good = AtomicBoolean(false)
        val id = "u" + System.nanoTime()
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                if (utteranceId == id) {
                    good.set(true)
                    latch.countDown()
                }
            }

            override fun onError(utteranceId: String?) {
                if (utteranceId == id) latch.countDown()
            }
        })
        val params: Bundle? = null
        val r = t.synthesizeToFile(text, params, out, id)
        if (r != TextToSpeech.SUCCESS) return false
        latch.await(120, TimeUnit.SECONDS)
        return good.get() && out.exists() && out.length() > 44
    }

    fun shutdown() {
        tts?.shutdown()
    }
}
