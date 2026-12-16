package com.ultron.app

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var log: TextView
    private lateinit var typeBox: EditText

    private fun button(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            setOnClickListener { onClick() }
        }

    private fun say(m: String) {
        log.append("\n$m")
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
        }
        setContentView(ScrollView(this).apply { addView(col) })

        col.addView(android.widget.ImageView(this).apply {
            setImageResource(R.drawable.ultron_hero)
            adjustViewBounds = true
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        })
        col.addView(TextView(this).apply { text = "ULTRON"; textSize = 28f; gravity = Gravity.CENTER })

        val keyBox = EditText(this).apply {
            hint = "Gemini API key"
            setText(Prefs.get(this@MainActivity, "gemini_key"))
        }
        val friendBox = EditText(this).apply {
            hint = "Friend code (optional)"
            setText(Prefs.get(this@MainActivity, "friend_code"))
        }
        col.addView(keyBox)
        col.addView(friendBox)

        col.addView(button("Save settings") {
            Prefs.set(this, "gemini_key", keyBox.text.toString().trim())
            Prefs.set(this, "friend_code", friendBox.text.toString().trim())
            say("Settings saved, boss.")
        })
        col.addView(button("Toggle friend auto-send") {
            val now = if (Prefs.get(this, "friend_auto") == "yes") "no" else "yes"
            Prefs.set(this, "friend_auto", now)
            say("Friend auto-send is now $now.")
        })
        col.addView(button("Grant permissions") { askPermissions() })
        col.addView(button("Start Ultron") {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                say("Grant the microphone first, boss.")
            } else {
                startForegroundService(Intent(this, UltronService::class.java))
            }
        })
        col.addView(button("Stop Ultron") {
            stopService(Intent(this, UltronService::class.java))
        })
        col.addView(button("Enable notification access (friend mode)") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        col.addView(button("Allow brightness control") {
            startActivity(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).setData(Uri.parse("package:$packageName"))
            )
        })
        col.addView(button("Enable screen lock (device admin)") {
            startActivity(
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(this, AdminReceiver::class.java))
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Lets Ultron lock the screen.")
            )
        })

        col.addView(button("Turn on Accessibility control (scroll, play, back, close)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        typeBox = EditText(this).apply { hint = "Type to Ultron" }
        col.addView(typeBox)
        col.addView(button("Send") {
            val msg = typeBox.text.toString().trim()
            if (msg.isEmpty()) return@button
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
        })

        log = TextView(this).apply { textSize = 14f; setPadding(0, 30, 0, 0) }
        col.addView(log)
        UltronService.onLog = { m -> runOnUiThread { say(m) } }
        val handler = android.os.Handler(mainLooper)
        val tick = object : Runnable {
            override fun run() {
                val color = when (UltronService.mode) {
                    "friend" -> 0xFF0F3B2A.toInt()
                    "class" -> 0xFF3B2F0F.toInt()
                    "game" -> 0xFF3B0F0F.toInt()
                    else -> 0xFF0B1220.toInt()
                }
                col.setBackgroundColor(color)
                (col.parent as? android.view.View)?.setBackgroundColor(color)
                handler.postDelayed(this, 1000)
            }
        }
        handler.post(tick)
    }

    private fun askPermissions() {
        val list = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.CAMERA
        )
        if (Build.VERSION.SDK_INT >= 33) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
            list.add(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            list.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        requestPermissions(list.toTypedArray(), 1)
    }
}
