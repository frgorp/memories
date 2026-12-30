package com.frgorp.memories.data.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.core.content.ContextCompat
import com.frgorp.memories.domain.AudioPlayer
import com.frgorp.memories.domain.MemoriesException
import com.frgorp.memories.model.SpeechAudioState
import com.frgorp.memories.model.SynthesizedAudio
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Thin playback engine abstraction wrapping Android's [MediaPlayer] so [AndroidAudioPlayer]
 * uses real `AudioAttributes.USAGE_MEDIA` / `CONTENT_TYPE_SPEECH` on device while staying
 * cleanly unit-testable on the JVM.
 */
interface MediaPlayerEngine {
    val durationMs: Long
    val currentPositionMs: Long
    val isPlaying: Boolean

    fun prepareAndStart(
        filePath: String,
        onCompletion: () -> Unit,
        onError: (what: Int, extra: Int) -> Unit,
    )

    fun pause()
    fun resume()
    fun setVolume(volume: Float) {}
    fun stopAndRelease()
}

/**
 * Callbacks delivered by [AudioSessionController] to [AndroidAudioPlayer] for system audio focus
 * changes and becoming-noisy output changes (e.g. wired headphone or Bluetooth disconnect).
 */
interface AudioSessionCallbacks {
    fun onAudioFocusChange(focusChange: Int)
    fun onBecomingNoisy()
}

/**
 * Abstracts Android [AudioManager] audio focus requests and playback-scoped
 * [AudioManager.ACTION_AUDIO_BECOMING_NOISY] receiver lifecycle so [AndroidAudioPlayer] uses
 * real platform APIs on device while staying cleanly unit-testable on the JVM.
 */
interface AudioSessionController {
    /**
     * Requests transient audio focus (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` with
     * `USAGE_MEDIA` / `CONTENT_TYPE_SPEECH`). Returns `true` if playback may proceed.
     */
    fun requestAudioFocus(callbacks: AudioSessionCallbacks): Boolean

    /** Abandons any active audio focus request. Safe to call repeatedly. */
    fun abandonAudioFocus()

    /** Registers a playback-scoped receiver for `ACTION_AUDIO_BECOMING_NOISY`. Idempotent. */
    fun registerBecomingNoisyReceiver(callbacks: AudioSessionCallbacks)

    /** Unregisters the `ACTION_AUDIO_BECOMING_NOISY` receiver. Safe against double-unregister. */
    fun unregisterBecomingNoisyReceiver()

    companion object {
        val NoOp: AudioSessionController = object : AudioSessionController {
            override fun requestAudioFocus(callbacks: AudioSessionCallbacks): Boolean = true
            override fun abandonAudioFocus() = Unit
            override fun registerBecomingNoisyReceiver(callbacks: AudioSessionCallbacks) = Unit
            override fun unregisterBecomingNoisyReceiver() = Unit
        }
    }
}

internal class AndroidAudioSessionController(
    context: Context,
) : AudioSessionController {
    private val appContext: Context = context.applicationContext
    private val audioManager: AudioManager? =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val sessionLock = Any()

    private var activeFocusRequest: AudioFocusRequest? = null
    private var noisyReceiver: BroadcastReceiver? = null

    override fun requestAudioFocus(callbacks: AudioSessionCallbacks): Boolean {
        synchronized(sessionLock) {
            val manager = audioManager ?: return true
            activeFocusRequest?.let { prior ->
                runCatching { manager.abandonAudioFocusRequest(prior) }
                activeFocusRequest = null
            }

            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()

            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener { focusChange ->
                    callbacks.onAudioFocusChange(focusChange)
                }
                .build()

            val result = runCatching { manager.requestAudioFocus(request) }
                .getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)

            return if (
                result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED ||
                result == AudioManager.AUDIOFOCUS_REQUEST_DELAYED
            ) {
                activeFocusRequest = request
                true
            } else {
                false
            }
        }
    }

    override fun abandonAudioFocus() {
        synchronized(sessionLock) {
            val request = activeFocusRequest ?: return
            activeFocusRequest = null
            runCatching { audioManager?.abandonAudioFocusRequest(request) }
        }
    }

    override fun registerBecomingNoisyReceiver(callbacks: AudioSessionCallbacks) {
        synchronized(sessionLock) {
            if (noisyReceiver != null) return
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                        callbacks.onBecomingNoisy()
                    }
                }
            }
            val registered = runCatching {
                ContextCompat.registerReceiver(
                    appContext,
                    receiver,
                    IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                true
            }.getOrDefault(false)
            if (registered) {
                noisyReceiver = receiver
            }
        }
    }

    override fun unregisterBecomingNoisyReceiver() {
        synchronized(sessionLock) {
            val receiver = noisyReceiver ?: return
            noisyReceiver = null
            runCatching { appContext.unregisterReceiver(receiver) }
        }
    }
}

