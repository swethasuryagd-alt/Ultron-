package com.ultron.app

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.webkit.JavascriptInterface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Bridge(private val activity: MainActivity) {
    @JavascriptInterface
    fun send(text: String) {
        activity.handleFromPage(text)
    }

    @JavascriptInterface
    fun setMode(name: String) {
        UltronService.mode = name
    }

    @JavascriptInterface
    fun startService() {
        activity.runOnUiThread { activity.startUltron() }
    }

    @JavascriptInterface
    fun openSettings() {
        activity.runOnUiThread {
            activity.startActivity(Intent(activity, SettingsActivity::class.java))
        }
    }

    @JavascriptInterface
    fun action(name: String): String {
        if (name.startsWith("language:")) return UltronService.setAccent(name.removePrefix("language:"))
        return when (name) {
            "voice_on" -> { UltronService.speakOn = true; "Voice replies are on, boss." }
            "voice_off" -> { UltronService.speakOn = false; "Voice replies are off, boss. I'll still reply on screen." }
            "update" -> open(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/swethasuryagd-alt/Ultron-")), "Opening the Ultron project page for updates, boss.")
            "signout" -> {
                Prefs.set(activity, "gemini_key", "")
                Prefs.set(activity, "history", "")
                "Signed out. Your Gemini key was removed, boss."
            }
            "notif" -> open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Opening notification access, boss.")
            "voice" -> UltronService.nextVoice()
            "clear_history" -> { Prefs.set(activity, "history", ""); "Chat history cleared, boss." }
            "lock" -> open(
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(activity, AdminReceiver::class.java))
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Lets Ultron lock the screen."),
                "Opening screen lock setup, boss."
            )
            "clear" -> { Prefs.set(activity, "history", ""); "Chat history cleared, boss." }
            "feedback" -> open(
                Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_SUBJECT, "Ultron feedback"),
                "Opening email for feedback, boss."
            )
            "privacy" -> "Ultron keeps its settings on this phone. It sends a message to Gemini only when you ask a question."
            "about" -> "ULTRON version 1.0.0"
            "update" -> "You are on the latest version, 1.0.0."
            "signout" -> "Ultron has no account to sign out of, boss."
            "language" -> "Ultron speaks English for now."
            "theme" -> "The colour theme is fixed for now, boss."
            "autoscroll_on" -> autoScroll(true)
            "autoscroll_off" -> autoScroll(false)
            "time" -> "It's " + SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()) + ", boss."
            "pitch_deep" -> UltronService.setPitchPreset("Deep Male")
            "pitch_ultron" -> UltronService.setPitchPreset("Deep Ultron")
            "pitch_calm" -> UltronService.setPitchPreset("Calm")
            "pitch_normal" -> UltronService.setPitchPreset("Normal")
            "pitch_quick" -> UltronService.setPitchPreset("Quick")
            "home", "chat" -> "Ask me anything, boss."
            "settings" -> open(Intent(activity, SettingsActivity::class.java), "Opening settings, boss.")
            else -> "That isn't connected yet, boss."
        }
    }

    private fun open(intent: Intent, message: String): String {
        activity.runOnUiThread { activity.startActivity(intent) }
        return message
    }

    private fun autoScroll(on: Boolean): String {
        val acc = UltronAccessibility.instance
            ?: return "Turn on Accessibility control in Settings first, boss."
        if (on) acc.startAutoScroll() else acc.stopAutoScroll()
        return if (on) "Auto scroll is on, boss." else "Auto scroll is off."
    }
}
