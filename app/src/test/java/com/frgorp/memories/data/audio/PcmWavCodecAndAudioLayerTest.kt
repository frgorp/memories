package com.frgorp.memories.data.audio

import android.media.AudioManager
import android.speech.SpeechRecognizer
import com.frgorp.memories.domain.AudioCache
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
        store.deleteConversationAudio("conv-2")
        assertNull(store.read("conv-2", "m1"))
        assertNull(store.read("conv-2", "m2"))
        assertFalse(File(root, "conv-2").exists())
    }

    @Test
    fun audioCacheStoreSavesMp3RawWithoutWavHeaderAndWrapsRawPcmAsWav() = runTest {
        val root = tempFolder.newFolder("audio_cache_formats")
        val store: AudioCache = AudioCacheStore(cacheRootDir = root)

        // 1. audio/mpeg written raw as .mp3 without WAV header.
        val rawMp3 = byteArrayOf(0x49, 0x44, 0x33, 0x03, 0x00, 0x00, 0x11, 0x22)
        val mp3Path = store.save(
            conversationId = "conv-mp3",
            messageId = "msg-mpeg",
            audio = SynthesizedAudio(
                audioBytes = rawMp3,
                mimeType = "audio/mpeg",
                sampleRateHz = 24_000,
                voiceNameUsed = "Charon",
                ttsModelUsed = "gemini-3.8-flash-lite-tts",
                voiceSeedUsed = 11,
                isWavEncoded = false,
            ),
        )
        assertNotNull(mp3Path)
        assertTrue(mp3Path!!.endsWith(".mp3"))
        val mp3Bytes = File(mp3Path).readBytes()
        assertFalse("MP3 cache must NOT wrap bytes in a RIFF/WAVE header", PcmWavCodec.isWavHeader(mp3Bytes))
        assertArrayEquals(rawMp3, mp3Bytes)

        // 2. audio/mp3 also written raw as .mp3 without WAV header.
        val mp3AltPath = store.save(
            conversationId = "conv-mp3",
            messageId = "msg-mp3",
            audio = SynthesizedAudio(
                audioBytes = rawMp3,
                mimeType = "audio/mp3",
                sampleRateHz = 24_000,
                voiceNameUsed = "Charon",
                ttsModelUsed = "gemini-3.8-flash-lite-tts",
                voiceSeedUsed = 12,
                isWavEncoded = false,
            ),
        )
        assertNotNull(mp3AltPath)
        assertTrue(mp3AltPath!!.endsWith(".mp3"))
        assertArrayEquals(rawMp3, File(mp3AltPath).readBytes())

        // 3. Raw PCM wrapped into valid .wav via PcmWavCodec.wrapPcmAsWav.
        val rawPcm = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06)
        val pcmPath = store.save(
            conversationId = "conv-wav",
            messageId = "msg-pcm",
            audio = SynthesizedAudio(
                audioBytes = rawPcm,
                mimeType = "audio/L16;codec=pcm;rate=24000",
                sampleRateHz = 24_000,
                voiceNameUsed = "Gacrux",
                ttsModelUsed = "gemini-3.8-flash-lite-tts",
                voiceSeedUsed = 13,
                isWavEncoded = false,
            ),
        )
        assertNotNull(pcmPath)
        assertTrue(pcmPath!!.endsWith(".wav"))
        val wrappedBytes = File(pcmPath).readBytes()
        assertTrue(PcmWavCodec.isWavHeader(wrappedBytes))
        assertEquals(44 + rawPcm.size, wrappedBytes.size)
        assertEquals(24_000, PcmWavCodec.parseWavSampleRateHz(wrappedBytes))

        // 4. Existing WAV passed through without double-wrapping.
        val preWrappedWav = PcmWavCodec.wrapPcmAsWav(rawPcm, 16_000)
        val wavPath = store.save(
            conversationId = "conv-wav",
            messageId = "msg-wav",
            audio = SynthesizedAudio(
                audioBytes = preWrappedWav,
                mimeType = "audio/wav",
                sampleRateHz = 16_000,
                voiceNameUsed = "Gacrux",
                ttsModelUsed = "gemini-3.8-flash-lite-tts",
                voiceSeedUsed = 14,
                isWavEncoded = true,
            ),
        )
        assertNotNull(wavPath)
        assertTrue(wavPath!!.endsWith(".wav"))
        assertArrayEquals(preWrappedWav, File(wavPath).readBytes())
    }

    @Test
    fun audioCacheStoreEnforcesBoundedLruEvictionHonoringReadTouchAndDeletesConversation() = runTest {
        val root = tempFolder.newFolder("audio_cache_lru")
        var fakeClockMs = 1_700_000_000_000L
        val store = AudioCacheStore(
            cacheRootDir = root,
            maxBytes = 250L,
            clockMs = { fakeClockMs },
        )

        fun mp3Clip(sizeBytes: Int, fill: Byte): SynthesizedAudio = SynthesizedAudio(
            audioBytes = ByteArray(sizeBytes) { fill },
            mimeType = "audio/mpeg",
            sampleRateHz = 24_000,
            voiceNameUsed = "Charon",
            ttsModelUsed = "gemini-3.8-flash-lite-tts",
            voiceSeedUsed = 101,
            isWavEncoded = false,
        )

        // Save 100 bytes in conv-a at t=0
        val pathA = store.save("conv-a", "m1", mp3Clip(100, 1))!!
        // Save 100 bytes in conv-b at t=+10s
        fakeClockMs += 10_000L
        val pathB = store.save("conv-b", "m2", mp3Clip(100, 2))!!

        assertTrue(File(pathA).exists())
        assertTrue(File(pathB).exists())

        // Touch conv-a/m1 via resolveExistingPath at t=+20s so conv-b/m2 becomes the LRU victim.
        fakeClockMs += 10_000L
        assertEquals(pathA, store.resolveExistingPath(pathA))

        // Save 100 bytes in conv-c at t=+30s -> total 300 > 250 cap -> evicts conv-b/m2 and empty conv-b dir!
        fakeClockMs += 10_000L
        val pathC = store.save("conv-c", "m3", mp3Clip(100, 3))!!

        assertFalse("Oldest untouched clip conv-b/m2 should be evicted", File(pathB).exists())
        assertFalse("Empty evicted conversation directory conv-b should be pruned", File(root, "conv-b").exists())
        assertNull(store.resolveExistingPath(pathB))
        assertTrue("Recently read clip conv-a/m1 must survive LRU eviction", File(pathA).exists())
        assertTrue("Newly written clip conv-c/m3 must survive LRU eviction", File(pathC).exists())
        assertEquals(pathA, store.resolveExistingPath(pathA))
        assertEquals(pathC, store.resolveExistingPath(pathC))

        // deleteConversationAudio purges only the target conversation.
        store.deleteConversationAudio("conv-a")
        assertFalse(File(pathA).exists())
        assertFalse(File(root, "conv-a").exists())
        assertTrue(File(pathC).exists())

        // clearAll removes remaining cache cleanly.
        store.clearAll()
        assertFalse(File(pathC).exists())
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
        var lastVolume: Float = 1.0f
        val volumeHistory = mutableListOf<Float>()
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

        override fun setVolume(volume: Float) {
            lastVolume = volume
            volumeHistory += volume
        }

        override fun stopAndRelease() {
            isPlaying = false
            stoppedAndReleased = true
        }
    }

    private class FakeAudioSessionController(
        var grantFocus: Boolean = true,
    ) : AudioSessionController {
        var activeCallbacks: AudioSessionCallbacks? = null
        var focusRequestCount: Int = 0
        var focusAbandonCount: Int = 0
        var noisyRegisterCount: Int = 0
        var noisyUnregisterCount: Int = 0
        var hasActiveFocus: Boolean = false
        var isNoisyRegistered: Boolean = false

        override fun requestAudioFocus(callbacks: AudioSessionCallbacks): Boolean {
            focusRequestCount += 1
            if (!grantFocus) return false
            activeCallbacks = callbacks
            hasActiveFocus = true
            return true
        }

        override fun abandonAudioFocus() {
            if (hasActiveFocus) {
                hasActiveFocus = false
                focusAbandonCount += 1
            }
        }

        override fun registerBecomingNoisyReceiver(callbacks: AudioSessionCallbacks) {
            activeCallbacks = callbacks
            if (!isNoisyRegistered) {
                isNoisyRegistered = true
                noisyRegisterCount += 1
            }
        }

        override fun unregisterBecomingNoisyReceiver() {
            if (isNoisyRegistered) {
                isNoisyRegistered = false
                noisyUnregisterCount += 1
            }
        }

        fun dispatchFocusChange(focusChange: Int) {
            activeCallbacks?.onAudioFocusChange(focusChange)
        }

        fun dispatchBecomingNoisy() {
            if (isNoisyRegistered) {
                activeCallbacks?.onBecomingNoisy()
            }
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
    fun audioPlayerHandlesAudioFocusLossTransientAndDuckingRestore() = runTest {
        val engines = mutableListOf<FakeMediaPlayerEngine>()
        val fakeSession = FakeAudioSessionController()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val player = AndroidAudioPlayer(
            tempDir = tempFolder.newFolder("focus_tmp"),
            engineFactory = { FakeMediaPlayerEngine().also { engines += it } },
            stateDispatcher = dispatcher,
            ioDispatcher = dispatcher,
            progressPollIntervalMs = 0L,
            sessionController = fakeSession,
        )

        val clipFile = File(tempFolder.root, "focus_clip.wav").apply {
            writeBytes(PcmWavCodec.wrapPcmAsWav(byteArrayOf(1, 2, 3, 4), 24_000))
        }

        assertTrue(player.playFile("msg-focus", clipFile.absolutePath, "Charon").isSuccess)
        assertTrue(player.state.value is SpeechAudioState.Playing)
        assertEquals(1, fakeSession.focusRequestCount)
        assertTrue(fakeSession.hasActiveFocus)
        assertTrue(fakeSession.isNoisyRegistered)
        assertEquals(AndroidAudioPlayer.NORMAL_VOLUME, engines.last().lastVolume, 0.001f)

        // 1. AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> lowers volume to 0.25f while staying Playing.
        fakeSession.dispatchFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        assertTrue(player.state.value is SpeechAudioState.Playing)
        assertEquals(AndroidAudioPlayer.DUCKED_VOLUME, engines.last().lastVolume, 0.001f)
        assertTrue(fakeSession.hasActiveFocus)
        assertTrue(fakeSession.isNoisyRegistered)

        // 2. AUDIOFOCUS_GAIN -> restores volume to 1.0f.
        fakeSession.dispatchFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertTrue(player.state.value is SpeechAudioState.Playing)
        assertEquals(AndroidAudioPlayer.NORMAL_VOLUME, engines.last().lastVolume, 0.001f)

        // 3. AUDIOFOCUS_LOSS_TRANSIENT -> pauses playback & unregisters noisy receiver, keeping focus listener alive.
        fakeSession.dispatchFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertTrue(player.state.value is SpeechAudioState.Paused)
        assertEquals(1, engines.last().pausedCount)
        assertFalse(fakeSession.isNoisyRegistered)
        assertTrue("Transient focus loss should retain focus listener until GAIN or LOSS/stop", fakeSession.hasActiveFocus)

        // 4. Resume re-acquires focus & re-registers noisy receiver cleanly.
        player.resume()
        assertTrue(player.state.value is SpeechAudioState.Playing)
        assertTrue(fakeSession.hasActiveFocus)
        assertTrue(fakeSession.isNoisyRegistered)
        assertEquals(AndroidAudioPlayer.NORMAL_VOLUME, engines.last().lastVolume, 0.001f)

        // 5. AUDIOFOCUS_LOSS -> pauses playback, unregisters noisy receiver, AND abandons focus.
        fakeSession.dispatchFocusChange(AudioManager.AUDIOFOCUS_LOSS)
        assertTrue(player.state.value is SpeechAudioState.Paused)
        assertEquals(2, engines.last().pausedCount)
        assertFalse(fakeSession.isNoisyRegistered)
        assertFalse(fakeSession.hasActiveFocus)
        assertEquals(1, fakeSession.focusAbandonCount)

        // 6. Playing again then completing abandons focus and unregisters noisy receiver cleanly.
        assertTrue(player.playFile("msg-focus-2", clipFile.absolutePath, "Gacrux").isSuccess)
        assertTrue(fakeSession.hasActiveFocus)
        assertTrue(fakeSession.isNoisyRegistered)
        engines.last().onCompletionCallback?.invoke()
        assertEquals(SpeechAudioState.Idle, player.state.value)
        assertFalse(fakeSession.hasActiveFocus)
        assertFalse(fakeSession.isNoisyRegistered)

        // 7. Error callback also abandons focus and unregisters noisy receiver cleanly.
        assertTrue(player.playFile("msg-focus-err", clipFile.absolutePath, "Gacrux").isSuccess)
        assertTrue(fakeSession.hasActiveFocus)
        assertTrue(fakeSession.isNoisyRegistered)
        engines.last().onErrorCallback?.invoke(1, -1004)
        assertTrue(player.state.value is SpeechAudioState.Error)
        assertFalse(fakeSession.hasActiveFocus)
        assertFalse(fakeSession.isNoisyRegistered)

        player.release()
    }

    @Test
    fun audioPlayerPausesImmediatelyOnBecomingNoisyAndUnregistersReceiverSafely() = runTest {
        val engines = mutableListOf<FakeMediaPlayerEngine>()
        val fakeSession = FakeAudioSessionController()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val player = AndroidAudioPlayer(
            tempDir = tempFolder.newFolder("noisy_tmp"),
            engineFactory = { FakeMediaPlayerEngine().also { engines += it } },
            stateDispatcher = dispatcher,
            ioDispatcher = dispatcher,
            progressPollIntervalMs = 0L,
            sessionController = fakeSession,
        )

        val clipFile = File(tempFolder.root, "noisy_clip.wav").apply {
            writeBytes(PcmWavCodec.wrapPcmAsWav(byteArrayOf(7, 8, 9, 10), 24_000))
        }

        assertTrue(player.playFile("msg-noisy", clipFile.absolutePath, "Charon").isSuccess)
        assertTrue(player.state.value is SpeechAudioState.Playing)
        assertTrue(fakeSession.isNoisyRegistered)
        assertEquals(1, fakeSession.noisyRegisterCount)

        // Headphone/Bluetooth unplug broadcast arrives while playing -> immediate pause + unregister + abandon focus!
        fakeSession.dispatchBecomingNoisy()
        assertTrue(player.state.value is SpeechAudioState.Paused)
        assertEquals(1, engines.last().pausedCount)
        assertFalse(fakeSession.isNoisyRegistered)
        assertEquals(1, fakeSession.noisyUnregisterCount)
        assertFalse(fakeSession.hasActiveFocus)

        // Subsequent stop + release are safe against double-unregister and double-abandon.
        player.stop()
        player.release()
        assertEquals(1, fakeSession.noisyUnregisterCount)
        assertEquals(1, fakeSession.focusAbandonCount)
    }

    @Test
    fun audioPlayerSweepsStaleTempPlaybackFilesOnInitWithoutDeletingUnrelatedFiles() = runTest {
        val tempDir = tempFolder.newFolder("sweep_tmp")
        val staleWav = File(tempDir, "${AndroidAudioPlayer.TEMP_FILE_PREFIX}old_1.wav").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        val staleMp3 = File(tempDir, "${AndroidAudioPlayer.TEMP_FILE_PREFIX}old_2.mp3").apply {
            writeBytes(byteArrayOf(5, 6, 7, 8))
        }
        val unrelated = File(tempDir, "keep_other_file.wav").apply {
            writeBytes(byteArrayOf(9, 10, 11, 12))
        }

        val engines = mutableListOf<FakeMediaPlayerEngine>()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val player = AndroidAudioPlayer(
            tempDir = tempDir,
            engineFactory = { FakeMediaPlayerEngine().also { engines += it } },
            stateDispatcher = dispatcher,
            ioDispatcher = dispatcher,
            progressPollIntervalMs = 0L,
        )

        assertFalse("Stale memories_play_*.wav should be swept on init", staleWav.exists())
        assertFalse("Stale memories_play_*.mp3 should be swept on init", staleMp3.exists())
        assertTrue("Unrelated files in tempDir must not be deleted", unrelated.exists())

        // New play() uses the memories_play_ prefix and cleans up after stop().
        val clip = SynthesizedAudio(
            audioBytes = PcmWavCodec.wrapPcmAsWav(byteArrayOf(1, 2, 3, 4), 24_000),
            mimeType = "audio/wav",
            sampleRateHz = 24_000,
            voiceNameUsed = "Charon",
            ttsModelUsed = "gemini-3.8-flash-lite-tts",
            voiceSeedUsed = 77,
            isWavEncoded = true,
        )
        assertTrue(player.play("msg-new", clip).isSuccess)
        val createdTemp = File(engines.single().preparedFilePath!!)
        assertTrue(createdTemp.name.startsWith(AndroidAudioPlayer.TEMP_FILE_PREFIX))
        assertTrue(createdTemp.exists())

        player.stop()
        assertFalse(createdTemp.exists())
        player.release()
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

    @Test
    fun voiceRecognizerHoldToSpeakAbsorbsSilenceCutoffsAndEmitsCombinedTranscriptOnRelease() {
        val fakeBackend = FakeSpeechBackend()
        val recognizer = AndroidVoiceRecognizer(
            availabilityChecker = { true },
            hasRecordAudioPermission = { true },
            backendFactory = { fakeBackend },
            runOnMain = { it() },
        )

        recognizer.startListening(localeTag = "en-US", holdToSpeak = true)
        assertEquals(1, fakeBackend.startCount)
        assertEquals(VoiceInputState.Listening, recognizer.state.value)

        // User speaks first clause, then pauses while still holding -> Android fires early onFinalResults
        fakeBackend.registeredCallbacks!!.onPartialResults("In Book IV")
        assertEquals(VoiceInputState.PartialResult("In Book IV"), recognizer.state.value)

        fakeBackend.registeredCallbacks!!.onFinalResults("In Book IV")
        // Still holding: must NOT finalize prematurely; must seamlessly restart backend!
        assertEquals(VoiceInputState.PartialResult("In Book IV"), recognizer.state.value)
        assertEquals(2, fakeBackend.startCount)

        // User thinks silently -> Android fires ERROR_SPEECH_TIMEOUT while still held -> absorbed & restarted!
        fakeBackend.registeredCallbacks!!.onError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        assertEquals(VoiceInputState.PartialResult("In Book IV"), recognizer.state.value)
        assertEquals(3, fakeBackend.startCount)

        // User speaks second clause and releases button
        fakeBackend.registeredCallbacks!!.onPartialResults("what does choridion mean?")
        assertEquals(
            VoiceInputState.PartialResult("In Book IV what does choridion mean?"),
            recognizer.state.value,
        )
        recognizer.stopListening()
        assertEquals(1, fakeBackend.stopCount)

        fakeBackend.registeredCallbacks!!.onFinalResults("what does choridion mean?")
        assertEquals(
            VoiceInputState.FinalResult("In Book IV what does choridion mean?"),
            recognizer.state.value,
        )

        // Second hold session: user releases after silence (ERROR_NO_MATCH after stopListening) -> preserves spoken words!
        recognizer.startListening(localeTag = "en-US", holdToSpeak = true)
        fakeBackend.registeredCallbacks!!.onFinalResults("Tell me about Rashomon")
        assertEquals(VoiceInputState.PartialResult("Tell me about Rashomon"), recognizer.state.value)
        recognizer.stopListening()
        fakeBackend.registeredCallbacks!!.onError(SpeechRecognizer.ERROR_NO_MATCH)
        assertEquals(
            VoiceInputState.FinalResult("Tell me about Rashomon"),
            recognizer.state.value,
        )

        recognizer.release()
    }
}
