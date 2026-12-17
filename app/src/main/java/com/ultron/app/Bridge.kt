package com.ultron.app

import android.content.Intent
import android.webkit.JavascriptInterface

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
}
