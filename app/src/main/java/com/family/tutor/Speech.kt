package com.family.tutor

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** 离线系统 TTS 封装（英美音、语速、重放）。 */
object Tts {
    private var tts: TextToSpeech? = null
    private var ready = false

    fun init(ctx: Context) {
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) tts?.language = Locale.US
        }
    }

    fun speak(ctx: Context, text: String, rate: Float = 1f, onDone: () -> Unit = {}) {
        init(ctx)
        val t = tts ?: return
        runCatching {
            t.language = Locale.US
            t.setSpeechRate(rate)
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { Handler(Looper.getMainLooper()).post { onDone() } }
                override fun onError(utteranceId: String?) { Handler(Looper.getMainLooper()).post { onDone() } }
                override fun onError(utteranceId: String?, errorCode: Int) { Handler(Looper.getMainLooper()).post { onDone() } }
            })
            t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "u" + System.nanoTime())
        }
    }

    fun stop() { runCatching { tts?.stop() } }
    fun shutdown() { runCatching { tts?.shutdown() }; tts = null; ready = false }
}

/** 语音指令监听：用系统 SpeechRecognizer（优先离线），只匹配固定关键词；按钮始终可作兜底。 */
class VoiceCommandListener(
    private val ctx: Context,
    private val onCommand: (String) -> Unit
) : RecognitionListener {
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private val handler = Handler(Looper.getMainLooper())

    fun start() {
        if (running) return
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) return
        running = true
        recognizer = SpeechRecognizer.createSpeechRecognizer(ctx).also { it.setRecognitionListener(this) }
        listen()
    }

    private fun listen() {
        if (!running) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "zh-CN")
            putExtra("android.speech.extra.PREFER_OFFLINE", true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        runCatching { recognizer?.startListening(intent) }
    }

    fun stop() {
        running = false
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.stopListening(); recognizer?.cancel() }
    }

    fun destroy() {
        stop()
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    private fun handleText(text: String) {
        val cmd = parseCommand(text) ?: return
        handler.post { onCommand(cmd) }
    }

    override fun onResults(results: Bundle?) {
        val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: arrayListOf()
        for (t in list) handleText(t)
        if (running) handler.postDelayed({ listen() }, 350)
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        for (t in list) handleText(t)
    }

    override fun onError(error: Int) {
        if (!running) return
        val delay = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1200L else 500L
        handler.postDelayed({ listen() }, delay)
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    companion object {
        fun parseCommand(text: String): String? {
            val t = text.replace(" ", "")
            return when {
                t.contains("跳过") -> "skip"
                t.contains("再来") || t.contains("重听") || t.contains("一遍") || t.contains("重复") || t.contains("再听") -> "replay"
                t.contains("慢") -> "slow"
                t.contains("下一个") || t.contains("可以了") || t.contains("继续") || t.contains("好了") || t.contains("下个") -> "next"
                else -> null
            }
        }
    }
}
