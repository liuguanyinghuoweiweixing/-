package com.family.tutor

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.Manifest
import androidx.core.content.ContextCompat
import java.util.concurrent.ConcurrentHashMap
import java.util.Locale

/** 离线系统 TTS 封装（英美音、语速、重放）。 */
object Tts {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var listenerInstalled = false
    private val completions = ConcurrentHashMap<String, () -> Unit>()

    fun init(ctx: Context) {
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                tts?.language = Locale.US
                tts?.let(::installListener)
            }
        }
    }

    fun speak(ctx: Context, text: String, rate: Float = 1f, onDone: () -> Unit = {}) {
        init(ctx)
        val t = tts ?: run { onDone(); return }
        val utteranceId = "u" + System.nanoTime()
        completions[utteranceId] = onDone
        runCatching {
            t.language = Locale.US
            t.setSpeechRate(rate)
            installListener(t)
            if (t.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId) != TextToSpeech.SUCCESS) complete(utteranceId)
        }.onFailure { complete(utteranceId) }
    }

    fun stop() { runCatching { tts?.stop() } }
    fun shutdown() { runCatching { tts?.shutdown() }; tts = null; ready = false; listenerInstalled = false; completions.clear() }

    @Synchronized
    private fun installListener(t: TextToSpeech) {
        if (listenerInstalled) return
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { utteranceId?.let(::complete) }
            override fun onError(utteranceId: String?) { utteranceId?.let(::complete) }
            override fun onError(utteranceId: String?, errorCode: Int) { utteranceId?.let(::complete) }
        })
        listenerInstalled = true
    }

    private fun complete(utteranceId: String) {
        completions.remove(utteranceId)?.let { callback -> Handler(Looper.getMainLooper()).post { callback() } }
    }
}

/** 语音指令监听：用系统 SpeechRecognizer（优先离线），只匹配固定关键词；按钮始终可作兜底。 */
class VoiceCommandListener(
    private val ctx: Context,
    private val onCommand: (String) -> Unit
) : RecognitionListener {
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private var pausedForSpeech = false
    private var lastCommand: String? = null
    private var lastCommandAt = 0L
    private val handler = Handler(Looper.getMainLooper())

    fun start(): Boolean {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        if (running) return true
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) return false
        running = true
        recognizer = SpeechRecognizer.createSpeechRecognizer(ctx).also { it.setRecognitionListener(this) }
        listen()
        return true
    }

    private fun listen() {
        if (!running || pausedForSpeech) return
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
        pausedForSpeech = false
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.stopListening(); recognizer?.cancel() }
    }

    /** Close the microphone while TTS is audible, then resume after the utterance completes. */
    fun pauseForSpeech() {
        if (!running) return
        pausedForSpeech = true
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.cancel() }
    }

    fun resumeAfterSpeech() {
        if (!running || !pausedForSpeech) return
        pausedForSpeech = false
        handler.postDelayed({ listen() }, 350)
    }

    fun destroy() {
        stop()
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    private fun handleText(text: String) {
        val cmd = parseCommand(text) ?: return
        val now = System.currentTimeMillis()
        if (cmd == lastCommand && now - lastCommandAt < 1_200L) return
        lastCommand = cmd
        lastCommandAt = now
        handler.post { onCommand(cmd) }
    }

    override fun onResults(results: Bundle?) {
        val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: arrayListOf()
        list.firstOrNull()?.let(::handleText)
        if (running && !pausedForSpeech) handler.postDelayed({ listen() }, 350)
    }

    // Partial hypotheses are noisy and must never execute a command.
    override fun onPartialResults(partialResults: Bundle?) {}

    override fun onError(error: Int) {
        if (!running || pausedForSpeech) return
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
