package com.ultron.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var web: WebView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            addJavascriptInterface(Bridge(this@MainActivity), "Android")
        }
        setContentView(web)
        web.loadUrl("file:///android_asset/ultron.html")
    }

    fun startUltron() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startForegroundService(Intent(this, UltronService::class.java))
        } else {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
    }

    fun handleFromPage(text: String) {
        Thread {
            val reply = Router.handle(this, text)
            runOnUiThread {
                if (reply == "__STOP__") {
                    stopService(Intent(this, UltronService::class.java))
                    web.evaluateJavascript("window.ultronReply(" + JSONObject.quote("Shutting down, boss.") + ")", null)
                } else {
                    UltronService.say(reply)
                    web.evaluateJavascript("window.ultronReply(" + JSONObject.quote(reply) + ")", null)
                }
            }
        }.start()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}
