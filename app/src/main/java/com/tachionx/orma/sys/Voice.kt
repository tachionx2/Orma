package com.tachionx.orma.sys

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Listens inside the app. Tries the phone's offline recogniser first, then the default one. */
class Voice(private val c: Context, private val onText: (String) -> Unit) : RecognitionListener {
    var listening by mutableStateOf(false); private set
    var partial by mutableStateOf(""); private set
    var level by mutableFloatStateOf(0f); private set
    var error by mutableStateOf(0); private set      // 0 none, 1 nothing heard, 2 no recogniser or language, 3 network
    private var r: SpeechRecognizer? = null
    private var local = false; private var lang = "it-IT"

    val available get() = SpeechRecognizer.isRecognitionAvailable(c)
    fun start(language: String) { lang = if (language == "it") "it-IT" else "en-GB"; error = 0; partial = ""; go(Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(c)) }

    private fun go(onDevice: Boolean) {
        r?.destroy(); local = onDevice
        try {
            r = if (onDevice && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(c) else SpeechRecognizer.createSpeechRecognizer(c)
            r!!.setRecognitionListener(this)
            r!!.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L).putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L))
            listening = true
        } catch (e: Exception) { if (onDevice) go(false) else { listening = false; error = 2 } }
    }
    fun stop() { r?.stopListening() }
    fun cancel() { r?.cancel(); listening = false; partial = "" }
    fun destroy() { r?.destroy(); r = null; listening = false }

    private fun best(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull { it.isNotBlank() } ?: ""
    override fun onPartialResults(b: Bundle?) { best(b).let { if (it.isNotEmpty()) partial = it } }
    override fun onResults(b: Bundle?) { val t = best(b).ifEmpty { partial }; listening = false; partial = ""; if (t.isBlank()) error = 1 else onText(t) }
    override fun onError(e: Int) {
        // 12, 13: this language is not on the phone; the default recogniser may still know it
        if (local && e != SpeechRecognizer.ERROR_NO_MATCH && e != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) { go(false); return }
        val t = partial; listening = false; partial = ""
        if (t.isNotBlank() && e == SpeechRecognizer.ERROR_NO_MATCH) { onText(t); return }
        error = when (e) { SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 1; SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> 3; else -> 2 }
    }
    override fun onRmsChanged(v: Float) { level = ((v + 2) / 12).coerceIn(0f, 1f) }
    override fun onReadyForSpeech(b: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onBufferReceived(b: ByteArray?) {}
    override fun onEndOfSpeech() { level = 0f }
    override fun onEvent(t: Int, b: Bundle?) {}
}
