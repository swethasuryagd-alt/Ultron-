package com.ultron.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import java.io.ByteArrayOutputStream
import java.util.Locale

class UltronService : Service(), TextToSpeech.OnInitListener {

    companion object {
        @Volatile var mode = "normal"
        @Volatile var speakOn = true
        var instance: UltronService? = null
        var onLog: ((String) -> Unit)? = null
        private const val CH = "ultron"
        private const val NID = 7

        fun say(msg: String) { instance?.speak(msg) }
        fun nextVoice(): String = instance?.cycleVoice() ?: "Start Ultron first, boss."
        fun setPitchPreset(name: String): String =
            instance?.applyPreset(name) ?: "Start Ultron first, boss, then pick the voice again."
        fun setAccent(name: String): String =
            instance?.applyAccent(name) ?: "Start Ultron first, boss, then choose the accent again."
    }

    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var wake: PowerManager.WakeLock? = null
    private var awaiting = false
    private var listening = false
    private val wakeWords = listOf("ultron", "ultra", "altron", "jarvis")
    private var voiceIndex = 0
    private var presetIndex = 0
    private val presets = listOf(
        Triple("Deep Male", 0.4f, 0.85f),
        Triple("Deep Ultron", 0.55f, 0.9f),
        Triple("Calm", 0.8f, 0.95f),
        Triple("Normal", 1.0f, 1.0f),
        Triple("Quick", 1.05f, 1.2f)
    )

