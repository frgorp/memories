package com.frgorp.memories.data.audio

import android.speech.SpeechRecognizer
import com.frgorp.memories.domain.MemoriesException
import com.frgorp.memories.model.SpeechAudioState
import com.frgorp.memories.model.SynthesizedAudio
import com.frgorp.memories.model.VoiceInputState
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64

class PcmWavCodecAndAudioLayerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // --- PcmWavCodec tests ---

    @Test
    fun pcm24kHzWrapsIntoValid44ByteRiffWaveHeader() {
        val pcmSamples = byteArrayOf(0x10, 0x00, 0x20, 0x00, 0x30, 0x00, 0x40, 0x00)
        val b64 = Base64.getEncoder().encodeToString(pcmSamples)

        val decoded = PcmWavCodec.decodeToPlayableAudio(
            base64Data = b64,
            mimeType = "audio/L16;codec=pcm;rate=24000",
        )

        assertTrue(decoded.isWavEncoded)
        assertEquals("audio/wav", decoded.mimeType)
        assertEquals(24_000, decoded.sampleRateHz)
        assertEquals(44 + pcmSamples.size, decoded.audioBytes.size)
        assertTrue(PcmWavCodec.isWavHeader(decoded.audioBytes))

        val buf = ByteBuffer.wrap(decoded.audioBytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(decoded.audioBytes, 0, 4))
        assertEquals(36 + pcmSamples.size, buf.getInt(4))
        assertEquals("WAVE", String(decoded.audioBytes, 8, 4))
        assertEquals("fmt ", String(decoded.audioBytes, 12, 4))
        assertEquals(16, buf.getInt(16)) // PCM subchunk size
        assertEquals(1.toShort(), buf.getShort(20)) // AudioFormat = 1 (PCM)
        assertEquals(1.toShort(), buf.getShort(22)) // Mono
        assertEquals(24_000, buf.getInt(24)) // SampleRate
        assertEquals(48_000, buf.getInt(28)) // ByteRate = 24000 * 1 * 2
        assertEquals(2.toShort(), buf.getShort(32)) // BlockAlign
        assertEquals(16.toShort(), buf.getShort(34)) // BitsPerSample
        assertEquals("data", String(decoded.audioBytes, 36, 4))
        assertEquals(pcmSamples.size, buf.getInt(40))

        val payloadSlice = decoded.audioBytes.copyOfRange(44, decoded.audioBytes.size)
        assertArrayEquals(pcmSamples, payloadSlice)
    }

    @Test
    fun pcmParsesCustomRateDefaultsTo24kAndPassesThroughWavAndMp3() {
        val pcm = byteArrayOf(1, 2, 3, 4)
        val b64Pcm = Base64.getEncoder().encodeToString(pcm)

        val customRate = PcmWavCodec.decodeToPlayableAudio(b64Pcm, "audio/pcm;rate=16000")
        assertEquals(16_000, customRate.sampleRateHz)
        assertEquals(16_000, PcmWavCodec.parseWavSampleRateHz(customRate.audioBytes))

        val defaultRate = PcmWavCodec.decodeToPlayableAudio(b64Pcm, "audio/pcm")
        assertEquals(24_000, defaultRate.sampleRateHz)

        // WAV passthrough does not double-wrap.
        val wavOriginal = PcmWavCodec.wrapPcm16MonoAsWav(pcm, sampleRateHz = 22_050)
        val wavDecoded = PcmWavCodec.decodeToPlayableAudio(
            Base64.getEncoder().encodeToString(wavOriginal),
            "audio/wav",
        )
        assertTrue(wavDecoded.isWavEncoded)
        assertEquals(22_050, wavDecoded.sampleRateHz)
        assertArrayEquals(wavOriginal, wavDecoded.audioBytes)

        // MP3 passthrough keeps raw bytes intact and marks isWavEncoded = false.
        val fakeMp3 = byteArrayOf(0x49, 0x44, 0x33, 0x03, 0x00, 0x01)
        val mp3Decoded = PcmWavCodec.decodeToPlayableAudio(
            Base64.getEncoder().encodeToString(fakeMp3),
            "audio/mpeg",
        )
        assertFalse(mp3Decoded.isWavEncoded)
        assertEquals("audio/mpeg", mp3Decoded.mimeType)
        assertArrayEquals(fakeMp3, mp3Decoded.audioBytes)
    }

    // --- AudioCacheStore tests ---

    @Test
    fun audioCacheStoreSavesReadsDeletesAndPreventsPathTraversal() = runTest {
        val root = tempFolder.newFolder("audio_cache")
        val store = AudioCacheStore(cacheRootDir = root)
        val wavBytes = PcmWavCodec.wrapPcm16MonoAsWav(byteArrayOf(5, 6, 7, 8), 24_000)

        val saved = store.saveWav("conv-marcus", "msg-1", wavBytes)
        assertTrue(saved.exists())
        assertEquals(File(File(root, "conv-marcus"), "msg-1.wav").canonicalPath, saved.canonicalPath)
        assertArrayEquals(wavBytes, store.read("conv-marcus", "msg-1"))
        assertEquals(saved.absolutePath, store.findExistingPath("conv-marcus", "msg-1"))

        assertTrue(store.deleteMessageAudio("conv-marcus", "msg-1"))
        assertNull(store.read("conv-marcus", "msg-1"))
        assertNull(store.findExistingPath("conv-marcus", "msg-1"))

        // Traversal attempt stays strictly inside cacheRootDir.
        val safeTarget = store.audioFile("../../etc", "../passwd")
        assertTrue(safeTarget.canonicalPath.startsWith(root.canonicalPath))

        // Delete conversation removes all messages in that conversation.
        store.saveWav("conv-2", "m1", wavBytes)
        store.saveWav("conv-2", "m2", wavBytes)
        assertTrue(store.deleteConversationAudio("conv-2"))
        assertNull(store.read("conv-2", "m1"))
        assertNull(store.read("conv-2", "m2"))
    }

    // --- AndroidAudioPlayer tests ---

    private class FakeMediaPlayerEngine(
        override val durationMs: Long = 4_000L,
        private val failPrepare: Boolean = false,
        private val completeSynchronouslyInPrepare: Boolean = false,
        private val errorSynchronouslyInPrepare: Boolean = false,
    ) : MediaPlayerEngine {
        override var currentPositionMs: Long = 0L
        override var isPlaying: Boolean = false
        var preparedFilePath: String? = null
        var pausedCount: Int = 0
        var resumedCount: Int = 0
        var stoppedAndReleased: Boolean = false
        var onCompletionCallback: (() -> Unit)? = null
        var onErrorCallback: ((Int, Int) -> Unit)? = null

        override fun prepareAndStart(
            filePath: String,
            onCompletion: () -> Unit,
            onError: (what: Int, extra: Int) -> Unit,
        ) {
            if (failPrepare) {
                throw IllegalStateException("Simulated prepare failure")
            }
            preparedFilePath = filePath
            onCompletionCallback = onCompletion
            onErrorCallback = onError
            isPlaying = true
            if (completeSynchronouslyInPrepare) {
                onCompletion()
            } else if (errorSynchronouslyInPrepare) {
                onError(1, -38)
            }
        }

        override fun pause() {
            isPlaying = false
            pausedCount += 1
        }

        override fun resume() {
            isPlaying = true
            resumedCount += 1
        }

        override fun stopAndRelease() {
            isPlaying = false
            stoppedAndReleased = true
        }
    }

    @Test
    fun audioPlayerLifecyclePauseResumePreemptAndErrorHandling() = runTest {
        val engines = mutableListOf<FakeMediaPlayerEngine>()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val player = AndroidAudioPlayer(
            tempDir = tempFolder.newFolder("playback_tmp"),
            engineFactory = {
                FakeMediaPlayerEngine().also { engines += it }
            },
            stateDispatcher = dispatcher,
            ioDispatcher = dispatcher,
            progressPollIntervalMs = 0L,
        )

        assertEquals(SpeechAudioState.Idle, player.state.value)

        // 1. Play raw PCM SynthesizedAudio -> automatically wraps to valid WAV temp file.
        val rawPcmAudio = SynthesizedAudio(
            audioBytes = byteArrayOf(1, 2, 3, 4, 5, 6),
            mimeType = "audio/L16;codec=pcm;rate=24000",
            sampleRateHz = 24_000,
            voiceNameUsed = "Charon",
            ttsModelUsed = "gemini-3.8-flash-lite-tts",
            voiceSeedUsed = 12345,
            isWavEncoded = false,
        )
        val play1 = player.play("msg-1", rawPcmAudio)
        assertTrue(play1.isSuccess)
        assertEquals(1, engines.size)
        val firstTempFile = File(engines[0].preparedFilePath!!)
        assertTrue(firstTempFile.exists())
        assertTrue(PcmWavCodec.isWavHeader(firstTempFile.readBytes()))
        val playing1 = player.state.value as SpeechAudioState.Playing
        assertEquals("msg-1", playing1.messageId)
        assertEquals("Charon", playing1.voiceName)

        // 2. Pause and Resume.
        engines[0].currentPositionMs = 2_000L
        player.pause()
        val paused = player.state.value as SpeechAudioState.Paused
        assertEquals("msg-1", paused.messageId)
        assertEquals(0.5f, paused.progressFraction, 0.01f)
        assertEquals(1, engines[0].pausedCount)

        player.resume()
        assertTrue(player.state.value is SpeechAudioState.Playing)
        assertEquals(1, engines[0].resumedCount)

        // 3. Preemptive playback of a cached file stops engine 0, deletes temp file 0, and ignores stale completion.
        val cachedFile = File(tempFolder.root, "cached_msg_2.wav").apply {
            writeBytes(PcmWavCodec.wrapPcm16MonoAsWav(byteArrayOf(9, 8, 7, 6), 24_000))
        }
        val play2 = player.playFile("msg-2", cachedFile.absolutePath, "Gacrux")
        assertTrue(play2.isSuccess)
        assertTrue(engines[0].stoppedAndReleased)
        assertFalse(firstTempFile.exists())
        assertEquals(2, engines.size)
        assertEquals("msg-2", (player.state.value as SpeechAudioState.Playing).messageId)

        // Firing stale completion from engine 0 must NOT interrupt msg-2.
        engines[0].onCompletionCallback?.invoke()
        assertEquals("msg-2", (player.state.value as SpeechAudioState.Playing).messageId)

        // Firing completion from engine 1 returns cleanly to Idle.
        engines[1].onCompletionCallback?.invoke()
        assertEquals(SpeechAudioState.Idle, player.state.value)
        assertTrue(engines[1].stoppedAndReleased)

        // 4. Missing file reports Error state and returns failure.
        val missingRes = player.playFile("msg-missing", "/nonexistent/audio.wav", "Charon")
        assertTrue(missingRes.exceptionOrNull() is MemoriesException.AudioPlaybackError)
        assertTrue(player.state.value is SpeechAudioState.Error)

        // 5. Runtime MediaPlayer error callback emits SpeechAudioState.Error and cleans up engine.
        val play3 = player.playFile("msg-err", cachedFile.absolutePath, "Gacrux")
        assertTrue(play3.isSuccess)
        engines[2].onErrorCallback?.invoke(1, -1004)
        val errState = player.state.value as SpeechAudioState.Error
        assertEquals("msg-err", errState.messageId)
        assertTrue(engines[2].stoppedAndReleased)

        // 6. Release stops cleanly and prevents subsequent playback.
        player.release()
        assertEquals(SpeechAudioState.Idle, player.state.value)
        assertTrue(player.playFile("msg-after", cachedFile.absolutePath, "Gacrux").isFailure)
    }

    @Test
    fun audioPlayerHandlesSynchronousCompletionAndErrorInsidePrepareWithoutStuckPlayingOrLeak() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val tmpDir = tempFolder.newFolder("sync_race_tmp")

        // 1. Synchronous completion during prepareAndStart must end in Idle, release engine, and delete temp file.
        lateinit var completionEngine: FakeMediaPlayerEngine
        val completionPlayer = AndroidAudioPlayer(
            tempDir = tmpDir,
            engineFactory = {
                FakeMediaPlayerEngine(completeSynchronouslyInPrepare = true).also { completionEngine = it }
            },
            stateDispatcher = dispatcher,
            ioDispatcher = dispatcher,
            progressPollIntervalMs = 0L,
        )
        val clip = SynthesizedAudio(
            audioBytes = PcmWavCodec.wrapPcm16MonoAsWav(byteArrayOf(1, 2, 3, 4), 24_000),
            mimeType = "audio/wav",
            sampleRateHz = 24_000,
            voiceNameUsed = "Charon",
            ttsModelUsed = "gemini-3.8-flash-lite-tts",
            voiceSeedUsed = 42,
            isWavEncoded = true,
        )

        val compRes = completionPlayer.play("msg-sync-done", clip)
        assertTrue(compRes.isSuccess)
        assertEquals(SpeechAudioState.Idle, completionPlayer.state.value)
        assertTrue(completionEngine.stoppedAndReleased)
        assertFalse(File(completionEngine.preparedFilePath!!).exists())

        // 2. Synchronous error during prepareAndStart must end in Error (not Playing), release engine, and delete temp file.
        lateinit var errorEngine: FakeMediaPlayerEngine
        val errorPlayer = AndroidAudioPlayer(
            tempDir = tmpDir,
            engineFactory = {
                FakeMediaPlayerEngine(errorSynchronouslyInPrepare = true).also { errorEngine = it }
            },
            stateDispatcher = dispatcher,
            ioDispatcher = dispatcher,
            progressPollIntervalMs = 0L,
        )

        val errRes = errorPlayer.play("msg-sync-err", clip)
        assertTrue(errRes.isFailure)
        val errState = errorPlayer.state.value as? SpeechAudioState.Error
        assertNotNull(errState)
        assertEquals("msg-sync-err", errState!!.messageId)
        assertTrue(errorEngine.stoppedAndReleased)
        assertFalse(File(errorEngine.preparedFilePath!!).exists())

        completionPlayer.release()
        errorPlayer.release()
    }

    @Test
    fun audioCacheStoreWrapsRawPcmSynthesizedAudioIntoValidWav() = runTest {
        val root = tempFolder.newFolder("audio_cache_pcm")
        val store = AudioCacheStore(cacheRootDir = root)
        val rawPcm = SynthesizedAudio(
            audioBytes = byteArrayOf(11, 22, 33, 44),
            mimeType = "audio/L16;codec=pcm;rate=24000",
            sampleRateHz = 24_000,
            voiceNameUsed = "Charon",
            ttsModelUsed = "gemini-3.8-flash-lite-tts",
            voiceSeedUsed = 999,
            isWavEncoded = false,
        )

        val saved = store.saveSynthesizedAudio("conv-pcm", "msg-pcm", rawPcm)
        val bytes = saved.readBytes()
        assertTrue(PcmWavCodec.isWavHeader(bytes))
        assertEquals(44 + 4, bytes.size)
        assertEquals(24_000, PcmWavCodec.parseWavSampleRateHz(bytes))
    }

    // --- AndroidVoiceRecognizer tests ---

    private class FakeSpeechBackend : SpeechRecognizerBackend {
        var registeredCallbacks: VoiceRecognitionCallbacks? = null
        var lastLocale: String? = null
        var startCount: Int = 0
        var stopCount: Int = 0
        var cancelCount: Int = 0
        var destroyed: Boolean = false

        override fun setCallbacks(callbacks: VoiceRecognitionCallbacks) {
            this.registeredCallbacks = callbacks
        }

        override fun startListening(localeTag: String) {
            lastLocale = localeTag
            startCount += 1
        }

        override fun stopListening() {
            stopCount += 1
        }

        override fun cancel() {
            cancelCount += 1
        }

        override fun destroy() {
            destroyed = true
        }
    }

    @Test
    fun voiceRecognizerStreamsListeningRmsPartialFinalAndCancelStates() {
        val fakeBackend = FakeSpeechBackend()
        var mainCalls = 0
        val recognizer = AndroidVoiceRecognizer(
            availabilityChecker = { true },
            hasRecordAudioPermission = { true },
            backendFactory = { fakeBackend },
            runOnMain = { block ->
                mainCalls += 1
                block()
            },
        )

        assertTrue(recognizer.isAvailable)
        assertEquals(VoiceInputState.Idle, recognizer.state.value)

        recognizer.startListening("en-GB")
        assertEquals("en-GB", fakeBackend.lastLocale)
        assertEquals(VoiceInputState.Listening, recognizer.state.value)
        assertTrue(mainCalls > 0)

        fakeBackend.registeredCallbacks!!.onRmsChanged(7.5f)
        assertEquals(7.5f, recognizer.rmsDb.value, 0.001f)

        fakeBackend.registeredCallbacks!!.onPartialResults("Why did Stalker")
        assertEquals(VoiceInputState.PartialResult("Why did Stalker"), recognizer.state.value)

        fakeBackend.registeredCallbacks!!.onFinalResults("Why did Stalker lead them into the Zone?")
        assertEquals(
            VoiceInputState.FinalResult("Why did Stalker lead them into the Zone?"),
            recognizer.state.value,
        )
        assertEquals(0f, recognizer.rmsDb.value, 0.001f)

        // Error mapping.
        fakeBackend.registeredCallbacks!!.onError(SpeechRecognizer.ERROR_NO_MATCH)
        val err = recognizer.state.value as VoiceInputState.Error
        assertEquals(SpeechRecognizer.ERROR_NO_MATCH, err.errorCode)
        assertTrue(err.message.contains("Didn't catch", ignoreCase = true))

        recognizer.cancel()
        assertEquals(VoiceInputState.Idle, recognizer.state.value)
        assertEquals(1, fakeBackend.cancelCount)

        recognizer.release()
        assertTrue(fakeBackend.destroyed)
        assertFalse(recognizer.isAvailable)
    }

    @Test
    fun voiceRecognizerHandlesUnavailableDeviceAndDeniedPermissionGracefully() {
        var backendCreated = false
        val unavailable = AndroidVoiceRecognizer(
            availabilityChecker = { false },
            hasRecordAudioPermission = { true },
            backendFactory = {
                backendCreated = true
                FakeSpeechBackend()
            },
            runOnMain = { it() },
        )
        assertFalse(unavailable.isAvailable)
        unavailable.startListening()
        val unavailState = unavailable.state.value as VoiceInputState.Error
        assertEquals(AndroidVoiceRecognizer.ERROR_UNAVAILABLE, unavailState.errorCode)
        assertFalse(backendCreated)

        val denied = AndroidVoiceRecognizer(
            availabilityChecker = { true },
            hasRecordAudioPermission = { false },
            backendFactory = {
                backendCreated = true
                FakeSpeechBackend()
            },
            runOnMain = { it() },
        )
        denied.startListening()
        val deniedState = denied.state.value as VoiceInputState.Error
        assertEquals(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, deniedState.errorCode)
        assertNotNull(deniedState.message)
        assertFalse(backendCreated)
    }
}
