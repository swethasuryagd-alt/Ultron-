package com.ultron.app

import android.content.Context
import android.content.Intent

object Adb {
    // Runs a shell command in Termux, where ADB is already connected.
    // Runs a shell command on one specific connected phone, by its ID (for example 10.192.88.133:39195).
    fun runOn(ctx: Context, serial: String, command: String): Boolean {
        val intent = Intent("com.termux.RUN_COMMAND").apply {
            setClassName("com.termux", "com.termux.app.RunCommandService")
            putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
            putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", "adb -s $serial shell $command"))
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
        }
        return try {
            ctx.startService(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun run(ctx: Context, command: String): Boolean {
        val intent = Intent("com.termux.RUN_COMMAND").apply {
            setClassName("com.termux", "com.termux.app.RunCommandService")
            putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
            putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", "adb shell " + command))
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
        }
        return try {
            ctx.startService(intent)
            true
        } catch (e: Exception) {
            false
        }
    }
}
