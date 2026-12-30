package com.frgorp.memories.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageModelsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun explanationLanguagesCatalogContainsAllTwelveCuratedLanguagesWithValidLookup() {
        assertEquals(12, LanguageCatalog.explanationLanguages.size)
        val codes = LanguageCatalog.explanationLanguages.map { it.bcp47Code }
        assertEquals(12, codes.toSet().size)
        assertTrue(
            codes.containsAll(
                listOf(
                    "en-US",
                    "zh-CN",
                    "ja-JP",
                    "es-ES",
                    "fr-FR",
                    "de-DE",
                    "ko-KR",
                    "it-IT",
                    "ru-RU",
                    "pt-BR",
                    "sv-SE",
                    "el-GR",
                ),
            ),
        )

        assertEquals(LanguageCatalog.ENGLISH, LanguageCatalog.byCode("en-US"))
        assertEquals(LanguageCatalog.ENGLISH, LanguageCatalog.byCode("en-GB"))
        assertEquals(LanguageCatalog.ENGLISH, LanguageCatalog.byCode("en"))
        assertEquals(LanguageCatalog.MANDARIN_CHINESE, LanguageCatalog.byCode("zh-CN"))
        assertEquals(LanguageCatalog.MANDARIN_CHINESE, LanguageCatalog.byCode("zh_TW"))
        assertEquals(LanguageCatalog.MANDARIN_CHINESE, LanguageCatalog.byCode("cmn"))
        assertEquals(LanguageCatalog.JAPANESE, LanguageCatalog.byCode("ja"))
        assertEquals(LanguageCatalog.GREEK, LanguageCatalog.byCode("el-GR"))
        // Unknown or blank defaults cleanly to English (en-US).
        assertEquals(LanguageCatalog.ENGLISH, LanguageCatalog.byCode(""))
        assertEquals(LanguageCatalog.ENGLISH, LanguageCatalog.byCode("xx-UNKNOWN"))
    }

    @Test
    fun luXunCuratedEntryHasValidIsbnMandarinChineseNativeLanguageAndDistinctTranslatorVoice() {
        val luXun = CuratedCatalog.findById("lu-xun")
        assertNotNull("Expected curated Lu Xun author entry", luXun)
        assertEquals(WorkType.BOOK, luXun!!.workType)
        assertEquals("Lu Xun", luXun.name)
        assertTrue(luXun.nativeLanguages.contains("Mandarin Chinese"))
        assertTrue(luXun.primarySources.size >= 3)
        assertTrue(luXun.ambiguityPhilosophy.isNotBlank())
        assertTrue(GeminiVoiceCatalog.isValidPrebuiltVoice(luXun.defaultVoiceProfile.prebuiltVoiceName))

        val ahQ = luXun.defaultWorks.single()
        assertEquals("9780140455489", ahQ.isbn)
        assertTrue("Expected valid ISBN-13 for Lu Xun edition", IsbnUtils.isValidIsbn(ahQ.isbn))
        assertEquals("Mandarin Chinese", ahQ.originalLanguage)
        assertEquals("Julia Lovell", ahQ.translatorName)
        assertTrue(ahQ.isTranslation)
        assertEquals("isbn:9780140455489", ahQ.disambiguationKey)

        val foundByIsbn = CuratedCatalog.findBookByIsbn("978-0-14-045548-9")
        assertNotNull(foundByIsbn)
        assertEquals("lu-xun", foundByIsbn!!.creator.id)

        val settings = AppSettings()
        val authorVoice = CuratedCatalog.resolveVoiceProfileForConversation(luXun, "conv-luxun", settings)
        val translatorVoice = CuratedCatalog.resolveTranslatorVoiceProfileForConversation(
            work = ahQ,
            authorVoice = authorVoice,
            settings = settings,
            conversationId = "conv-luxun",
        )
        assertNotNull(translatorVoice)
        assertNotEquals(authorVoice.prebuiltVoiceName, translatorVoice!!.prebuiltVoiceName)
        assertNotEquals(authorVoice.voiceSeed, translatorVoice.voiceSeed)
        assertTrue(GeminiVoiceCatalog.isValidPrebuiltVoice(translatorVoice.prebuiltVoiceName))

        val nativeLang = LanguageCatalog.resolveWorkNativeLanguage(ahQ, luXun)
        assertEquals("zh-CN", nativeLang.bcp47Code)
        assertEquals("Mandarin Chinese", nativeLang.displayName)
        assertEquals("中文", nativeLang.nativeName)
    }

    @Test
    fun resolveWorkNativeLanguageMapsAllCuratedAuthorsDirectorsAndClassicalWorks() {
        val expectations = listOf(
            "lu-xun" to "zh-CN",
            "murasaki-shikibu" to "ja-JP",
            "fyodor-dostoevsky" to "ru-RU",
            "marcus-aurelius" to "el-GR",
            "seneca-the-younger" to "it-IT",
            "jane-austen" to "en-US",
            "mary-shelley" to "en-US",
            "akira-kurosawa" to "ja-JP",
            "andrei-tarkovsky" to "ru-RU",
            "ingmar-bergman" to "sv-SE",
            "alfred-hitchcock" to "en-US",
            "christopher-nolan" to "en-US",
        )

        for ((creatorId, expectedBcp47) in expectations) {
            val creator = CuratedCatalog.findById(creatorId)!!
            val work = creator.defaultWorks.first()
            assertEquals(
                "Expected $expectedBcp47 for $creatorId with creator context",
                expectedBcp47,
                LanguageCatalog.resolveWorkNativeLanguage(work, creator).bcp47Code,
            )
            assertEquals(
                "Expected $expectedBcp47 for $creatorId even without creator argument",
                expectedBcp47,
                LanguageCatalog.resolveWorkNativeLanguage(work, null).bcp47Code,
            )
        }

        // Also verify custom Cantonese / Classical Chinese / Korean / Spanish works map cleanly.
        val cantoneseBook = WorkContext(
            id = "custom-yue",
            workType = WorkType.BOOK,
            title = "Hong Kong Stories",
            originalLanguage = "Cantonese",
        )
        assertEquals("zh-CN", LanguageCatalog.resolveWorkNativeLanguage(cantoneseBook).bcp47Code)

        val koreanFilm = WorkContext(
            id = "custom-ko",
            workType = WorkType.MOVIE,
            title = "Poetry",
            originalLanguage = "Korean",
        )
        assertEquals("ko-KR", LanguageCatalog.resolveWorkNativeLanguage(koreanFilm).bcp47Code)
    }

    @Test
    fun resolveResponseLanguageHonorsPrecedenceCrossLanguageAndClassicalFallback() {
        val luXun = CuratedCatalog.findById("lu-xun")!!
        val ahQ = luXun.defaultWorks.single()
        val key = ahQ.disambiguationKey // "isbn:9780140455489"

        // 1. Default global: EXPLANATION_LANGUAGE (en-US) for Mandarin book -> cross-language English
        val defaultSettings = AppSettings(
            defaultResponseLanguageMode = ResponseLanguageMode.EXPLANATION_LANGUAGE,
            preferredExplanationLanguageCode = "en-US",
        )
        val crossLangDefault = LanguageCatalog.resolveResponseLanguage(
            work = ahQ,
            creator = luXun,
            settings = defaultSettings,
            conversationOverride = null,
        )
        assertEquals(ResponseLanguageMode.EXPLANATION_LANGUAGE, crossLangDefault.mode)
        assertEquals("English", crossLangDefault.targetLanguageName)
        assertEquals("en-US", crossLangDefault.bcp47LanguageCode)
        assertEquals("Mandarin Chinese", crossLangDefault.workNativeLanguageName)
        assertTrue(crossLangDefault.isCrossLanguage)
        assertFalse(crossLangDefault.isClassicalFallback)
        assertFalse(crossLangDefault.isBookOverride)

        // 2. Per-book override wins over global default (e.g., Global=English, Lu Xun=Native Mandarin)
        val settingsWithBookOverride = defaultSettings.copy(
            perBookLanguageOverrides = mapOf(key to ResponseLanguageMode.NATIVE_WORK_LANGUAGE),
        )
        val nativeBookOverride = LanguageCatalog.resolveResponseLanguage(
            work = ahQ,
            creator = luXun,
            settings = settingsWithBookOverride,
            conversationOverride = null,
        )
        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, nativeBookOverride.mode)
        assertEquals("Mandarin Chinese", nativeBookOverride.targetLanguageName)
        assertEquals("中文", nativeBookOverride.targetNativeName)
        assertEquals("zh-CN", nativeBookOverride.bcp47LanguageCode)
        assertFalse(nativeBookOverride.isCrossLanguage)
        assertFalse(nativeBookOverride.isClassicalFallback)
        assertTrue(nativeBookOverride.isBookOverride)

        // 3. Conversation override wins over BOTH per-book override and global default
        val conversationBeatsBook = LanguageCatalog.resolveResponseLanguage(
            work = ahQ,
            creator = luXun,
            settings = settingsWithBookOverride,
            conversationOverride = ResponseLanguageMode.EXPLANATION_LANGUAGE,
        )
        assertEquals(ResponseLanguageMode.EXPLANATION_LANGUAGE, conversationBeatsBook.mode)
        assertEquals("en-US", conversationBeatsBook.bcp47LanguageCode)
        assertTrue(conversationBeatsBook.isCrossLanguage)
        assertTrue(conversationBeatsBook.isBookOverride)

        // 4. Reverse scenario: Global = NATIVE_WORK_LANGUAGE, per-book override = EXPLANATION_LANGUAGE (English)
        val globalNativeSettings = AppSettings(
            defaultResponseLanguageMode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            preferredExplanationLanguageCode = "en-US",
            perBookLanguageOverrides = mapOf(key to ResponseLanguageMode.EXPLANATION_LANGUAGE),
        )
        val overriddenToEnglish = LanguageCatalog.resolveResponseLanguage(
            work = ahQ,
            creator = luXun,
            settings = globalNativeSettings,
        )
        assertEquals(ResponseLanguageMode.EXPLANATION_LANGUAGE, overriddenToEnglish.mode)
        assertEquals("en-US", overriddenToEnglish.bcp47LanguageCode)
        assertTrue(overriddenToEnglish.isCrossLanguage)
        assertTrue(overriddenToEnglish.isBookOverride)

        // 5. Classical language works: Marcus Aurelius (Koine Greek -> el-GR) & Seneca (Latin -> it-IT)
        val marcus = CuratedCatalog.findById("marcus-aurelius")!!
        val meditations = marcus.defaultWorks.first()
        val marcusNative = LanguageCatalog.resolveResponseLanguage(
            work = meditations,
            creator = marcus,
            settings = AppSettings(defaultResponseLanguageMode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE),
        )
        assertEquals("el-GR", marcusNative.bcp47LanguageCode)
        assertEquals("Koine Greek", marcusNative.workNativeLanguageName)
        assertTrue(marcusNative.isClassicalFallback)
        assertFalse(marcusNative.isCrossLanguage)

        val seneca = CuratedCatalog.findById("seneca-the-younger")!!
        val senecaNative = LanguageCatalog.resolveResponseLanguage(
            work = seneca.defaultWorks.first(),
            creator = seneca,
            settings = AppSettings(defaultResponseLanguageMode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE),
        )
        assertEquals("it-IT", senecaNative.bcp47LanguageCode)
        assertEquals("Latin", senecaNative.workNativeLanguageName)
        assertTrue(senecaNative.isClassicalFallback)
        assertFalse(senecaNative.isCrossLanguage)

        // 6. English book with English explanation is NOT cross-language; with Mandarin explanation IS cross-language
        val austen = CuratedCatalog.findById("jane-austen")!!
        val pride = austen.defaultWorks.first()
        val austenEn = LanguageCatalog.resolveResponseLanguage(pride, austen, defaultSettings)
        assertFalse(austenEn.isCrossLanguage)
        assertEquals("en-US", austenEn.bcp47LanguageCode)

        val austenZh = LanguageCatalog.resolveResponseLanguage(
            pride,
            austen,
            defaultSettings.copy(preferredExplanationLanguageCode = "zh-CN"),
        )
        assertTrue(austenZh.isCrossLanguage)
        assertEquals("zh-CN", austenZh.bcp47LanguageCode)
        assertEquals("English", austenZh.workNativeLanguageName)
    }

    @Test
    fun syncableSettingsProjectsAndAppliesLanguageSettingsWithoutLeakingSecrets() {
        val local = AppSettings(
            geminiApiKey = "AIza-LOCAL-ONLY-SECRET",
            defaultResponseLanguageMode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            preferredExplanationLanguageCode = "ja-JP",
            perBookLanguageOverrides = mapOf(
                "isbn:9780140455489" to ResponseLanguageMode.EXPLANATION_LANGUAGE,
            ),
        )
        val syncable = local.toSyncableSettings()
        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, syncable.defaultResponseLanguageMode)
        assertEquals("ja-JP", syncable.preferredExplanationLanguageCode)
        assertEquals(
            mapOf("isbn:9780140455489" to ResponseLanguageMode.EXPLANATION_LANGUAGE),
            syncable.perBookLanguageOverrides,
        )

        val serialized = json.encodeToString(syncable)
        assertFalse(serialized.contains("AIza-LOCAL-ONLY-SECRET"))

        val decoded = json.decodeFromString<SyncableSettings>(serialized)
        assertEquals(syncable, decoded)

        val restored = AppSettings(geminiApiKey = "AIza-KEEP-ME").applySyncableSettings(decoded)
        assertEquals("AIza-KEEP-ME", restored.geminiApiKey)
        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, restored.defaultResponseLanguageMode)
        assertEquals("ja-JP", restored.preferredExplanationLanguageCode)
        assertEquals(
            ResponseLanguageMode.EXPLANATION_LANGUAGE,
            restored.perBookLanguageOverrides["isbn:9780140455489"],
        )
    }

    @Test
    fun nonAsciiCustomBooksProduceDistinctDisambiguationKeysWithoutColliding() {
        val dreamOfRedChamber = WorkContext(
            id = "custom-hlm",
            workType = WorkType.BOOK,
            title = "红楼梦",
            creatorName = "曹雪芹",
            originalLanguage = "Mandarin Chinese",
        )
        val threeKingdoms = WorkContext(
            id = "custom-sgyy",
            workType = WorkType.BOOK,
            title = "三国演义",
            creatorName = "罗贯中",
            originalLanguage = "Mandarin Chinese",
        )
        val dostoevskyCyrillic = WorkContext(
            id = "custom-ru",
            workType = WorkType.BOOK,
            title = "Преступление и наказание",
            creatorName = "Фёдор Достоевский",
            originalLanguage = "Russian",
        )

        assertEquals("work:红楼梦::曹雪芹", dreamOfRedChamber.disambiguationKey)
        assertEquals("work:三国演义::罗贯中", threeKingdoms.disambiguationKey)
        assertEquals("work:преступление-и-наказание::фёдор-достоевский", dostoevskyCyrillic.disambiguationKey)
        assertNotEquals(dreamOfRedChamber.disambiguationKey, threeKingdoms.disambiguationKey)

        // Setting a per-book override on one non-ISBN CJK book must not affect the other.
        val settings = AppSettings(
            defaultResponseLanguageMode = ResponseLanguageMode.EXPLANATION_LANGUAGE,
            perBookLanguageOverrides = mapOf(
                dreamOfRedChamber.disambiguationKey to ResponseLanguageMode.NATIVE_WORK_LANGUAGE,
            ),
        )
        val resolvedDream = LanguageCatalog.resolveResponseLanguage(dreamOfRedChamber, null, settings)
        val resolvedKingdoms = LanguageCatalog.resolveResponseLanguage(threeKingdoms, null, settings)
        assertEquals(ResponseLanguageMode.NATIVE_WORK_LANGUAGE, resolvedDream.mode)
        assertEquals("zh-CN", resolvedDream.bcp47LanguageCode)
        assertTrue(resolvedDream.isBookOverride)
        assertEquals(ResponseLanguageMode.EXPLANATION_LANGUAGE, resolvedKingdoms.mode)
        assertEquals("en-US", resolvedKingdoms.bcp47LanguageCode)
        assertFalse(resolvedKingdoms.isBookOverride)
    }

    @Test
    fun latinAmericanSpanishAndPortugueseAreNotMisclassifiedAsClassicalLatin() {
        val latAmSpanishBook = WorkContext(
            id = "custom-latam-es",
            workType = WorkType.BOOK,
            title = "Cien años de soledad",
            creatorName = "Gabriel García Márquez",
            originalLanguage = "Latin American Spanish",
        )
        val latAmPortugueseBook = WorkContext(
            id = "custom-latam-pt",
            workType = WorkType.BOOK,
            title = "Dom Casmurro",
            creatorName = "Machado de Assis",
            originalLanguage = "Latin American Portuguese",
        )
        val classicalLatinBook = WorkContext(
            id = "custom-la",
            workType = WorkType.BOOK,
            title = "Aeneid",
            creatorName = "Virgil",
            originalLanguage = "Classical Latin",
        )

        val nativeSettings = AppSettings(defaultResponseLanguageMode = ResponseLanguageMode.NATIVE_WORK_LANGUAGE)

        val resolvedEs = LanguageCatalog.resolveResponseLanguage(latAmSpanishBook, null, nativeSettings)
        assertEquals("es-ES", resolvedEs.bcp47LanguageCode)
        assertEquals("Spanish", resolvedEs.targetLanguageName)
        assertFalse(resolvedEs.isClassicalFallback)

        val resolvedPt = LanguageCatalog.resolveResponseLanguage(latAmPortugueseBook, null, nativeSettings)
        assertEquals("pt-BR", resolvedPt.bcp47LanguageCode)
        assertEquals("Portuguese", resolvedPt.targetLanguageName)
        assertFalse(resolvedPt.isClassicalFallback)

        val resolvedLa = LanguageCatalog.resolveResponseLanguage(classicalLatinBook, null, nativeSettings)
        assertEquals("it-IT", resolvedLa.bcp47LanguageCode)
        assertEquals("Classical Latin", resolvedLa.workNativeLanguageName)
        assertTrue(resolvedLa.isClassicalFallback)
    }
}
