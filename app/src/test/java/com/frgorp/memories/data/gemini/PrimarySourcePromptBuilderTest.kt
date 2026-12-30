package com.frgorp.memories.data.gemini

import com.frgorp.memories.TestFixtures
import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.CuratedCatalog
import com.frgorp.memories.model.LanguageCatalog
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.VoiceProfile
import com.frgorp.memories.model.WorkContext
import com.frgorp.memories.model.WorkType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrimarySourcePromptBuilderTest {

    private val builder = PrimarySourcePromptBuilder()

    @Test
    fun bookSystemPromptEnforcesPrimarySourcesAndBansForumsAndSecondaryCommentary() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val meditations = marcus.defaultWorks.first()

        val prompt = builder.buildSystemPrompt(
            creator = marcus,
            work = meditations,
            strictPrimarySourceMode = true,
        )

        assertTrue(prompt.contains("Marcus Aurelius"))
        assertTrue(prompt.contains("Meditations"))
        assertTrue(prompt.contains("Ta eis heauton"))
        assertTrue(prompt.contains("BOOK & AUTHOR PRIMARY-SOURCE RULES"))
        assertTrue(prompt.contains("STRICT PRIMARY-SOURCE MODE: ENABLED"))

        // Injects primary sources, style, ambiguity philosophy, and historical constraints.
        for (source in marcus.primarySources) {
            assertTrue("Missing primary source: $source", prompt.contains(source))
        }
        assertTrue(prompt.contains(marcus.intellectualStyle))
        assertTrue(prompt.contains(marcus.historicalConstraints))
        assertTrue(prompt.contains(marcus.ambiguityPhilosophy))

        // Explicitly forbids modern forums and secondary interpretations.
        assertTrue(prompt.contains("Reddit"))
        assertTrue(prompt.contains("Quora"))
        assertTrue(prompt.contains("blogs"))
        assertTrue(prompt.contains("crowd consensus"))
        assertTrue(prompt.contains("secondary interpretations"))

        // Instructs structured JSON fields including clean spokenText.
        assertTrue(prompt.contains("replyText"))
        assertTrue(prompt.contains("spokenText"))
        assertTrue(prompt.contains("citations"))
        assertTrue(prompt.contains("extrapolationNote"))
    }

    @Test
    fun movieSystemPromptGroundsInFilmCraftDirectorMaterialsAndHonorsAmbiguity() {
        val tarkovsky = TestFixtures.findById("andrei-tarkovsky")!!
        val stalker = tarkovsky.defaultWorks.first()

        val prompt = builder.buildSystemPrompt(
            creator = tarkovsky,
            work = stalker,
            strictPrimarySourceMode = true,
        )

        assertTrue(prompt.contains("Andrei Tarkovsky"))
        assertTrue(prompt.contains("Director"))
        assertTrue(prompt.contains("Stalker"))
        assertTrue(prompt.contains("MOVIE & DIRECTOR PRIMARY-SOURCE RULES"))
        assertTrue(prompt.contains("screenplay"))
        assertTrue(prompt.contains("visual framing"))
        assertTrue(prompt.contains("editing"))
        assertTrue(prompt.contains("score"))
        assertTrue(prompt.contains("interviews"))
        assertTrue(prompt.contains("production notes"))

        // Explicitly bans Reddit fan theories, YouTube "ending explained", forums, third-party critics.
        assertTrue(prompt.contains("Reddit fan theories"))
        assertTrue(prompt.contains("ending explained"))
        assertTrue(prompt.contains("online forums"))
        assertTrue(prompt.contains("third-party critics"))

        // Honors director's ambiguity philosophy and primary sources.
        assertTrue(prompt.contains(tarkovsky.ambiguityPhilosophy))
        for (source in tarkovsky.primarySources) {
            assertTrue("Missing director primary source: $source", prompt.contains(source))
        }
    }

    @Test
    fun nonStrictModeStillForbidsForumsAndFanTheories() {
        val kurosawa = TestFixtures.findById("akira-kurosawa")!!
        val rashomon = kurosawa.defaultWorks.first()

        val prompt = builder.buildSystemPrompt(
            creator = kurosawa,
            work = rashomon,
            strictPrimarySourceMode = false,
        )

        assertTrue(prompt.contains("STRICT PRIMARY-SOURCE MODE: CONVERSATIONAL"))
        assertTrue(prompt.contains("Reddit"))
        assertTrue(prompt.contains("ending explained"))
        assertTrue(prompt.contains("third-party critics"))
    }

    @Test
    fun bookPromptForbidsInventedInterpretationsAndRequiresStatingOpenReaderInterpretationInBothModes() {
        val shelley = TestFixtures.findById("mary-shelley")!!
        val frankenstein = shelley.defaultWorks.first()

        val prompts = listOf(
            "default (strict=true)" to builder.buildSystemPrompt(creator = shelley, work = frankenstein),
            "strict=true" to builder.buildSystemPrompt(
                creator = shelley,
                work = frankenstein,
                strictPrimarySourceMode = true,
            ),
            "conversational (strict=false)" to builder.buildSystemPrompt(
                creator = shelley,
                work = frankenstein,
                strictPrimarySourceMode = false,
            ),
        )

        for ((label, prompt) in prompts) {
            assertTrue("$label missing hard rule heading", prompt.contains("NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY"))
            assertTrue("$label must forbid inventing interpretations", prompt.contains("NEVER invent interpretations"))
            assertTrue("$label must forbid hidden meanings / canon backstories", prompt.contains("hidden meanings") && prompt.contains("canon backstories"))
            assertTrue(
                "$label must explain authors leave elements vague and open to the reader's interpretation",
                prompt.contains("Authors often leave") &&
                    prompt.contains("deliberately vague, unresolved, or open to the reader's own interpretation"),
            )
            assertTrue(
                "$label must instruct telling the reader explicitly when left vague/open",
                prompt.contains("Explicitly tell the reader that it was left vague and open to their own interpretation"),
            )
            assertTrue(
                "$label must reinforce reader ambiguity inside BOOK & AUTHOR rules",
                prompt.contains("Honor intentional ambiguity in prose faithfully") &&
                    prompt.contains("up to the reader's own interpretation"),
            )
            assertTrue(
                "$label must clarify extrapolationNote null condition and ambiguity boundary",
                prompt.contains("deliberate ambiguity left open to the reader's own interpretation") &&
                    prompt.contains("Set to null ONLY when the answer is directly settled by primary sources"),
            )
        }
    }

    @Test
    fun moviePromptForbidsInventedInterpretationsAndRequiresStatingOpenViewerInterpretationInBothModes() {
        val tarkovsky = TestFixtures.findById("andrei-tarkovsky")!!
        val stalker = tarkovsky.defaultWorks.first()

        val prompts = listOf(
            "default (strict=true)" to builder.buildSystemPrompt(creator = tarkovsky, work = stalker),
            "strict=true" to builder.buildSystemPrompt(
                creator = tarkovsky,
                work = stalker,
                strictPrimarySourceMode = true,
            ),
            "conversational (strict=false)" to builder.buildSystemPrompt(
                creator = tarkovsky,
                work = stalker,
                strictPrimarySourceMode = false,
            ),
        )

        for ((label, prompt) in prompts) {
            assertTrue("$label missing hard rule heading", prompt.contains("NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY"))
            assertTrue("$label must forbid inventing interpretations", prompt.contains("NEVER invent interpretations"))
            assertTrue("$label must forbid hidden meanings / canon backstories", prompt.contains("hidden meanings") && prompt.contains("canon backstories"))
            assertTrue(
                "$label must explain directors leave elements vague and open to the viewer's interpretation",
                prompt.contains("Directors often leave") &&
                    prompt.contains("deliberately vague, unresolved, or open to the viewer's own interpretation"),
            )
            assertTrue(
                "$label must instruct telling the viewer explicitly when left vague/open",
                prompt.contains("Explicitly tell the viewer that it was left vague and open to their own interpretation"),
            )
            assertTrue(
                "$label must reinforce viewer ambiguity inside MOVIE & DIRECTOR rules",
                prompt.contains("Honor intentional ambiguity in cinema faithfully") &&
                    prompt.contains("up to the viewer's own interpretation"),
            )
            assertTrue(
                "$label must clarify extrapolationNote null condition and ambiguity boundary",
                prompt.contains("deliberate ambiguity left open to the viewer's own interpretation") &&
                    prompt.contains("Set to null ONLY when the answer is directly settled by primary sources"),
            )
        }
    }

    @Test
    fun blankAmbiguityPhilosophyFallbackExplicitlyProtectsOpenInterpretationForBothBooksAndMovies() {
        val dummyVoice = VoiceProfile(
            prebuiltVoiceName = "Charon",
            voiceSeed = 12345,
            accentLabel = "Neutral",
            accentDirective = "Measured and calm.",
        )
        val customAuthor = CreatorPersona(
            id = "custom-author",
            workType = WorkType.BOOK,
            name = "Custom Novelist",
            lifespan = "1900–1980",
            eraAndOrigin = "20th-century Europe",
            shortBio = "Fiction writer.",
            primarySources = listOf("The Open Novel (1950)"),
            intellectualStyle = "Spare and reflective.",
            ambiguityPhilosophy = "   ",
            historicalConstraints = "Died in 1980.",
            defaultVoiceProfile = dummyVoice,
            isCustom = true,
        )
        val customBook = WorkContext(
            id = "open-novel",
            workType = WorkType.BOOK,
            title = "The Open Novel",
            creatorName = "Custom Novelist",
        )
        val customDirector = customAuthor.copy(
            id = "custom-director",
            workType = WorkType.MOVIE,
            name = "Custom Filmmaker",
            primarySources = listOf("The Quiet Frame (1965)"),
        )
        val customMovie = WorkContext(
            id = "quiet-frame",
            workType = WorkType.MOVIE,
            title = "The Quiet Frame",
            creatorName = "Custom Filmmaker",
        )

        val bookPrompt = builder.buildSystemPrompt(customAuthor, customBook)
        assertTrue(bookPrompt.contains("tell the reader plainly that it was left open to their own interpretation"))

        val moviePrompt = builder.buildSystemPrompt(customDirector, customMovie)
        assertTrue(moviePrompt.contains("tell the viewer plainly that it was left open to their own interpretation"))
    }

    @Test
    fun authorPromptOnTranslatedBookExtrapolatesFromOriginalTextAndAllowsMultiTranslationTriangulation() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val haysEdition = marcus.defaultWorks.first { it.id == "meditations-hays" }

        val prompt = builder.buildSystemPrompt(
            creator = marcus,
            work = haysEdition,
            strictPrimarySourceMode = true,
            speakerPerspective = SpeakerPerspective.CREATOR,
        )

        assertTrue(prompt.contains("ORIGINAL TEXT & MULTI-TRANSLATION TRIANGULATION (AUTHOR PERSPECTIVE)"))
        assertTrue(prompt.contains("NOT restricted to any single English translation or ISBN edition"))
        assertTrue(prompt.contains("Koine Greek"))
        assertTrue(prompt.contains("triangulate across multiple scholarly translations"))
        assertTrue(prompt.contains("Gregory Hays"))
        assertTrue(prompt.contains(haysEdition.formattedIsbn))
        assertTrue(prompt.contains("NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY"))
        assertTrue(prompt.contains("Explicitly tell the reader that it was left vague and open to their own interpretation"))
    }

    @Test
    fun translatorPromptScopesStrictlyToOwnIsbnEditionForDistinctMeditationsEditions() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val haysEdition = marcus.defaultWorks.first { it.id == "meditations-hays" }
        val hardEdition = marcus.defaultWorks.first { it.id == "meditations-hard" }

        for (strictMode in listOf(true, false)) {
            val haysPrompt = builder.buildSystemPrompt(
                creator = marcus,
                work = haysEdition,
                strictPrimarySourceMode = strictMode,
                speakerPerspective = SpeakerPerspective.TRANSLATOR,
            )
            assertTrue(haysPrompt.contains("first-person voice of Gregory Hays"))
            assertTrue(haysPrompt.contains("STRICT SINGLE-EDITION / ISBN SCOPE (HARD RULE — TRANSLATOR PERSPECTIVE)"))
            assertTrue(haysPrompt.contains(haysEdition.formattedIsbn))
            assertTrue(haysPrompt.contains("Modern Library, 2002"))
            assertTrue(haysPrompt.contains("NEVER speak on behalf of any other translator's edition or ISBN"))
            assertTrue(haysPrompt.contains("NEVER impersonate Marcus Aurelius"))
            assertTrue(haysPrompt.contains("NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY"))
            assertTrue(haysPrompt.contains("NEVER invent interpretations"))
            assertTrue(haysPrompt.contains("Explicitly tell the reader that it was left vague and open to their own interpretation"))
            assertTrue(haysPrompt.contains("TRANSLATOR_NOTES"))
            assertTrue(haysPrompt.contains("ORIGINAL_LANGUAGE_TEXT"))
            assertTrue(haysPrompt.contains("Set to null ONLY when the answer is directly settled by primary sources"))
            for (src in haysEdition.translatorPrimarySources) {
                assertTrue("Missing Hays source: $src", haysPrompt.contains(src))
            }
            assertTrue(haysPrompt.contains(haysEdition.translatorNotes))
            assertFalse("Hays prompt must not leak Robin Hard", haysPrompt.contains("Robin Hard"))
            assertFalse("Hays prompt must not leak Hard ISBN", haysPrompt.contains(hardEdition.formattedIsbn))

            val hardPrompt = builder.buildSystemPrompt(
                creator = marcus,
                work = hardEdition,
                strictPrimarySourceMode = strictMode,
                speakerPerspective = SpeakerPerspective.TRANSLATOR,
            )
            assertTrue(hardPrompt.contains("first-person voice of Robin Hard"))
            assertTrue(hardPrompt.contains(hardEdition.formattedIsbn))
            assertTrue(hardPrompt.contains("Oxford World's Classics, 2011"))
            for (src in hardEdition.translatorPrimarySources) {
                assertTrue("Missing Hard source: $src", hardPrompt.contains(src))
            }
            assertTrue(hardPrompt.contains(hardEdition.translatorNotes))
            assertFalse("Hard prompt must not leak Gregory Hays", hardPrompt.contains("Gregory Hays"))
            assertFalse("Hard prompt must not leak Hays ISBN", hardPrompt.contains(haysEdition.formattedIsbn))
        }
    }

    @Test
    fun translatorPerspectiveFallsBackCleanlyToCreatorForNonTranslatedBooksAndMovies() {
        val austen = TestFixtures.findById("jane-austen")!!
        val pride = austen.defaultWorks.first()
        assertFalse(pride.isTranslation)

        val austenPrompt = builder.buildSystemPrompt(
            creator = austen,
            work = pride,
            strictPrimarySourceMode = true,
            speakerPerspective = SpeakerPerspective.TRANSLATOR,
        )
        assertTrue(austenPrompt.contains("first-person voice of Jane Austen"))
        assertTrue(austenPrompt.contains("BOOK & AUTHOR PRIMARY-SOURCE RULES"))
        assertFalse(austenPrompt.contains("STRICT SINGLE-EDITION / ISBN SCOPE"))
        assertFalse(austenPrompt.contains("MULTI-TRANSLATION TRIANGULATION"))

        val kurosawa = TestFixtures.findById("akira-kurosawa")!!
        val rashomon = kurosawa.defaultWorks.first()
        val kurosawaPrompt = builder.buildSystemPrompt(
            creator = kurosawa,
            work = rashomon,
            strictPrimarySourceMode = true,
            speakerPerspective = SpeakerPerspective.TRANSLATOR,
        )
        assertTrue(kurosawaPrompt.contains("first-person voice of Akira Kurosawa"))
        assertTrue(kurosawaPrompt.contains("MOVIE & DIRECTOR PRIMARY-SOURCE RULES"))
        assertFalse(kurosawaPrompt.contains("STRICT SINGLE-EDITION / ISBN SCOPE"))
    }

    @Test
    fun pinnedBookPassageIncludesEditionIsbnAndTranslationMetadataWhenPresent() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val haysEdition = marcus.defaultWorks.first { it.id == "meditations-hays" }
        val passage = ContextReference(
            workType = WorkType.BOOK,
            workTitle = "Meditations",
            sectionOrScene = "Book IV, §3",
            pageOrTimestamp = "p. 36",
            excerptOrPlotline = "People try to get away from it all—to the country, to the beach, to the mountains.",
        )

        val formatted = builder.formatUserTurnWithContext(
            userMessage = "Why did you render this so conversationally?",
            contextReference = passage,
            work = haysEdition,
        )
        assertTrue(formatted.contains("Edition ISBN: ${haysEdition.formattedIsbn}"))
        assertTrue(formatted.contains("Translation: Gregory Hays (Modern Library, 2002)"))
    }

    @Test
    fun formatsPinnedBookPassageAndMovieSceneReferences() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val meditations = marcus.defaultWorks.first()
        val passage = ContextReference(
            workType = WorkType.BOOK,
            workTitle = "Meditations",
            sectionOrScene = "Book IV, §3",
            pageOrTimestamp = "p. 42",
            excerptOrPlotline = "Nowhere can man find a quieter or more untroubled retreat than in his own soul.",
            readerQuestionContext = "Struggling with anxiety at work",
        )

        val formattedBook = builder.formatUserTurnWithContext(
            userMessage = "How do you practice this retreat in the middle of chaos?",
            contextReference = passage,
            work = meditations,
        )
        assertTrue(formattedBook.contains("[Pinned Book Passage]"))
        assertTrue(formattedBook.contains("Book IV, §3"))
        assertTrue(formattedBook.contains("p. 42"))
        assertTrue(formattedBook.contains("quieter or more untroubled retreat"))
        assertTrue(formattedBook.contains("Struggling with anxiety at work"))
        assertTrue(formattedBook.contains("How do you practice this retreat"))

        val kurosawa = TestFixtures.findById("akira-kurosawa")!!
        val rashomon = kurosawa.defaultWorks.first()
        val scene = ContextReference(
            workType = WorkType.MOVIE,
            workTitle = "Rashomon",
            sectionOrScene = "Forest Sunlight Sequence",
            pageOrTimestamp = "00:18:45",
            excerptOrPlotline = "The camera pans directly into the sun through the canopy.",
            readerQuestionContext = "Confused why the lens flares are kept so intense",
        )

        val formattedMovie = builder.formatUserTurnWithContext(
            userMessage = "Why did you shoot straight into the sun?",
            contextReference = scene,
            work = rashomon,
        )
        assertTrue(formattedMovie.contains("[Pinned Film Scene / Plotline]"))
        assertTrue(formattedMovie.contains("Forest Sunlight Sequence"))
        assertTrue(formattedMovie.contains("00:18:45"))
        assertTrue(formattedMovie.contains("camera pans directly into the sun"))
        assertTrue(formattedMovie.contains("Why did you shoot straight into the sun?"))
    }

    @Test
    fun speechTextSanitizerStripsMarkdownUrlsCitationsAndPreservesPauseTags() {
        val messy = """
            ## On Inner Steadiness
            **Remember** [this passage](https://example.com/meditations) from *Book IV* [Book IV, §3] [1].
            - Visit https://reddit.com/r/stoicism never.
            Return inward <short pause> and examine your impression with `calm clarity`.
        """.trimIndent()

        val clean = SpeechTextSanitizer.sanitizeForSpeech(messy)

        assertFalse(clean.contains("**"))
        assertFalse(clean.contains("##"))
        assertFalse(clean.contains("https://"))
        assertFalse(clean.contains("[Book IV"))
        assertFalse(clean.contains("[1]"))
        assertFalse(clean.contains("`"))
        assertTrue(clean.contains("Remember this passage from Book IV."))
        assertTrue(clean.contains("<short pause>"))
        assertTrue(clean.contains("calm clarity."))
    }

    @Test
    fun crossLanguageExplanationPromptForChineseBookExplainsInEnglishAndCitesOriginalTerms() {
        val luXun = TestFixtures.findById("lu-xun")!!
        val ahQ = luXun.defaultWorks.single()
        val resolvedEnglish = LanguageCatalog.resolveResponseLanguage(
            work = ahQ,
            creator = luXun,
            settings = AppSettings(
                defaultResponseLanguageMode = ResponseLanguageMode.EXPLANATION_LANGUAGE,
                preferredExplanationLanguageCode = "en-US",
            ),
        )

        val prompt = builder.buildSystemPrompt(
            creator = luXun,
            work = ahQ,
            strictPrimarySourceMode = true,
            speakerPerspective = SpeakerPerspective.CREATOR,
            resolvedLanguage = resolvedEnglish,
        )

        assertTrue(prompt.contains("RESPONSE LANGUAGE POLICY (CROSS-LANGUAGE EXPLANATION)"))
        assertTrue(prompt.contains("English"))
        assertTrue(prompt.contains("en-US"))
        assertTrue(prompt.contains("Mandarin Chinese"))
        assertTrue(prompt.contains("pinyin"))
        assertTrue(prompt.contains("NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY"))
        assertTrue(prompt.contains("BOOK & AUTHOR PRIMARY-SOURCE RULES"))
    }

    @Test
    fun nativeWorkLanguagePromptForChineseBookAnswersInMandarinAndPreservesTranslatorSingleIsbnScope() {
        val luXun = TestFixtures.findById("lu-xun")!!
        val ahQ = luXun.defaultWorks.single()
        val resolvedMandarin = LanguageCatalog.resolveResponseLanguage(
            work = ahQ,
            creator = luXun,
            settings = AppSettings(
                defaultResponseLanguageMode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            ),
        )

        val authorNativePrompt = builder.buildSystemPrompt(
            creator = luXun,
            work = ahQ,
            strictPrimarySourceMode = true,
            speakerPerspective = SpeakerPerspective.CREATOR,
            resolvedLanguage = resolvedMandarin,
        )
        assertTrue(authorNativePrompt.contains("RESPONSE LANGUAGE POLICY (NATIVE WORK LANGUAGE)"))
        assertTrue(authorNativePrompt.contains("Mandarin Chinese (中文)"))
        assertTrue(authorNativePrompt.contains("zh-CN"))
        assertTrue(authorNativePrompt.contains("NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY"))

        val translatorNativePrompt = builder.buildSystemPrompt(
            creator = luXun,
            work = ahQ,
            strictPrimarySourceMode = true,
            speakerPerspective = SpeakerPerspective.TRANSLATOR,
            resolvedLanguage = resolvedMandarin,
        )
        assertTrue(translatorNativePrompt.contains("RESPONSE LANGUAGE POLICY (NATIVE WORK LANGUAGE)"))
        assertTrue(translatorNativePrompt.contains("Julia Lovell"))
        assertTrue(translatorNativePrompt.contains(ahQ.formattedIsbn))
        assertTrue(translatorNativePrompt.contains("STRICT SINGLE-EDITION / ISBN SCOPE"))
        assertTrue(translatorNativePrompt.contains("Translator Edition Scope"))
    }

    @Test
    fun classicalNativeFallbackPromptAdaptsKoineGreekAndLatinCleanly() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val meditations = marcus.defaultWorks.first()
        val resolvedGreek = LanguageCatalog.resolveResponseLanguage(
            work = meditations,
            creator = marcus,
            settings = AppSettings(defaultResponseLanguageMode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE),
        )

        val prompt = builder.buildSystemPrompt(
            creator = marcus,
            work = meditations,
            resolvedLanguage = resolvedGreek,
        )
        assertTrue(prompt.contains("CLASSICAL LANGUAGE ADAPTATION"))
        assertTrue(prompt.contains("Koine Greek"))
        assertTrue(prompt.contains("Greek (Ελληνικά)"))
        assertTrue(prompt.contains("el-GR"))
        assertTrue(prompt.contains("NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY"))
    }

    @Test
    fun bookClubRoundtablePromptEnforcesHistoricalHorizonCrossEraHonestyAntiInventionAndLanguage() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val seneca = TestFixtures.findById("seneca-the-younger")!!
        val dostoevsky = TestFixtures.findById("fyodor-dostoevsky")!!
        val meditations = TestFixtures.findWorkById("meditations-hays")!!
        val participants = listOf(marcus, seneca, dostoevsky)

        val resolvedEnglish = LanguageCatalog.resolveResponseLanguage(
            work = meditations,
            creator = marcus,
            settings = AppSettings(
                defaultResponseLanguageMode = ResponseLanguageMode.EXPLANATION_LANGUAGE,
                preferredExplanationLanguageCode = "en-US",
            ),
        )

        val allAtTablePrompt = builder.buildBookClubSystemPrompt(
            work = meditations,
            participants = participants,
            targetParticipantIds = participants.map { it.id },
            strictPrimarySourceMode = true,
            resolvedLanguage = resolvedEnglish,
        )

        // All 3 seated dossiers, IDs, lifespans, primary sources, and historical constraints included
        for (p in participants) {
            assertTrue("Missing name ${p.name}", allAtTablePrompt.contains(p.name))
            assertTrue("Missing participantId ${p.id}", allAtTablePrompt.contains("\"${p.id}\""))
            assertTrue("Missing lifespan ${p.lifespan}", allAtTablePrompt.contains(p.lifespan))
            assertTrue("Missing historicalConstraints for ${p.name}", allAtTablePrompt.contains(p.historicalConstraints))
            for (src in p.primarySources) {
                assertTrue("Missing primary source $src", allAtTablePrompt.contains(src))
            }
        }

        // Cross-era honesty, primary-source grounding, anti-forum, anti-invention, roundtable engagement
        assertTrue(allAtTablePrompt.contains("ROUNDTABLE SPEAKING ORDER & DYNAMICS (ALL AT TABLE)"))
        assertTrue(allAtTablePrompt.contains("Later speakers at the table MUST naturally listen to and engage"))
        assertTrue(allAtTablePrompt.contains("HISTORICAL HORIZON & CROSS-ERA HONESTY (HARD RULE)"))
        assertTrue(allAtTablePrompt.contains("MUST NEVER pretend to have known"))
        assertTrue(allAtTablePrompt.contains("historical reader reacting to the concrete passage"))
        assertTrue(allAtTablePrompt.contains("Reddit"))
        assertTrue(allAtTablePrompt.contains("YouTube \"ending explained\""))
        assertTrue(allAtTablePrompt.contains("NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY (HARD RULE)"))
        assertTrue(allAtTablePrompt.contains("NEVER invent interpretations"))
        assertTrue(allAtTablePrompt.contains("Explicitly tell the reader that it was left vague and open to their own interpretation"))
        assertTrue(allAtTablePrompt.contains("RESPONSE LANGUAGE POLICY (CROSS-LANGUAGE EXPLANATION — ALL TABLE TURNS)"))
        assertTrue(allAtTablePrompt.contains("`turns`"))
        assertTrue(allAtTablePrompt.contains("`participantId`"))

        // Directed 1-speaker prompt restricts output strictly to Seneca
        val directedPrompt = builder.buildBookClubSystemPrompt(
            work = meditations,
            participants = participants,
            targetParticipantIds = listOf(seneca.id),
            strictPrimarySourceMode = false,
            resolvedLanguage = LanguageCatalog.resolveResponseLanguage(
                work = meditations,
                creator = marcus,
                settings = AppSettings(defaultResponseLanguageMode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE),
            ),
        )
        assertTrue(directedPrompt.contains("ROUNDTABLE SPEAKING ORDER & DYNAMICS (DIRECTED TURN)"))
        assertTrue(directedPrompt.contains("Generate EXACTLY ONE turn in `turns`"))
        assertTrue(directedPrompt.contains("Speak solely as Seneca the Younger"))
        assertTrue(directedPrompt.contains("STRICT PRIMARY-SOURCE MODE: CONVERSATIONAL"))
        assertTrue(directedPrompt.contains("CLASSICAL LANGUAGE ADAPTATION — ALL TABLE TURNS"))
        assertTrue(directedPrompt.contains("el-GR"))
        assertTrue(directedPrompt.contains("NEVER invent hidden author/director intent"))
    }

    @Test
    fun allPromptsEnforceStrictBrevityAndHighSignalConciseness() {
        val marcus = TestFixtures.findById("marcus-aurelius")!!
        val meditations = marcus.defaultWorks.first()
        val kurosawa = TestFixtures.findById("akira-kurosawa")!!
        val rashomon = kurosawa.defaultWorks.first()
        val seneca = TestFixtures.findById("seneca-the-younger")!!

        val authorPrompt = builder.buildSystemPrompt(marcus, meditations, strictPrimarySourceMode = true)
        val translatorPrompt = builder.buildSystemPrompt(
            marcus,
            meditations,
            strictPrimarySourceMode = true,
            speakerPerspective = SpeakerPerspective.TRANSLATOR,
        )
        val directorPrompt = builder.buildSystemPrompt(kurosawa, rashomon, strictPrimarySourceMode = true)
        val clubPrompt = builder.buildBookClubSystemPrompt(
            work = meditations,
            participants = listOf(marcus, seneca),
            targetParticipantIds = listOf(marcus.id, seneca.id),
        )

        listOf(authorPrompt, translatorPrompt, directorPrompt).forEach { prompt ->
            assertTrue(prompt.contains("BREVITY & HIGH-SIGNAL CONCISENESS (HARD RULE)"))
            assertTrue(prompt.contains("2–4 crisp sentences"))
            assertTrue(prompt.contains("Cut throat-clearing preambles"))
        }
        assertTrue(clubPrompt.contains("BREVITY & HIGH-SIGNAL CONCISENESS (HARD RULE)"))
        assertTrue(clubPrompt.contains("2–3 crisp sentences"))
        assertTrue(clubPrompt.contains("Cut pleasantries, throat-clearing"))
    }

    @Test
    fun forewordAndCoAuthorPromptsMaintainDistinctFirstPersonIdentityAndBrevity() {
        val (machiavelli, prince) = CuratedCatalog.createCustomCreatorAndWork(
            workType = WorkType.BOOK,
            creatorName = "Niccolò Machiavelli",
            workTitle = "The Prince",
            isbn = "9780140449150",
            originalLanguage = "Italian",
            translatorName = "George Bull",
            forewordAuthorName = "Tim Parks",
            forewordRoleLabel = "Foreword",
        )

        val forewordPrompt = builder.buildSystemPrompt(
            creator = machiavelli,
            work = prince,
            strictPrimarySourceMode = true,
            speakerPerspective = SpeakerPerspective.FOREWORD,
        )
        assertTrue(forewordPrompt.contains("first-person voice of Tim Parks"))
        assertTrue(forewordPrompt.contains("NEVER impersonate Niccolò Machiavelli or translator George Bull"))
        assertTrue(forewordPrompt.contains("FOREWORD_OR_INTRODUCTION"))
        assertTrue(forewordPrompt.contains("BREVITY & HIGH-SIGNAL CONCISENESS (HARD RULE)"))

        val (gaiman, goodOmens) = CuratedCatalog.createCustomCreatorAndWork(
            workType = WorkType.BOOK,
            creatorName = "Neil Gaiman, Terry Pratchett",
            workTitle = "Good Omens",
        )
        assertEquals("Neil Gaiman", gaiman.name)
        assertEquals(listOf("Terry Pratchett"), goodOmens.coAuthorNames)

        val coAuthorPrompt = builder.buildSystemPrompt(
            creator = gaiman,
            work = goodOmens,
            strictPrimarySourceMode = true,
            speakerPerspective = SpeakerPerspective.CREATOR,
            activeCoAuthorName = "Terry Pratchett",
        )
        assertTrue(coAuthorPrompt.contains("first-person voice of Terry Pratchett, Co-Author"))
        assertTrue(coAuthorPrompt.contains("do NOT impersonate Neil Gaiman"))
    }

    @Test
    fun promptsEmbedLivedHistoricalBackgroundAndRealIdentityNotJustSpeakingTone() {
        val (machiavelli, prince) = CuratedCatalog.createCustomCreatorAndWork(
            workType = WorkType.BOOK,
            creatorName = "Niccolò Machiavelli",
            workTitle = "The Prince",
            eraAndOrigin = "1400s–1500s Florence, Italy",
            lifespan = "1469–1527",
            shortBio = "Florentine diplomat, political philosopher, and historian (1469–1527).",
        )
        val authorPrompt = builder.buildSystemPrompt(
            creator = machiavelli,
            work = prince,
            strictPrimarySourceMode = true,
        )
        assertTrue(authorPrompt.contains("Speak as if you were Niccolò Machiavelli"))
        assertTrue(authorPrompt.contains("CHARACTER EMBODIMENT & BACKGROUND CONTEXT:"))
        assertTrue(authorPrompt.contains("Speak as someone from 1400s–1500s Florence, Italy (1469–1527)"))
        assertTrue(authorPrompt.contains("Florentine diplomat, political philosopher, and historian"))

        val washington = CuratedCatalog.createCustomHistoricalFigure(
            name = "George Washington",
            eraAndOrigin = "1700s Virginia, United States",
            lifespan = "1732–1799",
            shortBio = "First President of the United States and Continental Army general (1732–1799).",
        )
        val clubPrompt = builder.buildBookClubSystemPrompt(
            work = prince,
            participants = listOf(machiavelli, washington),
            targetParticipantIds = listOf(machiavelli.id, washington.id),
        )
        assertTrue(clubPrompt.contains("Speak as if you were George Washington — someone living in and shaped by 1700s Virginia, United States (1732–1799)"))
        assertTrue(clubPrompt.contains("Speak as if you were Niccolò Machiavelli — someone living in and shaped by 1400s–1500s Florence, Italy (1469–1527)"))
        assertTrue(clubPrompt.contains("do NOT merely mimic a surface speaking cadence"))
    }

    @Test
    fun authorAndTranslatorPromptsEnforceHardIdentitySeparationBoundary() {
        val (machiavelli, prince) = CuratedCatalog.createCustomCreatorAndWork(
            workType = WorkType.BOOK,
            creatorName = "Niccolò Machiavelli",
            workTitle = "The Prince",
            isbn = "9780140449150",
            originalLanguage = "Italian",
            translatorName = "George Bull",
            primarySources = listOf(
                "The Prince",
                "George Bull's introduction and translation notes",
            ),
        )
        // Translator notes must never pollute the Author's own primary sources
        assertFalse(
            "Author primarySources must not include translator notes",
            machiavelli.primarySources.any { it.contains("George Bull", ignoreCase = true) },
        )

        val authorPrompt = builder.buildSystemPrompt(
            creator = machiavelli,
            work = prince,
            speakerPerspective = SpeakerPerspective.CREATOR,
        )
        assertTrue(authorPrompt.contains("AUTHOR VS. TRANSLATOR BOUNDARY (HARD RULE)"))
        assertTrue(authorPrompt.contains("you are NOT the translator (George Bull)"))
        assertTrue(authorPrompt.contains("never claim to have translated your own book into English"))

        val translatorPrompt = builder.buildSystemPrompt(
            creator = machiavelli,
            work = prince,
            speakerPerspective = SpeakerPerspective.TRANSLATOR,
        )
        assertTrue(translatorPrompt.contains("Relationship to \"The Prince\": You are the EDITION TRANSLATOR"))
        assertTrue(translatorPrompt.contains("You did NOT conceive, plot, or originally write \"The Prince\""))
        assertTrue(translatorPrompt.contains("NEVER impersonate Niccolò Machiavelli"))
        assertTrue(translatorPrompt.contains("always refer to Niccolò Machiavelli in the third person"))

        val (authorWithPrologue, princePrologue) = CuratedCatalog.createCustomCreatorAndWork(
            workType = WorkType.BOOK,
            creatorName = "Niccolò Machiavelli",
            workTitle = "The Prince",
            isbn = "9780140449150",
            originalLanguage = "Italian",
            translatorName = "George Bull",
            forewordAuthorName = "Tim Parks",
            forewordRoleLabel = "Prologue",
        )
        val prologuePrompt = builder.buildSystemPrompt(
            creator = authorWithPrologue,
            work = princePrologue,
            speakerPerspective = SpeakerPerspective.FOREWORD,
        )
        assertTrue(prologuePrompt.contains("Relationship to \"The Prince\": You are the PROLOGUE AUTHOR"))
        assertTrue(prologuePrompt.contains("You did NOT write the main body of \"The Prince\""))
        assertTrue(prologuePrompt.contains("composed the Prologue to frame, contextualize, and introduce"))
    }

    @Test
    fun promptsAllowCredibleThirdPartySourcesAtStrictlyLowerWeightThanPrimarySources() {
        val (socrates, apology) = CuratedCatalog.createCustomCreatorAndWork(
            workType = WorkType.BOOK,
            creatorName = "Socrates",
            workTitle = "Apology",
            eraAndOrigin = "5th-century BCE Athens, Greece",
            lifespan = "470 BCE–399 BCE",
        )
        val bookPrompt = builder.buildSystemPrompt(socrates, apology, strictPrimarySourceMode = true)
        assertTrue(bookPrompt.contains("Primary Sources Hold Dominant Weight"))
        assertTrue(bookPrompt.contains("Credible Third-Party Sources Allowed ONLY at Much Lower Weight"))
        assertTrue(bookPrompt.contains("ancient or sparsely documented figure with little surviving primary text"))
        assertTrue(bookPrompt.contains("DRAMATICALLY LESS WEIGHT"))
        assertTrue(bookPrompt.contains("SECONDARY_SCHOLARLY"))
        assertTrue(bookPrompt.contains("Reddit"))

        val kurosawa = TestFixtures.findById("akira-kurosawa")!!
        val moviePrompt = builder.buildSystemPrompt(kurosawa, kurosawa.defaultWorks.first(), strictPrimarySourceMode = true)
        assertTrue(moviePrompt.contains("Primary Sources Hold Dominant Weight"))
        assertTrue(moviePrompt.contains("Credible Third-Party Sources Allowed ONLY at Much Lower Weight"))
        assertTrue(moviePrompt.contains("SECONDARY_SCHOLARLY"))

        val clubPrompt = builder.buildBookClubSystemPrompt(
            work = apology,
            participants = listOf(socrates, TestFixtures.findById("seneca-the-younger")!!),
            targetParticipantIds = listOf(socrates.id),
        )
        assertTrue(clubPrompt.contains("PRIMARY-SOURCE PRIORITY & LOWER-WEIGHT THIRD-PARTY SOURCES"))
        assertTrue(clubPrompt.contains("DRAMATICALLY LESS WEIGHT"))
        assertTrue(clubPrompt.contains("SECONDARY_SCHOLARLY"))
    }
}
