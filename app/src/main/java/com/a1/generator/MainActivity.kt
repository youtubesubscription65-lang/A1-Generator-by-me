package com.a1.generator

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {

    private val sampleCartoon = """[khush] नमस्ते दोस्तों! आज हम एक मज़ेदार कहानी सुनेंगे।

[hairan] अरे! ये क्या हुआ? हमारा खरगोश कहाँ गया?

[gussa] चोर ने गाजर चुरा ली! मैं उसे छोड़ूँगा नहीं!

[udaas] लेकिन अब बहुत देर हो चुकी है, वो बहुत दूर चला गया।

[khush] चलो कोई बात नहीं, कल हम नई गाजर लगाएँगे!"""

    private val sampleDoc = """[img: galaxy stars space]
हमारा ब्रह्मांड अरबों आकाशगंगाओं से मिलकर बना है। हर आकाशगंगा में अरबों तारे हैं।

[img: earth from space]
इन्हीं के बीच एक छोटा सा नीला ग्रह है, जिसे हम पृथ्वी कहते हैं। यही हमारा घर है।

[img: forest green nature]
यहाँ जंगल हैं, नदियाँ हैं और करोड़ों तरह के जीव रहते हैं।"""

    private lateinit var status: TextView
    private lateinit var bar: ProgressBar
    private lateinit var btn: Button
    private lateinit var openBtn: Button
    private var resultUri: Uri? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(28), dp(16), dp(16))
        }
        val title = TextView(this).apply {
            text = "A1 Generator"
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
        }
        val sub = TextView(this).apply {
            text = "Script likho, format chuno, video pao."
            setPadding(0, dp(4), 0, dp(12))
        }
        val scriptBox = EditText(this).apply {
            hint = "Yahan apni script likho..."
            minLines = 9
            gravity = Gravity.TOP
            setText(sampleCartoon)
        }
        val rg = RadioGroup(this)
        val rbCartoon = RadioButton(this).apply {
            text = "2D Cartoon"
            id = View.generateViewId()
        }
        val rbDoc = RadioButton(this).apply {
            text = "Documentary"
            id = View.generateViewId()
        }
        rg.addView(rbCartoon)
        rg.addView(rbDoc)
        rbCartoon.isChecked = true
        rg.setOnCheckedChangeListener { _, checked ->
            val cur = scriptBox.text.toString().trim()
            if (checked == rbDoc.id && cur == sampleCartoon.trim()) scriptBox.setText(sampleDoc)
            if (checked == rbCartoon.id && cur == sampleDoc.trim()) scriptBox.setText(sampleCartoon)
        }
        val keyBox = EditText(this).apply {
            hint = "Pexels API key (sirf Documentary ke liye, optional)"
            setSingleLine()
            setText(getSharedPreferences("a1", 0).getString("key", ""))
        }
        btn = Button(this).apply { text = "Video Banao" }
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        status = TextView(this).apply {
            text = "Taiyar."
            setPadding(0, dp(8), 0, dp(8))
        }
        openBtn = Button(this).apply {
            text = "Video Dekho"
            visibility = View.GONE
        }

        root.addView(title)
        root.addView(sub)
        root.addView(scriptBox)
        root.addView(rg)
        root.addView(keyBox)
        root.addView(btn)
        root.addView(bar)
        root.addView(status)
        root.addView(openBtn)
        setContentView(ScrollView(this).apply { addView(root) })

        openBtn.setOnClickListener {
            val u = resultUri ?: return@setOnClickListener
            val i = Intent(Intent.ACTION_VIEW).setDataAndType(u, "video/mp4")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(i)
        }

        btn.setOnClickListener {
            btn.isEnabled = false
            openBtn.visibility = View.GONE
            bar.progress = 0
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val script = scriptBox.text.toString()
            val fmt = if (rbCartoon.isChecked) "cartoon" else "documentary"
            val key = keyBox.text.toString()
            getSharedPreferences("a1", 0).edit().putString("key", key).apply()
            val act = this@MainActivity
            Thread {
                try {
                    val gen = Generator(
                        act,
                        { m -> act.runOnUiThread { status.text = m } },
                        { p -> act.runOnUiThread { bar.progress = p } }
                    )
                    val uri = gen.run(script, fmt, key)
                    act.runOnUiThread {
                        resultUri = uri
                        status.text = "Video ban gayi! Movies/A1Generator folder me save hai."
                        openBtn.visibility = View.VISIBLE
                    }
                } catch (e: Throwable) {
                    act.runOnUiThread { status.text = "Error: " + (e.message ?: e.toString()) }
                } finally {
                    act.runOnUiThread {
                        btn.isEnabled = true
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            }.start()
        }
    }
}
