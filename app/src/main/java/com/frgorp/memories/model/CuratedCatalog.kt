package com.frgorp.memories.model

import java.util.Locale

/**
 * Pairs a [CreatorPersona] with one concrete book [WorkContext] edition for ISBN-based grouping.
 */
data class BookEditionEntry(
    val creator: CreatorPersona,
    val work: WorkContext,
) {
    val disambiguationKey: String get() = work.disambiguationKey
    val normalizedIsbn: String get() = work.normalizedIsbn
    val formattedIsbn: String get() = work.formattedIsbn
}

/**
 * Books organized and disambiguated by ISBN when available (falling back to normalized title + creator).
 */
data class IsbnBookGroup(
    val disambiguationKey: String,
    val normalizedIsbn: String,
    val formattedIsbn: String,
    val workTitle: String,
    val creatorName: String,
    val editions: List<BookEditionEntry>,
)

/**
 * Deterministic factories and voice-locking helpers for user-created Books, Movies, and
 * Historical Figures Book Club roundtables.
 *
 * Keeps zero hardcoded sample books, movies, or preset salons in the app; every work and
 * historical figure is created from the user's own library, scanned ISBN, or custom entry.
 */
object CuratedCatalog {

    /**
     * Organizes book editions by ISBN when available (so distinct translations/editions of the
     * same title stay clearly disambiguated), falling back to normalized title + creator when no ISBN is set.
     */
    fun booksOrganizedByIsbn(
        entries: List<BookEditionEntry>,
    ): List<IsbnBookGroup> {
        val grouped = LinkedHashMap<String, MutableList<BookEditionEntry>>()
        for (entry in entries) {
            if (entry.work.workType != WorkType.BOOK) continue
            grouped.getOrPut(entry.disambiguationKey) { mutableListOf() }.add(entry)
        }
        return grouped.entries.map { (key, list) ->
            val first = list.first()
            IsbnBookGroup(
                disambiguationKey = key,
                normalizedIsbn = first.normalizedIsbn,
                formattedIsbn = first.formattedIsbn,
                workTitle = first.work.title,
                creatorName = first.creator.name.ifBlank { first.work.creatorName },
                editions = list.toList(),
            )
        }
    }

    /**
     * Groups raw [WorkContext] items by [WorkContext.disambiguationKey] (ISBN when available,
     * else normalized title + creator).
     */
    fun groupWorksByIsbn(works: List<WorkContext>): Map<String, List<WorkContext>> {
        val grouped = LinkedHashMap<String, MutableList<WorkContext>>()
        for (work in works) {
            grouped.getOrPut(work.disambiguationKey) { mutableListOf() }.add(work)
        }
        return grouped
    }

