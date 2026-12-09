package com.example.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

enum class SpeechStatus {
    IDLE,
    PLAYING,
    PAUSED,
    UNAVAILABLE_NO_TEXT,
    ENGINE_ERROR
}

data class SpeechPlaybackState(
    val status: SpeechStatus = SpeechStatus.IDLE,
    val speechRate: Float = 1.0f,
    val currentSegmentIndex: Int = 0,
    val totalSegments: Int = 0,
    val statusMessageAr: String? = null
)

interface LessonSpeechController {
    val state: StateFlow<SpeechPlaybackState>
    fun playOrTogglePause(segments: List<String>)
    fun stop()
    fun setSpeechRate(rate: Float)
    fun onPageChanged()
    fun clearStatusMessage()
    fun release()
}

/**
 * Splits Arabic educational text into natural sentence/clause segments while preserving
 * diacritics (tashkeel), punctuation, and reading order. Excludes empty or non-text lines.
 */
fun splitArabicEducationalText(
    heading: String?,
    body: String?
): List<String> {
    val rawParts = buildList {
        heading?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
        body?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
    }
    if (rawParts.isEmpty()) return emptyList()

    val segments = mutableListOf<String>()
    val sentenceRegex = Regex("(?<=[.؟!؛\\n])\\s*")
    rawParts.forEach { block ->
        block.split(sentenceRegex)
            .map { it.trim() }
            .filter { segment ->
                segment.any { ch -> ch.isLetterOrDigit() }
            }
            .forEach { segments.add(it) }
    }
    return segments
}

