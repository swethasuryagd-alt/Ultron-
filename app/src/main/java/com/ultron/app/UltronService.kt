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
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import java.util.Locale

class UltronService : Service(), RecognitionListener, TextToSpeech.OnInitListener {

    companion object {
        @Volatile var mode = "normal"
        var instance: UltronService? = null
        var onLog: ((String) -> Unit)? = null
        private const val CH = "ultron"
        private const val NID = 7
        fun say(msg: String) { instance?.speak(msg) }
        fun nextVoice(): String = instance?.cycleVoice() ?: "Start Ultron first, boss."
    }

    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private var wake: PowerManager.WakeLock? = null
    private var awaiting = false
    private val wakeWords = listOf("ultron", "ultra", "altron", "jarvis")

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
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(this@UltronService)
        }
        main.postDelayed({ listen() }, 1500)
    }

    private var voiceIndex = 0
    private var presetIndex = 0
    private val presets = listOf(
        Triple("Deep Male", 0.4f, 0.85f),
        Triple("Deep Ultron", 0.55f, 0.9f),
        Triple("Calm", 0.8f, 0.95f),
        Triple("Normal", 1.0f, 1.0f),
        Triple("Quick", 1.05f, 1.2f)
    )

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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        instance = null
        try { unregisterReceiver(battery) } catch (e: Exception) { }
        recognizer?.destroy()
        recognizer = null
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
        tts?.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "ultron")
    }

    private fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US.toLanguageTag())
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        main.post {
            try {
                recognizer?.cancel()
                quietStart()
                val am = getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
                val prevNotif = am.getStreamVolume(android.media.AudioManager.STREAM_NOTIFICATION)
                val prevSys = am.getStreamVolume(android.media.AudioManager.STREAM_SYSTEM)
                am.setStreamVolume(android.media.AudioManager.STREAM_NOTIFICATION, 0, 0)
                am.setStreamVolume(android.media.AudioManager.STREAM_SYSTEM, 0, 0)
                recognizer?.startListening(intent)
                main.postDelayed({
                    am.setStreamVolume(android.media.AudioManager.STREAM_NOTIFICATION, prevNotif, 0)
                    am.setStreamVolume(android.media.AudioManager.STREAM_SYSTEM, prevSys, 0)
                }, 800)
            } catch (e: Exception) {
                main.postDelayed({ listen() }, 1000)
            }
        }
    }

    private val beepStreams = intArrayOf(AudioManager.STREAM_SYSTEM, AudioManager.STREAM_NOTIFICATION)

    // Mute the system sounds only while the microphone starts, so the start beep is silent.
    private fun quietStart() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        for (stream in beepStreams) {
            try { am.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, 0) } catch (e: Exception) { }
        }
        main.postDelayed({ unmuteBeeps() }, 600)
    }

    private fun unmuteBeeps() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        for (stream in beepStreams) {
            try { am.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0) } catch (e: Exception) { }
        }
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

    override fun onResults(results: Bundle?) {
        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
        if (!text.isNullOrBlank()) handleHeard(text)
        listen()
    }

    override fun onError(error: Int) {
        main.postDelayed({ listen() }, 600)
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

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
