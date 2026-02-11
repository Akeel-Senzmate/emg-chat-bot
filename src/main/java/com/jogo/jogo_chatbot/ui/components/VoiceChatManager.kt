package com.jogo.jogo_chatbot.ui.components

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import com.jogo.jogo_chatbot.core.RagManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

class VoiceChatManager(
    private val context: Application,
    private val coroutineScope: CoroutineScope
) {
    private val ragManager = RagManager(context)
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    init {
        initTTS()
    }

    /** Initialize Text-to-Speech engine */
    private fun initTTS() {
        tts = TextToSpeech(context) { status ->
            isTtsReady = status == TextToSpeech.SUCCESS
            if (isTtsReady) {
                tts?.language = Locale.getDefault()
                tts?.setPitch(1.0f)
                tts?.setSpeechRate(1.0f)
            } else {
                Log.e("VoiceChatManager", "TTS init failed")
            }
        }
    }

    var onUpdate: ((String, String) -> Unit)? = null
    var onUpdateLoading: ((String) -> Unit)? = null

    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onUpdate?.invoke("", "Speech recognition not available")
            return
        }

        recognizer = SpeechRecognizer.createSpeechRecognizer(context)

        recognizer?.setRecognitionListener(object : RecognitionListener {

            override fun onResults(results: Bundle) {
                val text = results
                    .getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?: ""

                coroutineScope.launch {
                    val response = getBotReply(text)
                    onUpdate?.invoke(text, response)
                    speak(response)
                    onUpdateLoading?.invoke("Listening...")
                    cleanup()
                }
            }

            override fun onError(error: Int) {
                onUpdate?.invoke(
                    "I could not hear you clearly. Please try again.",
                    "Could not recognize speech"
                )
                cleanup()
            }

            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {
                onUpdateLoading?.invoke("Listening...")
            }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                onUpdateLoading?.invoke("Processing...")
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }

        recognizer?.startListening(intent)
    }

    fun stopListening() {
        cleanup()
    }

    private fun cleanup() {
        recognizer?.stopListening()
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
    }

    private fun speak(text: String) {
        if (isTtsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tts1")
        } else {
            Log.e("VoiceChatManager", "TTS not ready")
        }
    }

    fun stopSpeck() {
        tts?.stop()
    }

    private suspend fun getBotReply(userText: String): String {
        if (userText.isBlank()) {
            return "I could not hear you clearly. Please try again."
        }

        return ragManager.getAnswer(userText)
    }
}
