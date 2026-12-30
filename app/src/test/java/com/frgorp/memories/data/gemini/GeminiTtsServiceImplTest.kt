package com.frgorp.memories.data.gemini

import com.frgorp.memories.TestFixtures
import com.frgorp.memories.data.audio.PcmWavCodec
import com.frgorp.memories.domain.MemoriesException
import com.frgorp.memories.model.AccentIntensity
import com.frgorp.memories.model.AccentPolicy
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.CuratedCatalog
import com.frgorp.memories.model.GeminiModels
import com.frgorp.memories.model.LanguageCatalog
import com.frgorp.memories.model.ResponseLanguageMode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Base64

class GeminiTtsServiceImplTest {

    private lateinit var server: MockWebServer
    private val json = Json { ignoreUnknownKeys = true }
    private val capturedLogs = mutableListOf<String>()

    private val testLogger = GeminiLogger { level, tag, message ->
        capturedLogs += "[$level/$tag] $message"
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        capturedLogs.clear()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun createService(
        maxRetries: Int = 0,
        nowEpochMs: Long = 1_750_000_000_000L,
    ): GeminiTtsServiceImpl = GeminiTtsServiceImpl(
        httpClient = OkHttpClient(),
        baseUrl = server.url("/v1beta").toString().trimEnd('/'),
        maxRetries = maxRetries,
        initialRetryDelayMs = 1L,
        delayFn = {},
        clockEpochMs = { nowEpochMs },
        logger = testLogger,
    )

    private fun enqueuePcmAudioResponse(
        pcmBytes: ByteArray = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06),
        mimeType: String = "audio/L16;codec=pcm;rate=24000",
    ) {
        val b64 = Base64.getEncoder().encodeToString(pcmBytes)
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "candidates": [
                    {
                      "content": {
                        "parts": [
                          {
                            "inlineData": {
                              "mimeType": "$mimeType",
                              "data": "$b64"
                            }
                          }
                        ]
                      }
                    }
                  ]
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun gemini38TtsSendsExactSpeechMetadataStyleSeedAndWraps24kPcmToWav() = runTest {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val profile = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = marcus,
            conversationId = "conv-tts-38",
            settings = AppSettings(
                ttsModel = GeminiModels.DEFAULT_TTS_MODEL,
                accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
                accentIntensity = AccentIntensity.MODERATE,
            ),
        )
        val rawPcm = byteArrayOf(10, 20, 30, 40, 50, 60, 70, 80)
        enqueuePcmAudioResponse(pcmBytes = rawPcm, mimeType = "audio/L16;codec=pcm;rate=24000")

        val apiKey = "AIzaSyTTS_SECRET_KEY_1111"
        val result = createService().synthesizeSpeech(
            text = "**Look inward** [Book IV] <short pause> and be still.",
            voiceProfile = profile,
            apiKey = apiKey,
        )

        assertTrue(result.isSuccess)
        val audio = result.getOrThrow()
        assertTrue(audio.isWavEncoded)
        assertEquals("audio/wav", audio.mimeType)
        assertEquals(24_000, audio.sampleRateHz)
        assertEquals("Charon", audio.voiceNameUsed)
        assertEquals(GeminiModels.DEFAULT_TTS_MODEL, audio.ttsModelUsed)
        assertEquals(profile.voiceSeed, audio.voiceSeedUsed)
        assertEquals(PcmWavCodec.WAV_HEADER_SIZE_BYTES + rawPcm.size, audio.audioBytes.size)
        assertTrue(PcmWavCodec.isWavHeader(audio.audioBytes))

        val req = server.takeRequest()
        assertEquals(
            "/v1beta/models/${GeminiModels.DEFAULT_TTS_MODEL}:generateContent?key=$apiKey",
            req.path,
        )
        val body = json.parseToJsonElement(req.body.readUtf8()).jsonObject
        val content0 = body["contents"]!!.jsonArray[0].jsonObject
        assertEquals("user", content0["role"]!!.jsonPrimitive.content)
        val part0 = content0["parts"]!!.jsonArray[0].jsonObject

        // Spoken text is clean verbatim prose without markdown/citations and NEVER contains the style directive.
        val sentText = part0["text"]!!.jsonPrimitive.content
        assertEquals("Look inward <short pause> and be still.", sentText)
        val style = part0["speechMetadata"]!!.jsonObject["style"]!!.jsonPrimitive.content
        assertTrue(style.contains("Mediterranean", ignoreCase = true))
        assertFalse(sentText.contains("Mediterranean", ignoreCase = true))

        val genConfig = body["generationConfig"]!!.jsonObject
        assertEquals(profile.voiceSeed, genConfig["seed"]!!.jsonPrimitive.int)
        assertEquals(
            listOf("AUDIO"),
            genConfig["responseModalities"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
        val speechConfig = genConfig["speechConfig"]!!.jsonObject
        assertEquals("en-US", speechConfig["languageCode"]!!.jsonPrimitive.content)
        assertEquals(
            "Charon",
            speechConfig["voiceConfig"]!!.jsonObject["prebuiltVoiceConfig"]!!
                .jsonObject["voiceName"]!!.jsonPrimitive.content,
        )
        assertTrue(capturedLogs.none { it.contains(apiKey) })
    }

    @Test
    fun maintainsStrictVoiceConsistencyAcrossMultipleTurns() = runTest {
        val kurosawa = TestFixtures.findById("akira-kurosawa")!!
        val locked = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = kurosawa,
            conversationId = "conv-kurosawa-steady",
            settings = AppSettings(
                accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
                accentIntensity = AccentIntensity.MODERATE,
            ),
        )
        val service = createService()

        repeat(3) { enqueuePcmAudioResponse() }

        val turns = listOf(
            "First, look at how the rain pours at Rashomon gate.",
            "Second, observe the sunlight flickering through the forest.",
            "Third, remember that truth shifts in each speaker's ego.",
        )

        val observedVoiceNames = mutableSetOf<String>()
        val observedSeeds = mutableSetOf<Int>()
        val observedStyles = mutableSetOf<String>()
        val observedLangs = mutableSetOf<String>()

        for (turnText in turns) {
            val res = service.synthesizeSpeech(turnText, locked, "AIzaSyCONSISTENT_KEY")
            assertTrue(res.isSuccess)
            val reqBody = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
            val part0 = reqBody["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray[0].jsonObject
            val genConfig = reqBody["generationConfig"]!!.jsonObject
            val speechConfig = genConfig["speechConfig"]!!.jsonObject

            observedStyles += part0["speechMetadata"]!!.jsonObject["style"]!!.jsonPrimitive.content
            observedSeeds += genConfig["seed"]!!.jsonPrimitive.int
            observedLangs += speechConfig["languageCode"]!!.jsonPrimitive.content
            observedVoiceNames += speechConfig["voiceConfig"]!!.jsonObject["prebuiltVoiceConfig"]!!
                .jsonObject["voiceName"]!!.jsonPrimitive.content
        }

        assertEquals(1, observedVoiceNames.size)
        assertEquals(1, observedSeeds.size)
        assertEquals(1, observedStyles.size)
        assertEquals(1, observedLangs.size)
    }

    @Test
    fun neutralPolicyAndOffIntensitySuppressRegionalAccentColoringAndSkipVoiceDesign() = runTest {
        val tarkovsky = TestFixtures.findById("andrei-tarkovsky")!!
        val service = createService()

        val neutralProfile = tarkovsky.defaultVoiceProfile.copy(
            accentPolicy = AccentPolicy.NEUTRAL,
            accentIntensity = AccentIntensity.MODERATE,
            designedVoiceId = "voice_should_be_ignored_when_neutral",
        )
        val offProfile = tarkovsky.defaultVoiceProfile.copy(
            accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
            accentIntensity = AccentIntensity.OFF,
        )

        val neutralStyle = service.buildStyleDirective(neutralProfile)
        val offStyle = service.buildStyleDirective(offProfile)

        assertTrue(neutralStyle.contains("no regional accent coloring", ignoreCase = true))
        assertFalse(neutralStyle.contains("Russian", ignoreCase = true))
        assertTrue(offStyle.contains("no regional accent coloring", ignoreCase = true))
        assertFalse(offStyle.contains("Russian", ignoreCase = true))

        // Deterministic across repeated invocations.
        assertEquals(neutralStyle, service.buildStyleDirective(neutralProfile))

        // Prompted voice design is cleanly rejected with 0 network calls.
        assertTrue(service.designPromptedVoice(tarkovsky, neutralProfile, "AIzaSyKEY").isFailure)
        assertTrue(service.designPromptedVoice(tarkovsky, offProfile, "AIzaSyKEY").isFailure)
        assertTrue(service.designPromptedVoice(tarkovsky, tarkovsky.defaultVoiceProfile, "  ").exceptionOrNull() is MemoriesException.MissingApiKey)
        assertEquals(0, server.requestCount)

        // Synthesis under NEUTRAL falls back to prebuilt voice rather than designed voice.
        enqueuePcmAudioResponse()
        val synth = service.synthesizeSpeech("Time is sculpted in rhythm.", neutralProfile, "AIzaSyKEY")
        assertTrue(synth.isSuccess)
        assertEquals(tarkovsky.defaultVoiceProfile.prebuiltVoiceName, synth.getOrThrow().voiceNameUsed)
    }

    @Test
    fun legacyNon38TtsOmitsSpeechMetadataAndSeedPrependsStyleAndMapsDesignedVoiceToPrebuilt() = runTest {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val legacyProfile = marcus.defaultVoiceProfile.copy(
            ttsModel = "gemini-2.5-flash-preview-tts",
            designedVoiceId = "voice_designed_38_only",
            designedVoiceExpiresAtIso = "2099-01-01T00:00:00Z",
        )
        enqueuePcmAudioResponse()

        val result = createService().synthesizeSpeech(
            text = "What stands in the way becomes the way.",
            voiceProfile = legacyProfile,
            apiKey = "AIzaSyLEGACY_KEY",
        )

        assertTrue(result.isSuccess)
        val audio = result.getOrThrow()
        assertEquals("Charon", audio.voiceNameUsed)
        assertEquals("gemini-2.5-flash-preview-tts", audio.ttsModelUsed)

        val reqBody = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        val part0 = reqBody["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray[0].jsonObject
        val genConfig = reqBody["generationConfig"]!!.jsonObject

        assertNull(part0["speechMetadata"])
        assertNull(genConfig["seed"])
        val combinedText = part0["text"]!!.jsonPrimitive.content
        assertTrue(combinedText.contains("Mediterranean", ignoreCase = true))
        assertTrue(combinedText.endsWith("\nWhat stands in the way becomes the way."))
        assertEquals(
            "Charon",
            genConfig["speechConfig"]!!.jsonObject["voiceConfig"]!!
                .jsonObject["prebuiltVoiceConfig"]!!.jsonObject["voiceName"]!!.jsonPrimitive.content,
        )
    }

    @Test
    fun designedVoiceEndpointWorksAndFallsBackToPrebuiltOn400Or404() = runTest {
        val austen = TestFixtures.findById("jane-austen")!!
        val profile = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = austen,
            conversationId = "conv-austen-1",
            settings = AppSettings(
                accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
                accentIntensity = AccentIntensity.MODERATE,
            ),
        )
        val service = createService()

        // 1. POST /v1beta/voices creates a prompted voice.
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"id":"voice_austen_42","expire_time":"2099-01-01T00:00:00Z"}""",
            ),
        )
        val designRes = service.designPromptedVoice(austen, profile, "AIzaSyDESIGN_KEY")
        assertTrue(designRes.isSuccess)
        val designed = designRes.getOrThrow()
        assertEquals("voice_austen_42", designed.voiceId)
        assertEquals("2099-01-01T00:00:00Z", designed.expiresAtIso)

        val designReq = server.takeRequest()
        assertEquals("/v1beta/voices?key=AIzaSyDESIGN_KEY", designReq.path)
        val designBody = json.parseToJsonElement(designReq.body.readUtf8()).jsonObject
        assertEquals("true", designBody["store"]!!.jsonPrimitive.content)
        val voiceObj = designBody["voice"]!!.jsonObject
        assertEquals(GeminiModels.STUDIO_TTS_MODEL, voiceObj["model"]!!.jsonPrimitive.content)
        assertEquals("prompted", voiceObj["type"]!!.jsonPrimitive.content)
        assertEquals("female", voiceObj["gender"]!!.jsonPrimitive.content)
        assertEquals("en-GB", voiceObj["language_code"]!!.jsonPrimitive.content)
        assertTrue(voiceObj["prompted"]!!.jsonObject["input"]!!.jsonPrimitive.content.isNotBlank())

        // 2. When synthesis with designedVoiceId gets 404 (expired/unknown voice), auto-retry once with prebuiltVoiceName.
        val profileWithDesigned = profile.copy(
            designedVoiceId = designed.voiceId,
            designedVoiceExpiresAtIso = designed.expiresAtIso,
        )
        server.enqueue(
            MockResponse().setResponseCode(404).setBody(
                """{"error":{"code":404,"message":"Voice voice_austen_42 not found"}}""",
            ),
        )
        val wavBytes = PcmWavCodec.wrapPcm16MonoAsWav(byteArrayOf(1, 2, 3, 4), 24_000)
        enqueuePcmAudioResponse(pcmBytes = wavBytes, mimeType = "audio/wav")

        val synthRes = service.synthesizeSpeech(
            text = "It is a truth universally acknowledged.",
            voiceProfile = profileWithDesigned,
            apiKey = "AIzaSyDESIGN_KEY",
        )
        assertTrue(synthRes.isSuccess)
        val synthAudio = synthRes.getOrThrow()
        assertEquals("Gacrux", synthAudio.voiceNameUsed)
        assertArrayEquals(wavBytes, synthAudio.audioBytes)

        val firstAttemptBody = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        val secondAttemptBody = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals(
            "voice_austen_42",
            firstAttemptBody["generationConfig"]!!.jsonObject["speechConfig"]!!
                .jsonObject["voiceConfig"]!!.jsonObject["prebuiltVoiceConfig"]!!
                .jsonObject["voiceName"]!!.jsonPrimitive.content,
        )
        assertEquals(
            "Gacrux",
            secondAttemptBody["generationConfig"]!!.jsonObject["speechConfig"]!!
                .jsonObject["voiceConfig"]!!.jsonObject["prebuiltVoiceConfig"]!!
                .jsonObject["voiceName"]!!.jsonPrimitive.content,
        )
        assertEquals(
            profile.voiceSeed,
            secondAttemptBody["generationConfig"]!!.jsonObject["seed"]!!.jsonPrimitive.int,
        )
    }

    @Test
    fun failsOverFromFlashLiteTtsToFlashTtsPreservingLockedVoiceAndSeed() = runTest {
        val hitchcock = TestFixtures.findById("alfred-hitchcock")!!
        val locked = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = hitchcock,
            conversationId = "conv-vertigo-failover",
            settings = AppSettings(ttsModel = GeminiModels.DEFAULT_TTS_MODEL),
        )

        server.enqueue(
            MockResponse().setResponseCode(503).setBody(
                """{"error":{"code":503,"message":"Service temporarily unavailable"}}""",
            ),
        )
        enqueuePcmAudioResponse()

        val result = createService(maxRetries = 0).synthesizeSpeech(
            text = "Suspense is created by sharing information with the audience.",
            voiceProfile = locked,
            apiKey = "AIzaSyFAILOVER_KEY",
        )

        assertTrue(result.isSuccess)
        val audio = result.getOrThrow()
        assertEquals(GeminiModels.STUDIO_TTS_MODEL, audio.ttsModelUsed)
        assertEquals(locked.prebuiltVoiceName, audio.voiceNameUsed)
        assertEquals(locked.voiceSeed, audio.voiceSeedUsed)

        val req1 = server.takeRequest()
        val req2 = server.takeRequest()
        assertTrue(req1.path!!.contains(GeminiModels.DEFAULT_TTS_MODEL))
        assertTrue(req2.path!!.contains(GeminiModels.STUDIO_TTS_MODEL))

        val body2 = json.parseToJsonElement(req2.body.readUtf8()).jsonObject
        assertEquals(locked.voiceSeed, body2["generationConfig"]!!.jsonObject["seed"]!!.jsonPrimitive.int)
        assertEquals(
            locked.prebuiltVoiceName,
            body2["generationConfig"]!!.jsonObject["speechConfig"]!!
                .jsonObject["voiceConfig"]!!.jsonObject["prebuiltVoiceConfig"]!!
                .jsonObject["voiceName"]!!.jsonPrimitive.content,
        )
    }

    @Test
    fun designedVoice400FallbackAndExpiredDesignedVoiceUseLockedPrebuiltVoice() = runTest {
        val bergman = TestFixtures.findById("ingmar-bergman")!!
        val baseProfile = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = bergman,
            conversationId = "conv-bergman-1",
            settings = AppSettings(
                accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
                accentIntensity = AccentIntensity.EXPRESSIVE,
            ),
        )

        // 1. Active designed voice returns HTTP 400 -> auto-retries once with locked prebuilt voice.
        val activeDesigned = baseProfile.copy(
            designedVoiceId = "voice_bergman_bad_400",
            designedVoiceExpiresAtIso = "2099-01-01T00:00:00Z",
        )
        val secretKey = "AIzaSyTTS_400_KEY_999"
        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                """{"error":{"code":400,"message":"Invalid voice voice_bergman_bad_400 for key $secretKey"}}""",
            ),
        )
        enqueuePcmAudioResponse()

        val fallbackRes = createService().synthesizeSpeech("Silence speaks louder than explanation.", activeDesigned, secretKey)
        assertTrue(fallbackRes.isSuccess)
        assertEquals(baseProfile.prebuiltVoiceName, fallbackRes.getOrThrow().voiceNameUsed)
        assertEquals(2, server.requestCount)
        assertTrue(capturedLogs.none { it.contains(secretKey) })

        // 2. Expired designed voice skips calling with designedVoiceId immediately and uses prebuiltVoiceName.
        val expiredDesigned = baseProfile.copy(
            designedVoiceId = "voice_bergman_expired",
            designedVoiceExpiresAtIso = "2020-01-01T00:00:00Z",
        )
        enqueuePcmAudioResponse()
        val expiredRes = createService().synthesizeSpeech("Look closely at the face.", expiredDesigned, secretKey)
        assertTrue(expiredRes.isSuccess)
        assertEquals(baseProfile.prebuiltVoiceName, expiredRes.getOrThrow().voiceNameUsed)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun styleDirectivesAreDeterministicAndDistinctAcrossAccentIntensities() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val service = createService()

        val subtle = marcus.defaultVoiceProfile.copy(
            accentPolicy = AccentPolicy.SUBTLE_HINT,
            accentIntensity = AccentIntensity.SUBTLE,
        )
        val moderate = marcus.defaultVoiceProfile.copy(
            accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
            accentIntensity = AccentIntensity.MODERATE,
        )
        val expressive = marcus.defaultVoiceProfile.copy(
            accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
            accentIntensity = AccentIntensity.EXPRESSIVE,
        )

        val dSubtle = service.buildStyleDirective(subtle)
        val dModerate = service.buildStyleDirective(moderate)
        val dExpressive = service.buildStyleDirective(expressive)

        assertEquals(dSubtle, service.buildStyleDirective(subtle))
        assertEquals(dModerate, service.buildStyleDirective(moderate))
        assertEquals(dExpressive, service.buildStyleDirective(expressive))

        assertTrue(dSubtle.contains("subtle", ignoreCase = true))
        assertTrue(dModerate.contains("dignified", ignoreCase = true))
        assertTrue(dExpressive.contains("never caricature", ignoreCase = true))
        assertFalse(dSubtle == dExpressive)
    }

    @Test
    fun failsOverFromFlashLiteTtsToFlashTtsOn429RateLimitPreservingVoiceAndSeed() = runTest {
        val nolan = TestFixtures.findById("christopher-nolan")!!
        val locked = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = nolan,
            conversationId = "conv-memento-429",
            settings = AppSettings(ttsModel = GeminiModels.DEFAULT_TTS_MODEL),
        )

        server.enqueue(
            MockResponse().setResponseCode(429).setBody(
                """{"error":{"code":429,"message":"Rate limit reached on flash-lite-tts"}}""",
            ),
        )
        enqueuePcmAudioResponse()

        val result = createService(maxRetries = 0).synthesizeSpeech(
            text = "Structure is how we put the audience inside Leonard's subjective state.",
            voiceProfile = locked,
            apiKey = "AIzaSyTTS_429_FAILOVER",
        )

        assertTrue(result.isSuccess)
        val audio = result.getOrThrow()
        assertEquals(GeminiModels.STUDIO_TTS_MODEL, audio.ttsModelUsed)
        assertEquals(locked.prebuiltVoiceName, audio.voiceNameUsed)
        assertEquals(locked.voiceSeed, audio.voiceSeedUsed)

        val req1 = server.takeRequest()
        val req2 = server.takeRequest()
        assertTrue(req1.path!!.contains(GeminiModels.DEFAULT_TTS_MODEL))
        assertTrue(req2.path!!.contains(GeminiModels.STUDIO_TTS_MODEL))
        val body2 = json.parseToJsonElement(req2.body.readUtf8()).jsonObject
        assertEquals(locked.voiceSeed, body2["generationConfig"]!!.jsonObject["seed"]!!.jsonPrimitive.int)
    }

    @Test
    fun legacyNon38TtsRetriesOnceWithoutLanguageCodeOnHttp400() = runTest {
        val austen = TestFixtures.findById("jane-austen")!!
        val legacyProfile = austen.defaultVoiceProfile.copy(
            ttsModel = "gemini-2.5-flash-preview-tts",
            languageCode = "en-GB",
        )

        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                """{"error":{"code":400,"message":"speechConfig.languageCode is not supported for this model"}}""",
            ),
        )
        enqueuePcmAudioResponse()

        val result = createService(maxRetries = 0).synthesizeSpeech(
            text = "Vanity and pride are different things.",
            voiceProfile = legacyProfile,
            apiKey = "AIzaSyLEGACY_LANG_KEY",
        )

        assertTrue(result.isSuccess)
        assertEquals("Gacrux", result.getOrThrow().voiceNameUsed)

        val req1Body = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        val req2Body = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject

        assertNotNull(req1Body["generationConfig"]!!.jsonObject["speechConfig"]!!.jsonObject["languageCode"])
        assertNull(req2Body["generationConfig"]!!.jsonObject["speechConfig"]!!.jsonObject["languageCode"])
        assertEquals(
            "Gacrux",
            req2Body["generationConfig"]!!.jsonObject["speechConfig"]!!
                .jsonObject["voiceConfig"]!!.jsonObject["prebuiltVoiceConfig"]!!
                .jsonObject["voiceName"]!!.jsonPrimitive.content,
        )
    }

    @Test
    fun multilingualTtsPreservesLockedVoiceAndSeedAcrossEnglishExplanationAndNativeMandarin() = runTest {
        val luXun = TestFixtures.findById("lu-xun")!!
        val ahQ = luXun.defaultWorks.single()
        val lockedVoice = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = luXun,
            conversationId = "conv-luxun-tts",
            settings = AppSettings(
                ttsModel = GeminiModels.DEFAULT_TTS_MODEL,
                accentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
                accentIntensity = AccentIntensity.MODERATE,
            ),
        )
        val service = createService()

        // 1. Cross-language English explanation: keeps en-US, locked Sadaltager + seed, and dignified Mandarin-in-English accent directive
        val englishExplanation = LanguageCatalog.resolveResponseLanguage(
            work = ahQ,
            creator = luXun,
            settings = AppSettings(
                defaultResponseLanguageMode = ResponseLanguageMode.EXPLANATION_LANGUAGE,
                preferredExplanationLanguageCode = "en-US",
            ),
        )
        enqueuePcmAudioResponse()
        val enRes = service.synthesizeSpeech(
            text = "Look closely at the Preface to Call to Arms.",
            voiceProfile = lockedVoice,
            apiKey = "AIzaSyMULTILANG_TTS_KEY",
            resolvedLanguage = englishExplanation,
        )
        assertTrue(enRes.isSuccess)
        val enReqBody = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        val enStyle = enReqBody["contents"]!!.jsonArray[0].jsonObject["parts"]!!
            .jsonArray[0].jsonObject["speechMetadata"]!!.jsonObject["style"]!!.jsonPrimitive.content
        val enGen = enReqBody["generationConfig"]!!.jsonObject
        val enSpeech = enGen["speechConfig"]!!.jsonObject
        assertEquals("en-US", enSpeech["languageCode"]!!.jsonPrimitive.content)
        assertEquals(lockedVoice.prebuiltVoiceName, enSpeech["voiceConfig"]!!.jsonObject["prebuiltVoiceConfig"]!!.jsonObject["voiceName"]!!.jsonPrimitive.content)
        assertEquals(lockedVoice.voiceSeed, enGen["seed"]!!.jsonPrimitive.int)
        assertTrue(enStyle.contains("Mandarin", ignoreCase = true))
        assertTrue(enStyle.contains("English", ignoreCase = true))

        // 2. Native Mandarin Chinese: switches speechConfig.languageCode to zh-CN while locking EXACT same voice & seed,
        // and uses natural native Mandarin cadence WITHOUT injecting an English foreign-accent directive!
        val nativeMandarin = LanguageCatalog.resolveResponseLanguage(
            work = ahQ,
            creator = luXun,
            settings = AppSettings(defaultResponseLanguageMode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE),
        )
        enqueuePcmAudioResponse()
        val zhRes = service.synthesizeSpeech(
            text = "在《呐喊》自序里，我谈到铁屋子里的沉睡与呐喊。",
            voiceProfile = lockedVoice,
            apiKey = "AIzaSyMULTILANG_TTS_KEY",
            resolvedLanguage = nativeMandarin,
        )
        assertTrue(zhRes.isSuccess)
        val zhAudio = zhRes.getOrThrow()
        assertEquals(lockedVoice.prebuiltVoiceName, zhAudio.voiceNameUsed)
        assertEquals(lockedVoice.voiceSeed, zhAudio.voiceSeedUsed)

        val zhReqBody = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        val zhPart0 = zhReqBody["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray[0].jsonObject
        assertEquals("在《呐喊》自序里，我谈到铁屋子里的沉睡与呐喊。", zhPart0["text"]!!.jsonPrimitive.content)
        val zhStyle = zhPart0["speechMetadata"]!!.jsonObject["style"]!!.jsonPrimitive.content
        val zhGen = zhReqBody["generationConfig"]!!.jsonObject
        val zhSpeech = zhGen["speechConfig"]!!.jsonObject

        assertEquals("zh-CN", zhSpeech["languageCode"]!!.jsonPrimitive.content)
        assertEquals(
            lockedVoice.prebuiltVoiceName,
            zhSpeech["voiceConfig"]!!.jsonObject["prebuiltVoiceConfig"]!!.jsonObject["voiceName"]!!.jsonPrimitive.content,
        )
        assertEquals(lockedVoice.voiceSeed, zhGen["seed"]!!.jsonPrimitive.int)
        assertTrue(zhStyle.contains("Mandarin Chinese (zh-CN)"))
        assertTrue(zhStyle.contains("native cadence", ignoreCase = true))
        assertFalse(
            "Native Mandarin speech must NOT inject a foreign-accent-in-English directive: $zhStyle",
            zhStyle.contains("English", ignoreCase = true),
        )
    }

    @Test
    fun designedVoiceFallsBackToLockedPrebuiltVoiceWhenTurnLanguageDiffersFromDesignedLanguage() = runTest {
        val luXun = TestFixtures.findById("lu-xun")!!
        val ahQ = luXun.defaultWorks.single()
        val designedProfile = CuratedCatalog.resolveVoiceProfileForConversation(
            creator = luXun,
            conversationId = "conv-luxun-designed",
            settings = AppSettings(ttsModel = GeminiModels.DEFAULT_TTS_MODEL),
        ).copy(
            languageCode = "en-US",
            designedVoiceId = "voice_luxun_designed_en",
            designedVoiceExpiresAtIso = "2099-01-01T00:00:00Z",
        )
        val service = createService()

        // Turn 1: English explanation matches designedVoiceId language (en-US) -> uses designedVoiceId
        val englishLang = LanguageCatalog.resolveResponseLanguage(
            work = ahQ,
            creator = luXun,
            settings = AppSettings(defaultResponseLanguageMode = ResponseLanguageMode.EXPLANATION_LANGUAGE),
        )
        enqueuePcmAudioResponse()
        val enRes = service.synthesizeSpeech("Iron house metaphor.", designedProfile, "AIzaSyDESIGN_LANG", englishLang)
        assertTrue(enRes.isSuccess)
        assertEquals("voice_luxun_designed_en", enRes.getOrThrow().voiceNameUsed)
        val req1Speech = json.parseToJsonElement(server.takeRequest().body.readUtf8())
            .jsonObject["generationConfig"]!!.jsonObject["speechConfig"]!!.jsonObject
        assertEquals("en-US", req1Speech["languageCode"]!!.jsonPrimitive.content)
        assertEquals(
            "voice_luxun_designed_en",
            req1Speech["voiceConfig"]!!.jsonObject["prebuiltVoiceConfig"]!!.jsonObject["voiceName"]!!.jsonPrimitive.content,
        )

        // Turn 2: Native Mandarin (zh-CN) differs from designed language (en-US) -> safely falls back
        // to locked prebuiltVoiceName (Sadaltager) with identical voiceSeed rather than risking 400!
        val mandarinLang = LanguageCatalog.resolveResponseLanguage(
            work = ahQ,
            creator = luXun,
            settings = AppSettings(defaultResponseLanguageMode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE),
        )
        enqueuePcmAudioResponse()
        val zhRes = service.synthesizeSpeech("铁屋子里的沉睡。", designedProfile, "AIzaSyDESIGN_LANG", mandarinLang)
        assertTrue(zhRes.isSuccess)
        assertEquals(designedProfile.prebuiltVoiceName, zhRes.getOrThrow().voiceNameUsed)
        assertEquals(designedProfile.voiceSeed, zhRes.getOrThrow().voiceSeedUsed)
        val req2Gen = json.parseToJsonElement(server.takeRequest().body.readUtf8())
            .jsonObject["generationConfig"]!!.jsonObject
        val req2Speech = req2Gen["speechConfig"]!!.jsonObject
        assertEquals("zh-CN", req2Speech["languageCode"]!!.jsonPrimitive.content)
        assertEquals(
            designedProfile.prebuiltVoiceName,
            req2Speech["voiceConfig"]!!.jsonObject["prebuiltVoiceConfig"]!!.jsonObject["voiceName"]!!.jsonPrimitive.content,
        )
        assertEquals(designedProfile.voiceSeed, req2Gen["seed"]!!.jsonPrimitive.int)
    }

    @Test
    fun britishCreatorPreservesEnGbInEnglishAndSwitchesToZhCnForMandarinExplanation() = runTest {
        val austen = TestFixtures.findById("jane-austen")!!
        val pride = austen.defaultWorks.first()
        val locked = CuratedCatalog.resolveVoiceProfileForConversation(austen, "conv-austen-lang", AppSettings())
        val service = createService()

        // English explanation preserves Jane Austen's en-GB profile
        val enResolved = LanguageCatalog.resolveResponseLanguage(
            work = pride,
            creator = austen,
            settings = AppSettings(preferredExplanationLanguageCode = "en-US"),
        )
        enqueuePcmAudioResponse()
        service.synthesizeSpeech("First impressions often deceive.", locked, "AIzaSyAUSTEN", enResolved)
        val req1Lang = json.parseToJsonElement(server.takeRequest().body.readUtf8())
            .jsonObject["generationConfig"]!!.jsonObject["speechConfig"]!!.jsonObject["languageCode"]!!.jsonPrimitive.content
        assertEquals("en-GB", req1Lang)

        // Mandarin explanation switches speechConfig.languageCode to zh-CN while locking Gacrux + seed
        val zhResolved = LanguageCatalog.resolveResponseLanguage(
            work = pride,
            creator = austen,
            settings = AppSettings(preferredExplanationLanguageCode = "zh-CN"),
        )
        enqueuePcmAudioResponse()
        val zhRes = service.synthesizeSpeech("第一印象常常令人误解。", locked, "AIzaSyAUSTEN", zhResolved)
        assertTrue(zhRes.isSuccess)
        val req2Gen = json.parseToJsonElement(server.takeRequest().body.readUtf8())
            .jsonObject["generationConfig"]!!.jsonObject
        assertEquals("zh-CN", req2Gen["speechConfig"]!!.jsonObject["languageCode"]!!.jsonPrimitive.content)
        assertEquals(
            "Gacrux",
            req2Gen["speechConfig"]!!.jsonObject["voiceConfig"]!!.jsonObject["prebuiltVoiceConfig"]!!.jsonObject["voiceName"]!!.jsonPrimitive.content,
        )
        assertEquals(locked.voiceSeed, req2Gen["seed"]!!.jsonPrimitive.int)
    }
}
