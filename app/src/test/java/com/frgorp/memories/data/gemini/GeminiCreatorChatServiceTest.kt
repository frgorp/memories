package com.frgorp.memories.data.gemini

import com.frgorp.memories.domain.MemoriesException
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.ChatMessage
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CuratedCatalog
import com.frgorp.memories.model.GeminiModels
import com.frgorp.memories.model.LanguageCatalog
import com.frgorp.memories.model.MessageRole
import com.frgorp.memories.model.PrimarySourceType
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.WorkType
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeminiCreatorChatServiceTest {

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

    private fun createService(maxRetries: Int = 2): GeminiCreatorChatService =
        GeminiCreatorChatService(
            httpClient = OkHttpClient(),
            baseUrl = server.url("/v1beta").toString().trimEnd('/'),
            maxRetries = maxRetries,
            initialRetryDelayMs = 1L,
            delayFn = { /* instant in unit tests */ },
            logger = testLogger,
        )

    private fun sampleBookConversation(messages: List<ChatMessage> = emptyList()): Conversation {
        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        val work = marcus.defaultWorks.first()
        val voice = CuratedCatalog.resolveVoiceProfileForConversation(marcus, "conv-book-1", AppSettings())
        return Conversation(
            id = "conv-book-1",
            title = "Marcus Aurelius — Meditations",
            creator = marcus,
            work = work,
            lockedVoiceProfile = voice,
            messages = messages,
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_000_000L,
            updatedAtIso = "2026-12-29T23:00:00Z",
        )
    }

    private fun sampleMovieConversation(messages: List<ChatMessage> = emptyList()): Conversation {
        val kurosawa = CuratedCatalog.findById("akira-kurosawa")!!
        val work = kurosawa.defaultWorks.first()
        val voice = CuratedCatalog.resolveVoiceProfileForConversation(kurosawa, "conv-movie-1", AppSettings())
        return Conversation(
            id = "conv-movie-1",
            title = "Akira Kurosawa — Rashomon",
            creator = kurosawa,
            work = work,
            lockedVoiceProfile = voice,
            messages = messages,
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_000_000L,
            updatedAtIso = "2026-12-29T23:00:00Z",
        )
    }

    @Test
    fun sendsStructuredSchemaMultiTurnHistoryAndParsesBookReply() = runTest {
        val structuredJsonText = """
            {
              "replyText": "Retreat into the ruling center within; no external turmoil can touch what you do not assent to.",
              "spokenText": "Retreat into the ruling center within. No external turmoil can touch what you do not assent to.",
              "citations": [
                {
                  "sourceTitle": "Meditations",
                  "sectionOrMoment": "Book IV, §3",
                  "relevanceNote": "Describes retiring briefly into one's own mind to renew steadiness.",
                  "sourceType": "BOOK_PASSAGE"
                }
              ],
              "extrapolationNote": "Applied directly from Book IV principles to the reader's modern stress."
            }
        """.trimIndent()

        val geminiEnvelope = """
            {
              "candidates": [
                {
                  "content": {
                    "role": "model",
                    "parts": [{ "text": ${JsonPrimitive(structuredJsonText)} }]
                  }
                }
              ]
            }
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(geminiEnvelope))

        val priorHistory = listOf(
            ChatMessage(
                id = "u1",
                role = MessageRole.USER,
                text = "Why did you write Meditations in Greek?",
                createdAtEpochMs = 1_000L,
            ),
            ChatMessage(
                id = "c1",
                role = MessageRole.CREATOR,
                text = "Greek was the natural tongue of philosophy for private examination.",
                createdAtEpochMs = 2_000L,
            ),
        )
        val pinned = ContextReference(
            workType = WorkType.BOOK,
            workTitle = "Meditations",
            sectionOrScene = "Book IV, §3",
            pageOrTimestamp = "p. 42",
            excerptOrPlotline = "Retreat into this little territory of your own.",
        )

        val apiKey = "AIzaSyTEST_CHAT_KEY_123456"
        val result = createService().generateCreatorReply(
            conversation = sampleBookConversation(priorHistory),
            userMessage = "How do I return inward amidst noise?",
            contextReference = pinned,
            apiKey = apiKey,
            chatModel = GeminiModels.DEFAULT_CHAT_MODEL,
            strictPrimarySourceMode = true,
        )

        assertTrue(result.isSuccess)
        val reply = result.getOrThrow()
        assertEquals(
            "Retreat into the ruling center within; no external turmoil can touch what you do not assent to.",
            reply.replyText,
        )
        assertEquals(1, reply.citations.size)
        assertEquals("Meditations", reply.citations[0].workTitle)
        assertEquals("Book IV, §3", reply.citations[0].location)
        assertEquals(PrimarySourceType.BOOK_PASSAGE, reply.citations[0].sourceType)
        assertEquals(
            "Applied directly from Book IV principles to the reader's modern stress.",
            reply.reasoningNote,
        )
        assertEquals(GeminiModels.DEFAULT_CHAT_MODEL, reply.modelUsed)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals(
            "/v1beta/models/${GeminiModels.DEFAULT_CHAT_MODEL}:generateContent?key=$apiKey",
            recorded.path,
        )

        val sentJson = json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        val systemText = sentJson["systemInstruction"]!!.jsonObject["parts"]!!
            .jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(systemText.contains("Marcus Aurelius"))
        assertTrue(systemText.contains("Reddit"))

        val contents = sentJson["contents"]!!.jsonArray
        assertEquals(3, contents.size)
        assertEquals("user", contents[0].jsonObject["role"]!!.jsonPrimitive.content)
        assertEquals("model", contents[1].jsonObject["role"]!!.jsonPrimitive.content)
        assertEquals("user", contents[2].jsonObject["role"]!!.jsonPrimitive.content)
        val latestUserText = contents[2].jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(latestUserText.contains("[Pinned Book Passage]"))
        assertTrue(latestUserText.contains("Book IV, §3"))
        assertTrue(latestUserText.contains("How do I return inward amidst noise?"))

        val genConfig = sentJson["generationConfig"]!!.jsonObject
        assertEquals("application/json", genConfig["responseMimeType"]!!.jsonPrimitive.content)
        val schemaProps = genConfig["responseSchema"]!!.jsonObject["properties"]!!.jsonObject
        assertNotNull(schemaProps["replyText"])
        assertNotNull(schemaProps["spokenText"])
        assertNotNull(schemaProps["citations"])
        assertNotNull(schemaProps["extrapolationNote"])

        // Zero API key leakage in logs.
        assertTrue(capturedLogs.none { it.contains(apiKey) })
    }

    @Test
    fun avoidsDuplicatingUserMessageWhenAlreadyAppendedToConversationHistory() = runTest {
        val structured = """{"replyText":"Watch the light in the forest.","spokenText":"Watch the light in the forest.","citations":[]}"""
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":${JsonPrimitive(structured)}}]}}]}""",
            ),
        )

        val userMsg = "Why does the bandit's story contradict the samurai's wife?"
        val conv = sampleMovieConversation(
            messages = listOf(
                ChatMessage(
                    id = "m-user",
                    role = MessageRole.USER,
                    text = userMsg,
                    createdAtEpochMs = 100L,
                ),
            ),
        )

        val result = createService().generateCreatorReply(
            conversation = conv,
            userMessage = userMsg,
            contextReference = ContextReference(
                workType = WorkType.MOVIE,
                workTitle = "Rashomon",
                sectionOrScene = "Courtroom Testimonies",
                pageOrTimestamp = "00:42:10",
            ),
            apiKey = "AIzaSyTEST_MOVIE_KEY_999",
        )

        assertTrue(result.isSuccess)
        val recorded = server.takeRequest()
        val contents = json.parseToJsonElement(recorded.body.readUtf8())
            .jsonObject["contents"]!!.jsonArray
        assertEquals(1, contents.size)
        val text = contents[0].jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(text.contains("[Pinned Film Scene / Plotline]"))
        assertTrue(text.contains("Courtroom Testimonies"))
    }

    @Test
    fun parsesPlainTextAndFencedJsonFallbackCleanly() = runTest {
        val plainText = "Human beings cannot be honest with themselves about themselves."
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":"$plainText"}]}}]}""",
            ),
        )

        val result = createService().generateCreatorReply(
            conversation = sampleMovieConversation(),
            userMessage = "What is Rashomon really about?",
            apiKey = "AIzaSyTEST_FALLBACK_KEY",
        )

        assertTrue(result.isSuccess)
        val reply = result.getOrThrow()
        assertEquals(plainText, reply.replyText)
        assertTrue(reply.citations.isEmpty())
        assertNull(reply.reasoningNote)

        // Also test markdown-fenced JSON parsing directly.
        val fenced = """
            ```json
            {
              "replyText": "Look closely at the **camera movement** [1].",
              "spokenText": "Look closely at the camera movement.",
              "citations": [
                {
                  "sourceTitle": "Something Like an Autobiography",
                  "sectionOrMoment": "Rashomon chapter",
                  "relevanceNote": "Discusses pointing the lens directly into the sun."
                }
              ],
              "extrapolationNote": null
            }
            ```
        """.trimIndent()
        val parsed = createService().parseStructuredPayload(fenced, WorkType.MOVIE)
        assertEquals("Look closely at the **camera movement** [1].", parsed.replyText)
        assertEquals("Look closely at the camera movement.", parsed.spokenText)
        assertEquals(1, parsed.citations.size)
        assertEquals("Something Like an Autobiography", parsed.citations[0].sourceTitle)
    }

    @Test
    fun mapsHttpErrorsRetries429And500AndNeverLogsOrLeaksApiKey() = runTest {
        val secretKey = "AIzaSyTOPSECRET_KEY_NEVER_LOG_7777"

        // 1. Missing API key -> zero network calls.
        val missing = createService().generateCreatorReply(
            conversation = sampleBookConversation(),
            userMessage = "Hello",
            apiKey = "   ",
        )
        assertTrue(missing.exceptionOrNull() is MemoriesException.MissingApiKey)
        assertEquals(0, server.requestCount)

        // 2. HTTP 401 -> InvalidApiKey without retrying, and strips key echoed by server.
        server.enqueue(
            MockResponse().setResponseCode(401).setBody(
                """{"error":{"code":401,"message":"API key not valid for request ?key=$secretKey ($secretKey)","status":"UNAUTHENTICATED"}}""",
            ),
        )
        val unauthorized = createService(maxRetries = 2).generateCreatorReply(
            conversation = sampleBookConversation(),
            userMessage = "Hello",
            apiKey = secretKey,
        )
        val unauthErr = unauthorized.exceptionOrNull()
        assertTrue("Expected InvalidApiKey but got $unauthErr", unauthErr is MemoriesException.InvalidApiKey)
        assertFalse(unauthErr!!.message!!.contains(secretKey))
        assertEquals(1, server.requestCount)

        // 3. HTTP 429 then 500 then 200 -> succeeds via retry!
        server.enqueue(
            MockResponse().setResponseCode(429).setBody(
                """{"error":{"code":429,"message":"Resource exhausted for $secretKey"}}""",
            ),
        )
        server.enqueue(
            MockResponse().setResponseCode(500).setBody(
                """{"error":{"code":500,"message":"Internal error"}}""",
            ),
        )
        val recoveredJson = """{"replyText":"Endure with steadiness.","spokenText":"Endure with steadiness.","citations":[]}"""
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":${JsonPrimitive(recoveredJson)}}]}}]}""",
            ),
        )
        val recovered = createService(maxRetries = 2).generateCreatorReply(
            conversation = sampleBookConversation(),
            userMessage = "How do you endure setbacks?",
            apiKey = secretKey,
        )
        assertTrue(recovered.isSuccess)
        assertEquals("Endure with steadiness.", recovered.getOrThrow().replyText)
        assertEquals(4, server.requestCount) // 1 (401) + 3 (429, 500, 200)

        // 4. Exhausted 429 -> RateLimited.
        server.enqueue(MockResponse().setResponseCode(429).setBody("""{"error":{"message":"Quota exceeded"}}"""))
        server.enqueue(MockResponse().setResponseCode(429).setBody("""{"error":{"message":"Quota exceeded"}}"""))
        val rateLimited = createService(maxRetries = 1).generateCreatorReply(
            conversation = sampleBookConversation(),
            userMessage = "Again",
            apiKey = secretKey,
        )
        assertTrue(rateLimited.exceptionOrNull() is MemoriesException.RateLimited)

        // Verify ZERO log entries ever contain the raw secret key!
        assertTrue(
            "Found leaked API key in logs: $capturedLogs",
            capturedLogs.none { it.contains(secretKey) },
        )
    }

    @Test
    fun maps400And403AndRetries408AndMapsNetworkErrors() = runTest {
        val secretKey = "AIzaSyNET_ERR_KEY_8888"

        // 1. HTTP 400 (non-key error) -> non-retryable ApiError(400)
        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                """{"error":{"code":400,"message":"Invalid argument in request"}}""",
            ),
        )
        val badReq = createService(maxRetries = 2).generateCreatorReply(
            conversation = sampleBookConversation(),
            userMessage = "Hello",
            apiKey = secretKey,
        )
        val badReqErr = badReq.exceptionOrNull() as? MemoriesException.ApiError
        assertNotNull(badReqErr)
        assertEquals(400, badReqErr!!.statusCode)
        assertFalse(badReqErr.isRetryable)

        // 2. HTTP 403 -> InvalidApiKey
        server.enqueue(
            MockResponse().setResponseCode(403).setBody(
                """{"error":{"code":403,"message":"Forbidden for key $secretKey"}}""",
            ),
        )
        val forbidden = createService(maxRetries = 2).generateCreatorReply(
            conversation = sampleBookConversation(),
            userMessage = "Hello",
            apiKey = secretKey,
        )
        assertTrue(forbidden.exceptionOrNull() is MemoriesException.InvalidApiKey)
        assertFalse(forbidden.exceptionOrNull()!!.message!!.contains(secretKey))

        // 3. HTTP 408 -> retried and succeeds
        server.enqueue(MockResponse().setResponseCode(408).setBody("""{"error":{"message":"Request timeout"}}"""))
        val okPayload = """{"replyText":"Observe the screen closely.","spokenText":"Observe the screen closely.","citations":[{"sourceTitle":"Sculpting in Time","sectionOrMoment":"Chapter 3","relevanceNote":"Essay on rhythm in editing"}]}"""
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":${JsonPrimitive(okPayload)}}]}}]}""",
            ),
        )
        val afterTimeout = createService(maxRetries = 1).generateCreatorReply(
            conversation = sampleMovieConversation(),
            userMessage = "Why are the takes so long?",
            apiKey = secretKey,
        )
        assertTrue(afterTimeout.isSuccess)
        assertEquals(
            PrimarySourceType.DIRECTOR_ESSAY_OR_BOOK,
            afterTimeout.getOrThrow().citations.single().sourceType,
        )

        // 4. Network error when server is unreachable
        val deadServer = MockWebServer()
        deadServer.start()
        val deadUrl = deadServer.url("/v1beta").toString().trimEnd('/')
        deadServer.shutdown()
        val offlineService = GeminiCreatorChatService(
            httpClient = OkHttpClient(),
            baseUrl = deadUrl,
            maxRetries = 0,
            initialRetryDelayMs = 1L,
            delayFn = {},
            logger = testLogger,
        )
        val netRes = offlineService.generateCreatorReply(
            conversation = sampleBookConversation(),
            userMessage = "Are you there?",
            apiKey = secretKey,
        )
        assertTrue(netRes.exceptionOrNull() is MemoriesException.NetworkError)
        assertTrue(capturedLogs.none { it.contains(secretKey) })
    }

    @Test
    fun excludesGemini3ThinkingPartsFromCandidateText() = runTest {
        val answerJson = """
            {
              "replyText": "The Zone mirrors what lies unspoken in the traveler.",
              "spokenText": "The Zone mirrors what lies unspoken in the traveler.",
              "citations": [
                {
                  "sourceTitle": "Sculpting in Time",
                  "sectionOrMoment": "Chapter VIII",
                  "relevanceNote": "Reflects on Stalker's spiritual threshold.",
                  "sourceType": "DIRECTOR_ESSAY_OR_BOOK"
                }
              ],
              "extrapolationNote": null
            }
        """.trimIndent()

        val thinkingEnvelope = """
            {
              "candidates": [
                {
                  "content": {
                    "role": "model",
                    "parts": [
                      {
                        "thought": true,
                        "text": "Internal reasoning trace: DO NOT LEAK THIS THOUGHT TEXT INTO THE REPLY."
                      },
                      {
                        "text": ${JsonPrimitive(answerJson)}
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(thinkingEnvelope))

        val result = createService().generateCreatorReply(
            conversation = sampleMovieConversation(),
            userMessage = "What does the Zone represent?",
            apiKey = "AIzaSyTHINKING_MODEL_KEY",
            chatModel = GeminiModels.ADVANCED_CHAT_MODEL,
        )

        assertTrue(result.isSuccess)
        val reply = result.getOrThrow()
        assertEquals("The Zone mirrors what lies unspoken in the traveler.", reply.replyText)
        assertFalse(reply.replyText.contains("DO NOT LEAK"))
        assertEquals(1, reply.citations.size)
        assertEquals(GeminiModels.ADVANCED_CHAT_MODEL, reply.modelUsed)
    }

    @Test
    fun responseSchemaEnforcesNoInventedInterpretationsAndOpenInterpretationTransparency() {
        val schema = createService().buildResponseSchema()
        val props = schema["properties"]!!.jsonObject

        val replyDesc = props["replyText"]!!.jsonObject["description"]!!.jsonPrimitive.content
        assertTrue(replyDesc.contains("Never invent interpretations"))
        assertTrue(replyDesc.contains("hidden meanings"))
        assertTrue(replyDesc.contains("canon backstories"))
        assertTrue(replyDesc.contains("explicitly tell the reader/viewer that it was left open to their own interpretation"))

        val spokenDesc = props["spokenText"]!!.jsonObject["description"]!!.jsonPrimitive.content
        assertTrue(spokenDesc.contains("left vague or open to the reader's/viewer's own interpretation"))
        assertTrue(spokenDesc.contains("without adding invented interpretations"))

        val extrapolationObj = props["extrapolationNote"]!!.jsonObject
        assertEquals(true, extrapolationObj["nullable"]!!.jsonPrimitive.booleanOrNull)
        val extrapolationDesc = extrapolationObj["description"]!!.jsonPrimitive.content
        assertTrue(extrapolationDesc.contains("attested primary evidence"))
        assertTrue(extrapolationDesc.contains("deliberate ambiguity left open to the reader's/viewer's own interpretation"))
        assertTrue(extrapolationDesc.contains("null ONLY when the answer is directly settled by primary sources"))

        val sourceTypeEnum = props["citations"]!!.jsonObject["items"]!!.jsonObject["properties"]!!
            .jsonObject["sourceType"]!!.jsonObject["enum"]!!.jsonArray
            .map { it.jsonPrimitive.content }
        assertTrue(sourceTypeEnum.contains("TRANSLATOR_NOTES"))
        assertTrue(sourceTypeEnum.contains("ORIGINAL_LANGUAGE_TEXT"))
    }

    @Test
    fun generatesTranslatorScopedReplyWithSpeakerLabeledHistoryAndTranslatorCitationTypes() = runTest {
        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        val haysEdition = marcus.defaultWorks.first { it.id == "meditations-hays" }
        val authorVoice = CuratedCatalog.resolveVoiceProfileForConversation(marcus, "conv-side-by-side", AppSettings())
        val translatorVoice = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(
            work = haysEdition,
            authorVoice = authorVoice,
            settings = AppSettings(),
            conversationId = "conv-side-by-side",
        )!!

        val history = listOf(
            ChatMessage(
                id = "u1",
                role = MessageRole.USER,
                text = "What does prohairesis mean here?",
                createdAtEpochMs = 1_000L,
            ),
            ChatMessage(
                id = "a1",
                role = MessageRole.CREATOR,
                text = "In Greek I speak of the ruling center and moral choice under one's own power.",
                createdAtEpochMs = 2_000L,
                speakerPerspective = SpeakerPerspective.CREATOR,
                speakerDisplayName = "Marcus Aurelius",
            ),
        )
        val conversation = Conversation(
            id = "conv-side-by-side",
            title = "Marcus Aurelius — Meditations (Hays)",
            creator = marcus,
            work = haysEdition,
            lockedVoiceProfile = authorVoice,
            lockedTranslatorVoiceProfile = translatorVoice,
            activeSpeakerPerspective = SpeakerPerspective.CREATOR,
            messages = history,
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_000_000L,
            updatedAtIso = "2026-12-29T23:40:00Z",
        )

        val translatorStructured = """
            {
              "replyText": "In my Modern Library edition I kept the English brisk to mirror Marcus's clipped Koine Greek, though the Greek leaves the boundary deliberately open for the reader.",
              "spokenText": "In my Modern Library edition I kept the English brisk to mirror Marcus's clipped Koine Greek, though the Greek leaves the boundary deliberately open for the reader.",
              "citations": [
                {
                  "sourceTitle": "Gregory Hays's Introduction to Meditations",
                  "sectionOrMoment": "Note on the Translation",
                  "relevanceNote": "Explains opting for crisp modern phrasing over archaic prose."
                },
                {
                  "sourceTitle": "Ta eis heauton (Koine Greek)",
                  "sectionOrMoment": "Book IV, §3",
                  "relevanceNote": "Original Koine Greek phrasing of the inner retreat."
                }
              ],
              "extrapolationNote": "Distinguishes attested Koine Greek wording from translator lexical choice; leaves personal application open to the reader."
            }
        """.trimIndent()

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":${JsonPrimitive(translatorStructured)}}]}}]}""",
            ),
        )

        val result = createService().generateCreatorReply(
            conversation = conversation,
            userMessage = "Why did you choose such plain modern English in this passage?",
            apiKey = "AIzaSyTEST_TRANSLATOR_KEY",
            speakerPerspective = SpeakerPerspective.TRANSLATOR,
        )

        assertTrue(result.isSuccess)
        val reply = result.getOrThrow()
        assertEquals(2, reply.citations.size)
        assertEquals(PrimarySourceType.TRANSLATOR_NOTES, reply.citations[0].sourceType)
        assertEquals(PrimarySourceType.ORIGINAL_LANGUAGE_TEXT, reply.citations[1].sourceType)
        assertNotNull(reply.reasoningNote)

        val recorded = server.takeRequest()
        val sentJson = json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        val systemText = sentJson["systemInstruction"]!!.jsonObject["parts"]!!
            .jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(systemText.contains("first-person voice of Gregory Hays"))
        assertTrue(systemText.contains(haysEdition.formattedIsbn))
        assertTrue(systemText.contains("STRICT SINGLE-EDITION / ISBN SCOPE"))
        assertTrue(systemText.contains("NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY"))

        val contents = sentJson["contents"]!!.jsonArray
        assertEquals(3, contents.size)
        val priorAuthorTurn = contents[1].jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(priorAuthorTurn.contains("[Speaker: Marcus Aurelius (Author)]"))

        // Switch back to Author after a Translator turn: prior Translator turn must be labeled and
        // system prompt must restore Author's original-text + multi-translation triangulation prompt.
        val mixedHistory = history + listOf(
            ChatMessage(
                id = "u2",
                role = MessageRole.USER,
                text = "Why did you choose such plain modern English in this passage?",
                createdAtEpochMs = 3_000L,
            ),
            ChatMessage(
                id = "t1",
                role = MessageRole.CREATOR,
                text = "I kept the English brisk to mirror the clipped Koine Greek.",
                createdAtEpochMs = 4_000L,
                speakerPerspective = SpeakerPerspective.TRANSLATOR,
                speakerDisplayName = "Gregory Hays",
            ),
        )
        val backToAuthorStructured = """
            {
              "replyText": "In my Greek I wrote plainly for myself; different renderings capture different edges of that terseness.",
              "spokenText": "In my Greek I wrote plainly for myself. Different renderings capture different edges of that terseness.",
              "citations": [],
              "extrapolationNote": null
            }
        """.trimIndent()
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":${JsonPrimitive(backToAuthorStructured)}}]}}]}""",
            ),
        )

        val backToAuthorResult = createService().generateCreatorReply(
            conversation = conversation.copy(messages = mixedHistory),
            userMessage = "Does Hays's brisk phrasing match what you had in mind in Greek?",
            apiKey = "AIzaSyTEST_TRANSLATOR_KEY",
            speakerPerspective = SpeakerPerspective.CREATOR,
        )
        assertTrue(backToAuthorResult.isSuccess)
        val secondRecorded = server.takeRequest()
        val secondJson = json.parseToJsonElement(secondRecorded.body.readUtf8()).jsonObject
        val authorSystem = secondJson["systemInstruction"]!!.jsonObject["parts"]!!
            .jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(authorSystem.contains("ORIGINAL TEXT & MULTI-TRANSLATION TRIANGULATION (AUTHOR PERSPECTIVE)"))
        assertTrue(authorSystem.contains("NOT restricted to any single English translation or ISBN edition"))
        val secondContents = secondJson["contents"]!!.jsonArray
        assertEquals(5, secondContents.size)
        val priorTranslatorTurn = secondContents[3].jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(priorTranslatorTurn.contains("[Speaker: Gregory Hays (Translator, ISBN ${haysEdition.formattedIsbn})]"))

        // 6-arg overload honors conversation.activeSpeakerPerspective == TRANSLATOR automatically.
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":${JsonPrimitive(translatorStructured)}}]}}]}""",
            ),
        )
        val implicitTranslatorResult = createService().generateCreatorReply(
            conversation = conversation.copy(activeSpeakerPerspective = SpeakerPerspective.TRANSLATOR),
            userMessage = "How does your introduction frame Book IV?",
            apiKey = "AIzaSyTEST_TRANSLATOR_KEY",
        )
        assertTrue(implicitTranslatorResult.isSuccess)
        val thirdRecorded = server.takeRequest()
        val thirdSystem = json.parseToJsonElement(thirdRecorded.body.readUtf8())
            .jsonObject["systemInstruction"]!!.jsonObject["parts"]!!
            .jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(thirdSystem.contains("first-person voice of Gregory Hays"))
    }

    @Test
    fun buildRequestJsonInjectsNoInventedInterpretationsPromptAndSchemaForBothBookAndMovieInAllModes() {
        val service = createService()
        val cases = listOf(
            Triple(sampleBookConversation(), true, "reader"),
            Triple(sampleBookConversation(), false, "reader"),
            Triple(sampleMovieConversation(), true, "viewer"),
            Triple(sampleMovieConversation(), false, "viewer"),
        )

        for ((conversation, strictMode, expectedAudience) in cases) {
            val systemPrompt = service.buildSystemPrompt(
                creator = conversation.creator,
                work = conversation.work,
                strictPrimarySourceMode = strictMode,
            )
            val requestBody = service.buildRequestJson(
                conversation = conversation,
                systemPrompt = systemPrompt,
                userMessage = "What did you mean by the ending?",
                contextReference = null,
                strictPrimarySourceMode = strictMode,
            )

            val root = json.parseToJsonElement(requestBody).jsonObject
            val sentSystemPrompt = root["systemInstruction"]!!.jsonObject["parts"]!!
                .jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
            val schemaProps = root["generationConfig"]!!.jsonObject["responseSchema"]!!
                .jsonObject["properties"]!!.jsonObject

            assertTrue(sentSystemPrompt.contains("NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY"))
            assertTrue(sentSystemPrompt.contains("NEVER invent interpretations"))
            assertTrue(
                sentSystemPrompt.contains(
                    "Explicitly tell the $expectedAudience that it was left vague and open to their own interpretation",
                ),
            )
            assertTrue(
                schemaProps["extrapolationNote"]!!.jsonObject["description"]!!.jsonPrimitive.content
                    .contains("null ONLY when the answer is directly settled by primary sources"),
            )
        }
    }

    @Test
    fun generateCreatorReplySupportsCrossLanguageEnglishAndNativeMandarinChineseForLuXun() = runTest {
        val luXun = CuratedCatalog.findById("lu-xun")!!
        val ahQ = luXun.defaultWorks.single()
        val lockedVoice = CuratedCatalog.resolveVoiceProfileForConversation(luXun, "conv-luxun-chat", AppSettings())
        val conv = Conversation(
            id = "conv-luxun-chat",
            title = "Lu Xun — The Real Story of Ah-Q",
            creator = luXun,
            work = ahQ,
            lockedVoiceProfile = lockedVoice,
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            updatedAtIso = "2026-12-30T01:00:00Z",
        )

        // 1. Cross-language English explanation for Mandarin Chinese book
        val englishResolved = LanguageCatalog.resolveResponseLanguage(
            work = ahQ,
            creator = luXun,
            settings = AppSettings(
                defaultResponseLanguageMode = ResponseLanguageMode.EXPLANATION_LANGUAGE,
                preferredExplanationLanguageCode = "en-US",
            ),
        )
        val englishStructured = """
            {
              "replyText": "In Call to Arms, Ah-Q's 'spiritual victory' (精神胜利法, jīngshén shènglì fǎ) exposes how humiliation is turned into self-deceiving triumph.",
              "spokenText": "In Call to Arms, Ah-Q's spiritual victory exposes how humiliation is turned into self-deceiving triumph.",
              "citations": [
                {
                  "sourceTitle": "Call to Arms (呐喊)",
                  "sectionOrMoment": "The Real Story of Ah-Q",
                  "relevanceNote": "Depicts Ah-Q reframing defeats as moral victories",
                  "sourceType": "ORIGINAL_LANGUAGE_TEXT"
                }
              ],
              "extrapolationNote": null
            }
        """.trimIndent()
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":${JsonPrimitive(englishStructured)}}]}}]}""",
            ),
        )

        val enResult = createService().generateCreatorReply(
            conversation = conv,
            userMessage = "What does spiritual victory mean in Ah-Q?",
            apiKey = "AIzaSyLUXUN_CHAT_KEY",
            resolvedLanguage = englishResolved,
        )
        assertTrue(enResult.isSuccess)
        assertTrue(enResult.getOrThrow().replyText.contains("精神胜利法"))

        val req1Json = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        val sysPrompt1 = req1Json["systemInstruction"]!!.jsonObject["parts"]!!
            .jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(sysPrompt1.contains("RESPONSE LANGUAGE POLICY (CROSS-LANGUAGE EXPLANATION)"))
        assertTrue(sysPrompt1.contains("en-US"))

        // 2. Native Mandarin Chinese response
        val mandarinResolved = LanguageCatalog.resolveResponseLanguage(
            work = ahQ,
            creator = luXun,
            settings = AppSettings(defaultResponseLanguageMode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE),
        )
        val mandarinStructured = """
            {
              "replyText": "在《呐喊》的《阿Q正传》里，所谓精神胜利法，正是人在屈辱面前借自我安慰来麻痹自己的写照。",
              "spokenText": "在呐喊的阿Q正传里，所谓精神胜利法，正是人在屈辱面前借自我安慰来麻痹自己的写照。",
              "citations": [
                {
                  "sourceTitle": "呐喊 · 阿Q正传",
                  "sectionOrMoment": "优胜纪略",
                  "relevanceNote": "原文呈现阿Q以精神胜利自我解脱的情节",
                  "sourceType": "ORIGINAL_LANGUAGE_TEXT"
                }
              ],
              "extrapolationNote": null
            }
        """.trimIndent()
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":${JsonPrimitive(mandarinStructured)}}]}}]}""",
            ),
        )

        val zhResult = createService().generateCreatorReply(
            conversation = conv,
            userMessage = "阿Q的精神胜利法是什么意思？",
            apiKey = "AIzaSyLUXUN_CHAT_KEY",
            resolvedLanguage = mandarinResolved,
        )
        assertTrue(zhResult.isSuccess)
        assertTrue(zhResult.getOrThrow().replyText.contains("精神胜利法"))

        val req2Json = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        val sysPrompt2 = req2Json["systemInstruction"]!!.jsonObject["parts"]!!
            .jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(sysPrompt2.contains("RESPONSE LANGUAGE POLICY (NATIVE WORK LANGUAGE)"))
        assertTrue(sysPrompt2.contains("zh-CN"))
    }
}
