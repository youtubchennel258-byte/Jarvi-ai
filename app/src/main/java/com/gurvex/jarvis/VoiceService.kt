package com.gurvex.jarvis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import java.util.Locale

/**
 * Early voice prototype. Android's standard SpeechRecognizer is not a dedicated
 * always-on wake-word engine; recognition may stop or be throttled by the OS.
 */
class VoiceService : Service(), RecognitionListener, TextToSpeech.OnInitListener {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var listening = false
    private var lastAnswer = ""

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(7, buildNotification("JARVIS voice service चालू है"))
        tts = TextToSpeech(this, this)
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { it.setRecognitionListener(this) }
            listening = true
            startRecognition()
        } else speak("इस फोन में speech recognition उपलब्ध नहीं है")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    private fun startRecognition() {
        if (!listening) return
        val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        try { recognizer?.startListening(request) } catch (_: Exception) { scheduleRestart() }
    }

    override fun onResults(results: Bundle?) {
        val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        handleSpeech(heard)
        scheduleRestart()
    }

    private fun handleSpeech(raw: String) {
        val text = raw.lowercase(Locale.ROOT)
        if (text.isBlank()) return
        if (text.contains("hey jarvis") || text.contains("हे जार्विस") || text.contains("जार्विस")) {
            val answer = when {
                text.contains("समय") || text.contains("टाइम") -> "मैं अभी समय बता सकता हूँ।"
                text.contains("तुम कौन") || text.contains("तुम्हारा नाम") -> "मैं JARVIS हूँ, आपका AI असिस्टेंट।"
                else -> "जी, बताइए। अभी मेरा शुरुआती वॉइस टेस्ट मोड चालू है।"
            }
            lastAnswer = answer
            speak(answer)
            if (text.contains("स्क्रीन पर") || text.contains("लिखकर दिखाओ") || text.contains("दिखा दो")) {
                showAnswer(answer)
            }
        }
    }

    private fun showAnswer(value: String) {
        val open = Intent(this, AnswerActivity::class.java).putExtra("answer", value)
        val pending = PendingIntent.getActivity(this, 22, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(8, NotificationCompat.Builder(this, "jarvis_voice")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("JARVIS — स्क्रीन पर जवाब")
            .setContentText(value.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(value))
            .setContentIntent(pending).setAutoCancel(true).build())
    }

    private fun speak(value: String) {
        if (ttsReady) tts?.speak(value, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply")
    }

    private fun scheduleRestart() {
        handler.postDelayed({ if (listening) startRecognition() }, 900)
    }

    override fun onError(error: Int) { scheduleRestart() }
    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("hi", "IN")) ?: TextToSpeech.LANG_NOT_SUPPORTED
            ttsReady = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("jarvis_voice", "JARVIS Voice", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(message: String): Notification {
        val stopIntent = PendingIntent.getService(this, 9,
            Intent(this, VoiceService::class.java).setAction("STOP"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, "jarvis_voice")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("JARVIS AI")
            .setContentText(message)
            .addAction(0, "बंद करें", stopIntent)
            .setOngoing(true).build()
    }

    override fun onDestroy() {
        listening = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        tts?.stop(); tts?.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
