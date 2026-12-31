package com.mantradarshan.app

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.annotation.Permission
import com.getcapacitor.annotation.PermissionCallback

/**
 * Stage 2 Native Android Speech Plugin for Mantra Darshan
 *
 * Uses Android's native SpeechRecognizer with `hi-IN` / `en-IN` and
 * `EXTRA_PREFER_OFFLINE = true` for fast, zero-crash chanting recognition.
 */
@CapacitorPlugin(
    name = "MantraSpeech",
    permissions = [
        Permission(strings = [Manifest.permission.RECORD_AUDIO], alias = "microphone")
    ]
)
class MantraSpeechPlugin : Plugin() {
    private var recognizer: SpeechRecognizer? = null
    private var activeCall: PluginCall? = null
    private var latestTranscript: String = ""
    private val mainHandler = Handler(Looper.getMainLooper())
    private var timeoutRunnable: Runnable? = null

    @PluginMethod
    fun listenOnce(call: PluginCall) {
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            requestPermissionForAlias("microphone", call, "micPermissionCallback")
            return
        }
        startCapture(call)
    }

    @PermissionCallback
    private fun micPermissionCallback(call: PluginCall) {
        if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
            startCapture(call)
        } else {
            call.reject("Microphone permission denied")
        }
    }

    @PluginMethod
    fun stop(call: PluginCall) {
        mainHandler.post {
            finishCapture(null)
            call.resolve()
        }
    }

    private fun startCapture(call: PluginCall) {
        mainHandler.post {
            teardown()
            activeCall = call
            latestTranscript = ""

            val durationMs = ((call.getDouble("durationSec") ?: 7.0) * 1000).toLong()
            val locale = call.getString("locale") ?: "hi-IN"
            val preferOffline = call.getBoolean("preferOffline") ?: true

            recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) {
                        finishCapture(if (latestTranscript.isEmpty()) "Speech error $error" else null)
                    }
                    override fun onResults(results: Bundle?) {
                        val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!list.isNullOrEmpty()) {
                            latestTranscript = list.joinToString(" · ")
                        }
                        finishCapture(null)
                    }
                    override fun onPartialResults(partialResults: Bundle?) {
                        val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!list.isNullOrEmpty()) {
                            latestTranscript = list[0]
                        }
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            }

            recognizer?.startListening(intent)
            timeoutRunnable = Runnable { finishCapture(null) }.also {
                mainHandler.postDelayed(it, durationMs)
            }
        }
    }

    private fun finishCapture(errorMsg: String?) {
        val call = activeCall ?: return
        val transcript = latestTranscript.trim()
        activeCall = null
        teardown()

        if (errorMsg != null && transcript.isEmpty()) {
            call.reject(errorMsg)
        } else {
            val ret = JSObject().apply {
                put("transcript", transcript)
                put("engine", "android_speech")
            }
            call.resolve(ret)
        }
    }

    private fun teardown() {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
        try {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {}
        recognizer = null
    }
}