class AndroidLessonSpeechController(
    context: Context
) : LessonSpeechController {

    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(SpeechPlaybackState())
    override val state: StateFlow<SpeechPlaybackState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var isLanguageSupported = false
    private var activeSegments: List<String> = emptyList()
    private var pendingStartOnInit = false

    private fun ensureTtsInitialized() {
        if (tts != null) return
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val localeResult = selectArabicLocale(engine)
                isInitialized = true
                isLanguageSupported = localeResult != TextToSpeech.LANG_MISSING_DATA &&
                    localeResult != TextToSpeech.LANG_NOT_SUPPORTED
                engine.setSpeechRate(_state.value.speechRate)
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit

                    override fun onDone(utteranceId: String?) {
                        handleUtteranceCompleted(utteranceId)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _state.update {
                            it.copy(
                                status = SpeechStatus.ENGINE_ERROR,
                                statusMessageAr = "تعذر تشغيل النطق الصوتي على هذا الجهاز"
                            )
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _state.update {
                            it.copy(
                                status = SpeechStatus.ENGINE_ERROR,
                                statusMessageAr = "تعذر تشغيل النطق الصوتي على هذا الجهاز"
                            )
                        }
                    }
                })

                if (pendingStartOnInit) {
                    pendingStartOnInit = false
                    if (isLanguageSupported && activeSegments.isNotEmpty()) {
                        speakCurrentSegment()
                    } else if (!isLanguageSupported) {
                        _state.update {
                            it.copy(
                                status = SpeechStatus.ENGINE_ERROR,
                                statusMessageAr = "حزمة الصوت العربي غير متوفرة في إعدادات الجهاز"
                            )
                        }
                    }
                }
            } else {
                isInitialized = false
                isLanguageSupported = false
                _state.update {
                    it.copy(
                        status = SpeechStatus.ENGINE_ERROR,
                        statusMessageAr = "محرك النطق الصوتي غير متاح حالياً"
                    )
                }
            }
        }
    }

    private fun selectArabicLocale(engine: TextToSpeech): Int {
        val candidates = listOf(
            Locale("ar", "YE"),
            Locale("ar", "SA"),
            Locale("ar")
        )
        var bestResult = TextToSpeech.LANG_NOT_SUPPORTED
        for (locale in candidates) {
            val res = engine.setLanguage(locale)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                return res
            }
            bestResult = res
        }
        return bestResult
    }

    override fun playOrTogglePause(segments: List<String>) {
        val cleanSegments = segments.map { it.trim() }.filter { seg ->
            seg.any { it.isLetterOrDigit() }
        }
        if (cleanSegments.isEmpty()) {
            stopEngineOnly()
            _state.update {
                it.copy(
                    status = SpeechStatus.UNAVAILABLE_NO_TEXT,
                    currentSegmentIndex = 0,
                    totalSegments = 0,
                    statusMessageAr = "لا يتوفر نص موثوق للقراءة الصوتية في هذه الصفحة (صفحة مصوّرة)"
                )
            }
            return
        }

        val currentStatus = _state.value.status
        if (currentStatus == SpeechStatus.PLAYING) {
            // Pause at the current segment index so user can resume from the same position
            stopEngineOnly()
            _state.update {
                it.copy(
                    status = SpeechStatus.PAUSED,
                    statusMessageAr = null
                )
            }
            return
        }

        if (currentStatus == SpeechStatus.PAUSED && activeSegments == cleanSegments) {
            // Resume from paused segment
            _state.update {
                it.copy(status = SpeechStatus.PLAYING, statusMessageAr = null)
            }
            speakOrQueue()
            return
        }

        // Start fresh from segment 0
        activeSegments = cleanSegments
        _state.update {
            it.copy(
                status = SpeechStatus.PLAYING,
                currentSegmentIndex = 0,
                totalSegments = cleanSegments.size,
                statusMessageAr = null
            )
        }
        speakOrQueue()
    }

    private fun speakOrQueue() {
        ensureTtsInitialized()
        if (!isInitialized) {
            pendingStartOnInit = true
            return
        }
        if (!isLanguageSupported) {
            _state.update {
                it.copy(
                    status = SpeechStatus.ENGINE_ERROR,
                    statusMessageAr = "حزمة الصوت العربي غير متوفرة في إعدادات الجهاز"
                )
            }
            return
        }
        speakCurrentSegment()
    }

    private fun speakCurrentSegment() {
        val engine = tts ?: return
        val idx = _state.value.currentSegmentIndex
        if (idx !in activeSegments.indices) {
            _state.update {
                it.copy(status = SpeechStatus.IDLE, currentSegmentIndex = 0)
            }
            return
        }
        engine.setSpeechRate(_state.value.speechRate)
        val params = Bundle()
        engine.speak(
            activeSegments[idx],
            TextToSpeech.QUEUE_FLUSH,
            params,
            "seg_$idx"
        )
    }

    private fun handleUtteranceCompleted(utteranceId: String?) {
        val current = _state.value
        if (current.status != SpeechStatus.PLAYING) return
        val completedIdx = utteranceId?.removePrefix("seg_")?.toIntOrNull()
        if (completedIdx != null && completedIdx != current.currentSegmentIndex) return

        val nextIndex = current.currentSegmentIndex + 1
        if (nextIndex < activeSegments.size) {
            _state.update { it.copy(currentSegmentIndex = nextIndex) }
            speakCurrentSegment()
        } else {
            _state.update {
                it.copy(
                    status = SpeechStatus.IDLE,
                    currentSegmentIndex = 0
                )
            }
        }
    }

    override fun stop() {
        pendingStartOnInit = false
        stopEngineOnly()
        activeSegments = emptyList()
        _state.update {
            it.copy(
                status = SpeechStatus.IDLE,
                currentSegmentIndex = 0,
                totalSegments = 0,
                statusMessageAr = null
            )
        }
    }

    override fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.75f, 1.5f)
        _state.update { it.copy(speechRate = clamped) }
        tts?.setSpeechRate(clamped)
        if (_state.value.status == SpeechStatus.PLAYING && isInitialized && isLanguageSupported) {
            speakCurrentSegment()
        }
    }

    override fun onPageChanged() {
        if (_state.value.status != SpeechStatus.IDLE || _state.value.statusMessageAr != null) {
            stop()
        }
    }

    override fun clearStatusMessage() {
        _state.update { it.copy(statusMessageAr = null) }
    }

    private fun stopEngineOnly() {
        runCatching { tts?.stop() }
    }

    override fun release() {
        pendingStartOnInit = false
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isInitialized = false
    }
}