    /**
     * Creates a custom Book+Author (with optional ISBN and translation edition metadata) or
     * Movie+Director pair with primary-source guardrails and a deterministic default [VoiceProfile].
     */
    fun createCustomCreatorAndWork(
        workType: WorkType,
        creatorName: String,
        workTitle: String,
        eraAndOrigin: String = "",
        yearOrEra: String = "",
        lifespan: String = "",
        shortBio: String = "",
        intellectualStyle: String = "",
        nativeLanguages: List<String> = emptyList(),
        mediumSpecificNotes: String = "",
        primarySources: List<String> = emptyList(),
        voiceGender: VoiceGender = VoiceGender.MALE,
        preferredVoiceName: String? = null,
        accentLabel: String = "",
        accentPolicy: AccentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
        accentIntensity: AccentIntensity = AccentIntensity.MODERATE,
        ttsModel: String = GeminiModels.DEFAULT_TTS_MODEL,
        isbn: String = "",
        editionLabel: String = "",
        originalLanguage: String = "",
        translatorName: String = "",
        translatorNotes: String = "",
        translatorPrimarySources: List<String> = emptyList(),
        coAuthorNames: List<String> = emptyList(),
        forewordAuthorName: String = "",
        forewordRoleLabel: String = "Foreword",
        forewordNotes: String = "",
        forewordPrimarySources: List<String> = emptyList(),
        coverImageUrl: String = "",
    ): Pair<CreatorPersona, WorkContext> {
        val cleanTranslatorName = if (workType == WorkType.BOOK) translatorName.trim() else ""
        val cleanForewordAuthor = if (workType == WorkType.BOOK) forewordAuthorName.trim() else ""
        val cleanForewordRole = forewordRoleLabel.trim().ifEmpty { "Foreword" }
        val splitAuthors = IsbnUtils.splitAuthorList(
            rawAuthors = listOf(creatorName) + coAuthorNames,
            excludeNames = listOf(cleanTranslatorName, cleanForewordAuthor),
        ).ifEmpty { IsbnUtils.splitAuthorNames(creatorName) }
        val cleanCreator = splitAuthors.firstOrNull().orEmpty().ifEmpty {
            if (workType == WorkType.BOOK) "Unknown Author" else "Unknown Director"
        }
        val cleanCoAuthors = splitAuthors.drop(1).take(3)
        // Guard against misclassified catalog records where translatorName duplicates the primary author
        val effectiveTranslatorName = if (
            cleanTranslatorName.isNotEmpty() &&
            cleanTranslatorName.equals(cleanCreator, ignoreCase = true)
        ) {
            ""
        } else {
            cleanTranslatorName
        }
        val cleanWork = workTitle.trim().ifEmpty {
            if (workType == WorkType.BOOK) "Untitled Book" else "Untitled Film"
        }
        val cleanIsbn = if (workType == WorkType.BOOK) IsbnUtils.normalizeIsbn(isbn) else ""
        val cleanEditionLabel = if (workType == WorkType.BOOK) editionLabel.trim() else ""
        val cleanOriginalLanguage = originalLanguage.trim()
        val cleanTranslatorNotes = if (workType == WorkType.BOOK) translatorNotes.trim() else ""
        val cleanForewordNotes = if (workType == WorkType.BOOK) forewordNotes.trim() else ""
        val cleanForewordSources = if (workType == WorkType.BOOK && cleanForewordAuthor.isNotEmpty()) {
            forewordPrimarySources
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty {
                    listOf(
                        "$cleanForewordAuthor's $cleanForewordRole to $cleanWork",
                        "Published books, essays, letters, and documented writings by $cleanForewordAuthor",
                    )
                }
        } else {
            emptyList()
        }
        val cleanTranslatorSources = if (workType == WorkType.BOOK && effectiveTranslatorName.isNotEmpty()) {
            translatorPrimarySources
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty {
                    listOf(
                        "$effectiveTranslatorName's introduction, translator's notes, and glossary for $cleanWork",
                        buildString {
                            append("Original ")
                            if (cleanOriginalLanguage.isNotEmpty()) {
                                append("$cleanOriginalLanguage ")
                            }
                            append("text of $cleanWork")
                        },
                    )
                }
        } else {
            emptyList()
        }

        val slugCreator = slugify(cleanCreator)
        val slugWork = slugify(cleanWork)
        val creatorId = "custom-${workType.name.lowercase(Locale.US)}-$slugCreator"
        val workId = if (cleanIsbn.isNotEmpty()) {
            "custom-work-$slugWork-$cleanIsbn"
        } else {
            "custom-work-$slugWork"
        }

        val resolvedVoice = preferredVoiceName
            ?.let { GeminiVoiceCatalog.byName(it) }
            ?: GeminiVoiceCatalog.defaultForGender(voiceGender)

        val effectivePrimarySources = primarySources
            .map { it.trim() }
            .filter { src ->
                if (src.isEmpty()) return@filter false
                if (effectiveTranslatorName.isNotEmpty()) {
                    val lower = src.lowercase(Locale.US)
                    val trLower = effectiveTranslatorName.lowercase(Locale.US)
                    if (lower.contains(trLower) && (lower.contains("translat") || lower.contains("introduction"))) {
                        return@filter false
                    }
                }
                true
            }
            .ifEmpty {
                when (workType) {
                    WorkType.BOOK -> listOf(
                        cleanWork,
                        "Other published writings, letters, journals, and documented statements by $cleanCreator",
                    )
                    WorkType.MOVIE -> listOf(
                        "$cleanWork (film itself, visual framing, editing, and screenplay)",
                        "Recorded interviews, commentaries, essays, and production notes by $cleanCreator",
                    )
                }
            }

        val resolvedOrigin = eraAndOrigin.trim().ifEmpty {
            if (workType == WorkType.BOOK) "Literary tradition of $cleanCreator" else "Cinematic tradition of $cleanCreator"
        }

        val resolvedAccentLabel = accentLabel.trim().ifEmpty {
            if (eraAndOrigin.isNotBlank()) {
                "Natural cadence suited to $resolvedOrigin"
            } else {
                "Clear, dignified conversational cadence"
            }
        }

        val baseDirective = buildString {
            append("Speak as $cleanCreator in clear, natural English")
            if (eraAndOrigin.isNotBlank()) {
                append(" with a subtle, respectful, historically appropriate cadence suited to $resolvedOrigin")
            }
            append(". Maintain calm, thoughtful, articulate delivery without caricature.")
        }

        val work = WorkContext(
            id = workId,
            workType = workType,
            title = cleanWork,
            creatorName = cleanCreator,
            yearOrEra = yearOrEra.trim(),
            mediumSpecificNotes = mediumSpecificNotes.trim(),
            isbn = cleanIsbn,
            editionLabel = cleanEditionLabel,
            originalLanguage = cleanOriginalLanguage,
            translatorName = effectiveTranslatorName,
            translatorPrimarySources = cleanTranslatorSources,
            translatorNotes = cleanTranslatorNotes,
            coAuthorNames = cleanCoAuthors,
            forewordAuthorName = cleanForewordAuthor,
            forewordRoleLabel = cleanForewordRole,
            forewordPrimarySources = cleanForewordSources,
            forewordNotes = cleanForewordNotes,
            coverImageUrl = coverImageUrl.trim(),
        )

        val voiceProfile = VoiceProfile(
            prebuiltVoiceName = resolvedVoice.name,
            voiceGender = resolvedVoice.gender,
            languageCode = "en-US",
            voiceSeed = VoiceProfile.deterministicSeedFrom("$creatorId:$workId"),
            accentLabel = resolvedAccentLabel,
            accentDirective = baseDirective,
            accentPolicy = accentPolicy,
            accentIntensity = accentIntensity,
            ttsModel = ttsModel,
        )

        val resolvedLifespan = lifespan.trim()
            .ifEmpty { yearOrEra.trim() }
            .ifEmpty { "Historical / documented era of $cleanCreator" }
        val resolvedShortBio = shortBio.trim().ifEmpty {
            when (workType) {
                WorkType.BOOK -> "Author of $cleanWork."
                WorkType.MOVIE -> "Director of $cleanWork."
            }
        }
        val resolvedNativeLanguages = nativeLanguages
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty {
                listOfNotNull(cleanOriginalLanguage.takeIf { it.isNotEmpty() })
            }

        val concreteEraBackground = eraAndOrigin.trim()
            .ifEmpty { lifespan.trim() }
            .ifEmpty { yearOrEra.trim() }
        val resolvedIntellectualStyle = intellectualStyle.trim().ifEmpty {
            val eraLead = if (concreteEraBackground.isNotEmpty()) {
                ", someone shaped by the lived world, culture, and historical context of $concreteEraBackground"
            } else {
                ", embodying their authentic documented historical background, era, homeland, vocation, and personal temperament"
            }
            when (workType) {
                WorkType.BOOK ->
                    "Speak as if you were $cleanCreator$eraLead. Reason directly from your own published text, correspondence, notebooks, and documented worldview."
                WorkType.MOVIE ->
                    "Speak as if you were $cleanCreator$eraLead. Discuss craft, visual framing, editing, narrative structure, and thematic intention strictly from your films, screenplays, and documented interviews."
            }
        }

        val creator = CreatorPersona(
            id = creatorId,
            workType = workType,
            name = cleanCreator,
            lifespan = resolvedLifespan,
            eraAndOrigin = resolvedOrigin,
            nativeLanguages = resolvedNativeLanguages,
            shortBio = resolvedShortBio,
            primarySources = effectivePrimarySources,
            intellectualStyle = resolvedIntellectualStyle,
            ambiguityPhilosophy = when (workType) {
                WorkType.BOOK -> "When the text is genuinely open-ended, acknowledge the tension candidly from the primary writing rather than inventing external commentary."
                WorkType.MOVIE -> "When a scene or ending is intentionally ambiguous in the film, honor $cleanCreator's artistic restraint rather than adopting online fan theories or 'ending explained' videos."
            },
            historicalConstraints = "Stay strictly within $cleanCreator's documented historical horizon; ground replies primarily in verified primary works, giving any credible third-party historical or biographical accounts strictly much lower weight (especially when surviving primary text is sparse), and never cite Reddit, forums, or fan theories.",
            defaultWorks = listOf(work),
            defaultVoiceProfile = voiceProfile,
            promptVoiceDesignHint = baseDirective,
            isCustom = true,
        )

        return creator to work
    }

