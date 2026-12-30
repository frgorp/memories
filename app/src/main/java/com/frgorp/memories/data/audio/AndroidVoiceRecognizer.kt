package com.frgorp.memories.data.audio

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
import androidx.core.content.ContextCompat
import com.frgorp.memories.domain.VoiceRecognizer
import com.frgorp.memories.model.VoiceInputState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Callback interface bridging Android's [RecognitionListener] cleanly for both device execution
 * and deterministic JVM unit tests.
 */
internal interface VoiceRecognitionCallbacks {
    fun onReadyForSpeech()
    fun onBeginningOfSpeech()
    fun onRmsChanged(rmsdB: Float)
    fun onPartialResults(transcript: String?)
    fun onFinalResults(transcript: String?)
    fun onEndOfSpeech()
    fun onError(errorCode: Int)
}

internal interface SpeechRecognizerBackend {
    fun setCallbacks(callbacks: VoiceRecognitionCallbacks)
    fun startListening(localeTag: String)
    fun stopListening()
    fun cancel()
    fun destroy()
}

internal class PlatformSpeechRecognizerBackend(
    private val appContext: Context,
) : SpeechRecognizerBackend {
    private val recognizer: SpeechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext)

    override fun setCallbacks(callbacks: VoiceRecognitionCallbacks) {
        recognizer.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    callbacks.onReadyForSpeech()
                }

                override fun onBeginningOfSpeech() {
                    callbacks.onBeginningOfSpeech()
                }

                override fun onRmsChanged(rmsdB: Float) {
                    callbacks.onRmsChanged(rmsdB)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    callbacks.onEndOfSpeech()
                }

                override fun onError(error: Int) {
                    callbacks.onError(error)
                }

                override fun onResults(results: Bundle?) {
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { it.isNotBlank() }
                    callbacks.onFinalResults(text)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { it.isNotBlank() }
                    callbacks.onPartialResults(text)
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            },
        )
    }

    override fun startListening(localeTag: String) {
        val cleanLocale = localeTag.trim().ifEmpty { DEFAULT_LOCALE_TAG }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, cleanLocale)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, cleanLocale)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, HOLD_SILENCE_TIMEOUT_MS)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, HOLD_SILENCE_TIMEOUT_MS)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, HOLD_SILENCE_TIMEOUT_MS)
        }
        recognizer.startListening(intent)
    }

    override fun stopListening() {
        recognizer.stopListening()
    }

    override fun cancel() {
        recognizer.cancel()
    }

    override fun destroy() {
        recognizer.destroy()
    }

    companion object {
        private const val DEFAULT_LOCALE_TAG = "en-US"
        private const val HOLD_SILENCE_TIMEOUT_MS = 15_000L
    }
}

/**
 * Android [VoiceRecognizer] wrapping [SpeechRecognizer] strictly on the Main looper.
 *
 * Supports both single-utterance capture and **Hold-to-Speak** (`holdToSpeak = true`): while
 * the user keeps holding the microphone button, intermediate Android silence cutoffs are absorbed
 * and seamlessly restarted with accumulated transcript segments until [stopListening] is invoked
 * on button release.
 */
