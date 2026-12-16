package com.a1.generator

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object DocumentaryRenderer {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val matrix = Matrix()

    /** Slow zoom (Ken Burns). Alternates zoom-in / zoom-out per scene. */
    fun draw(c: Canvas, bmp: Bitmap, t: Float, dur: Float, idx: Int) {
        c.drawColor(Color.BLACK)
        val k = (t / dur).coerceIn(0f, 1f)
        val zoom = 1f + 0.12f * (if (idx % 2 == 0) k else 1f - k)
        val s = maxOf(VW.toFloat() / bmp.width, VH.toFloat() / bmp.height) * zoom
        matrix.reset()
        matrix.postScale(s, s)
        matrix.postTranslate((VW - bmp.width * s) / 2f, (VH - bmp.height * s) / 2f)
        c.drawBitmap(bmp, matrix, paint)
    }

    /** Free photo from Pexels (needs free API key), else a gradient background. */
    fun loadImage(query: String?, key: String?, seed: String): Bitmap {
        if (!key.isNullOrBlank() && !query.isNullOrBlank()) {
            try {
                val q = URLEncoder.encode(query, "UTF-8")
                val u = URL("https://api.pexels.com/v1/search?query=$q&per_page=1&orientation=landscape")
                val con = u.openConnection() as HttpURLConnection
                con.setRequestProperty("Authorization", key.trim())
                con.connectTimeout = 20000
                con.readTimeout = 30000
                val json = con.inputStream.bufferedReader().readText()
                val photos = JSONObject(json).getJSONArray("photos")
                if (photos.length() > 0) {
                    val src = photos.getJSONObject(0).getJSONObject("src").getString("large2x")
                    val bmp = BitmapFactory.decodeStream(URL(src).openStream())
                    if (bmp != null) return bmp
                }
            } catch (e: Exception) {
                // fall through to gradient
            }
        }
        return gradient(seed)
    }

    private fun gradient(seed: String): Bitmap {
        val h = seed.hashCode()
        val c1 = Color.rgb((h shr 16) and 255, (h shr 8) and 255, h and 255)
        val c2 = Color.rgb(255 - ((h shr 16) and 255) / 2, 255 - ((h shr 8) and 255) / 2, 255 - (h and 255) / 2)
        val bmp = Bitmap.createBitmap(VW, VH, Bitmap.Config.ARGB_8888)
        val p = Paint()
        p.shader = LinearGradient(0f, 0f, 0f, VH.toFloat(), c1, c2, Shader.TileMode.CLAMP)
        Canvas(bmp).drawRect(0f, 0f, VW.toFloat(), VH.toFloat(), p)
        return bmp
    }
}
