package com.ultron.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast

class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        val uri: Uri? = intent?.getParcelableExtra(Intent.EXTRA_STREAM)
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
        Thread {
            val result = when {
                uri != null -> FileBrain.analyse(this, uri)
                !text.isNullOrBlank() -> Brain.ask(this, "Boss shared this text. In two sentences say what it is, then suggest one next step:\n$text", false)
                else -> "I got nothing to read, boss."
            }
            runOnUiThread {
                Toast.makeText(this, result.take(300), Toast.LENGTH_LONG).show()
                UltronService.say(result)
                finish()
            }
        }.start()
    }
}
