package com.chatgpt.chattpg.util

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class TtsHelper(context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false

    private val _speakingId = MutableStateFlow<String?>(null)
    val speakingId: StateFlow<String?> = _speakingId.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ready = true
                tts?.language = Locale.CHINESE
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _speakingId.value = utteranceId
            }

            override fun onDone(utteranceId: String?) {
                if (_speakingId.value == utteranceId) _speakingId.value = null
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _speakingId.value = null
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _speakingId.value = null
            }
        })
    }

    fun speak(id: String, rawText: String, speed: Float = 1f, pitch: Float = 1f, locale: Locale = Locale.CHINESE) {
        val engine = tts ?: return
        if (!ready) return
        stop()
        engine.language = locale
        engine.setSpeechRate(speed.coerceIn(0.5f, 2f))
        engine.setPitch(pitch.coerceIn(0.5f, 1.8f))
        val clean = rawText
            .replace(Regex("```[\\s\\S]*?```"), "。代码部分省略朗读。")
            .replace(Regex("[#*>`~|\\-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(1800)
        if (clean.isBlank()) return
        _speakingId.value = id
        engine.speak(clean, TextToSpeech.QUEUE_FLUSH, Bundle(), id)
    }

    fun stop() {
        _speakingId.value = null
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }
}