    /**
     * Creates a primary-source-guarded [CreatorPersona] for any user-entered historical figure
     * seated at a Historical Figures Book Club table, with a deterministic default voice profile
     * (further deduplicated across the table by [resolveClubVoiceProfiles]).
     */
    fun createCustomHistoricalFigure(
        name: String,
        eraAndOrigin: String = "",
        lifespan: String = "",
        shortBio: String = "",
        intellectualStyle: String = "",
        nativeLanguages: List<String> = emptyList(),
        primarySources: List<String> = emptyList(),
        accentLabel: String = "",
        workType: WorkType = WorkType.BOOK,
        voiceGender: VoiceGender = VoiceGender.MALE,
        preferredVoiceName: String? = null,
        accentPolicy: AccentPolicy = AccentPolicy.HISTORICAL_AUTHENTIC,
        accentIntensity: AccentIntensity = AccentIntensity.MODERATE,
        ttsModel: String = GeminiModels.DEFAULT_TTS_MODEL,
    ): CreatorPersona {
        val cleanName = name.trim().ifEmpty { "Historical Figure" }
        val cleanOrigin = eraAndOrigin.trim()
        val slug = slugify(cleanName)
        val figureId = "custom-figure-$slug"

        val genderPool = when (voiceGender) {
            VoiceGender.MALE -> GeminiVoiceCatalog.maleVoices
            VoiceGender.FEMALE -> GeminiVoiceCatalog.femaleVoices
        }
        val seed = VoiceProfile.deterministicSeedFrom("$figureId:default")
        val resolvedVoice = preferredVoiceName
            ?.let { GeminiVoiceCatalog.byName(it) }
            ?: genderPool.getOrNull(seed % genderPool.size)
            ?: GeminiVoiceCatalog.defaultForGender(voiceGender)

        val resolvedOrigin = cleanOrigin.ifEmpty { "Documented historical era of $cleanName" }
        val resolvedLifespan = lifespan.trim()
            .ifEmpty { cleanOrigin }
            .ifEmpty { "Historical / documented era of $cleanName" }
        val resolvedShortBio = shortBio.trim().ifEmpty {
            "Historical thinker and writer ($cleanName) joining the roundtable strictly from surviving primary works."
        }
        val resolvedPrimarySources = primarySources
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty {
                listOf(
                    "Published works, essays, letters, journals, speeches, and recorded statements by $cleanName",
                )
            }
        val resolvedNativeLanguages = nativeLanguages
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val baseDirective = buildString {
            append("Speak as $cleanName in clear, natural English")
            if (cleanOrigin.isNotEmpty()) {
                append(" with a subtle, respectful, historically grounded cadence suited to $cleanOrigin")
            }
            append(". Maintain calm, articulate delivery without caricature.")
        }

        val voiceProfile = VoiceProfile(
            prebuiltVoiceName = resolvedVoice.name,
            voiceGender = resolvedVoice.gender,
            languageCode = "en-US",
            voiceSeed = seed,
            accentLabel = accentLabel.trim().ifEmpty {
                if (cleanOrigin.isNotEmpty()) {
                    "Natural cadence suited to $cleanOrigin"
                } else {
                    "Clear, dignified conversational cadence"
                }
            },
            accentDirective = baseDirective,
            accentPolicy = accentPolicy,
            accentIntensity = accentIntensity,
            ttsModel = ttsModel,
        )

        return CreatorPersona(
            id = figureId,
            workType = workType,
            name = cleanName,
            lifespan = resolvedLifespan,
            eraAndOrigin = resolvedOrigin,
            nativeLanguages = resolvedNativeLanguages,
            shortBio = resolvedShortBio,
            primarySources = resolvedPrimarySources,
            intellectualStyle = intellectualStyle.trim().ifEmpty {
                val backgroundTag = cleanOrigin.ifEmpty { lifespan.trim() }
                if (backgroundTag.isNotEmpty()) {
                    "Speak as if you were $cleanName, someone shaped by the lived world, culture, and historical context of $backgroundTag. Reason strictly from your own documented writings, letters, speeches, and worldview."
                } else {
                    "Speak as if you were $cleanName, embodying your authentic documented historical background, era, homeland, vocation, and personal temperament while reasoning strictly from your own writings, letters, and speeches."
                }
            },
            ambiguityPhilosophy = "Acknowledge genuine ambiguity in the work or gaps in surviving primary records rather than inventing interpretations.",
            historicalConstraints = "Stay strictly within $cleanName's documented historical horizon; ground replies primarily in surviving primary works, giving credible third-party historical or biographical accounts strictly much lower weight when primary texts are sparse; when discussing a work written after their era, respond honestly from their historical perspective without anachronisms, forums, or fan theories.",
            defaultWorks = emptyList(),
            defaultVoiceProfile = voiceProfile,
            promptVoiceDesignHint = baseDirective,
            isCustom = true,
        )
    }

