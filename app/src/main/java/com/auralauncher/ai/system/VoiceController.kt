package com.auralauncher.ai.system

import android.Manifest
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
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

enum class VoiceState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING
}

class VoiceController(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false

    private val _voiceState = MutableStateFlow(VoiceState.IDLE)
    val voiceState: StateFlow<VoiceState> = _voiceState.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var onFinalResultCallback: ((String) -> Unit)? = null
    private var onTtsDoneCallback: (() -> Unit)? = null

    init {
        initTts()
    }

    private fun initTts() {
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    tts?.language = Locale.SIMPLIFIED_CHINESE
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _voiceState.value = VoiceState.SPEAKING
                        }

                        override fun onDone(utteranceId: String?) {
                            if (_voiceState.value == VoiceState.SPEAKING) {
                                _voiceState.value = VoiceState.IDLE
                            }
                            mainHandler.post { onTtsDoneCallback?.invoke() }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (_voiceState.value == VoiceState.SPEAKING) {
                                _voiceState.value = VoiceState.IDLE
                            }
                        }
                    })
                }
            }
        }
    }

    fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isSpeechRecognitionAvailable(): Boolean {
        return SpeechRecognizer.isRecognitionAvailable(context)
    }

    fun startListening(languageTag: String = "zh-CN", onFinalResult: (String) -> Unit) {
        mainHandler.post {
            _errorMessage.value = null
            if (!hasRecordPermission()) {
                _errorMessage.value = "请先授予麦克风权限以使用语音指令"
                _voiceState.value = VoiceState.IDLE
                return@post
            }
            if (!isSpeechRecognitionAvailable()) {
                _errorMessage.value = "当前系统未安装语音识别服务，请直接输入文字或在系统设置启用语音输入"
                _voiceState.value = VoiceState.IDLE
                return@post
            }

            stopSpeaking()
            onFinalResultCallback = onFinalResult
            _partialTranscript.value = ""

            destroyRecognizerInternal()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _voiceState.value = VoiceState.LISTENING
                }

                override fun onBeginningOfSpeech() {
                    _voiceState.value = VoiceState.LISTENING
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _audioLevel.value = norm
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    _audioLevel.value = 0f
                    if (_voiceState.value == VoiceState.LISTENING) {
                        _voiceState.value = VoiceState.PROCESSING
                    }
                }

                override fun onError(error: Int) {
                    _audioLevel.value = 0f
                    _voiceState.value = VoiceState.IDLE
                    val partial = _partialTranscript.value.trim()
                    if (partial.isNotEmpty() && (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || error == SpeechRecognizer.ERROR_NO_MATCH)) {
                        _partialTranscript.value = ""
                        onFinalResultCallback?.invoke(partial)
                        return
                    }
                    _errorMessage.value = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "未听清，请再说一次"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "未检测到说话"
                        SpeechRecognizer.ERROR_AUDIO -> "麦克风采集异常"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "语音识别网络超时"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "缺少录音权限"
                        else -> "语音识别中断 ($error)"
                    }
                }

                override fun onResults(results: Bundle?) {
                    _audioLevel.value = 0f
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull()?.trim().orEmpty()
                    _partialTranscript.value = ""
                    _voiceState.value = VoiceState.IDLE
                    if (best.isNotEmpty()) {
                        onFinalResultCallback?.invoke(best)
                    } else {
                        _errorMessage.value = "未识别到语音内容"
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    if (partial.isNotEmpty()) {
                        _partialTranscript.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            _voiceState.value = VoiceState.LISTENING
            runCatching { recognizer.startListening(intent) }.onFailure {
                _voiceState.value = VoiceState.IDLE
                _errorMessage.value = "启动语音识别失败: ${it.message}"
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            runCatching { speechRecognizer?.stopListening() }
            _audioLevel.value = 0f
            if (_voiceState.value == VoiceState.LISTENING) {
                _voiceState.value = VoiceState.IDLE
            }
        }
    }

    fun cancelListening() {
        mainHandler.post {
            destroyRecognizerInternal()
            _audioLevel.value = 0f
            _partialTranscript.value = ""
            if (_voiceState.value == VoiceState.LISTENING) {
                _voiceState.value = VoiceState.IDLE
            }
        }
    }

    fun speak(text: String, languageTag: String = "zh-CN", onFinished: (() -> Unit)? = null) {
        val clean = sanitizeForSpeech(text)
        if (clean.isEmpty() || !ttsReady) {
            onFinished?.invoke()
            return
        }
        mainHandler.post {
            onTtsDoneCallback = onFinished
            runCatching {
                val locale = if (languageTag.startsWith("en", ignoreCase = true)) {
                    Locale.US
                } else {
                    Locale.SIMPLIFIED_CHINESE
                }
                tts?.language = locale
                _voiceState.value = VoiceState.SPEAKING
                tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
            }
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            onTtsDoneCallback = null
            runCatching { tts?.stop() }
            if (_voiceState.value == VoiceState.SPEAKING) {
                _voiceState.value = VoiceState.IDLE
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun shutdown() {
        mainHandler.post {
            destroyRecognizerInternal()
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
            tts = null
            ttsReady = false
        }
    }

    private fun destroyRecognizerInternal() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    private fun sanitizeForSpeech(raw: String): String {
        return raw
            .replace(Regex("[#*`>_~\\[\\]]"), " ")
            .replace(Regex("https?://\\S+"), "链接")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(500)
    }
}