internal class AndroidMediaPlayerEngine : MediaPlayerEngine {
    private var mediaPlayer: MediaPlayer? = null

    override val durationMs: Long
        get() = runCatching { mediaPlayer?.duration?.toLong()?.coerceAtLeast(0L) ?: 0L }.getOrDefault(0L)

    override val currentPositionMs: Long
        get() = runCatching { mediaPlayer?.currentPosition?.toLong()?.coerceAtLeast(0L) ?: 0L }.getOrDefault(0L)

    override val isPlaying: Boolean
        get() = runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)

    override fun prepareAndStart(
        filePath: String,
        onCompletion: () -> Unit,
        onError: (what: Int, extra: Int) -> Unit,
    ) {
        stopAndRelease()
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val player = MediaPlayer()
        try {
            player.setAudioAttributes(attributes)
            player.setDataSource(filePath)
            player.setOnCompletionListener { onCompletion() }
            player.setOnErrorListener { _, what, extra ->
                onError(what, extra)
                true
            }
            player.prepare()
            mediaPlayer = player
            player.start()
        } catch (t: Throwable) {
            runCatching { player.release() }
            mediaPlayer = null
            throw t
        }
    }

    override fun pause() {
        runCatching {
            val player = mediaPlayer
            if (player != null && player.isPlaying) {
                player.pause()
            }
        }
    }

    override fun resume() {
        runCatching {
            mediaPlayer?.start()
        }
    }

    override fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        runCatching {
            mediaPlayer?.setVolume(clamped, clamped)
        }
    }

    override fun stopAndRelease() {
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            runCatching {
                player.setOnCompletionListener(null)
                player.setOnErrorListener(null)
                if (player.isPlaying) {
                    player.stop()
                }
            }
            runCatching { player.reset() }
            runCatching { player.release() }
        }
    }
}

/**
 * Android [AudioPlayer] implementation backed by [MediaPlayer] with `USAGE_MEDIA` and
 * `CONTENT_TYPE_SPEECH`, transient Android `AudioFocusRequest` management (including volume
 * ducking and restoration), playback-scoped `ACTION_AUDIO_BECOMING_NOISY` pause handling,
 * and automatic stale temp-file sweeping on initialization.
 */