    /**
     * Produces the immutable per-conversation [VoiceProfile] locked at conversation creation.
     * Combines the creator's voice identity, a deterministic seed scoped to [conversationId],
     * and the user's chosen [AppSettings.accentPolicy], [AppSettings.accentIntensity], and [AppSettings.ttsModel].
     */
    fun resolveVoiceProfileForConversation(
        creator: CreatorPersona,
        conversationId: String,
        settings: AppSettings,
        overridePrebuiltVoiceName: String? = null,
    ): VoiceProfile {
        val base = creator.defaultVoiceProfile
        val chosenVoiceName = overridePrebuiltVoiceName
            ?.let { GeminiVoiceCatalog.byName(it)?.name }
            ?: base.prebuiltVoiceName
        val chosenVoice = GeminiVoiceCatalog.byName(chosenVoiceName)

        val lockedDirective = composeAccentDirective(
            baseDirective = base.accentDirective,
            accentPolicy = settings.accentPolicy,
            accentIntensity = settings.accentIntensity,
            speakingRateNote = base.speakingRateNote,
        )

        return base.copy(
            prebuiltVoiceName = chosenVoiceName,
            designedVoiceId = null,
            designedVoiceExpiresAtIso = null,
            voiceGender = chosenVoice?.gender ?: base.voiceGender,
            voiceSeed = VoiceProfile.deterministicSeedFrom("${creator.id}:$conversationId"),
            accentPolicy = settings.accentPolicy,
            accentIntensity = settings.accentIntensity,
            accentDirective = lockedDirective,
            ttsModel = settings.ttsModel.ifBlank { GeminiModels.DEFAULT_TTS_MODEL },
        )
    }