    private val battery = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            if (lvl < 0 || scale <= 0) return
            val pct = lvl * 100 / scale
            if (pct <= 30 && !plugged) {
                speak("Battery is at $pct percent. Shutting down to save power, boss.")
                main.postDelayed({ stopSelf() }, 2500)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        createChannel()
        val notif = buildNotif("Ultron is listening, boss.")
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NID, notif)
        }
        wake = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ultron:listen")
            .apply { acquire() }
        registerReceiver(battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        tts = TextToSpeech(this, this)
        main.postDelayed({ startListening() }, 1500)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        listening = false
        instance = null
        try { unregisterReceiver(battery) } catch (e: Exception) { }
        tts?.stop()
        tts?.shutdown()
        tts = null
        wake?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            applyMale()
            speak("Ultron online. Ready, boss.")
        } else {
            onLog?.invoke("Voice engine failed to start.")
        }
    }

    fun speak(msg: String) {
        onLog?.invoke("Ultron: $msg")
        notify(msg)
        if (mode == "game" || mode == "class") return
        if (!speakOn) return
        tts?.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "ultron")
    }

    private fun applyMale() {
        val engine = tts ?: return
        engine.setPitch(0.4f)
        engine.setSpeechRate(0.85f)
        val male = engine.voices
            ?.filter {
                val n = it.name.lowercase()
                it.locale.language == "en" && !it.isNetworkConnectionRequired &&
                    n.contains("male") && !n.contains("female")
            }
            ?.sortedBy { it.name }
        male?.firstOrNull()?.let { engine.voice = it }
    }

    fun applyPreset(name: String): String {
        val engine = tts ?: return "Voice engine isn't ready, boss."
        val idx = presets.indexOfFirst { it.first == name }
        if (idx < 0) return "Unknown voice style, boss."
        presetIndex = idx
        engine.setPitch(presets[idx].second)
        engine.setSpeechRate(presets[idx].third)
        return "Voice set to ${presets[idx].first}, boss."
    }

    fun applyAccent(name: String): String {
        val engine = tts ?: return "Voice engine isn't ready, boss."
        val locale = when (name) {
            "English (UK)" -> Locale.UK
            "English (India)" -> Locale("en", "IN")
            "English (Australia)" -> Locale("en", "AU")
            else -> Locale.US
        }
        val result = engine.setLanguage(locale)
        return if (result >= TextToSpeech.LANG_AVAILABLE) "Accent set to $name, boss."
        else "This phone doesn't have the $name voice. Install it in text-to-speech settings."
    }

    fun cycleVoice(): String {
        val engine = tts ?: return "Voice engine isn't ready, boss."
        presetIndex = (presetIndex + 1) % presets.size
        val (name, pitch, rate) = presets[presetIndex]
        engine.setPitch(pitch)
        engine.setSpeechRate(rate)
        val voices = engine.voices
            ?.filter { it.locale.language == "en" && !it.isNetworkConnectionRequired }
            ?.sortedBy { it.name } ?: emptyList()
        var extra = ""
        if (voices.size > 1) {
            voiceIndex = (voiceIndex + 1) % voices.size
            engine.voice = voices[voiceIndex]
            extra = " Installed voice ${voiceIndex + 1} of ${voices.size}."
        }
        return "Voice set to $name.$extra"
    }

    private fun handleHeard(raw: String) {
        val t = raw.lowercase(Locale.getDefault()).trim()
        onLog?.invoke("Heard: $raw")
        notify("Heard: $raw")
        val wake = wakeWords.firstOrNull { t.contains(it) }
        val cmd = when {
            awaiting -> t
            wake != null -> t.substringAfter(wake).trim()
            else -> return
        }
        awaiting = false
        if (cmd.isBlank()) {
            awaiting = true
            speak("Yes, boss?")
            return
        }
        Thread {
            val reply = Router.handle(this, cmd)
            main.post {
                if (reply == "__STOP__") {
                    speak("Shutting down, boss.")
                    main.postDelayed({ stopSelf() }, 1500)
                } else {
                    speak(reply)
                }
            }
        }.start()
    }

    // Keeps listening through the microphone. If the recorder fails, it restarts itself.
    private fun startListening() {
        if (listening) return
        listening = true
        Thread {
            while (listening) {
                try {
                    listenOnce()
                } catch (e: Exception) {
                    onLog?.invoke("Microphone restarting: ${e.message}")
                }
                if (listening) Thread.sleep(1000)
            }
        }.start()
    }

    private fun listenOnce() {
        val rate = 16000
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, rate,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, 8192)
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            throw IllegalStateException("microphone not ready")
        }
        try {
            rec.startRecording()
            val frame = ShortArray(320)
            val speech = ByteArrayOutputStream()
            var capturing = false
            var voiceMs = 0
            var silentMs = 0
            var totalMs = 0
            while (listening) {
                val n = rec.read(frame, 0, frame.size)
                if (n < 0) break
                if (n == 0) continue
                var sum = 0.0
                for (i in 0 until n) sum += frame[i].toDouble() * frame[i]
                val voiced = Math.sqrt(sum / n) > 700.0
                if (!capturing) {
                    voiceMs = if (voiced) voiceMs + 20 else 0
                    if (voiceMs >= 200) {
                        capturing = true
                        speech.reset()
                        silentMs = 0
                        totalMs = 0
                    }
                }
                if (capturing) {
                    for (i in 0 until n) {
                        speech.write(frame[i].toInt() and 0xFF)
                        speech.write((frame[i].toInt() shr 8) and 0xFF)
                    }
                    totalMs += 20
                    silentMs = if (voiced) 0 else silentMs + 20
                    if (silentMs >= 700 || totalMs >= 8000) {
                        capturing = false
                        voiceMs = 0
                        val pcm = speech.toByteArray()
                        if (pcm.size > rate) {
                            Thread {
                                val text = Transcriber.transcribe(this, Transcriber.wav(pcm, rate))
                                if (text.isNotBlank()) main.post { handleHeard(text) }
                            }.start()
                        }
                    }
                }
            }
        } finally {
            try { rec.stop() } catch (e: Exception) { }
            rec.release()
        }
    }

    // If the app is swiped away, schedule the service to start again.
    override fun onTaskRemoved(rootIntent: Intent?) {
        val restart = PendingIntent.getService(
            this, 1, Intent(this, UltronService::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val am = getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        am.set(android.app.AlarmManager.ELAPSED_REALTIME, android.os.SystemClock.elapsedRealtime() + 1500, restart)
        super.onTaskRemoved(rootIntent)
    }

    private fun notify(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NID, buildNotif(text))
    }

    private fun buildNotif(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("ULTRON")
            .setContentText(text.take(200))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(CH, "Ultron", NotificationManager.IMPORTANCE_LOW)
            ch.setSound(null, null)
            ch.enableVibration(false)
            nm.createNotificationChannel(ch)
        }
    }
}
