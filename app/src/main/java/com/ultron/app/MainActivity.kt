package com.ultron.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var log: TextView
    private lateinit var typeBox: EditText
    private lateinit var status: TextView
    private val ui = Handler(Looper.getMainLooper())

    private fun say(m: String) {
        log.append("\n$m")
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        root.addView(
            ImageView(this).apply {
                setImageResource(R.drawable.ultron_hero)
                scaleType = ImageView.ScaleType.CENTER_CROP
                alpha = 0.45f
            },
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(30, 150, 30, 30)
        }
        root.addView(
            column,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        status = TextView(this).apply {
            text = "ULTRON"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        column.addView(status)

        log = TextView(this).apply {
            textSize = 15f
            setTextColor(Color.WHITE)
        }
        column.addView(
            ScrollView(this).apply { addView(log) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        typeBox = EditText(this).apply {
            hint = "Type to Ultron"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
        }
        row.addView(typeBox, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Button(this).apply {
            text = "Send"
            setOnClickListener { sendText() }
        })
        column.addView(row)

        val settings = Button(this).apply {
            text = "Settings"
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }
        root.addView(
            settings,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            ).apply { setMargins(0, 40, 20, 0) }
        )

        setContentView(root)
        UltronService.onLog = { m -> runOnUiThread { say(m) } }
        startTicker()
    }

    private fun sendText() {
        val msg = typeBox.text.toString().trim()
        if (msg.isEmpty()) return
        typeBox.setText("")
        say("You: $msg")
        Thread {
            val r = Router.handle(this, msg)
            runOnUiThread {
                if (r == "__STOP__") {
                    stopService(Intent(this, UltronService::class.java))
                    say("Ultron: Shutting down, boss.")
                } else {
                    say("Ultron: $r")
                }
            }
        }.start()
    }

    private fun startTicker() {
        val tick = object : Runnable {
            override fun run() {
                val color = when (UltronService.mode) {
                    "friend" -> Color.rgb(120, 255, 170)
                    "class" -> Color.rgb(255, 210, 110)
                    "game" -> Color.rgb(255, 120, 120)
                    else -> Color.rgb(160, 220, 255)
                }
                status.text = "ULTRON - " + UltronService.mode.uppercase() + " MODE"
                status.setTextColor(color)
                ui.postDelayed(this, 1000)
            }
        }
        ui.post(tick)
    }
}