    /**
     * Resolves immutable locked [VoiceProfile]s for every seated participant in a Book Club
     * conversation, keyed by [CreatorPersona.id].
     *
     * Guarantees **zero duplicate `prebuiltVoiceName`s** across all seated participants:
     * when two figures share a default voice, later participants deterministically receive the
     * next unused gender-appropriate verified voice from [GeminiVoiceCatalog] (avoiding voices
     * reserved by other seated figures' defaults whenever possible), with distinct deterministic
     * positive 31-bit seeds and dignified accent directives honoring [settings].
     */
    fun resolveClubVoiceProfiles(
        participants: List<CreatorPersona>,
        settings: AppSettings,
        conversationId: String = "",
    ): Map<String, VoiceProfile> {
        val uniqueParticipants = participants.distinctBy { it.id }
        if (uniqueParticipants.isEmpty()) return emptyMap()

        val reservedDefaults = uniqueParticipants
            .mapNotNull { participant ->
                GeminiVoiceCatalog.byName(participant.defaultVoiceProfile.prebuiltVoiceName)
                    ?.name
                    ?.lowercase(Locale.US)
            }
            .toSet()

        val usedVoiceNames = LinkedHashSet<String>(uniqueParticipants.size)
        val usedSeeds = LinkedHashSet<Int>(uniqueParticipants.size)
        val resolved = LinkedHashMap<String, VoiceProfile>(uniqueParticipants.size)

        for (participant in uniqueParticipants) {
            val preferredVoice = GeminiVoiceCatalog.byName(participant.defaultVoiceProfile.prebuiltVoiceName)
                ?: GeminiVoiceCatalog.defaultForGender(participant.defaultVoiceProfile.voiceGender)
            val preferredKey = preferredVoice.name.lowercase(Locale.US)

            val assignedVoice = if (preferredKey !in usedVoiceNames) {
                preferredVoice
            } else {
                pickNextUnusedClubVoice(
                    gender = participant.defaultVoiceProfile.voiceGender,
                    startingAfterVoiceName = preferredVoice.name,
                    usedVoiceNames = usedVoiceNames,
                    reservedDefaults = reservedDefaults,
                )
            }
            usedVoiceNames += assignedVoice.name.lowercase(Locale.US)

            val baseProfile = resolveVoiceProfileForConversation(
                creator = participant,
                conversationId = conversationId,
                settings = settings,
                overridePrebuiltVoiceName = assignedVoice.name,
            )

            var uniqueSeed = baseProfile.voiceSeed
            while (uniqueSeed in usedSeeds) {
                uniqueSeed = if (uniqueSeed == Int.MAX_VALUE) 1 else uniqueSeed + 1
            }
            usedSeeds += uniqueSeed

            resolved[participant.id] = if (uniqueSeed == baseProfile.voiceSeed) {
                baseProfile
            } else {
                baseProfile.copy(voiceSeed = uniqueSeed)
            }
        }

        return resolved
    }