class AndroidVoiceRecognizer internal constructor(
    private val availabilityChecker: () -> Boolean,
    private val hasRecordAudioPermission: () -> Boolean,
    private val backendFactory: () -> SpeechRecognizerBackend,
    private val runOnMain: (() -> Unit) -> Unit,
) : VoiceRecognizer {

    constructor(context: Context) : this(
        availabilityChecker = { checkAvailability(context.applicationContext) },
        hasRecordAudioPermission = { checkRecordAudioPermission(context.applicationContext) },
        backendFactory = { PlatformSpeechRecognizerBackend(context.applicationContext) },
        runOnMain = defaultMainLooperRunner(),
    )

    private val released = AtomicBoolean(false)
    private var backend: SpeechRecognizerBackend? = null
    private var holdActive: Boolean = false
    private var activeLocaleTag: String = "en-US"
    private val accumulatedSegments = mutableListOf<String>()
    private var currentPartialSegment: String = ""

    private val _state = MutableStateFlow<VoiceInputState>(VoiceInputState.Idle)
    override val state: StateFlow<VoiceInputState> = _state.asStateFlow()

    private val _rmsDb = MutableStateFlow(0f)
    val rmsDb: StateFlow<Float> = _rmsDb.asStateFlow()

    override val isAvailable: Boolean
        get() = !released.get() && runCatching { availabilityChecker() }.getOrDefault(false)

    private fun combineTranscript(tail: String = ""): String {
        val parts = ArrayList<String>(accumulatedSegments.size + 1)
        parts.addAll(accumulatedSegments)
        val cleanTail = tail.trim()
        if (cleanTail.isNotEmpty()) {
            parts.add(cleanTail)
        }
        return parts.joinToString(" ").trim()
    }

    private fun resetHoldBuffers() {
        accumulatedSegments.clear()
        currentPartialSegment = ""
    }

    private fun restartBackendWhileHeld() {
        if (released.get() || !holdActive) return
        val activeBackend = backend ?: return
        try {
            activeBackend.startListening(activeLocaleTag)
        } catch (t: Throwable) {
            holdActive = false
            val preserved = combineTranscript(currentPartialSegment)
            resetHoldBuffers()
            _rmsDb.value = 0f
            _state.value = if (preserved.isNotEmpty()) {
                VoiceInputState.FinalResult(preserved)
            } else {
                VoiceInputState.Error(
                    message = "Could not continue speech recognition: ${t.message ?: "unexpected error"}",
                    errorCode = SpeechRecognizer.ERROR_CLIENT,
                )
            }
        }
    }

    private val callbacks = object : VoiceRecognitionCallbacks {
        override fun onReadyForSpeech() {
            if (released.get()) return
            val existing = combineTranscript(currentPartialSegment)
            _state.value = if (existing.isNotEmpty()) {
                VoiceInputState.PartialResult(existing)
            } else {
                VoiceInputState.Listening
            }
        }

        override fun onBeginningOfSpeech() {
            if (released.get()) return
            val existing = combineTranscript(currentPartialSegment)
            _state.value = if (existing.isNotEmpty()) {
                VoiceInputState.PartialResult(existing)
            } else {
                VoiceInputState.Listening
            }
        }

        override fun onRmsChanged(rmsdB: Float) {
            if (!released.get()) {
                _rmsDb.value = rmsdB
            }
        }

        override fun onPartialResults(transcript: String?) {
            if (released.get()) return
            val cleaned = transcript?.trim().orEmpty()
            if (cleaned.isNotEmpty()) {
                currentPartialSegment = cleaned
                _state.value = VoiceInputState.PartialResult(combineTranscript(cleaned))
            }
        }

        override fun onFinalResults(transcript: String?) {
            if (released.get()) return
            _rmsDb.value = 0f
            val cleaned = transcript?.trim().orEmpty()
            val segment = cleaned.ifEmpty { currentPartialSegment }
            currentPartialSegment = ""

            if (holdActive) {
                if (segment.isNotEmpty()) {
                    accumulatedSegments.add(segment)
                }
                val combined = combineTranscript()
                _state.value = if (combined.isNotEmpty()) {
                    VoiceInputState.PartialResult(combined)
                } else {
                    VoiceInputState.Listening
                }
                restartBackendWhileHeld()
                return
            }

            val fullTranscript = combineTranscript(segment)
            resetHoldBuffers()
            _state.value = if (fullTranscript.isNotEmpty()) {
                VoiceInputState.FinalResult(fullTranscript)
            } else {
                VoiceInputState.Idle
            }
        }

        override fun onEndOfSpeech() {
            if (!released.get()) {
                _rmsDb.value = 0f
            }
        }

        override fun onError(errorCode: Int) {
            if (released.get()) return
            _rmsDb.value = 0f

            val isRecoverableSilence = errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                errorCode == SpeechRecognizer.ERROR_NO_MATCH ||
                errorCode == SpeechRecognizer.ERROR_RECOGNIZER_BUSY

            if (holdActive && isRecoverableSilence) {
                if (currentPartialSegment.isNotEmpty()) {
                    accumulatedSegments.add(currentPartialSegment)
                    currentPartialSegment = ""
                }
                val combined = combineTranscript()
                _state.value = if (combined.isNotEmpty()) {
                    VoiceInputState.PartialResult(combined)
                } else {
                    VoiceInputState.Listening
                }
                restartBackendWhileHeld()
                return
            }

            holdActive = false
            val preserved = combineTranscript(currentPartialSegment)
            resetHoldBuffers()

            if (
                preserved.isNotEmpty() &&
                (errorCode == SpeechRecognizer.ERROR_NO_MATCH || errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
            ) {
                _state.value = VoiceInputState.FinalResult(preserved)
                return
            }

            _state.value = VoiceInputState.Error(
                message = mapErrorMessage(errorCode),
                errorCode = errorCode,
            )
        }
    }

    override fun startListening(localeTag: String, holdToSpeak: Boolean) {
        if (released.get()) {
            _state.value = VoiceInputState.Error(
                message = "Voice recognizer has been released.",
                errorCode = ERROR_RELEASED,
            )
            return
        }

        if (!isAvailable) {
            _rmsDb.value = 0f
            _state.value = VoiceInputState.Error(
                message = "Voice recognition is not available on this device. You can type your question instead.",
                errorCode = ERROR_UNAVAILABLE,
            )
            return
        }

        if (!runCatching { hasRecordAudioPermission() }.getOrDefault(false)) {
            _rmsDb.value = 0f
            _state.value = VoiceInputState.Error(
                message = "Microphone permission is required for voice input.",
                errorCode = SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            )
            return
        }

        runOnMain {
            if (released.get()) return@runOnMain
            try {
                val activeBackend = backend ?: backendFactory().also { created ->
                    created.setCallbacks(callbacks)
                    backend = created
                }
                activeLocaleTag = localeTag.trim().ifEmpty { "en-US" }
                holdActive = holdToSpeak
                resetHoldBuffers()
                _rmsDb.value = 0f
                _state.value = VoiceInputState.Listening
                activeBackend.startListening(activeLocaleTag)
            } catch (e: SecurityException) {
                holdActive = false
                resetHoldBuffers()
                _rmsDb.value = 0f
                _state.value = VoiceInputState.Error(
                    message = "Microphone permission was denied.",
                    errorCode = SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
                )
            } catch (t: Throwable) {
                holdActive = false
                resetHoldBuffers()
                _rmsDb.value = 0f
                _state.value = VoiceInputState.Error(
                    message = "Could not start speech recognition: ${t.message ?: "unexpected error"}",
                    errorCode = SpeechRecognizer.ERROR_CLIENT,
                )
            }
        }
    }

    override fun stopListening() {
        runOnMain {
            if (released.get()) return@runOnMain
            holdActive = false
            _rmsDb.value = 0f
            runCatching { backend?.stopListening() }
        }
    }

    override fun cancel() {
        runOnMain {
            if (released.get()) return@runOnMain
            holdActive = false
            resetHoldBuffers()
            _rmsDb.value = 0f
            runCatching { backend?.cancel() }
            _state.value = VoiceInputState.Idle
        }
    }

    override fun release() {
        if (!released.compareAndSet(false, true)) return
        runOnMain {
            holdActive = false
            resetHoldBuffers()
            _rmsDb.value = 0f
            val toDestroy = backend
            backend = null
            runCatching { toDestroy?.cancel() }
            runCatching { toDestroy?.destroy() }
            _state.value = VoiceInputState.Idle
        }
    }

    companion object {
        const val ERROR_UNAVAILABLE: Int = -100
        const val ERROR_RELEASED: Int = -101

        internal fun mapErrorMessage(errorCode: Int): String = when (errorCode) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                "Microphone permission is required for voice input."
            SpeechRecognizer.ERROR_NO_MATCH ->
                "Didn't catch that. Hold the microphone button to try again or type your question."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                "No speech detected. Hold the microphone button while speaking."
            SpeechRecognizer.ERROR_AUDIO ->
                "Microphone audio error. Check your microphone and try again."
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                "Network error during speech recognition. Check your connection."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                "Speech recognizer is busy. Please wait a moment and try again."
            SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED ->
                "Speech recognition service is temporarily unavailable."
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                "Selected speech language is unavailable on this device."
            SpeechRecognizer.ERROR_CLIENT ->
                "Voice input was interrupted."
            else ->
                "Voice recognition error (code $errorCode)."
        }

        private fun checkAvailability(appContext: Context): Boolean =
            runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)

        private fun checkRecordAudioPermission(appContext: Context): Boolean =
            runCatching {
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)

        private fun defaultMainLooperRunner(): (() -> Unit) -> Unit = { block ->
            val mainLooper = runCatching { Looper.getMainLooper() }.getOrNull()
            if (mainLooper == null || Looper.myLooper() == mainLooper) {
                block()
            } else {
                Handler(mainLooper).post(block)
            }
        }
    }
}
