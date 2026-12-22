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
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {

    private fun button(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            setOnClickListener { onClick() }
        }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
        }
        setContentView(ScrollView(this).apply { addView(col) })

        col.addView(TextView(this).apply { text = "Ultron settings"; textSize = 22f })

        val keyBox = EditText(this).apply {
            hint = "Gemini API key"
            setText(Prefs.get(this@SettingsActivity, "gemini_key"))
        }
        val friendBox = EditText(this).apply {
            hint = "Friend code (optional)"
            setText(Prefs.get(this@SettingsActivity, "friend_code"))
        }
        col.addView(keyBox)
        col.addView(friendBox)

        col.addView(button("Save settings") {
            Prefs.set(this, "gemini_key", keyBox.text.toString().trim())
            Prefs.set(this, "friend_code", friendBox.text.toString().trim())
            toast("Settings saved")
        })
        col.addView(button("Toggle friend auto-send") {
            val now = if (Prefs.get(this, "friend_auto") == "yes") "no" else "yes"
            Prefs.set(this, "friend_auto", now)
            toast("Friend auto-send is now $now")
        })
        col.addView(button("Change voice") { toast(UltronService.nextVoice()) })
        col.addView(button("Grant permissions") { askPermissions() })
        col.addView(button("Start Ultron") {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                toast("Grant the microphone first")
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
        col.addView(button("Turn on Accessibility control") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        col.addView(button("Allow brightness control") {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).setData(Uri.parse("package:$packageName")))
        })
        col.addView(button("Enable screen lock (device admin)") {
            startActivity(
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(this, AdminReceiver::class.java))
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Lets Ultron lock the screen.")
            )
        })
        col.addView(button("Back to Ultron") { finish() })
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
        list.add("com.termux.permission.RUN_COMMAND")
        requestPermissions(list.toTypedArray(), 1)
    }
}
