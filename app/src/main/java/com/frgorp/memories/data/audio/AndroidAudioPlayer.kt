package com.frgorp.memories.data.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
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
    fun stopAndRelease()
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
 * `CONTENT_TYPE_SPEECH`. Supports playing in-memory [SynthesizedAudio] (WAV, MP3, or raw 24kHz PCM)
 * as well as cached `.wav` files, preemptive cancellation of overlapping playback, progress
 * updates, pause/resume, stop, and full resource release.
 */
class AndroidAudioPlayer(
    private val tempDir: File,
    private val engineFactory: () -> MediaPlayerEngine = { AndroidMediaPlayerEngine() },
    private val stateDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val progressPollIntervalMs: Long = DEFAULT_PROGRESS_POLL_MS,
) : AudioPlayer {

    constructor(context: Context) : this(
        tempDir = File(context.applicationContext.cacheDir, TEMP_PLAYBACK_DIR_NAME),
    )

    private val lock = Any()
    private val released = AtomicBoolean(false)
    private val playbackGeneration = AtomicLong(0L)
    private val scope = CoroutineScope(SupervisorJob() + stateDispatcher)

    private var activeEngine: MediaPlayerEngine? = null
    private var activeTempFile: File? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow<SpeechAudioState>(SpeechAudioState.Idle)
    override val state: StateFlow<SpeechAudioState> = _state.asStateFlow()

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
            PcmWavCodec.wrapPcm16MonoAsWav(audio.audioBytes, audio.sampleRateHz)
        } else {
            audio.audioBytes
        }

        val tempFile = try {
            withContext(ioDispatcher) {
                if (!tempDir.exists()) {
                    tempDir.mkdirs()
                }
                val safeId = messageId.replace(Regex("[^A-Za-z0-9._-]+"), "_").ifEmpty { "clip" }
                val file = File(tempDir, "${safeId}_${System.nanoTime()}.$extension")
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
        synchronized(lock) {
            val current = _state.value
            val engine = activeEngine
            if (current is SpeechAudioState.Playing && engine != null) {
                progressJob?.cancel()
                progressJob = null
                engine.pause()
                val duration = engine.durationMs.takeIf { it > 0L } ?: current.durationMs
                val progress = computeProgress(engine.currentPositionMs, duration, current.progressFraction)
                _state.value = SpeechAudioState.Paused(
                    messageId = current.messageId,
                    voiceName = current.voiceName,
                    progressFraction = progress,
                    durationMs = duration,
                )
            }
        }
    }

    override fun resume() {
        val currentGeneration: Long
        val playingState: SpeechAudioState.Playing?
        synchronized(lock) {
            val current = _state.value
            val engine = activeEngine
            if (current is SpeechAudioState.Paused && engine != null && !released.get()) {
                engine.resume()
                val resumed = SpeechAudioState.Playing(
                    messageId = current.messageId,
                    voiceName = current.voiceName,
                    progressFraction = current.progressFraction,
                    durationMs = current.durationMs,
                )
                _state.value = resumed
                playingState = resumed
                currentGeneration = playbackGeneration.get()
            } else {
                playingState = null
                currentGeneration = -1L
            }
        }
        if (playingState != null) {
            startProgressPolling(currentGeneration, playingState.messageId, playingState.voiceName)
        }
    }

    override fun stop() {
        val engineToRelease: MediaPlayerEngine?
        val tempToDelete: File?
        synchronized(lock) {
            playbackGeneration.incrementAndGet()
            progressJob?.cancel()
            progressJob = null
            engineToRelease = activeEngine
            activeEngine = null
            tempToDelete = activeTempFile
            activeTempFile = null
            _state.value = SpeechAudioState.Idle
        }
        runCatching { engineToRelease?.stopAndRelease() }
        runCatching { tempToDelete?.delete() }
    }

    override fun release() {
        if (released.compareAndSet(false, true)) {
            stop()
            scope.cancel()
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
            priorEngine = activeEngine
            activeEngine = null
            priorTemp = activeTempFile
            activeTempFile = null
        }
        runCatching { priorEngine?.stopAndRelease() }
        runCatching { priorTemp?.delete() }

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
            synchronized(lock) {
                if (playbackGeneration.get() == generation) {
                    _state.value = SpeechAudioState.Error(
                        messageId = messageId,
                        message = err.message,
                        isRetryable = true,
                    )
                }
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
            engineToRelease = activeEngine
            activeEngine = null
            tempToDelete = activeTempFile
            activeTempFile = null
            _state.value = SpeechAudioState.Idle
        }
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
        private const val TEMP_PLAYBACK_DIR_NAME = "memories_audio_playback"
        private const val DEFAULT_PROGRESS_POLL_MS = 200L
    }
}
