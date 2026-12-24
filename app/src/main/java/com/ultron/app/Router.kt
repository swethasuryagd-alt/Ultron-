package com.ultron.app

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.view.KeyEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Router {
    private const val SYS = "You are Ultron, personal assistant to the user, who you call boss. Answer in at most three short plain sentences, no markdown."

    private fun has(ctx: Context, p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    private fun num(t: String): Int? = Regex("\\d+").find(t)?.value?.toIntOrNull()

    fun handle(ctx: Context, raw: String): String {
        val r = route(ctx, raw)
        Memory.add(ctx, raw, r)
        return r
    }

    private fun route(ctx: Context, raw: String): String {
        val t = raw.lowercase(Locale.getDefault()).trim()
        if (t.isEmpty()) return "Say that again, boss."
        return try {
            when {
                t.contains("bye") || t.contains("shut down") || t.contains("shutdown") -> "__STOP__"
                t.startsWith("professional mode") -> { UltronService.mode = "professional"; "Professional mode on. I will answer formally and check the web." }
                t.startsWith("game mode") -> { UltronService.mode = "game"; "Game mode on. I'll stay silent and out of your way." }
                t.startsWith("class mode") -> { UltronService.mode = "class"; "Class mode on. Text only." }
                t.startsWith("normal mode") -> { UltronService.mode = "normal"; "Normal mode, boss." }
                t.startsWith("friend mode") -> friendMode(ctx, t)
                t.contains("send it") || t.contains("send reply") -> Friends.sendPending(ctx)
                t.contains("battery") -> battery(ctx)
                t.contains("timer") -> timer(ctx, t)
                t.contains("time") -> "It's " + SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()) + "."
                t.contains("date") || t.contains("day is it") -> "Today is " + SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date()) + "."
                t.contains("volume") || t.contains("louder") || t.contains("quieter") || t.startsWith("mute") -> volume(ctx, t)
                t.contains("brightness") || t.contains("brighter") || t.contains("dimmer") -> brightness(ctx, t)
                t.contains("flashlight") || t.contains("torch") -> torch(ctx, !t.contains("off"))
                t.contains("answer") && t.contains("call") -> telecom(ctx) { it.acceptRingingCall(); "Call answered, boss." }
                t.contains("hang up") || t.contains("end call") -> telecom(ctx) {
                    if (it.endCall()) "Call ended, boss." else "There is no active call."
                }
                t.startsWith("call ") -> callContact(ctx, t.removePrefix("call ").trim())
                t.startsWith("text ") || t.startsWith("message ") -> sms(ctx, t.substringAfter(" ").trim())
                t.startsWith("whatsapp ") -> whatsapp(ctx, t.removePrefix("whatsapp ").trim())
                t.startsWith("email ") -> email(ctx, t.removePrefix("email ").trim())
                t.startsWith("open ") -> openApp(ctx, t.removePrefix("open ").trim())
                t == "pause" || t == "stop music" -> mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PAUSE, "Paused.")
                t == "resume" || t == "play music" -> mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY, "Playing.")
                t == "next" || t == "next song" -> mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_NEXT, "Next track.")
                t == "previous" || t == "previous song" -> mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous track.")
                t == "play a song" || t == "play song" || t == "play a tamil song" || t == "play tamil song" -> playGeneric(ctx)
                t.startsWith("remind me") -> reminder(ctx, t)
                t.contains("change voice") || t.contains("another voice") -> UltronService.nextVoice()
                t == "go back" || t == "back" -> accessAction { it.back(); "Going back, boss." }
                t == "go home" || t == "home" -> accessAction { it.home(); "Home screen, boss." }
                t == "recent apps" || t == "recents" -> accessAction { it.recents(); "Recent apps, boss." }
                t.contains("auto scroll") || t.contains("start scrolling") -> accessAction { it.startAutoScroll(); "Auto scrolling, boss. Say stop scrolling to end." }
                t.contains("stop scrolling") -> accessAction { it.stopAutoScroll(); "Stopped scrolling, boss." }
                t == "scroll" || t == "scroll down" || t == "next reel" || t == "next video" -> accessAction { it.swipeUp(); "Next, boss." }
                t.startsWith("set other phone to ") -> {
                    Prefs.set(ctx, "other_device", t.removePrefix("set other phone to ").replace(" ", "").trim())
                    "Other phone saved, boss."
                }
                t.contains("other phone") -> otherPhone(ctx, t.replace(",", "").replace("control the other phone", "").replace("other phone", "").trim())
                t.startsWith("adb ") -> adbCommand(ctx, t.removePrefix("adb ").trim())
                t.startsWith("close ") -> closeApp(ctx, t.removePrefix("close ").trim())
                t.startsWith("play ") -> playSong(ctx, t.removePrefix("play song ").removePrefix("play ").trim())
                t.startsWith("alarm ") -> alarm(ctx, t)
                t.contains("screen on") || t.contains("wake screen") -> screenOn(ctx)
                t.contains("screen off") || t.contains("lock screen") || t.contains("turn off the screen") || t.contains("turn off screen") || t.contains("lock the phone") -> lockScreen(ctx)
                t.contains("ideas") || t.contains("suggest") ->
                    Brain.ask(ctx, "$SYS Suggest three useful things I could do right now, one short line each.", true)
                else -> Brain.ask(ctx, "${systemPrompt()}\nRecent conversation:\n${Memory.recent(ctx)}\nBoss says: $raw", true)
            }
        } catch (e: Exception) {
            "Something broke, boss: ${e.message}"
        }
    }

    private fun playGeneric(ctx: Context): String {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode("tamil top hits")))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        Handler(Looper.getMainLooper()).postDelayed({ pressSpotifyPlay(ctx) }, 4000)
        return "Opening Tamil top hits on Spotify and pressing play, boss."
    }

    private fun reminder(ctx: Context, t: String): String {
        if (Intent(AlarmClock.ACTION_SET_ALARM).resolveActivity(ctx.packageManager) == null) {
            return "This phone has no clock app that accepts alarms, boss."
        }
        val text = t.removePrefix("remind me to ").removePrefix("remind me ").substringBefore(" at ").trim()
        val timePart = t.substringAfter(" at ", "")
        val h0 = num(timePart) ?: return "Tell me the time, like: remind me to call mom at 7 pm."
        val pm = timePart.contains("pm")
        val h = when {
            pm && h0 < 12 -> h0 + 12
            !pm && h0 == 12 -> 0
            else -> h0
        }
        val min = Regex(":(\\d{2})").find(timePart)?.groupValues?.get(1)?.toInt() ?: 0
        ctx.startActivity(
            Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, h)
                .putExtra(AlarmClock.EXTRA_MINUTES, min)
                .putExtra(AlarmClock.EXTRA_MESSAGE, text)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return "Reminder set: $text at %02d:%02d.".format(h, min)
    }

    private fun adbCommand(ctx: Context, cmd: String): String {
        val n = num(cmd)
        val shell = when {
            cmd.contains("wake") || cmd.contains("screen on") -> "input keyevent KEYCODE_WAKEUP"
            cmd.contains("swipe") || cmd.contains("scroll") -> "input swipe 540 1500 540 500"
            cmd.contains("brightness") && n != null ->
                "settings put system screen_brightness_mode 0; settings put system screen_brightness " + (n * 255 / 100).coerceIn(0, 255)
            cmd.contains("volume") && n != null -> "cmd media_session volume --stream 3 --set " + n.coerceIn(0, 15)
            else -> return "Tell me the ADB action, boss: wake, swipe, brightness 50, or volume 5."
        }
        return if (Adb.run(ctx, shell)) "Sent to ADB, boss." else "Termux didn't respond. Check the Termux setup in Settings."
    }

    private fun systemPrompt(): String = when (UltronService.mode) {
        "professional" -> "You are ULTRON in professional mode. Answer formally and precisely in at most three sentences. Use web search for current facts. No jokes, no emojis."
        "game" -> "You are ULTRON. The boss is gaming. Keep answers to two short sentences."
        else -> SYS
    }

    private fun otherPhone(ctx: Context, cmd: String): String {
        val serial = Prefs.get(ctx, "other_device")
        if (serial.isBlank()) return "Tell me the other phone first, boss. Say: set other phone to IP and port."
        val n = num(cmd)
        val shell = when {
            cmd.contains("wake") || cmd.contains("screen on") -> "input keyevent KEYCODE_WAKEUP"
            cmd.contains("swipe") || cmd.contains("scroll") -> "input swipe 540 1500 540 500"
            cmd.contains("home") -> "input keyevent KEYCODE_HOME"
            cmd.contains("back") -> "input keyevent KEYCODE_BACK"
            cmd.contains("lock") || cmd.contains("screen off") -> "input keyevent KEYCODE_POWER"
            cmd.contains("brightness") && n != null ->
                "settings put system screen_brightness_mode 0; settings put system screen_brightness " + (n * 255 / 100).coerceIn(0, 255)
            cmd.contains("volume") && n != null -> "cmd media_session volume --stream 3 --set " + n.coerceIn(0, 15)
            cmd.startsWith("open ") -> {
                val pkg = appPackage(cmd.removePrefix("open ").trim()) ?: return "I don't know that app yet, boss."
                "monkey -p $pkg -c android.intent.category.LAUNCHER 1"
            }
            else -> return "Tell me the action, boss: wake, swipe, home, back, lock, brightness 50, volume 5, or open an app."
        }
        return if (Adb.runOn(ctx, serial, shell)) "Sent to the other phone, boss." else "Termux didn't respond. Check the connection."
    }

    private fun appPackage(name: String): String? = mapOf(
        "instagram" to "com.instagram.android",
        "whatsapp" to "com.whatsapp",
        "youtube" to "com.google.android.youtube",
        "spotify" to "com.spotify.music",
        "chrome" to "com.android.chrome",
        "settings" to "com.android.settings",
        "camera" to "com.android.camera"
    ).entries.firstOrNull { name.contains(it.key) }?.value

    private fun pressSpotifyPlay(ctx: Context) {
        val acc = UltronAccessibility.instance
        if (acc != null && acc.clickByDescription(listOf("play"))) return
        mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY, "")
    }

    private fun accessAction(block: (UltronAccessibility) -> String): String {
        val acc = UltronAccessibility.instance ?: return "Turn on Accessibility control in the Ultron app first, boss."
        return block(acc)
    }

    private fun closeApp(ctx: Context, name: String): String {
        val acc = UltronAccessibility.instance ?: return "Turn on Accessibility control in the Ultron app first, boss."
        acc.home()
        return "Sent you to the home screen. Android keeps $name running in the background, boss."
    }

    private fun friendMode(ctx: Context, t: String): String {
        val want = Prefs.get(ctx, "friend_code").lowercase().replace(" ", "")
        val given = t.removePrefix("friend mode").lowercase().replace(" ", "")
        if (want.isNotEmpty() && given != want) return "Wrong friend code, boss."
        UltronService.mode = "friend"
        return "Friend mode on. I'll read your messages and draft replies."
    }

    private fun battery(ctx: Context): String {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return "I can't read the battery, boss."
        val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        return "Battery is at ${lvl * 100 / scale} percent."
    }

    private fun volume(ctx: Context, t: String): String {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val step = maxOf(1, max / 5)
        val n = num(t)
        val up = listOf("up", "increase", "raise", "louder", "higher", "more").any { t.contains(it) }
        val down = listOf("down", "decrease", "lower", "reduce", "quieter", "softer").any { t.contains(it) }
        if (up && cur >= max) return "Volume is already at maximum, boss."
        if (down && cur <= 0) return "Volume is already at zero, boss."
        val target = when {
            t.contains("mute") -> 0
            t.contains("max") -> max
            n != null -> (n * max / 100).coerceIn(0, max)
            up -> (cur + step).coerceAtMost(max)
            down -> (cur - step).coerceAtLeast(0)
            else -> cur
        }
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        return "Volume is now at level $target out of $max, boss."
    }

    private fun brightness(ctx: Context, t: String): String {
        if (!Settings.System.canWrite(ctx)) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
                    .setData(Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return "Allow brightness control on the screen I just opened, boss, then ask me again."
        }
        val cr = ctx.contentResolver
        val cur = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
        val n = num(t)
        val up = listOf("up", "increase", "raise", "brighter", "higher", "more").any { t.contains(it) }
        val down = listOf("down", "decrease", "lower", "reduce", "dimmer", "darker", "dim").any { t.contains(it) }
        if (up && cur >= 255) return "Brightness is already at maximum, boss."
        if (down && cur <= 0) return "Brightness is already at minimum, boss."
        val target = when {
            n != null -> (n * 255 / 100).coerceIn(0, 255)
            up -> (cur + 40).coerceAtMost(255)
            down -> (cur - 40).coerceAtLeast(0)
            else -> cur
        }
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, target)
        return "Brightness is now at level $target out of 255, boss."
    }

    private fun torch(ctx: Context, on: Boolean): String {
        val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return "No flashlight found, boss."
        cm.setTorchMode(id, on)
        return if (on) "Flashlight on." else "Flashlight off."
    }

    private fun telecom(ctx: Context, block: (TelecomManager) -> String): String {
        if (!has(ctx, Manifest.permission.ANSWER_PHONE_CALLS)) return "I need phone-answer permission, boss. Grant it in the Ultron app."
        return block(ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager)
    }

    private fun findNumber(ctx: Context, name: String): Pair<String, String>? {
        if (!has(ctx, Manifest.permission.READ_CONTACTS)) return null
        val q = name.lowercase().trim()
        val qWords = q.split(" ").filter { it.isNotBlank() }
        var best: Pair<String, String>? = null
        var bestScore = 0
        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val n = c.getString(0) ?: continue
                val number = c.getString(1) ?: continue
                val words = n.lowercase().split(" ")
                val score = when {
                    n.lowercase() == q -> 4
                    qWords.isNotEmpty() && qWords.all { words.contains(it) } -> 3
                    else -> 0
                }
                if (score > bestScore) {
                    bestScore = score
                    best = n to number
                }
            }
        }
        return if (bestScore >= 3) best else null
    }

    private fun callContact(ctx: Context, name: String): String {
        if (!has(ctx, Manifest.permission.CALL_PHONE)) return "I need call permission, boss. Grant it in the Ultron app."
        val (display, number) = findNumber(ctx, name) ?: return "I couldn't find $name in your contacts, boss."
        ctx.startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        Handler(Looper.getMainLooper()).postDelayed({ am.isSpeakerphoneOn = true }, 4000)
        return "Calling $display on speaker."
    }

    private fun sms(ctx: Context, rest: String): String {
        if (!has(ctx, Manifest.permission.SEND_SMS)) return "I need text permission, boss. Grant it in the Ultron app."
        val parts = rest.split(" ", limit = 2)
        if (parts.size < 2) return "Say it like: text akash your message."
        val (display, number) = findNumber(ctx, parts[0]) ?: return "No contact named ${parts[0]}, boss."
        @Suppress("DEPRECATION")
        SmsManager.getDefault().sendTextMessage(number, null, parts[1], null, null)
        return "Message sent to $display."
    }

    private fun whatsapp(ctx: Context, rest: String): String {
        val parts = rest.split(" ", limit = 2)
        if (parts.size < 2) return "Say it like: whatsapp akash your message."
        val (display, number) = findNumber(ctx, parts[0]) ?: return "No contact named ${parts[0]}, boss."
        val digits = number.filter { it.isDigit() }
        val url = "https://wa.me/$digits?text=" + Uri.encode(parts[1])
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "WhatsApp is open to $display. Tap send, boss."
    }

    private fun email(ctx: Context, rest: String): String {
        val parts = rest.split(" ", limit = 2)
        if (parts.size < 2) return "Say it like: email name@example.com your message."
        ctx.startActivity(
            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${parts[0]}"))
                .putExtra(Intent.EXTRA_TEXT, parts[1])
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return "Email drafted, boss. Tap send."
    }

    private fun openApp(ctx: Context, q: String): String {
        val pm = ctx.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val hit = apps.firstOrNull { it.loadLabel(pm).toString().lowercase() == q }
            ?: apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(q) }
            ?: return "I couldn't find an app called $q, boss."
        val label = hit.loadLabel(pm)
        val launch = pm.getLaunchIntentForPackage(hit.activityInfo.packageName)
            ?: return "I can't open $label, boss."
        ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Opening $label."
    }

    private fun mediaKey(ctx: Context, code: Int, msg: String): String {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return msg
    }

    private fun playSong(ctx: Context, q: String): String {
        if (q.isBlank()) return mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY, "Playing.")
        val canRead = has(ctx, Manifest.permission.READ_MEDIA_AUDIO) || has(ctx, Manifest.permission.READ_EXTERNAL_STORAGE)
        if (canRead) {
            var found: Pair<Long, String>? = null
            ctx.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE),
                "${MediaStore.Audio.Media.TITLE} LIKE ?", arrayOf("%$q%"), null
            )?.use { if (it.moveToFirst()) found = it.getLong(0) to it.getString(1) }
            found?.let { (id, title) ->
                val uri = Uri.withAppendedPath(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id.toString())
                ctx.startActivity(
                    Intent(Intent.ACTION_VIEW).setDataAndType(uri, "audio/*").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                return "Playing $title from your phone, boss."
            }
        }
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(q))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        Handler(Looper.getMainLooper()).postDelayed({ mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY, "") }, 4000)
        return "Searching $q on Spotify and trying to start it, boss."
    }

    private fun timer(ctx: Context, t: String): String {
        val m = num(t) ?: return "How long, boss?"
        val seconds = t.contains("second")
        val secs = if (seconds) m else m * 60
        ctx.startActivity(
            Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, secs)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return "Timer set for $m ${if (seconds) "seconds" else "minutes"}."
    }

    private fun alarm(ctx: Context, t: String): String {
        if (Intent(AlarmClock.ACTION_SET_ALARM).resolveActivity(ctx.packageManager) == null) {
            return "This phone has no clock app that accepts alarms, boss."
        }
        val h0 = num(t) ?: return "Which hour, boss?"
        val pm = t.contains("pm")
        val h = when {
            pm && h0 < 12 -> h0 + 12
            !pm && h0 == 12 -> 0
            else -> h0
        }
        val min = Regex(":(\\d{2})").find(t)?.groupValues?.get(1)?.toInt() ?: 0
        ctx.startActivity(
            Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, h)
                .putExtra(AlarmClock.EXTRA_MINUTES, min)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return "Alarm set for %02d:%02d.".format(h, min)
    }

    private fun screenOn(ctx: Context): String {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        @Suppress("DEPRECATION")
        val wl = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "ultron:screen"
        )
        wl.acquire(5000)
        return "Screen on."
    }

    private fun lockScreen(ctx: Context): String {
        val dpm = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = ComponentName(ctx, AdminReceiver::class.java)
        if (!dpm.isAdminActive(admin)) return "Enable screen lock in the Ultron app first, boss."
        dpm.lockNow()
        return "Screen locked."
    }
}

object Memory {
    fun add(ctx: Context, said: String, did: String) {
        val old = Prefs.get(ctx, "history").split("\n").filter { it.isNotBlank() }
        val updated = (old + "Boss: $said | Ultron: ${did.take(120)}").takeLast(20)
        Prefs.set(ctx, "history", updated.joinToString("\n"))
    }

    fun recent(ctx: Context): String = Prefs.get(ctx, "history")
}
