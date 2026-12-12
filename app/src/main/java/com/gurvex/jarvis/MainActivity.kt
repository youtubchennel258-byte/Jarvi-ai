package com.gurvex.jarvis

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private lateinit var statusText: TextView
    private lateinit var answerText: TextView
    private lateinit var startBtn: Button
    private lateinit var stopBtn: Button

    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var lastAnswer: String = ""

    companion object {
        private const val PERMISSION_REQUEST_CODE = 100
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this, this)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 48, 36, 36)
        }

        val title = TextView(this).apply {
            text = "JARVIS AI"
            textSize = 30f
        }

        statusText = TextView(this).apply {
            text = "Voice assistant बंद है"
            textSize = 17f
            setPadding(0, 24, 0, 24)
        }

        startBtn = Button(this).apply {
            text = "Listening चालू करें"
            setOnClickListener {
                requestPermissionsAndStart()
            }
        }

        stopBtn = Button(this).apply {
            text = "Listening बंद करें"
            setOnClickListener {
                stopListeningMode()
            }
        }

        answerText = TextView(this).apply {
            text = ""
            textSize = 18f
            setPadding(0, 28, 0, 0)
        }

        layout.addView(title)
        layout.addView(statusText)
        layout.addView(startBtn)
        layout.addView(stopBtn)
        layout.addView(answerText)

        setContentView(layout)

        val incomingAnswer = intent.getStringExtra("answer")
        if (incomingAnswer != null) {
            lastAnswer = incomingAnswer
            showAnswer(incomingAnswer)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val hindiResult = tts?.setLanguage(Locale("hi", "IN"))
            if (hindiResult == TextToSpeech.LANG_MISSING_DATA || hindiResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.language = Locale.US
            }
            isTtsReady = true
        }
    }

    private fun speak(text: String) {
        if (isTtsReady && text.isNotBlank()) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "JARVIS_UTTERANCE")
        }
    }

    private fun requestPermissionsAndStart() {
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(
                this,
                missing.toTypedArray(),
                PERMISSION_REQUEST_CODE
            )
        } else {
            startVoiceSystem()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
                startVoiceSystem()
            } else {
                Toast.makeText(this, "माइक्रोफ़ोन अनुमति ज़रूरी है", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun startVoiceSystem() {
        startVoiceService()
        startSpeechRecognition()
    }

    private fun startVoiceService() {
        val serviceIntent = Intent(this, VoiceService::class.java)
        ContextCompat.startForegroundService(this, serviceIntent)
        statusText.text = "Listening चालू है (Voice-Only Mode)"
        isListening = true
    }

    private fun stopListeningMode() {
        isListening = false
        speechRecognizer?.stopListening()
        speechRecognizer?.destroy()
        speechRecognizer = null

        stopService(Intent(this, VoiceService::class.java))
        statusText.text = "Voice assistant बंद है"
    }

    private fun startSpeechRecognition() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "इस डिवाइस पर Speech Recognition उपलब्ध नहीं है", Toast.LENGTH_LONG).show()
            return
        }

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (isListening) {
                        statusText.text = "सुन रहा हूँ... बोलिए"
                    }
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    if (isListening) {
                        restartListeningSoon()
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spokenText = matches?.firstOrNull()?.trim().orEmpty()
                    if (spokenText.isNotEmpty()) {
                        handleVoiceCommand(spokenText)
                    }
                    if (isListening) {
                        restartListeningSoon()
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }

        speechRecognizer?.startListening(recognizerIntent)
    }

    private fun restartListeningSoon() {
        statusText.postDelayed({
            if (isListening) {
                startSpeechRecognition()
            }
        }, 400)
    }

    private fun handleVoiceCommand(command: String) {
        val lower = command.lowercase(Locale.ROOT)

        when {
            lower.contains("स्क्रीन पर लिखकर दिखाओ") ||
                lower.contains("स्क्रीन पर दिखाओ") ||
                lower.contains("लिखकर दिखाओ") ||
                lower.contains("show this answer on screen") ||
                lower.contains("show on screen") -> {
                if (lastAnswer.isNotBlank()) {
                    showAnswer(lastAnswer)
                    speak("यह रहा जवाब स्क्रीन पर।")
                } else {
                    speak("अभी दिखाने के लिए कोई जवाब मौजूद नहीं है।")
                }
            }

            lower.contains("स्क्रीन से हटाओ") ||
                lower.contains("हटाओ") ||
                lower.contains("hide answer") -> {
                hideAnswer()
                speak("स्क्रीन से जवाब हटा दिया गया है।")
            }

            lower.contains("राजधानी") && lower.contains("भारत") -> {
                val reply = "भारत की राजधानी नई दिल्ली है।"
                lastAnswer = reply
                speak(reply)
            }

            else -> {
                val reply = "मैंने सुना: $command। अभी बेसिक वॉइस मोड चालू है।"
                lastAnswer = reply
                speak(reply)
            }
        }
    }

    private fun showAnswer(value: String) {
        answerText.text = value
        statusText.text = "जवाब स्क्रीन पर दिखाया गया"
    }

    private fun hideAnswer() {
        answerText.text = ""
        statusText.text = "Listening चालू है (Voice-Only Mode)"
    }

    override fun onDestroy() {
        isListening = false
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