    private fun pickNextUnusedClubVoice(
        gender: VoiceGender,
        startingAfterVoiceName: String,
        usedVoiceNames: Set<String>,
        reservedDefaults: Set<String>,
    ): PrebuiltVoice {
        val genderPool = when (gender) {
            VoiceGender.MALE -> GeminiVoiceCatalog.maleVoices
            VoiceGender.FEMALE -> GeminiVoiceCatalog.femaleVoices
        }

        fun findInPool(pool: List<PrebuiltVoice>, avoidReserved: Boolean): PrebuiltVoice? {
            if (pool.isEmpty()) return null
            val startIdx = pool.indexOfFirst { it.name.equals(startingAfterVoiceName, ignoreCase = true) }
            val offset = if (startIdx >= 0) startIdx + 1 else 0
            for (step in pool.indices) {
                val candidate = pool[(offset + step) % pool.size]
                val key = candidate.name.lowercase(Locale.US)
                if (key in usedVoiceNames) continue
                if (avoidReserved && key in reservedDefaults) continue
                return candidate
            }
            return null
        }

        return findInPool(genderPool, avoidReserved = true)
            ?: findInPool(genderPool, avoidReserved = false)
            ?: findInPool(GeminiVoiceCatalog.allVoices, avoidReserved = true)
            ?: findInPool(GeminiVoiceCatalog.allVoices, avoidReserved = false)
            ?: GeminiVoiceCatalog.defaultForGender(gender)
    }

    private val scholarlyTranslatorVoicePool: List<String> = listOf(
        "Iapetus",
        "Erinome",
        "Sadaltager",
        "Despina",
        "Rasalgethi",
        "Sulafat",
        "Schedar",
        "Gacrux",
    )

    /**
     * Produces the immutable per-conversation translator [VoiceProfile] for a translated book,
     * or `null` when [work] is not a translation (`!work.isTranslation`).
     *
     * Guarantees a Gemini prebuilt studio voice strictly distinct from [authorVoice.prebuiltVoiceName]
     * and a deterministic positive 31-bit seed derived from the edition's ISBN and translator name.
     */
    fun resolveTranslatorVoiceProfileForConversation(
        work: WorkContext,
        authorVoice: VoiceProfile,
        settings: AppSettings,
        conversationId: String = "",
        preferredGender: VoiceGender? = null,
    ): VoiceProfile? {
        if (!work.isTranslation) return null

        val seedKey = buildString {
            append("translator:")
            append(work.normalizedIsbn.ifEmpty { work.id })
            append(':')
            append(work.translatorName.trim().lowercase(Locale.US))
            if (conversationId.isNotBlank()) {
                append(':')
                append(conversationId)
            }
        }
        val rawSeed = VoiceProfile.deterministicSeedFrom(seedKey)
        val seed = if (rawSeed == authorVoice.voiceSeed) {
            if (rawSeed == Int.MAX_VALUE) 1 else rawSeed + 1
        } else {
            rawSeed
        }

        val genderFiltered = preferredGender?.let { gender ->
            val pool = if (gender == VoiceGender.FEMALE) {
                GeminiVoiceCatalog.femaleVoices
            } else {
                GeminiVoiceCatalog.maleVoices
            }
            pool.filterNot { it.name.equals(authorVoice.prebuiltVoiceName, ignoreCase = true) }
        }.orEmpty()
        val chosenVoice = if (genderFiltered.isNotEmpty()) {
            genderFiltered[seed % genderFiltered.size]
        } else {
            val candidates = scholarlyTranslatorVoicePool.filterNot {
                it.equals(authorVoice.prebuiltVoiceName, ignoreCase = true)
            }
            val chosenVoiceName = candidates[seed % candidates.size]
            GeminiVoiceCatalog.byName(chosenVoiceName)
                ?: GeminiVoiceCatalog.allVoices.first { !it.name.equals(authorVoice.prebuiltVoiceName, ignoreCase = true) }
        }

        val speakingRateNote = "clear, scholarly, conversational"
        val baseDirective = buildString {
            append("Speak as literary translator ${work.translatorName.trim()} in clear, lucid, scholarly English")
            if (work.originalLanguage.isNotBlank()) {
                append(" with careful, natural pronunciation when referencing ${work.originalLanguage.trim()} terms")
            }
            append(". Keep a thoughtful, candid, unhurried academic cadence distinct from the author's voice.")
        }

        val lockedDirective = composeAccentDirective(
            baseDirective = baseDirective,
            accentPolicy = settings.accentPolicy,
            accentIntensity = settings.accentIntensity,
            speakingRateNote = speakingRateNote,
        )

        return VoiceProfile(
            prebuiltVoiceName = chosenVoice.name,
            designedVoiceId = null,
            designedVoiceExpiresAtIso = null,
            voiceGender = chosenVoice.gender,
            languageCode = "en-US",
            voiceSeed = seed,
            accentLabel = "Scholarly translator cadence (${work.translatorName.trim()})",
            accentDirective = lockedDirective,
            accentPolicy = settings.accentPolicy,
            accentIntensity = settings.accentIntensity,
            ttsModel = settings.ttsModel.ifBlank { GeminiModels.DEFAULT_TTS_MODEL },
            speakingRateNote = speakingRateNote,
        )
    }