class AndroidAudioPlayer(
    private val tempDir: File,
    private val engineFactory: () -> MediaPlayerEngine = { AndroidMediaPlayerEngine() },
    private val stateDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val progressPollIntervalMs: Long = DEFAULT_PROGRESS_POLL_MS,
    private val sessionController: AudioSessionController = AudioSessionController.NoOp,
) : AudioPlayer {

    constructor(context: Context) : this(
        tempDir = File(context.applicationContext.cacheDir, TEMP_PLAYBACK_DIR_NAME),
        sessionController = AndroidAudioSessionController(context.applicationContext),
    )

    private val lock = Any()
    private val released = AtomicBoolean(false)
    private val playbackGeneration = AtomicLong(0L)
    private val scope = CoroutineScope(SupervisorJob() + stateDispatcher)

    private var activeEngine: MediaPlayerEngine? = null
    private var activeTempFile: File? = null
    private var progressJob: Job? = null
    private var isDucked: Boolean = false

    private val sessionCallbacks = object : AudioSessionCallbacks {
        override fun onAudioFocusChange(focusChange: Int) {
            handleAudioFocusChange(focusChange)
        }

        override fun onBecomingNoisy() {
            pause()
        }
    }

    private val _state = MutableStateFlow<SpeechAudioState>(SpeechAudioState.Idle)
    override val state: StateFlow<SpeechAudioState> = _state.asStateFlow()

    init {
        sweepStaleTempFiles()
    }

    override suspend fun play(messageId: String, audio: SynthesizedAudio): Result<Unit> {
        if (released.get()) {
            return Result.failure(MemoriesException.AudioPlaybackError("AudioPlayer has been released."))
        }
        if (audio.audioBytes.isEmpty()) {
            val err = MemoriesException.AudioPlaybackError("Synthesized audio payload is empty.")
            _state.value = SpeechAudioState.Error(messageId, err.message, isRetryable = true)
            return Result.failure(err)
        }

        val isMp3 = audio.mimeType.contains("mpeg", ignoreCase = true) ||
            audio.mimeType.contains("mp3", ignoreCase = true)
        val extension = if (isMp3) "mp3" else "wav"

        val playableBytes = if (
            !audio.isWavEncoded &&
            !isMp3 &&
            PcmWavCodec.isRawPcmMimeType(audio.mimeType) &&
            !PcmWavCodec.isWavHeader(audio.audioBytes)
        ) {
            PcmWavCodec.wrapPcmAsWav(audio.audioBytes, audio.sampleRateHz)
        } else {
            audio.audioBytes
        }

        val tempFile = try {
            withContext(ioDispatcher) {
                if (!tempDir.exists()) {
                    tempDir.mkdirs()
                }
                val safeId = messageId.replace(Regex("[^A-Za-z0-9._-]+"), "_").ifEmpty { "clip" }
                val file = File(tempDir, "${TEMP_FILE_PREFIX}${safeId}_${System.nanoTime()}.$extension")
                file.writeBytes(playableBytes)
                file
            }
        } catch (t: Throwable) {
            val err = MemoriesException.AudioPlaybackError(
                message = "Could not prepare temporary audio file for playback.",
                cause = t,
            )
            _state.value = SpeechAudioState.Error(messageId, err.message, isRetryable = true)
            return Result.failure(err)
        }

        val result = startFilePlaybackInternal(
            messageId = messageId,
            filePath = tempFile.absolutePath,
            voiceName = audio.voiceNameUsed,
            ownedTempFile = tempFile,
        )
        if (result.isFailure) {
            runCatching { tempFile.delete() }
        }
        return result
    }

    override suspend fun playFile(
        messageId: String,
        filePath: String,
        voiceName: String,
    ): Result<Unit> {
        if (released.get()) {
            return Result.failure(MemoriesException.AudioPlaybackError("AudioPlayer has been released."))
        }
        return startFilePlaybackInternal(
            messageId = messageId,
            filePath = filePath,
            voiceName = voiceName,
            ownedTempFile = null,
        )
    }

    override fun pause() {
        pauseInternal(abandonFocus = true)
    }

    override fun resume() {
        val pausedGeneration: Long
        synchronized(lock) {
            val canResume = _state.value is SpeechAudioState.Paused && activeEngine != null && !released.get()
            if (!canResume) return
            pausedGeneration = playbackGeneration.get()
        }

        if (!sessionController.requestAudioFocus(sessionCallbacks)) {
            return
        }
        sessionController.registerBecomingNoisyReceiver(sessionCallbacks)

        val playingState: SpeechAudioState.Playing?
        val stillSameGeneration: Boolean
        synchronized(lock) {
            stillSameGeneration = playbackGeneration.get() == pausedGeneration && !released.get()
            val current = _state.value
            val engine = activeEngine
            if (stillSameGeneration && current is SpeechAudioState.Paused && engine != null) {
                isDucked = false
                engine.setVolume(NORMAL_VOLUME)
                engine.resume()
                val resumed = SpeechAudioState.Playing(
                    messageId = current.messageId,
                    voiceName = current.voiceName,
                    progressFraction = current.progressFraction,
                    durationMs = current.durationMs,
                )
                _state.value = resumed
                playingState = resumed
            } else {
                playingState = null
            }
        }

        if (playingState != null) {
            startProgressPolling(pausedGeneration, playingState.messageId, playingState.voiceName)
        } else if (stillSameGeneration || released.get()) {
            sessionController.unregisterBecomingNoisyReceiver()
            sessionController.abandonAudioFocus()
        }
    }

    override fun stop() {
        val engineToRelease: MediaPlayerEngine?
        val tempToDelete: File?
        synchronized(lock) {
            playbackGeneration.incrementAndGet()
            progressJob?.cancel()
            progressJob = null
            isDucked = false
            engineToRelease = activeEngine
            activeEngine = null
            tempToDelete = activeTempFile
            activeTempFile = null
            _state.value = SpeechAudioState.Idle
        }
        sessionController.unregisterBecomingNoisyReceiver()
        sessionController.abandonAudioFocus()
        runCatching { engineToRelease?.stopAndRelease() }
        runCatching { tempToDelete?.delete() }
    }

    override fun release() {
        if (released.compareAndSet(false, true)) {
            stop()
            scope.cancel()
        }
    }

    private fun pauseInternal(abandonFocus: Boolean) {
        var didPause = false
        synchronized(lock) {
            val current = _state.value
            val engine = activeEngine
            if (current is SpeechAudioState.Playing && engine != null) {
                progressJob?.cancel()
                progressJob = null
                isDucked = false
                engine.pause()
                val duration = engine.durationMs.takeIf { it > 0L } ?: current.durationMs
                val progress = computeProgress(engine.currentPositionMs, duration, current.progressFraction)
                _state.value = SpeechAudioState.Paused(
                    messageId = current.messageId,
                    voiceName = current.voiceName,
                    progressFraction = progress,
                    durationMs = duration,
                )
                didPause = true
            }
        }
        if (didPause) {
            sessionController.unregisterBecomingNoisyReceiver()
            if (abandonFocus) {
                sessionController.abandonAudioFocus()
            }
        }
    }

    private fun handleAudioFocusChange(focusChange: Int) {
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                pauseInternal(abandonFocus = true)
                sessionController.unregisterBecomingNoisyReceiver()
                sessionController.abandonAudioFocus()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                pauseInternal(abandonFocus = false)
                sessionController.unregisterBecomingNoisyReceiver()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                synchronized(lock) {
                    isDucked = true
                    if (_state.value is SpeechAudioState.Playing) {
                        activeEngine?.setVolume(DUCKED_VOLUME)
                    }
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                synchronized(lock) {
                    isDucked = false
                    activeEngine?.setVolume(NORMAL_VOLUME)
                }
            }
        }
    }

    private fun sweepStaleTempFiles() {
        runCatching {
            if (!tempDir.isDirectory) return
            tempDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith(TEMP_FILE_PREFIX)) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    private suspend fun startFilePlaybackInternal(
        messageId: String,
        filePath: String,
        voiceName: String,
        ownedTempFile: File?,
    ): Result<Unit> {
        val file = File(filePath)
        val fileValid = withContext(ioDispatcher) { file.isFile && file.length() > 0L }
        if (!fileValid) {
            val err = MemoriesException.AudioPlaybackError("Audio file is missing or empty.")
            _state.value = SpeechAudioState.Error(messageId, err.message, isRetryable = true)
            return Result.failure(err)
        }

        // Preemptively stop any active playback before preparing the new clip.
        val generation: Long
        val priorEngine: MediaPlayerEngine?
        val priorTemp: File?
        synchronized(lock) {
            generation = playbackGeneration.incrementAndGet()
            progressJob?.cancel()
            progressJob = null
            isDucked = false
            priorEngine = activeEngine
            activeEngine = null
            priorTemp = activeTempFile
            activeTempFile = null
        }
        if (priorEngine != null) {
            sessionController.unregisterBecomingNoisyReceiver()
            sessionController.abandonAudioFocus()
        }
        runCatching { priorEngine?.stopAndRelease() }
        runCatching { priorTemp?.delete() }

        if (released.get() || playbackGeneration.get() != generation) {
            runCatching { ownedTempFile?.delete() }
            return Result.success(Unit)
        }

        if (!sessionController.requestAudioFocus(sessionCallbacks)) {
            val err = MemoriesException.AudioPlaybackError("Unable to obtain audio focus for playback.")
            synchronized(lock) {
                if (playbackGeneration.get() == generation) {
                    _state.value = SpeechAudioState.Error(
                        messageId = messageId,
                        message = err.message,
                        isRetryable = true,
                    )
                }
            }
            return Result.failure(err)
        }
        sessionController.registerBecomingNoisyReceiver(sessionCallbacks)

        if (released.get() || playbackGeneration.get() != generation) {
            if (released.get()) {
                sessionController.unregisterBecomingNoisyReceiver()
                sessionController.abandonAudioFocus()
            }
            runCatching { ownedTempFile?.delete() }
            return Result.success(Unit)
        }

        val newEngine = engineFactory()
        val syncErrorMessage = java.util.concurrent.atomic.AtomicReference<String?>(null)
        return try {
            withContext(ioDispatcher) {
                newEngine.prepareAndStart(
                    filePath = filePath,
                    onCompletion = { handleCompletion(generation) },
                    onError = { what, extra ->
                        val msg = "Audio playback failed (code $what/$extra)."
                        syncErrorMessage.compareAndSet(null, msg)
                        handlePlaybackError(generation, messageId, what, extra)
                    },
                )
            }

            // If another play/stop/release/completion/error occurred during prepareAndStart,
            // discard this stale engine and temp file without clobbering Idle/Error state.
            val stale: Boolean
            val durationMs = newEngine.durationMs
            synchronized(lock) {
                stale = released.get() || playbackGeneration.get() != generation
                if (!stale) {
                    activeEngine = newEngine
                    activeTempFile = ownedTempFile
                    newEngine.setVolume(if (isDucked) DUCKED_VOLUME else NORMAL_VOLUME)
                    _state.value = SpeechAudioState.Playing(
                        messageId = messageId,
                        voiceName = voiceName,
                        progressFraction = 0f,
                        durationMs = durationMs,
                    )
                }
            }

            if (stale) {
                runCatching { newEngine.stopAndRelease() }
                runCatching { ownedTempFile?.delete() }
                val errMsg = syncErrorMessage.get()
                return if (errMsg != null) {
                    Result.failure(MemoriesException.AudioPlaybackError(errMsg))
                } else {
                    Result.success(Unit)
                }
            }

            startProgressPolling(generation, messageId, voiceName)
            Result.success(Unit)
        } catch (t: Throwable) {
            runCatching { newEngine.stopAndRelease() }
            val err = MemoriesException.AudioPlaybackError(
                message = "Unable to play audio: ${t.message ?: "MediaPlayer error"}",
                cause = t,
            )
            val stillCurrent = synchronized(lock) {
                val matches = playbackGeneration.get() == generation
                if (matches) {
                    isDucked = false
                    _state.value = SpeechAudioState.Error(
                        messageId = messageId,
                        message = err.message,
                        isRetryable = true,
                    )
                }
                matches
            }
            if (stillCurrent) {
                sessionController.unregisterBecomingNoisyReceiver()
                sessionController.abandonAudioFocus()
            }
            Result.failure(err)
        }
    }

    private fun handleCompletion(generation: Long) {
        val engineToRelease: MediaPlayerEngine?
        val tempToDelete: File?
        synchronized(lock) {
            if (!playbackGeneration.compareAndSet(generation, generation + 1L)) return
            progressJob?.cancel()
            progressJob = null
            isDucked = false
            engineToRelease = activeEngine
            activeEngine = null
            tempToDelete = activeTempFile
            activeTempFile = null
            _state.value = SpeechAudioState.Idle
        }
        sessionController.unregisterBecomingNoisyReceiver()
        sessionController.abandonAudioFocus()
        runCatching { engineToRelease?.stopAndRelease() }
        runCatching { tempToDelete?.delete() }
    }

    private fun handlePlaybackError(
        generation: Long,
        messageId: String,
        what: Int,
        extra: Int,
    ) {
        val engineToRelease: MediaPlayerEngine?
        val tempToDelete: File?
        synchronized(lock) {
            if (!playbackGeneration.compareAndSet(generation, generation + 1L)) return
            progressJob?.cancel()
            progressJob = null
            isDucked = false
            engineToRelease = activeEngine
            activeEngine = null
            tempToDelete = activeTempFile
            activeTempFile = null
            _state.value = SpeechAudioState.Error(
                messageId = messageId,
                message = "Audio playback failed (code $what/$extra).",
                isRetryable = true,
            )
        }
        sessionController.unregisterBecomingNoisyReceiver()
        sessionController.abandonAudioFocus()
        runCatching { engineToRelease?.stopAndRelease() }
        runCatching { tempToDelete?.delete() }
    }

    private fun startProgressPolling(
        generation: Long,
        messageId: String,
        voiceName: String,
    ) {
        if (progressPollIntervalMs <= 0L) return
        val job = scope.launch {
            while (isActive) {
                delay(progressPollIntervalMs)
                synchronized(lock) {
                    if (playbackGeneration.get() != generation) return@launch
                    val engine = activeEngine ?: return@launch
                    val currentState = _state.value
                    if (currentState !is SpeechAudioState.Playing) return@launch
                    val duration = engine.durationMs.takeIf { it > 0L } ?: currentState.durationMs
                    val position = engine.currentPositionMs
                    val fraction = computeProgress(position, duration, currentState.progressFraction)
                    _state.value = SpeechAudioState.Playing(
                        messageId = messageId,
                        voiceName = voiceName,
                        progressFraction = fraction,
                        durationMs = duration,
                    )
                }
            }
        }
        synchronized(lock) {
            if (playbackGeneration.get() == generation) {
                progressJob?.cancel()
                progressJob = job
            } else {
                job.cancel()
            }
        }
    }

    private fun computeProgress(
        positionMs: Long,
        durationMs: Long,
        fallback: Float,
    ): Float {
        if (durationMs <= 0L) return fallback.coerceIn(0f, 1f)
        return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    companion object {
        const val TEMP_PLAYBACK_DIR_NAME: String = "memories_audio_playback"
        const val TEMP_FILE_PREFIX: String = "memories_play_"
        const val NORMAL_VOLUME: Float = 1.0f
        const val DUCKED_VOLUME: Float = 0.25f
        private const val DEFAULT_PROGRESS_POLL_MS = 200L
    }
}