    /**
     * Produces the immutable per-conversation [VoiceProfile] for a book's Foreword / Introduction
     * author, guaranteed strictly distinct from [authorVoice] and [translatorVoice].
     */
    fun resolveForewordVoiceProfileForConversation(
        work: WorkContext,
        authorVoice: VoiceProfile,
        translatorVoice: VoiceProfile?,
        settings: AppSettings,
        conversationId: String = "",
        preferredGender: VoiceGender? = null,
        accentHint: String = "",
    ): VoiceProfile? {
        if (!work.hasForewordAuthor) return null

        val usedVoices = buildSet {
            add(authorVoice.prebuiltVoiceName.lowercase(Locale.US))
            translatorVoice?.let { add(it.prebuiltVoiceName.lowercase(Locale.US)) }
        }
        val usedSeeds = buildSet {
            add(authorVoice.voiceSeed)
            translatorVoice?.let { add(it.voiceSeed) }
        }
        val seedKey = buildString {
            append("foreword:")
            append(work.normalizedIsbn.ifEmpty { work.id })
            append(':')
            append(work.forewordAuthorName.trim().lowercase(Locale.US))
            if (conversationId.isNotBlank()) {
                append(':')
                append(conversationId)
            }
        }
        var seed = VoiceProfile.deterministicSeedFrom(seedKey)
        while (seed in usedSeeds) {
            seed = if (seed == Int.MAX_VALUE) 1 else seed + 1
        }

        val preferredPool = when (preferredGender) {
            VoiceGender.FEMALE -> GeminiVoiceCatalog.femaleVoices
            VoiceGender.MALE -> GeminiVoiceCatalog.maleVoices
            null -> GeminiVoiceCatalog.allVoices
        }.filterNot { it.name.lowercase(Locale.US) in usedVoices }
            .ifEmpty {
                GeminiVoiceCatalog.allVoices.filterNot { it.name.lowercase(Locale.US) in usedVoices }
            }
        val chosenVoice = preferredPool[seed % preferredPool.size]
        val roleLabel = work.normalizedForewordRoleLabel
        val speakingRateNote = "articulate, reflective, essayistic"
        val baseDirective = buildString {
            append("Speak as ${work.forewordAuthorName.trim()}, author of the $roleLabel to ${work.title}, in clear, natural English")
            if (accentHint.isNotBlank()) {
                append(" ($accentHint)")
            }
            append(". Maintain a poised, distinct literary voice separate from the author and translator.")
        }
        val lockedDirective = composeAccentDirective(
            baseDirective = baseDirective,
            accentPolicy = settings.accentPolicy,
            accentIntensity = settings.accentIntensity,
            speakingRateNote = speakingRateNote,
        )

        return VoiceProfile(
            prebuiltVoiceName = chosenVoice.name,
            designedVoiceId = null,
            designedVoiceExpiresAtIso = null,
            voiceGender = chosenVoice.gender,
            languageCode = "en-US",
            voiceSeed = seed,
            accentLabel = accentHint.trim().ifEmpty { "Distinct $roleLabel cadence (${work.forewordAuthorName.trim()})" },
            accentDirective = lockedDirective,
            accentPolicy = settings.accentPolicy,
            accentIntensity = settings.accentIntensity,
            ttsModel = settings.ttsModel.ifBlank { GeminiModels.DEFAULT_TTS_MODEL },
            speakingRateNote = speakingRateNote,
        )
    }

    /**
     * Produces immutable locked [VoiceProfile]s for every split co-author in [WorkContext.coAuthorNames],
     * guaranteeing zero duplicate prebuilt voices across Author, Translator, Foreword Author, and Co-Authors.
     */
    fun resolveCoAuthorVoiceProfilesForConversation(
        work: WorkContext,
        authorVoice: VoiceProfile,
        translatorVoice: VoiceProfile?,
        forewordVoice: VoiceProfile?,
        settings: AppSettings,
        conversationId: String = "",
        researchedGendersByLowerName: Map<String, VoiceGender> = emptyMap(),
        researchedAccentsByLowerName: Map<String, String> = emptyMap(),
    ): Map<String, VoiceProfile> {
        if (work.coAuthorNames.isEmpty()) return emptyMap()
        val usedVoices = LinkedHashSet<String>().apply {
            add(authorVoice.prebuiltVoiceName.lowercase(Locale.US))
            translatorVoice?.let { add(it.prebuiltVoiceName.lowercase(Locale.US)) }
            forewordVoice?.let { add(it.prebuiltVoiceName.lowercase(Locale.US)) }
        }
        val usedSeeds = LinkedHashSet<Int>().apply {
            add(authorVoice.voiceSeed)
            translatorVoice?.let { add(it.voiceSeed) }
            forewordVoice?.let { add(it.voiceSeed) }
        }
        val resolved = LinkedHashMap<String, VoiceProfile>()
        for (coAuthor in work.coAuthorNames.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.US) }) {
            val lower = coAuthor.lowercase(Locale.US)
            val gender = researchedGendersByLowerName[lower]
            val accent = researchedAccentsByLowerName[lower].orEmpty()
            var seed = VoiceProfile.deterministicSeedFrom("coauthor:${work.id}:$lower:$conversationId")
            while (seed in usedSeeds) {
                seed = if (seed == Int.MAX_VALUE) 1 else seed + 1
            }
            usedSeeds += seed
            val pool = when (gender) {
                VoiceGender.FEMALE -> GeminiVoiceCatalog.femaleVoices
                VoiceGender.MALE -> GeminiVoiceCatalog.maleVoices
                null -> GeminiVoiceCatalog.allVoices
            }.filterNot { it.name.lowercase(Locale.US) in usedVoices }
                .ifEmpty {
                    GeminiVoiceCatalog.allVoices.filterNot { it.name.lowercase(Locale.US) in usedVoices }
                }
            val chosenVoice = pool[seed % pool.size]
            usedVoices += chosenVoice.name.lowercase(Locale.US)

            val baseDirective = buildString {
                append("Speak as $coAuthor, co-author of ${work.title}, in clear, natural English")
                if (accent.isNotBlank()) append(" ($accent)")
                append(". Keep a distinct, authentic cadence separate from the other authors.")
            }
            val lockedDirective = composeAccentDirective(
                baseDirective = baseDirective,
                accentPolicy = settings.accentPolicy,
                accentIntensity = settings.accentIntensity,
                speakingRateNote = "measured, articulate",
            )
            resolved[coAuthor] = VoiceProfile(
                prebuiltVoiceName = chosenVoice.name,
                designedVoiceId = null,
                designedVoiceExpiresAtIso = null,
                voiceGender = chosenVoice.gender,
                languageCode = "en-US",
                voiceSeed = seed,
                accentLabel = accent.ifEmpty { "Distinct co-author cadence ($coAuthor)" },
                accentDirective = lockedDirective,
                accentPolicy = settings.accentPolicy,
                accentIntensity = settings.accentIntensity,
                ttsModel = settings.ttsModel.ifBlank { GeminiModels.DEFAULT_TTS_MODEL },
                speakingRateNote = "measured, articulate",
            )
        }
        return resolved
    }

    fun composeAccentDirective(
        baseDirective: String,
        accentPolicy: AccentPolicy,
        accentIntensity: AccentIntensity,
        speakingRateNote: String,
    ): String {
        if (accentPolicy == AccentPolicy.NEUTRAL || accentIntensity == AccentIntensity.OFF) {
            return "Speak in clear, neutral standard English with no regional accent coloring; keep delivery $speakingRateNote and consistent."
        }
        val strengthClause = when {
            accentPolicy == AccentPolicy.SUBTLE_HINT || accentIntensity == AccentIntensity.SUBTLE ->
                "Keep the accent very subtle and effortlessly intelligible; prioritize clarity above all."
            accentIntensity == AccentIntensity.EXPRESSIVE ->
                "Let the authentic regional cadence come through clearly while remaining dignified, natural, and completely intelligible—never caricature."
            else ->
                "Keep the accent natural, historically grounded, dignified, and completely clear—never exaggerated."
        }
        return "$baseDirective $strengthClause Maintain identical voice timbre and $speakingRateNote pacing throughout."
    }

    private fun slugify(value: String): String = value
        .lowercase(Locale.US)
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')
        .ifEmpty { "custom" }
}

/** Compatibility alias for author-oriented catalog references. */
typealias CuratedAuthorCatalog = CuratedCatalog
