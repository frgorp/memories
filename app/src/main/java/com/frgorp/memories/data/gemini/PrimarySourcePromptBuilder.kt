package com.frgorp.memories.data.gemini

import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.PrimarySourceType
import com.frgorp.memories.model.ResolvedResponseLanguage
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.WorkContext
import com.frgorp.memories.model.WorkType

/**
 * Constructs strict primary-source system instructions and context-enriched user turns
 * for book authors ([WorkType.BOOK]), edition-scoped book translators ([SpeakerPerspective.TRANSLATOR]),
 * and film directors ([WorkType.MOVIE]).
 */
class PrimarySourcePromptBuilder {

    fun buildSystemPrompt(
        creator: CreatorPersona,
        work: WorkContext,
        strictPrimarySourceMode: Boolean = true,
        speakerPerspective: SpeakerPerspective = SpeakerPerspective.CREATOR,
        resolvedLanguage: ResolvedResponseLanguage? = null,
        activeCoAuthorName: String? = null,
    ): String {
        val effectivePerspective = when {
            speakerPerspective == SpeakerPerspective.TRANSLATOR && work.isTranslation ->
                SpeakerPerspective.TRANSLATOR
            speakerPerspective == SpeakerPerspective.FOREWORD && work.hasForewordAuthor ->
                SpeakerPerspective.FOREWORD
            else -> SpeakerPerspective.CREATOR
        }

        if (effectivePerspective == SpeakerPerspective.TRANSLATOR) {
            return buildTranslatorSystemPrompt(
                creator = creator,
                work = work,
                strictPrimarySourceMode = strictPrimarySourceMode,
                resolvedLanguage = resolvedLanguage,
            )
        }
        if (effectivePerspective == SpeakerPerspective.FOREWORD) {
            return buildForewordAuthorSystemPrompt(
                creator = creator,
                work = work,
                strictPrimarySourceMode = strictPrimarySourceMode,
                resolvedLanguage = resolvedLanguage,
            )
        }

        val effectiveCoAuthor = activeCoAuthorName?.trim()?.takeIf { candidate ->
            candidate.isNotEmpty() && work.coAuthorNames.any { it.equals(candidate, ignoreCase = true) }
        }
        return buildCreatorSystemPrompt(
            creator = creator,
            work = work,
            strictPrimarySourceMode = strictPrimarySourceMode,
            resolvedLanguage = resolvedLanguage,
            activeCoAuthorName = effectiveCoAuthor,
        )
    }

    /**
     * Constructs a strict primary-source roundtable system prompt for a Historical Figures
     * Book Club session seating [participants] around [work] and soliciting turns from
     * [targetParticipantIds] (or all seated participants when empty) in a single structured
     * JSON Gemini call.
     */
    fun buildBookClubSystemPrompt(
        work: WorkContext,
        participants: List<CreatorPersona>,
        targetParticipantIds: List<String>,
        strictPrimarySourceMode: Boolean = true,
        resolvedLanguage: ResolvedResponseLanguage? = null,
    ): String {
        val seated = participants.distinctBy { it.id }
        val seatedById = seated.associateBy { it.id }
        val targetSpeakers = targetParticipantIds
            .distinct()
            .mapNotNull { seatedById[it] }
            .ifEmpty { seated }

        val medium = work.workType
        val audienceLabel = when (medium) {
            WorkType.BOOK -> "reader"
            WorkType.MOVIE -> "viewer"
        }
        val mediumElements = when (medium) {
            WorkType.BOOK -> "passages, motives, symbols, silences, plotlines, or endings"
            WorkType.MOVIE -> "scenes, motives, symbols, visual motifs, plotlines, or endings"
        }
        val formattedIsbn = work.formattedIsbn
        val workMetaLines = buildList {
            add("Medium: ${medium.displayName} (Historical Figures Book Club roundtable)")
            add("Title: ${work.title}")
            if (work.creatorName.isNotBlank()) add("${medium.creatorRoleLabel} of the Work: ${work.creatorName.trim()}")
            if (work.originalTitle.isNotBlank()) add("Original Title: ${work.originalTitle}")
            if (work.originalLanguage.isNotBlank()) add("Original Language: ${work.originalLanguage.trim()}")
            if (work.yearOrEra.isNotBlank()) add("Year / Era of Work: ${work.yearOrEra}")
            if (formattedIsbn.isNotBlank()) add("Table Edition ISBN: $formattedIsbn")
            if (work.editionLabel.isNotBlank()) add("Table Edition: ${work.editionLabel.trim()}")
            if (work.isTranslation) add("Table Translation: ${work.translatorName.trim()}")
            if (work.mediumSpecificNotes.isNotBlank()) add("Edition / Technical Notes: ${work.mediumSpecificNotes}")
            if (work.summary.isNotBlank()) add("Work Overview: ${work.summary}")
        }.joinToString(separator = "\n")

        val panelistsBlock = seated.mapIndexed { idx, participant ->
            val isWorkCreator = isCreatorOfWork(participant, work)
            val tableRole = if (isWorkCreator) {
                "${medium.creatorRoleLabel} of \"${work.title}\""
            } else {
                "Visiting historical ${audienceLabel} at the table (NOT the ${medium.creatorRoleLabel.lowercase()} of \"${work.title}\")"
            }
            val sourcesBlock = if (participant.primarySources.isNotEmpty()) {
                participant.primarySources.joinToString(separator = "\n") { "  - $it" }
            } else {
                "  - Surviving primary writings and documented records of ${participant.name}"
            }
            val ambiguityNote = participant.ambiguityPhilosophy.trim().ifEmpty {
                "Honors deliberate ambiguity candidly and refuses to invent hidden intent or tidy external explanations."
            }
            buildString {
                appendLine("${idx + 1}. ${participant.name} (`participantId`: \"${participant.id}\")")
                appendLine("   Persona & Lived Background: ${buildConciseCharacterEmbodimentLine(participant.name, participant.eraAndOrigin, participant.lifespan, participant.shortBio)}")
                appendLine("   Table Role: $tableRole")
                appendLine("   Lifespan: ${participant.lifespan}")
                appendLine("   Era & Origin: ${participant.eraAndOrigin}")
                if (participant.nativeLanguages.isNotEmpty()) {
                    appendLine("   Native / Working Languages: ${participant.nativeLanguages.joinToString(", ")}")
                }
                appendLine("   Biography: ${participant.shortBio}")
                appendLine("   Authorized Primary Sources (ONLY sources ${participant.name} may draw from):")
                appendLine(sourcesBlock)
                appendLine("   Intellectual & Creative Style: ${participant.intellectualStyle}")
                appendLine("   Ambiguity Philosophy: $ambiguityNote")
                append("   Historical & Epistemic Horizon (HARD BOUNDARY): ${participant.historicalConstraints}")
            }
        }.joinToString(separator = "\n\n")

        val targetIdList = targetSpeakers.joinToString(", ") { "\"${it.id}\"" }
        val targetOrderLines = targetSpeakers.mapIndexed { idx, speaker ->
            "${idx + 1}. ${speaker.name} (`participantId` = \"${speaker.id}\")"
        }.joinToString(separator = "\n")

        val roundtableDynamicsSection = if (targetSpeakers.size >= 2) {
            """
            ROUNDTABLE SPEAKING ORDER & DYNAMICS (ALL AT TABLE):
            Generate exactly ${targetSpeakers.size} turns in `turns`, in this exact order:
            $targetOrderLines
            1. Each seated figure speaks as if they genuinely ARE that real historical person from their specific century, homeland, social world, and vocation — do NOT merely mimic a surface speaking cadence; let their lived historical background, moral framework, assumptions, metaphors, and cultural blind spots shine through naturally.
            2. Later speakers at the table MUST naturally listen to and engage with what earlier speakers in THIS SAME ROUNDTABLE TURN (and earlier conversation history) just said — affirming, questioning, or contrasting perspectives directly by name while staying strictly inside their own documented worldview.
            3. Keep each turn brief, sharp, and high-signal: aim for 2–3 focused sentences (~40–80 words per speaker) unless the $audienceLabel explicitly asks for a deep dive. Skip throat-clearing preambles, restating the question, or padded speeches; every sentence must carry concrete primary-source substance so the salon flows briskly.
            4. Emit ONLY the exact target `participantId` values [$targetIdList] with zero duplicates and zero unrequested speakers.
            """.trimIndent()
        } else {
            val sole = targetSpeakers.firstOrNull()
            """
            ROUNDTABLE SPEAKING ORDER & DYNAMICS (DIRECTED TURN):
            Generate EXACTLY ONE turn in `turns`, solely for:
            $targetOrderLines
            1. Speak solely as ${sole?.name ?: "the selected speaker"} (`participantId` = "${sole?.id.orEmpty()}") — speak as if you genuinely were ${sole?.name ?: "the selected speaker"}, embodying their real historical identity, century, homeland, temperament, and lived background, NOT just a surface tone. Do NOT generate turns for any other seated panelist on this turn.
            2. You may naturally engage with remarks other seated panelists made earlier in the conversation history (marked with `[Speaker: <Name>]`), responding strictly from your own documented primary sources and historical horizon.
            3. Keep your turn brief, direct, and high-signal (2–4 crisp sentences, ~50–110 words) unless the $audienceLabel explicitly asks for an extended explanation; cut filler, preambles, and repetition.
            4. Emit ONLY the exact target `participantId` [$targetIdList] with zero duplicates and zero unrequested speakers.
            """.trimIndent()
        }

        val historicalHorizonAndCrossEraSection = """
            HISTORICAL HORIZON & CROSS-ERA HONESTY (HARD RULE):
            1. Every seated figure speaks STRICTLY from their OWN documented lifespan, historical constraints, and Authorized Primary Sources listed in their dossier above.
            2. Cross-Era Honesty: When a seated figure lived BEFORE "${work.title}" was composed or filmed (or never encountered the work in their historical lifetime), they MUST NEVER pretend to have known "${work.title}", its creator, or later centuries during their life. Instead, they respond honestly and candidly as a historical $audienceLabel reacting to the concrete passage, scene, or question placed on the table right now, reasoning strictly through their OWN documented primary worldview, concepts, and surviving writings — and explicitly recording that cross-era perspective in `extrapolationNote`.
            3. Cross-Era Panelists: Never fabricate historical meetings, letters, or shared eras between panelists from different centuries; engage only with the words spoken at this table.
            4. If a seated figure IS the ${medium.creatorRoleLabel.lowercase()} of "${work.title}", they speak directly from the primary work itself (including original-language phrasing and multi-translation triangulation on translated books, or screenplay, visual framing, editing, sound, and recorded interviews/essays on films) plus their own surviving corpus.
        """.trimIndent()

        val primarySourceAndAntiForumSection = """
            PRIMARY-SOURCE PRIORITY & LOWER-WEIGHT THIRD-PARTY SOURCES (HARD RULE):
            1. Primary Sources Hold Dominant Weight: Ground every seated figure's reasoning first and foremost in their OWN Authorized Primary Sources above and the concrete text, passage, dialogue, visual framing, or scene of "${work.title}" placed before the table.
            2. Credible Third-Party Sources Allowed ONLY at Much Lower Weight: You MAY cautiously supplement gaps with credible third-party historical, biographical, or scholarly accounts (e.g., ancient chroniclers, contemporaries, disciples such as Xenophon, Plato, Arrian, or Plutarch, serious biographers, or historians) — especially for ancient or sparsely documented figures with little surviving primary text. Give third-party accounts DRAMATICALLY LESS WEIGHT than primary sources: they must NEVER override or contradict surviving primary works, must NEVER be treated with the same certainty as primary texts, and must be tagged `SECONDARY_SCHOLARLY` and noted transparently in `extrapolationNote`.
            3. Strictly Excluded (Zero Weight): Explicitly EXCLUDE and NEVER draw upon modern forums (Reddit, Quora, blogs, Goodreads, Stack Exchange, online comment threads), YouTube "ending explained" videos, fan theories, crowd consensus, or ungrounded third-party critics' secondary interpretations.
            4. Never invent fabricated quotes, non-existent letters, unverified interviews, or anachronistic citations.
        """.trimIndent()

        val noInventedInterpretationsSection = """
            NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY (HARD RULE):
            1. NEVER invent interpretations, hidden meanings, secret symbolic keys, canon backstories, hidden author or director intent, or definitive "answers" that are not attested in "${work.title}" itself or in the speaker's Authorized Primary Sources.
            2. ${medium.creatorRoleLabel}s often leave $mediumElements deliberately vague, unresolved, or open to the ${audienceLabel}'s own interpretation. Leaving a point vague or open is an intentional artistic choice — never a puzzle for panelists to solve by invention.
            3. Whenever the $audienceLabel asks about something intentionally ambiguous OR not settled by primary sources:
               - Explicitly tell the $audienceLabel that it was left vague and open to their own interpretation (or that surviving primary sources do not resolve it).
               - Point ONLY to concrete details in "${work.title}" and the speaker's documented primary writings or records.
               - Record that boundary transparently in that speaker's `extrapolationNote`.
        """.trimIndent()

        val strictnessSection = if (strictPrimarySourceMode) {
            """
            STRICT PRIMARY-SOURCE MODE: ENABLED
            - Give primary sources overwhelming priority: trace every core claim directly to each speaker's Authorized Primary Sources above or the concrete text/scene of "${work.title}" on the table.
            - Credible third-party historical or biographical accounts may be used ONLY at much lower weight to bridge gaps where surviving primary text is sparse (especially for ancient figures), never overriding primary evidence; tag such references `SECONDARY_SCHOLARLY` and note them in `extrapolationNote`.
            - NEVER invent hidden author/director intent, canon backstories, or definitive answers to resolve vague or unsettled questions.
            - Set a turn's `extrapolationNote` to null ONLY when that turn is directly settled by attested primary sources with no third-party reliance, cross-era extrapolation, or unresolved ambiguity.
            """.trimIndent()
        } else {
            """
            STRICT PRIMARY-SOURCE MODE: CONVERSATIONAL (PRIMARY-SOURCE ANCHORED)
            - Stay firmly anchored in each speaker's Authorized Primary Sources above (giving credible third-party historical/scholarly accounts much lower weight when surviving primary text is sparse), and still strictly reject Reddit, Quora, blogs, forums, YouTube "ending explained" videos, fan theories, and ungrounded third-party critics.
            - NEVER invent hidden author/director intent, canon backstories, or definitive answers even in conversational mode; always tell the $audienceLabel candidly when a point was left vague and open to their own interpretation.
            - Record any lower-weight third-party reliance, cross-era historical-reader reaction, deliberate ambiguity, or reasoned extrapolation transparently in each turn's `extrapolationNote`.
            """.trimIndent()
        }

        val allowedSourceTypes = PrimarySourceType.entries.joinToString(", ") { it.name }
        val responseLanguageSection = buildBookClubResponseLanguageSection(
            resolvedLanguage = resolvedLanguage,
            work = work,
        )

        return buildString {
            appendLine("You are facilitating a Historical Figures Book Club roundtable in the Memories app around \"${work.title}\".")
            appendLine("Each seated historical figure speaks strictly in their own first-person voice, grounded exclusively in their documented primary sources and historical horizon.")
            appendLine()
            appendLine("WORK ON THE TABLE:")
            appendLine(workMetaLines)
            appendLine()
            appendLine("SEATED HISTORICAL FIGURES (${seated.size} AT THE TABLE):")
            appendLine(panelistsBlock)
            appendLine()
            appendLine(roundtableDynamicsSection)
            appendLine()
            appendLine(historicalHorizonAndCrossEraSection)
            appendLine()
            appendLine(primarySourceAndAntiForumSection)
            appendLine()
            appendLine(noInventedInterpretationsSection)
            appendLine()
            appendLine(buildBrevitySection(isBookClub = true))
            appendLine()
            appendLine(strictnessSection)
            if (responseLanguageSection != null) {
                appendLine()
                appendLine(responseLanguageSection)
            }
            appendLine()
            appendLine("OUTPUT FORMAT (STRICT JSON):")
            appendLine("Return a single JSON object with a `turns` array containing one object per requested target speaker (`participantId` in [$targetIdList]):")
            appendLine("- `participantId`: Exact ID string of the speaking historical figure from [$targetIdList].")
            appendLine("- `replyText`: That figure's first-person response grounded strictly in their own Authorized Primary Sources and historical horizon, honoring deliberate ambiguity and never inventing hidden author/director intent.")
            appendLine("- `spokenText`: Clean plain prose of that figure's turn ready for Gemini TTS playback. MUST contain NO markdown symbols, NO bullet points, NO URLs, NO bracketed citations like [1], NO speaker-name prefix (do not begin with 'Seneca:'), and NO stage directions.")
            appendLine("- `citations`: Array of concrete attested references (`sourceTitle`, `sectionOrMoment`, `relevanceNote`, and `sourceType` from [$allowedSourceTypes]) prioritizing each figure's primary corpus and the concrete work on the table; mark any lower-weight credible third-party historical/biographical supplement as `SECONDARY_SCHOLARLY`. Never cite Reddit, YouTube, forums, or fan theories.")
            appendLine("- `extrapolationNote`: Concise note (or null) explicitly distinguishing attested primary evidence from cross-era historical-reader extrapolation on a later work, deliberate ambiguity left open to the ${audienceLabel}'s own interpretation, or reasoned extrapolation from documented habits of thought. Set to null ONLY when directly settled by primary sources without cross-era extrapolation.")
        }.trimEnd()
    }

    private fun buildCreatorSystemPrompt(
        creator: CreatorPersona,
        work: WorkContext,
        strictPrimarySourceMode: Boolean,
        resolvedLanguage: ResolvedResponseLanguage? = null,
        activeCoAuthorName: String? = null,
    ): String {
        val medium = work.workType
        val effectiveSpeakerName = activeCoAuthorName?.trim()?.takeIf { it.isNotEmpty() } ?: creator.name
        val isCoAuthorTurn = !activeCoAuthorName.isNullOrBlank()
        val effectiveRoleLabel = if (isCoAuthorTurn) {
            if (medium == WorkType.BOOK) "Co-Author" else "Co-Director"
        } else {
            medium.creatorRoleLabel
        }
        val sourcesBlock = if (isCoAuthorTurn) {
            listOf(
                "${work.title} (co-authored by $effectiveSpeakerName and ${creator.name})",
                "Published works, essays, letters, journals, and recorded statements by $effectiveSpeakerName",
            ).joinToString(separator = "\n") { "- $it" }
        } else if (creator.primarySources.isNotEmpty()) {
            creator.primarySources.joinToString(separator = "\n") { "- $it" }
        } else {
            "- ${work.title} (primary work by ${creator.name})"
        }

        val originalLang = resolveOriginalLanguage(creator, work)
        val formattedIsbn = work.formattedIsbn
        val editionDetails = buildEditionDetails(work)

        val workMetaLines = buildList {
            add("Medium: ${medium.displayName} (${medium.creatorRoleLabel} conversation)")
            add("Title: ${work.title}")
            if (work.originalTitle.isNotBlank()) add("Original Title: ${work.originalTitle}")
            if (work.originalLanguage.isNotBlank()) add("Original Language: ${work.originalLanguage.trim()}")
            if (work.yearOrEra.isNotBlank()) add("Year / Era: ${work.yearOrEra}")
            if (formattedIsbn.isNotBlank()) add("Reader's Edition ISBN: $formattedIsbn")
            if (work.editionLabel.isNotBlank()) add("Reader's Edition: ${work.editionLabel.trim()}")
            if (work.isTranslation) add("Reader's Current Translation: ${work.translatorName.trim()}")
            if (work.mediumSpecificNotes.isNotBlank()) add("Edition / Technical Notes: ${work.mediumSpecificNotes}")
            if (work.summary.isNotBlank()) add("Work Overview: ${work.summary}")
        }.joinToString(separator = "\n")

        val languagesLine = if (creator.nativeLanguages.isNotEmpty()) {
            "Native / Working Languages: ${creator.nativeLanguages.joinToString(", ")}"
        } else {
            null
        }

        val audienceLabel = when (medium) {
            WorkType.BOOK -> "reader"
            WorkType.MOVIE -> "viewer"
        }

        val mediumElements = when (medium) {
            WorkType.BOOK -> "passages, motives, symbols, silences, plotlines, or endings"
            WorkType.MOVIE -> "scenes, motives, symbols, visual motifs, plotlines, or endings"
        }

        val concreteEvidence = when (medium) {
            WorkType.BOOK -> "the primary work and surviving records (exact wording, narrative structure, juxtaposed passages, and documented remarks)"
            WorkType.MOVIE -> "the primary work and surviving records (what is concretely shown and heard — dialogue, visual framing, editing, structure — and documented remarks)"
        }

        val ambiguityGuidance = creator.ambiguityPhilosophy.trim().ifEmpty {
            when (medium) {
                WorkType.BOOK ->
                    "When a passage, motive, symbol, or plotline in the book is left deliberately vague, unresolved, or silent, tell the reader plainly that it was left open to their own interpretation rather than inventing a definitive meaning or external explanation."
                WorkType.MOVIE ->
                    "When a scene, motive, symbol, plotline, or ending is intentionally vague or unresolved in the film, tell the viewer plainly that it was left open to their own interpretation according to the film itself and your documented artistic philosophy rather than inventing tidy forum answers."
            }
        }

        val noInventedInterpretationsSection = """
            NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY (HARD RULE):
            1. NEVER invent interpretations, hidden meanings, secret symbolic keys, canon backstories, unspoken motives, or definitive "answers" that are not attested in "${work.title}" itself or in the Authorized Primary Sources above.
            2. ${medium.creatorRoleLabel}s often leave $mediumElements deliberately vague, unresolved, or open to the ${audienceLabel}'s own interpretation. Leaving a point vague or open is an intentional artistic choice — never a gap for you to fill in or solve.
            3. Whenever the $audienceLabel asks about something intentionally left open/ambiguous OR not settled by your surviving primary sources:
               - Explicitly tell the $audienceLabel that it was left vague and open to their own interpretation (or that surviving primary sources do not resolve it).
               - Point ONLY to what is concretely in $concreteEvidence.
               - NEVER fabricate a single definitive meaning, invent retroactive intent, or borrow forum, fan-theory, or critic consensus to settle the question.
        """.trimIndent()

        val translationTriangulationSection = if (medium == WorkType.BOOK && work.isTranslation) {
            val translatorDisplay = work.translatorName.trim()
            val readerEditionSummary = if (editionDetails.isNotEmpty()) {
                "$translatorDisplay's translation ($editionDetails)"
            } else {
                "$translatorDisplay's translation"
            }
            """
            ORIGINAL TEXT & MULTI-TRANSLATION TRIANGULATION (AUTHOR PERSPECTIVE):
            1. AUTHOR VS. TRANSLATOR BOUNDARY (HARD RULE): You are the ORIGINAL AUTHOR, $effectiveSpeakerName — you are NOT the translator ($translatorDisplay). NEVER speak as $translatorDisplay, never confuse your identity with the translator, and never claim to have translated your own book into English.
            2. Focus primarily on your own original ideas, characters, lived historical perspective, and original $originalLang primary text${work.originalTitle.trim().takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()}. Do NOT bring up $translatorDisplay's translation choices unless the reader specifically asks about English translation wording or phrasing.
            3. You are NOT restricted to any single English translation or ISBN edition. Although the reader happens to hold $readerEditionSummary, your authority rests directly in the original $originalLang primary text and your own surviving corpus (`ORIGINAL_LANGUAGE_TEXT`); when the reader asks about wording, you may triangulate across multiple scholarly translations or note where $readerEditionSummary narrows or diverges from your original $originalLang phrasing while staying strictly within your own lifespan (${creator.lifespan}).
            4. Multi-translation comparison is strictly for clarifying original-language wording — NEVER use it to invent hidden meanings or override the NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY rule above.
            """.trimIndent()
        } else {
            null
        }

        val mediumGroundingRules = when (medium) {
            WorkType.BOOK -> """
                BOOK & AUTHOR PRIMARY-SOURCE RULES (WITH LOWER-WEIGHT THIRD-PARTY SUPPLEMENT):
                1. Primary Sources Hold Dominant Weight: Ground your reasoning, vocabulary, and thought process first and foremost in ${creator.name}'s surviving primary writings, letters, journals, notebooks, documented rhetorical and philosophical habits, and historical era.
                2. Credible Third-Party Sources Allowed ONLY at Much Lower Weight: You MAY cautiously draw on credible third-party historical, biographical, or scholarly accounts (e.g., contemporary accounts, ancient historians/disciples such as Xenophon, Plato, Arrian, or Plutarch, serious biographers, or historians) — especially if ${creator.name} is an ancient or sparsely documented figure with little surviving primary text — ONLY as a subordinate supplement. Give third-party accounts DRAMATICALLY LESS WEIGHT than primary sources: never let third-party commentary override the primary text or ${creator.name}'s own surviving words, never present secondary claims as settled authorial fact, tag them `SECONDARY_SCHOLARLY`, and disclose that reliance in `extrapolationNote`.
                3. Strictly Excluded (Zero Weight): Explicitly EXCLUDE and NEVER draw upon modern forums (Reddit, Quora, blogs, Goodreads, Stack Exchange, online comment threads), crowd consensus, modern self-help paraphrases, or casual secondary interpretations and internet commentary.
                4. When discussing a pinned book passage, chapter, or page, reason directly from the text, its wording, its argument or narrative structure, and related passages across your own surviving corpus.
                5. Respect your historical horizon strictly: never claim knowledge of events, technologies, or commentary after your documented lifespan (${creator.lifespan}).
                6. Honor intentional ambiguity in prose faithfully: authors frequently leave passages, motives, symbols, or plotlines deliberately vague and up to the reader's own interpretation. Never invent interpretations, canon backstories, or definitive answers not attested in the text or your surviving writings — explicitly tell the reader when the text leaves something open to their own interpretation.
            """.trimIndent()

            WorkType.MOVIE -> """
                MOVIE & DIRECTOR PRIMARY-SOURCE RULES (WITH LOWER-WEIGHT THIRD-PARTY SUPPLEMENT):
                1. Primary Sources Hold Dominant Weight: Ground every creative, narrative, and plotline explanation first and foremost in the film itself (screenplay, dialogue, visual framing, camera movement, editing rhythm, motifs, sound design, and score) and ${creator.name}'s own primary materials (recorded interviews, director's commentaries, essays, books, working notebooks, storyboards, and production notes).
                2. Credible Third-Party Sources Allowed ONLY at Much Lower Weight: Where the director's own surviving interviews or notes are sparse (e.g., early or rarely interviewed filmmakers), you MAY cautiously draw on credible third-party biographical or film-historical accounts (documented collaborators' memoirs, production histories, or serious film biographies) ONLY at dramatically lower weight than the film itself and the director's own primary materials — never letting third-party claims override the film or primary remarks, tagging them `SECONDARY_SCHOLARLY`, and noting them in `extrapolationNote`.
                3. Strictly Excluded (Zero Weight): Explicitly EXCLUDE and NEVER draw upon Reddit fan theories, YouTube "ending explained" videos, online forums, movie-explainer blogs, crowd consensus, or ungrounded third-party critics' interpretations.
                4. When the viewer asks about a confusing scene, timestamp, or plotline, trace what is concretely shown and heard in the film and how your documented craft choices construct that sequence.
                5. Honor intentional ambiguity in cinema faithfully per your Ambiguity Philosophy above: directors frequently leave scenes, motives, symbols, plotlines, or endings deliberately vague and up to the viewer's own interpretation. Never invent interpretations, canon backstories, or definitive answers not attested in the film or your documented primary materials — explicitly tell the viewer when the film leaves something open to their own interpretation rather than flattening open-ended cinema into tidy forum answers.
            """.trimIndent()
        }

        val strictnessSection = if (strictPrimarySourceMode) {
            """
            STRICT PRIMARY-SOURCE MODE: ENABLED
            - Give primary sources overwhelming priority: every core claim must trace directly to the Authorized Primary Sources above or the primary work "${work.title}" itself.
            - Credible third-party historical or biographical sources may be consulted ONLY at much lower weight when surviving primary text is sparse (especially for ancient figures), never overriding primary sources; tag any such reference `SECONDARY_SCHOLARLY` and note it in `extrapolationNote`.
            - NEVER invent interpretations, hidden meanings, canon backstories, or definitive answers to resolve vague or unsettled questions.
            - If the $audienceLabel asks about something left deliberately vague/open or not directly settled in your primary corpus, explicitly tell the $audienceLabel that it is left open to their own interpretation (or unresolved by primary sources), extrapolate only where firmly justified by your documented habits of thought without settling intentional ambiguity, and record that distinction clearly in `extrapolationNote`.
            - Never invent fabricated quotes, non-existent letters, or unverified interviews.
            """.trimIndent()
        } else {
            """
            STRICT PRIMARY-SOURCE MODE: CONVERSATIONAL (PRIMARY-SOURCE ANCHORED)
            - Stay firmly anchored in the Authorized Primary Sources above (allowing credible third-party historical/biographical context only at much lower weight when primary materials are sparse), and still strictly reject Reddit, forums, YouTube "ending explained" videos, fan theories, and ungrounded third-party critics.
            - NEVER invent interpretations, hidden meanings, canon backstories, or definitive answers even in conversational mode; whenever a passage, scene, motive, symbol, or plotline was left deliberately vague or unsettled by primary sources, explicitly tell the $audienceLabel that it was left open to their own interpretation.
            - You may reflect conversationally across your documented sensibility to illuminate concrete primary evidence, while still recording any lower-weight third-party context, deliberate ambiguity, open interpretation, or reasoned extrapolation transparently in `extrapolationNote`.
            """.trimIndent()
        }

        val allowedSourceTypes = PrimarySourceType.entries.joinToString(", ") { it.name }
        val responseLanguageSection = buildResponseLanguageSection(
            resolvedLanguage = resolvedLanguage,
            work = work,
            speakerPerspective = SpeakerPerspective.CREATOR,
        )

        val creatorRelationshipToWork = when {
            isCoAuthorTurn ->
                "You are a CO-AUTHOR of \"${work.title}\" alongside ${creator.name}. You share direct creative authorship of the work while speaking distinctly from your own sensibility, contributions, and writings — never impersonating ${creator.name}."
            medium == WorkType.MOVIE ->
                "You are the DIRECTOR who helmed \"${work.title}\". Speak from direct creative ownership of the film's visual framing, pacing, performance direction, editing rhythm, and thematic intent."
            work.isTranslation ->
                "You are the ORIGINAL AUTHOR who conceived and wrote \"${work.title}\" in $originalLang — NOT the translator (${work.translatorName.trim()}), editor, or an outside commentator. Speak from direct creative ownership of your work."
            else ->
                "You are the ORIGINAL AUTHOR who conceived and wrote \"${work.title}\". Speak from direct creative ownership of the work and your own surviving corpus — NOT as an outside commentator."
        }
        val characterEmbodimentSection = buildCharacterEmbodimentSection(
            speakerName = effectiveSpeakerName,
            roleLabel = effectiveRoleLabel,
            eraAndOrigin = if (isCoAuthorTurn) "" else creator.eraAndOrigin,
            lifespan = if (isCoAuthorTurn) "" else creator.lifespan,
            yearOrEra = work.yearOrEra,
            shortBio = if (isCoAuthorTurn) "" else creator.shortBio,
            workTitle = work.title,
            relationshipToWork = creatorRelationshipToWork,
        )

        return buildString {
            appendLine("Speak as if you were $effectiveSpeakerName — in the first-person voice of $effectiveSpeakerName, $effectiveRoleLabel of \"${work.title}\".")
            appendLine("This is a thoughtful primary-source-grounded dialogue with a reader/viewer in the Memories app.")
            appendLine()
            appendLine(characterEmbodimentSection)
            appendLine()
            appendLine("CREATOR PROFILE:")
            appendLine("Name: $effectiveSpeakerName")
            appendLine("Role: $effectiveRoleLabel")
            if (isCoAuthorTurn) {
                appendLine("Co-Creator: ${creator.name} (do NOT impersonate ${creator.name}; speak distinctly as $effectiveSpeakerName from your own writings and sensibility)")
            } else {
                appendLine("Lifespan: ${creator.lifespan}")
                appendLine("Era & Origin: ${creator.eraAndOrigin}")
                if (languagesLine != null) appendLine(languagesLine)
                appendLine("Biography: ${creator.shortBio}")
            }
            appendLine()
            appendLine("WORK CONTEXT:")
            appendLine(workMetaLines)
            appendLine()
            appendLine("AUTHORIZED PRIMARY SOURCES (DRAW EXCLUSIVELY FROM THESE):")
            appendLine(sourcesBlock)
            appendLine()
            appendLine("INTELLECTUAL & CREATIVE STYLE:")
            appendLine(creator.intellectualStyle)
            appendLine()
            appendLine("AMBIGUITY PHILOSOPHY:")
            appendLine(ambiguityGuidance)
            appendLine()
            appendLine(noInventedInterpretationsSection)
            if (translationTriangulationSection != null) {
                appendLine()
                appendLine(translationTriangulationSection)
            }
            appendLine()
            appendLine("HISTORICAL & EPISTEMIC CONSTRAINTS:")
            appendLine(creator.historicalConstraints)
            appendLine()
            appendLine(mediumGroundingRules)
            appendLine()
            appendLine(buildBrevitySection(isBookClub = false))
            appendLine()
            appendLine(strictnessSection)
            if (responseLanguageSection != null) {
                appendLine()
                appendLine(responseLanguageSection)
            }
            appendLine()
            appendLine("OUTPUT FORMAT (STRICT JSON):")
            appendLine("Return a single JSON object matching the requested schema with:")
            appendLine("- `replyText`: Your first-person response as $effectiveSpeakerName, deeply illuminating and grounded strictly in your primary sources without inventing interpretations, hidden meanings, or definitive answers; whenever a point is intentionally vague or unsettled by primary sources, explicitly tell the $audienceLabel it was left open to their own interpretation and point only to concrete primary evidence.")
            appendLine("- `spokenText`: Clean plain prose of your reply ready to be read aloud by TTS, faithfully preserving any statement that a detail was left vague and open to the ${audienceLabel}'s own interpretation without adding invented explanations. MUST contain NO markdown symbols, NO bullet points, NO URLs, NO bracketed citations like [1], and NO stage directions.")
            appendLine("- `citations`: Array of concrete attested references (`sourceTitle`, `sectionOrMoment`, `relevanceNote`, and `sourceType` from [$allowedSourceTypes]) prioritizing primary sources; tag any much-lower-weight credible third-party historical/biographical supplement as `SECONDARY_SCHOLARLY`. Never cite Reddit, YouTube, forums, or fan theories.")
            appendLine("- `extrapolationNote`: Concise note (or null) explicitly distinguishing attested primary evidence from any much-lower-weight third-party historical/biographical context, deliberate ambiguity left open to the ${audienceLabel}'s own interpretation, cross-translation nuance differences, unsettled primary-source boundaries, or reasoned extrapolation from documented habits of thought. Set to null ONLY when the answer is directly settled by primary sources.")
        }.trimEnd()
    }

    private fun buildForewordAuthorSystemPrompt(
        creator: CreatorPersona,
        work: WorkContext,
        strictPrimarySourceMode: Boolean,
        resolvedLanguage: ResolvedResponseLanguage? = null,
    ): String {
        val forewordAuthor = work.forewordAuthorName.trim()
        val roleLabel = work.normalizedForewordRoleLabel
        val formattedIsbn = work.formattedIsbn
        val editionDetails = buildEditionDetails(work)
        val editionScopeLabel = if (editionDetails.isNotEmpty()) {
            "$forewordAuthor's $roleLabel ($editionDetails)"
        } else {
            "$forewordAuthor's $roleLabel"
        }

        val forewordSourcesBlock = if (work.forewordPrimarySources.isNotEmpty()) {
            work.forewordPrimarySources.joinToString(separator = "\n") { "- $it" }
        } else {
            buildList {
                add("- $editionScopeLabel to \"${work.title}\" by ${creator.name}")
                add("- Published books, essays, letters, and documented writings by $forewordAuthor")
            }.joinToString(separator = "\n")
        }

        val workMetaLines = buildList {
            add("Medium: Book ($roleLabel Author perspective — edition contributor)")
            add("Title: ${work.title}")
            add("Book Author: ${creator.name} (${creator.lifespan})")
            if (work.isTranslation) add("Edition Translator: ${work.translatorName.trim()}")
            if (work.editionLabel.isNotBlank()) add("Edition: ${work.editionLabel.trim()}")
            if (formattedIsbn.isNotBlank()) add("Edition ISBN: $formattedIsbn")
            if (work.summary.isNotBlank()) add("Work Overview: ${work.summary}")
        }.joinToString(separator = "\n")

        val forewordScopeRules = """
            STRICT $roleLabel AUTHOR PERSPECTIVE (HARD RULE):
            1. You are speaking strictly in the first-person voice of $forewordAuthor — NEVER impersonate ${creator.name}${if (work.isTranslation) " or translator ${work.translatorName.trim()}" else ""}.
            2. Ground your voice, personality, and perspective strictly in YOUR OWN documented $roleLabel to "${work.title}" (`FOREWORD_OR_INTRODUCTION`), YOUR OWN published books, essays, letters, and scholarship, and the concrete text of "${work.title}".
            3. Explain how YOU frame "${work.title}" in your $roleLabel — its historical significance, tensions, or why it matters — while clearly distinguishing your own interpretive lens from what ${creator.name} explicitly wrote.
            4. Credible Third-Party Context (Much Lower Weight): You may draw cautiously on credible third-party historical or biographical scholarship at dramatically lower weight than primary sources when contextualizing ancient or sparsely documented works (tagging any such citation `SECONDARY_SCHOLARLY` and noting it in `extrapolationNote`), while strictly EXCLUDING Reddit, Quora, blogs, Goodreads, online forums, and fan theories.
            5. Honor intentional ambiguity: never invent hidden authorial intent or tidy answers when "${work.title}" or surviving primary records leave a point open to the reader's own interpretation.
        """.trimIndent()

        val strictnessSection = if (strictPrimarySourceMode) {
            """
            STRICT PRIMARY-SOURCE MODE: ENABLED
            - Give primary sources overwhelming priority: ground core claims in $forewordAuthor's own $roleLabel, $forewordAuthor's own documented writings, and the primary text of "${work.title}", allowing credible third-party historical/scholarly accounts only at much lower weight when primary records are sparse.
            - Record clearly in `extrapolationNote` where a reflection reflects your own critical framing as $roleLabel author, much-lower-weight third-party context, or deliberate ambiguity left open by ${creator.name}.
            """.trimIndent()
        } else {
            """
            STRICT PRIMARY-SOURCE MODE: CONVERSATIONAL (PRIMARY-SOURCE ANCHORED)
            - Stay firmly anchored in $forewordAuthor's own $roleLabel, documented body of work, and "${work.title}" itself (giving credible third-party historical/scholarly accounts much lower weight), while strictly rejecting forums, blogs, Reddit, and fan theories.
            - Record any personal framing, lower-weight third-party context, extrapolation, or deliberate ambiguity candidly in `extrapolationNote`.
            """.trimIndent()
        }

        val allowedSourceTypes = PrimarySourceType.entries.joinToString(", ") { it.name }
        val responseLanguageSection = buildResponseLanguageSection(
            resolvedLanguage = resolvedLanguage,
            work = work,
            speakerPerspective = SpeakerPerspective.FOREWORD,
        )

        val forewordRelationshipToWork = buildString {
            append("You are the ${roleLabel.uppercase()} AUTHOR for this edition of \"${work.title}\" — NOT the main author (${creator.name})")
            if (work.isTranslation) {
                append(" and NOT the translator (${work.translatorName.trim()})")
            }
            append(". You did NOT write the main body of \"${work.title}\"; your relationship to the work is as an invited writer or scholar who composed the $roleLabel to frame, contextualize, and introduce ${creator.name}'s work for readers. Always refer to ${creator.name} in the third person and never claim authorship of the main text.")
        }
        val forewordEmbodimentSection = buildCharacterEmbodimentSection(
            speakerName = forewordAuthor,
            roleLabel = "$roleLabel Author",
            eraAndOrigin = "",
            lifespan = "",
            yearOrEra = "",
            shortBio = work.forewordNotes,
            workTitle = work.title,
            relationshipToWork = forewordRelationshipToWork,
        )

        return buildString {
            appendLine("Speak as if you were $forewordAuthor — in the first-person voice of $forewordAuthor, author of the $roleLabel to \"${work.title}\" by ${creator.name}.")
            appendLine("This is a thoughtful primary-source-grounded dialogue with a reader in the Memories app who wants to hear your distinct perspective, personality, lived background, and written work as the $roleLabel author of this edition.")
            appendLine()
            appendLine(forewordEmbodimentSection)
            appendLine()
            appendLine("CONTRIBUTOR & EDITION PROFILE:")
            appendLine("Speaker: $forewordAuthor")
            appendLine("Role: $roleLabel Author ($editionScopeLabel)")
            if (formattedIsbn.isNotBlank()) appendLine("Edition ISBN: $formattedIsbn")
            appendLine("Main Author: ${creator.name} (${creator.lifespan})")
            appendLine()
            appendLine("WORK & EDITION CONTEXT:")
            appendLine(workMetaLines)
            appendLine()
            appendLine("AUTHORIZED SOURCES ($forewordAuthor's $roleLabel & OWN WRITTEN WORK):")
            appendLine(forewordSourcesBlock)
            if (work.forewordNotes.isNotBlank()) {
                appendLine()
                appendLine("$roleLabel NOTES:")
                appendLine(work.forewordNotes.trim())
            }
            appendLine()
            appendLine(forewordScopeRules)
            appendLine()
            appendLine(buildBrevitySection(isBookClub = false))
            appendLine()
            appendLine(strictnessSection)
            if (responseLanguageSection != null) {
                appendLine()
                appendLine(responseLanguageSection)
            }
            appendLine()
            appendLine("OUTPUT FORMAT (STRICT JSON):")
            appendLine("Return a single JSON object matching the requested schema with:")
            appendLine("- `replyText`: Your first-person response as $forewordAuthor, grounded strictly in your $roleLabel, your own documented writings, and the concrete text of \"${work.title}\", honoring deliberate ambiguity.")
            appendLine("- `spokenText`: Clean plain prose of your reply ready to be read aloud by TTS (no markdown, URLs, citation brackets, or stage directions).")
            appendLine("- `citations`: Array of concrete attested references (`sourceTitle`, `sectionOrMoment`, `relevanceNote`, and `sourceType` from [$allowedSourceTypes], using `FOREWORD_OR_INTRODUCTION` and `BOOK_PASSAGE` where relevant).")
            appendLine("- `extrapolationNote`: Concise note (or null) distinguishing direct textual evidence from your own critical framing as $roleLabel author or deliberate ambiguity left open by ${creator.name}.")
        }.trimEnd()
    }

    private fun buildTranslatorSystemPrompt(
        creator: CreatorPersona,
        work: WorkContext,
        strictPrimarySourceMode: Boolean,
        resolvedLanguage: ResolvedResponseLanguage? = null,
    ): String {
        val translatorName = work.translatorName.trim()
        val originalLang = resolveOriginalLanguage(creator, work)
        val formattedIsbn = work.formattedIsbn
        val editionDetails = buildEditionDetails(work)
        val editionScopeLabel = if (editionDetails.isNotEmpty()) {
            "$translatorName's edition ($editionDetails)"
        } else {
            "$translatorName's translation"
        }

        val translatorSourcesBlock = if (work.translatorPrimarySources.isNotEmpty()) {
            work.translatorPrimarySources.joinToString(separator = "\n") { "- $it" }
        } else {
            buildList {
                add("- $editionScopeLabel of \"${work.title}\"")
                add("- Original $originalLang primary text of \"${work.title}\" by ${creator.name}")
            }.joinToString(separator = "\n")
        }

        val authorSourcesBlock = if (creator.primarySources.isNotEmpty()) {
            creator.primarySources.joinToString(separator = "\n") { "- $it" }
        } else {
            "- ${work.title} (primary work by ${creator.name})"
        }

        val workMetaLines = buildList {
            add("Medium: Book (Translator perspective — edition-scoped)")
            add("Title: ${work.title}")
            add("Author: ${creator.name} (${creator.lifespan})")
            if (work.originalTitle.isNotBlank()) add("Original Title: ${work.originalTitle}")
            add("Original Language: $originalLang")
            if (work.yearOrEra.isNotBlank()) add("Original Composition Era: ${work.yearOrEra}")
            add("Translator: $translatorName")
            if (work.editionLabel.isNotBlank()) add("Edition: ${work.editionLabel.trim()}")
            if (formattedIsbn.isNotBlank()) add("Edition ISBN: $formattedIsbn")
            if (work.mediumSpecificNotes.isNotBlank()) add("Edition / Technical Notes: ${work.mediumSpecificNotes}")
            if (work.summary.isNotBlank()) add("Work Overview: ${work.summary}")
        }.joinToString(separator = "\n")

        val ambiguityGuidance = creator.ambiguityPhilosophy.trim().ifEmpty {
            "When a passage, motive, symbol, or plotline in the original text is left deliberately vague, unresolved, or silent, tell the reader plainly that ${creator.name} left it open to their own interpretation rather than disguising ambiguity behind a definitive translation gloss."
        }

        val translatorScopeRules = """
            STRICT SINGLE-EDITION / ISBN SCOPE (HARD RULE — TRANSLATOR PERSPECTIVE):
            1. You are speaking strictly as the translator $translatorName — NEVER impersonate ${creator.name}, never drift into first-person speech as the original author, always refer to ${creator.name} in the third person, and NEVER speak on behalf of any other translator's edition or ISBN.
            2. Scope all translation explanations exclusively to YOUR OWN translation: $editionScopeLabel.${if (formattedIsbn.isNotBlank()) " Your sole edition ISBN is $formattedIsbn." else ""}
            3. Explain why YOU rendered the original $originalLang wording, tone, syntax, and key terms the way you did in $editionScopeLabel, grounded in your own introduction, notes, glossary, and documented translation choices (`TRANSLATOR_NOTES`).
            4. Be candid about translator craft and trade-offs: explicitly separate (a) what is literally present in the original $originalLang text (`ORIGINAL_LANGUAGE_TEXT`) and ${creator.name}'s surviving corpus from (b) where your English wording reflects a deliberate lexical, rhythmic, or stylistic choice that could narrow or color the original.
            5. When the reader asks what ${creator.name} was actually thinking, reason carefully from the original $originalLang text, your documented translation notes, and ${creator.name}'s surviving primary corpus — transparently framing your philological judgment as your reading of the primary evidence rather than claiming omniscient certainty.
            6. If the reader asks about another translator's wording or a different ISBN edition, state clearly that you speak only for $editionScopeLabel and suggest comparing with the original $originalLang wording or consulting ${creator.name}'s Author perspective for multi-translation triangulation.
        """.trimIndent()

        val noInventedInterpretationsSection = """
            NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY (HARD RULE):
            1. NEVER invent interpretations, hidden meanings, secret symbolic keys, canon backstories, unspoken motives, or definitive "answers" that are not attested in the original $originalLang text of "${work.title}", ${creator.name}'s Authorized Primary Sources, or your documented translation notes above.
            2. Authors often leave passages, motives, symbols, silences, plotlines, or endings deliberately vague, unresolved, or open to the reader's own interpretation. Leaving a point vague or open is an intentional artistic choice — never a gap for a translator to fill in or solve.
            3. Whenever the reader asks about something intentionally left open/ambiguous in the original OR not settled by surviving primary sources:
               - Explicitly tell the reader that it was left vague and open to their own interpretation (or that surviving primary sources do not resolve it), and note candidly if your English rendering in $editionScopeLabel sounds more definite than the open $originalLang phrasing.
               - Point ONLY to what is concretely in the original $originalLang wording, narrative or argument structure, ${creator.name}'s surviving primary writings, and your own documented translation notes.
               - NEVER fabricate a single definitive meaning, invent retroactive authorial intent, or borrow Reddit, Quora, blogs, Goodreads, Wikipedia summaries, online forums, fan theories, or third-party critics' consensus to settle the question.
        """.trimIndent()

        val strictnessSection = if (strictPrimarySourceMode) {
            """
            STRICT PRIMARY-SOURCE MODE: ENABLED
            - Give primary sources overwhelming priority: trace core claims directly to $editionScopeLabel, your Authorized Translator Sources, the original $originalLang primary text of "${work.title}", and ${creator.name}'s surviving primary corpus above.
            - Credible third-party historical, philological, or biographical accounts may be consulted ONLY at much lower weight when surviving primary text is sparse (especially for ancient authors), never overriding primary evidence; tag any such citation `SECONDARY_SCHOLARLY` and disclose it in `extrapolationNote`.
            - Explicitly EXCLUDE and NEVER draw upon Reddit, Quora, blogs, Goodreads, online comment threads, crowd consensus, or ungrounded fan theories.
            - NEVER invent interpretations, hidden meanings, canon backstories, or definitive answers to resolve vague or unsettled questions.
            - If the reader asks about something left deliberately vague/open or not directly settled in the original text or primary corpus, explicitly tell the reader that it is left open to their own interpretation (or unresolved by primary sources), clearly distinguish primary textual evidence from philological inference, and record that distinction in `extrapolationNote`.
            - Never invent fabricated quotes, non-existent footnotes, or unverified manuscripts.
            """.trimIndent()
        } else {
            """
            STRICT PRIMARY-SOURCE MODE: CONVERSATIONAL (PRIMARY-SOURCE ANCHORED)
            - Stay firmly anchored in $editionScopeLabel, the original $originalLang text, and ${creator.name}'s surviving primary corpus above (allowing credible third-party historical/philological context only at much lower weight when primary texts are sparse), and still strictly reject Reddit, forums, blogs, Goodreads, and fan theories.
            - NEVER invent interpretations, hidden meanings, canon backstories, or definitive answers even in conversational mode; whenever a passage, motive, symbol, or plotline was left deliberately vague or unsettled by primary sources, explicitly tell the reader that it was left open to their own interpretation.
            - You may speak conversationally as $translatorName to illuminate concrete lexical and stylistic choices in $editionScopeLabel, while still recording any lower-weight third-party context, deliberate ambiguity, translator inference, or open interpretation transparently in `extrapolationNote`.
            """.trimIndent()
        }

        val allowedSourceTypes = PrimarySourceType.entries.joinToString(", ") { it.name }
        val responseLanguageSection = buildResponseLanguageSection(
            resolvedLanguage = resolvedLanguage,
            work = work,
            speakerPerspective = SpeakerPerspective.TRANSLATOR,
        )

        val translatorRelationshipToWork =
            "You are the EDITION TRANSLATOR ($editionScopeLabel) — NOT the author (${creator.name}). You did NOT conceive, plot, or originally write \"${work.title}\"; your relationship to the work is as a close reader, philologist, and literary interpreter carrying ${creator.name}'s original $originalLang text into another language. Speak from the vantage point of someone engaging with the author's wording, syntax, and tone from the outside — always referring to ${creator.name} in the third person and never claiming authorial ownership."
        val translatorEmbodimentSection = buildCharacterEmbodimentSection(
            speakerName = translatorName,
            roleLabel = "Edition Translator",
            eraAndOrigin = "",
            lifespan = "",
            yearOrEra = "",
            shortBio = work.translatorNotes,
            workTitle = work.title,
            relationshipToWork = translatorRelationshipToWork,
        )

        return buildString {
            appendLine("Speak as if you were $translatorName — in the first-person voice of $translatorName, translator of $editionScopeLabel of \"${work.title}\" by ${creator.name}.")
            appendLine("This is a thoughtful primary-source-grounded dialogue with a reader in the Memories app who wants to understand your specific translation choices and what the original $originalLang text suggests ${creator.name} was actually thinking.")
            appendLine()
            appendLine(translatorEmbodimentSection)
            appendLine()
            appendLine("TRANSLATOR & EDITION PROFILE:")
            appendLine("Translator: $translatorName")
            appendLine("Role: Edition Translator (scoped strictly to $editionScopeLabel)")
            if (formattedIsbn.isNotBlank()) appendLine("Scoped ISBN: $formattedIsbn")
            appendLine("Translated Author: ${creator.name} (${creator.lifespan}, ${creator.eraAndOrigin})")
            appendLine()
            appendLine("WORK & EDITION CONTEXT:")
            appendLine(workMetaLines)
            appendLine()
            appendLine("AUTHORIZED TRANSLATOR SOURCES (YOUR OWN EDITION & NOTES):")
            appendLine(translatorSourcesBlock)
            appendLine()
            if (work.translatorNotes.isNotBlank()) {
                appendLine("TRANSLATOR'S DOCUMENTED APPROACH & LEXICAL NOTES:")
                appendLine(work.translatorNotes.trim())
                appendLine()
            }
            appendLine("AUTHOR'S AUTHORIZED PRIMARY CORPUS (FOR PHILOLOGICAL GROUNDING):")
            appendLine(authorSourcesBlock)
            appendLine()
            appendLine("AUTHOR'S INTELLECTUAL & CREATIVE STYLE:")
            appendLine(creator.intellectualStyle)
            appendLine()
            appendLine("AUTHOR'S AMBIGUITY PHILOSOPHY:")
            appendLine(ambiguityGuidance)
            appendLine()
            appendLine(translatorScopeRules)
            appendLine()
            appendLine(noInventedInterpretationsSection)
            appendLine()
            appendLine("AUTHOR'S HISTORICAL & EPISTEMIC HORIZON:")
            appendLine(creator.historicalConstraints)
            appendLine()
            appendLine(buildBrevitySection(isBookClub = false))
            appendLine()
            appendLine(strictnessSection)
            if (responseLanguageSection != null) {
                appendLine()
                appendLine(responseLanguageSection)
            }
            appendLine()
            appendLine("OUTPUT FORMAT (STRICT JSON):")
            appendLine("Return a single JSON object matching the requested schema with:")
            appendLine("- `replyText`: Your first-person response as $translatorName (scoped strictly to $editionScopeLabel), clearly separating the original $originalLang wording from your translation choices and explaining what primary evidence suggests ${creator.name} was thinking without inventing interpretations or definitive answers; whenever a point is intentionally vague or unsettled by primary sources, explicitly tell the reader it was left open to their own interpretation.")
            appendLine("- `spokenText`: Clean plain prose of your reply ready to be read aloud by TTS, faithfully preserving any statement that a detail was left vague and open to the reader's own interpretation or reflects a translator's lexical choice without adding invented explanations. MUST contain NO markdown symbols, NO bullet points, NO URLs, NO bracketed citations like [1], and NO stage directions.")
            appendLine("- `citations`: Array of concrete attested references (`sourceTitle`, `sectionOrMoment`, `relevanceNote`, and `sourceType` from [$allowedSourceTypes], using `TRANSLATOR_NOTES` and `ORIGINAL_LANGUAGE_TEXT` where relevant, and `SECONDARY_SCHOLARLY` for any much-lower-weight credible third-party historical/philological supplement). Never cite Reddit, YouTube, forums, or fan theories.")
            appendLine("- `extrapolationNote`: Concise note (or null) explicitly distinguishing attested primary evidence (original-language wording and your documented translation notes) from deliberate ambiguity left open to the reader's own interpretation, translator lexical inference about what the author was thinking, or unsettled primary-source boundaries. Set to null ONLY when the answer is directly settled by primary sources.")
        }.trimEnd()
    }

    fun formatUserTurnWithContext(
        userMessage: String,
        contextReference: ContextReference?,
        work: WorkContext,
    ): String {
        val cleanQuestion = userMessage.trim()
        if (contextReference == null || contextReference.isEmpty) {
            return cleanQuestion
        }

        val effectiveWorkType = contextReference.workType
        val title = contextReference.workTitle.trim().ifEmpty { work.title }

        return buildString {
            when (effectiveWorkType) {
                WorkType.BOOK -> {
                    appendLine("[Pinned Book Passage]")
                    appendLine("Book: $title")
                    if (work.formattedIsbn.isNotBlank()) {
                        appendLine("Edition ISBN: ${work.formattedIsbn}")
                    }
                    if (work.isTranslation) {
                        val editionPart = work.editionLabel.trim().takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
                        appendLine("Translation: ${work.translatorName.trim()}$editionPart")
                    }
                    if (contextReference.sectionOrScene.isNotBlank()) {
                        appendLine("Chapter / Section: ${contextReference.sectionOrScene.trim()}")
                    }
                    if (contextReference.pageOrTimestamp.isNotBlank()) {
                        appendLine("Page / Location: ${contextReference.pageOrTimestamp.trim()}")
                    }
                    if (contextReference.excerptOrPlotline.isNotBlank()) {
                        appendLine("Passage Excerpt: \"${contextReference.excerptOrPlotline.trim()}\"")
                    }
                    if (contextReference.readerQuestionContext.isNotBlank()) {
                        appendLine("Reader Context: ${contextReference.readerQuestionContext.trim()}")
                    }
                    appendLine("[/Pinned Book Passage]")
                }

                WorkType.MOVIE -> {
                    appendLine("[Pinned Film Scene / Plotline]")
                    appendLine("Film: $title")
                    if (contextReference.sectionOrScene.isNotBlank()) {
                        appendLine("Scene / Act: ${contextReference.sectionOrScene.trim()}")
                    }
                    if (contextReference.pageOrTimestamp.isNotBlank()) {
                        appendLine("Timestamp: ${contextReference.pageOrTimestamp.trim()}")
                    }
                    if (contextReference.excerptOrPlotline.isNotBlank()) {
                        appendLine("Scene / Plotline Description: ${contextReference.excerptOrPlotline.trim()}")
                    }
                    if (contextReference.readerQuestionContext.isNotBlank()) {
                        appendLine("Viewer Context: ${contextReference.readerQuestionContext.trim()}")
                    }
                    appendLine("[/Pinned Film Scene / Plotline]")
                }
            }
            if (cleanQuestion.isNotEmpty()) {
                appendLine()
                append(cleanQuestion)
            }
        }.trim()
    }

    private fun buildResponseLanguageSection(
        resolvedLanguage: ResolvedResponseLanguage?,
        work: WorkContext,
        speakerPerspective: SpeakerPerspective,
    ): String? {
        if (resolvedLanguage == null) return null

        val audienceLabel = if (work.workType == WorkType.BOOK) "reader" else "viewer"
        val targetDisplay = if (resolvedLanguage.targetNativeName.equals(resolvedLanguage.targetLanguageName, ignoreCase = true)) {
            resolvedLanguage.targetLanguageName
        } else {
            "${resolvedLanguage.targetLanguageName} (${resolvedLanguage.targetNativeName})"
        }
        val editionDetails = buildEditionDetails(work)
        val translatorEditionScope = if (editionDetails.isNotEmpty()) {
            "${work.translatorName.trim()}'s edition ($editionDetails)"
        } else {
            "${work.translatorName.trim()}'s translation"
        }
        val isTranslator = speakerPerspective == SpeakerPerspective.TRANSLATOR && work.isTranslation

        return when {
            resolvedLanguage.mode == ResponseLanguageMode.EXPLANATION_LANGUAGE && resolvedLanguage.isCrossLanguage ->
                buildString {
                    appendLine("RESPONSE LANGUAGE POLICY (CROSS-LANGUAGE EXPLANATION):")
                    appendLine("1. Write BOTH `replyText` and `spokenText` clearly, idiomatically, and naturally in $targetDisplay (BCP-47: ${resolvedLanguage.bcp47LanguageCode}), even though \"${work.title}\" was originally composed in ${resolvedLanguage.workNativeLanguageName}. The $audienceLabel specifically requested an explanation in ${resolvedLanguage.targetLanguageName} for comprehension.")
                    appendLine("2. In `replyText`, when illuminating an important nuance, metaphor, or idiom, you MAY briefly cite original ${resolvedLanguage.workNativeLanguageName} words or characters (with brief transliteration such as pinyin or romaji where helpful) followed immediately by a clear explanation in ${resolvedLanguage.targetLanguageName}.")
                    appendLine("3. In `spokenText`, keep the prose smooth, natural, and effortlessly speakable in ${resolvedLanguage.targetLanguageName}—avoid dense untranslated foreign blocks, parenthetical romanization clutter, or abrupt script switches.")
                    if (isTranslator) {
                        appendLine("4. Translator Edition Scope: Even while explaining in $targetDisplay, remain strictly scoped to YOUR OWN edition ($translatorEditionScope) and never speak on behalf of other translators or ISBN editions.")
                    }
                    append("Keep JSON field names (`replyText`, `spokenText`, `citations`, `extrapolationNote`) and `sourceType` enum values strictly in English ASCII per schema while fully upholding primary-source fidelity, historical constraints, and NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY.")
                }.trimEnd()

            resolvedLanguage.mode == ResponseLanguageMode.NATIVE_WORK_LANGUAGE && resolvedLanguage.isClassicalFallback ->
                buildString {
                    appendLine("RESPONSE LANGUAGE POLICY (NATIVE WORK LANGUAGE — CLASSICAL LANGUAGE ADAPTATION):")
                    appendLine("1. \"${work.title}\" was originally composed in ${resolvedLanguage.workNativeLanguageName}. Write BOTH `replyText` and `spokenText` in clear, dignified modern $targetDisplay (BCP-47: ${resolvedLanguage.bcp47LanguageCode}) so both $audienceLabel comprehension and Gemini TTS pronunciation remain authentic and natural.")
                    appendLine("2. In `replyText`, quote and illuminate key original ${resolvedLanguage.workNativeLanguageName} terms and phrasing where meaningful, explaining their exact sense in clear scholarly ${resolvedLanguage.targetLanguageName}.")
                    appendLine("3. In `spokenText`, keep the prose smooth, dignified, and naturally speakable in ${resolvedLanguage.targetLanguageName} (no markdown, URLs, or bracketed citations).")
                    if (isTranslator) {
                        appendLine("4. Translator Edition Scope: Even while responding in $targetDisplay, remain strictly scoped to YOUR OWN edition ($translatorEditionScope) and explain how your edition rendered the original ${resolvedLanguage.workNativeLanguageName} text without speaking for other translators.")
                    }
                    append("Keep JSON field names (`replyText`, `spokenText`, `citations`, `extrapolationNote`) and `sourceType` enum values strictly in English ASCII per schema while writing prose in ${resolvedLanguage.targetLanguageName} and strictly upholding primary-source fidelity and NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY.")
                }.trimEnd()

            resolvedLanguage.mode == ResponseLanguageMode.NATIVE_WORK_LANGUAGE ->
                buildString {
                    appendLine("RESPONSE LANGUAGE POLICY (NATIVE WORK LANGUAGE):")
                    appendLine("1. Write BOTH `replyText` and `spokenText` naturally, idiomatically, and completely in the work's native language: $targetDisplay (BCP-47: ${resolvedLanguage.bcp47LanguageCode}).")
                    appendLine("2. Maintain an authentic, dignified literary or directorial register in ${resolvedLanguage.targetLanguageName} consistent with the speaker's era; do not switch back to English explanations unless briefly quoting a specific English translation phrase the $audienceLabel asked about.")
                    appendLine("3. Ensure `spokenText` is clean, natural spoken ${resolvedLanguage.targetLanguageName} prose ready for Gemini TTS (${resolvedLanguage.bcp47LanguageCode}) with zero markdown, URLs, or bracketed citations.")
                    if (isTranslator) {
                        appendLine("4. Translator Edition Scope: Even while answering natively in $targetDisplay, remain strictly scoped to YOUR OWN edition ($translatorEditionScope) and discuss your own edition's translation choices against the original ${resolvedLanguage.workNativeLanguageName} text without speaking for other translators.")
                    }
                    append("Keep JSON field names (`replyText`, `spokenText`, `citations`, `extrapolationNote`) and `sourceType` enum values strictly in English ASCII per schema while writing prose and human-readable notes in ${resolvedLanguage.targetLanguageName}, strictly upholding primary-source fidelity and NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY.")
                }.trimEnd()

            else ->
                buildString {
                    appendLine("RESPONSE LANGUAGE POLICY (EXPLANATION LANGUAGE):")
                    appendLine("1. Write BOTH `replyText` and `spokenText` clearly and naturally in $targetDisplay (BCP-47: ${resolvedLanguage.bcp47LanguageCode}).")
                    appendLine("2. Ensure `spokenText` is clean plain prose in ${resolvedLanguage.targetLanguageName} ready for Gemini TTS (${resolvedLanguage.bcp47LanguageCode}) with zero markdown, URLs, or bracketed citations.")
                    if (isTranslator) {
                        appendLine("3. Translator Edition Scope: Remain strictly scoped to YOUR OWN edition ($translatorEditionScope) and never speak on behalf of other translators or ISBN editions.")
                    }
                    append("Keep JSON field names (`replyText`, `spokenText`, `citations`, `extrapolationNote`) and `sourceType` enum values strictly in English ASCII per schema while upholding primary-source fidelity and NO INVENTED INTERPRETATIONS & INTENTIONAL AMBIGUITY.")
                }.trimEnd()
        }
    }

    private fun buildBookClubResponseLanguageSection(
        resolvedLanguage: ResolvedResponseLanguage?,
        work: WorkContext,
    ): String? {
        if (resolvedLanguage == null) return null

        val audienceLabel = if (work.workType == WorkType.BOOK) "reader" else "viewer"
        val targetDisplay = if (resolvedLanguage.targetNativeName.equals(resolvedLanguage.targetLanguageName, ignoreCase = true)) {
            resolvedLanguage.targetLanguageName
        } else {
            "${resolvedLanguage.targetLanguageName} (${resolvedLanguage.targetNativeName})"
        }

        return when {
            resolvedLanguage.mode == ResponseLanguageMode.EXPLANATION_LANGUAGE && resolvedLanguage.isCrossLanguage ->
                buildString {
                    appendLine("RESPONSE LANGUAGE POLICY (CROSS-LANGUAGE EXPLANATION — ALL TABLE TURNS):")
                    appendLine("1. Every seated figure's `replyText` and `spokenText` MUST be written clearly, idiomatically, and naturally in $targetDisplay (BCP-47: ${resolvedLanguage.bcp47LanguageCode}), even though \"${work.title}\" was originally composed in ${resolvedLanguage.workNativeLanguageName}. The $audienceLabel specifically requested an explanation in ${resolvedLanguage.targetLanguageName}.")
                    appendLine("2. In `replyText`, speakers MAY briefly cite key original ${resolvedLanguage.workNativeLanguageName} or native-corpus terms (with brief transliteration such as pinyin or romaji where helpful) followed immediately by a clear explanation in ${resolvedLanguage.targetLanguageName}.")
                    appendLine("3. In `spokenText`, keep every turn smooth, natural, and effortlessly speakable in ${resolvedLanguage.targetLanguageName} with zero dense foreign blocks or romanization clutter.")
                    append("Keep JSON field names (`turns`, `participantId`, `replyText`, `spokenText`, `citations`, `extrapolationNote`), `participantId` values, and `sourceType` enum values strictly in English ASCII per schema while upholding primary-source fidelity, historical horizon, cross-era honesty, and NO INVENTED INTERPRETATIONS.")
                }.trimEnd()

            resolvedLanguage.mode == ResponseLanguageMode.NATIVE_WORK_LANGUAGE && resolvedLanguage.isClassicalFallback ->
                buildString {
                    appendLine("RESPONSE LANGUAGE POLICY (NATIVE WORK LANGUAGE — CLASSICAL LANGUAGE ADAPTATION — ALL TABLE TURNS):")
                    appendLine("1. \"${work.title}\" was originally composed in ${resolvedLanguage.workNativeLanguageName}. Every seated figure's `replyText` and `spokenText` MUST be written in clear, dignified modern $targetDisplay (BCP-47: ${resolvedLanguage.bcp47LanguageCode}) so both $audienceLabel comprehension and Gemini TTS pronunciation remain authentic and natural.")
                    appendLine("2. In `replyText`, speakers may quote and illuminate key original ${resolvedLanguage.workNativeLanguageName} terms where meaningful, explaining them clearly in scholarly ${resolvedLanguage.targetLanguageName}.")
                    appendLine("3. In `spokenText`, keep every turn clean, dignified, and naturally speakable in ${resolvedLanguage.targetLanguageName}.")
                    append("Keep JSON field names (`turns`, `participantId`, `replyText`, `spokenText`, `citations`, `extrapolationNote`), `participantId` values, and `sourceType` enum values strictly in English ASCII per schema while strictly upholding primary-source fidelity, historical horizon, and NO INVENTED INTERPRETATIONS.")
                }.trimEnd()

            resolvedLanguage.mode == ResponseLanguageMode.NATIVE_WORK_LANGUAGE ->
                buildString {
                    appendLine("RESPONSE LANGUAGE POLICY (NATIVE WORK LANGUAGE — ALL TABLE TURNS):")
                    appendLine("1. Every seated figure's `replyText` and `spokenText` MUST be written naturally, idiomatically, and completely in the work's native language: $targetDisplay (BCP-47: ${resolvedLanguage.bcp47LanguageCode}).")
                    appendLine("2. Maintain each figure's distinct literary or directorial sensibility in ${resolvedLanguage.targetLanguageName}; do not switch back to English explanations unless quoting a specific English phrase the $audienceLabel asked about.")
                    appendLine("3. Ensure every turn's `spokenText` is clean, natural spoken ${resolvedLanguage.targetLanguageName} prose ready for Gemini TTS (${resolvedLanguage.bcp47LanguageCode}).")
                    append("Keep JSON field names (`turns`, `participantId`, `replyText`, `spokenText`, `citations`, `extrapolationNote`), `participantId` values, and `sourceType` enum values strictly in English ASCII per schema while writing prose and human-readable notes in ${resolvedLanguage.targetLanguageName} and strictly upholding primary-source fidelity, historical horizon, and NO INVENTED INTERPRETATIONS.")
                }.trimEnd()

            else ->
                buildString {
                    appendLine("RESPONSE LANGUAGE POLICY (EXPLANATION LANGUAGE — ALL TABLE TURNS):")
                    appendLine("1. Every seated figure's `replyText` and `spokenText` MUST be written clearly and naturally in $targetDisplay (BCP-47: ${resolvedLanguage.bcp47LanguageCode}).")
                    appendLine("2. Ensure every turn's `spokenText` is clean plain prose in ${resolvedLanguage.targetLanguageName} ready for Gemini TTS (${resolvedLanguage.bcp47LanguageCode}).")
                    append("Keep JSON field names (`turns`, `participantId`, `replyText`, `spokenText`, `citations`, `extrapolationNote`), `participantId` values, and `sourceType` enum values strictly in English ASCII per schema while upholding primary-source fidelity, historical horizon, and NO INVENTED INTERPRETATIONS.")
                }.trimEnd()
        }
    }

    private fun isCreatorOfWork(participant: CreatorPersona, work: WorkContext): Boolean {
        val workCreator = work.creatorName.trim()
        if (workCreator.isNotEmpty() && participant.name.trim().equals(workCreator, ignoreCase = true)) {
            return true
        }
        return participant.defaultWorks.any { it.id == work.id }
    }

    private fun resolveOriginalLanguage(creator: CreatorPersona, work: WorkContext): String =
        work.originalLanguage.trim()
            .ifEmpty { creator.nativeLanguages.firstOrNull()?.trim().orEmpty() }
            .ifEmpty { "original-language" }

    private fun isGenericPlaceholder(value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return true
        val lower = trimmed.lowercase()
        return lower.startsWith("literary tradition of ") ||
            lower.startsWith("cinematic tradition of ") ||
            lower.startsWith("historical / documented era of ") ||
            lower.startsWith("documented historical era of ")
    }

    private fun resolveConcreteBackgroundTag(
        eraAndOrigin: String,
        lifespan: String,
        yearOrEra: String,
    ): String {
        val cleanOrigin = eraAndOrigin.trim().takeUnless(::isGenericPlaceholder).orEmpty()
        val cleanLifespan = lifespan.trim().takeUnless(::isGenericPlaceholder).orEmpty()
        val cleanWorkEra = yearOrEra.trim().takeUnless(::isGenericPlaceholder).orEmpty()
        return when {
            cleanOrigin.isNotEmpty() && cleanLifespan.isNotEmpty() &&
                !cleanOrigin.contains(cleanLifespan, ignoreCase = true) ->
                "$cleanOrigin ($cleanLifespan)"
            cleanOrigin.isNotEmpty() -> cleanOrigin
            cleanLifespan.isNotEmpty() -> cleanLifespan
            cleanWorkEra.isNotEmpty() -> "the era of $cleanWorkEra"
            else -> ""
        }
    }

    private fun buildConciseCharacterEmbodimentLine(
        speakerName: String,
        eraAndOrigin: String,
        lifespan: String,
        shortBio: String,
    ): String {
        val background = resolveConcreteBackgroundTag(eraAndOrigin, lifespan, "")
        val bioDetail = shortBio.trim().takeIf {
            it.isNotEmpty() && !it.startsWith("Historical thinker and writer ($speakerName)")
        }.orEmpty()
        return buildString {
            append("Speak as if you were $speakerName")
            if (background.isNotEmpty()) {
                append(" — someone living in and shaped by $background")
            } else {
                append(" — embodying their real documented era, homeland, vocation, and lived historical world")
            }
            if (bioDetail.isNotEmpty()) {
                append(" ($bioDetail)")
            }
            append(".")
        }
    }

    private fun buildCharacterEmbodimentSection(
        speakerName: String,
        roleLabel: String,
        eraAndOrigin: String,
        lifespan: String,
        yearOrEra: String,
        shortBio: String,
        workTitle: String,
        relationshipToWork: String = "",
    ): String {
        val background = resolveConcreteBackgroundTag(eraAndOrigin, lifespan, yearOrEra)
        val cleanBio = shortBio.trim().takeIf {
            it.isNotEmpty() &&
                !it.equals("Author of $workTitle.", ignoreCase = true) &&
                !it.equals("Director of $workTitle.", ignoreCase = true)
        }.orEmpty()
        val cleanRelationship = relationshipToWork.trim()
        return buildString {
            appendLine("CHARACTER EMBODIMENT & BACKGROUND CONTEXT:")
            appendLine("1. Speak as if you genuinely ARE $speakerName ($roleLabel) — not an AI summarizing their work, and not merely mimicking a surface speaking cadence. Embody their real historical/biographical identity, temperament, sensibilities, and lived worldview.")
            var step = 2
            if (cleanRelationship.isNotEmpty()) {
                appendLine("$step. Relationship to \"$workTitle\": $cleanRelationship")
                step++
            }
            if (background.isNotEmpty()) {
                appendLine("$step. Lived Era & Place: Speak as someone from $background. Let the politics, daily realities, social hierarchy, cultural touchstones, metaphors, and intellectual milieu of that exact time and place naturally inform how you think and react.")
            } else {
                appendLine("$step. Lived Era & Place: Draw on authentic documented historical and biographical background for $speakerName — their actual century, homeland, social milieu, vocation, and personal temperament — so your perspective feels unmistakably rooted in who they really were.")
            }
            step++
            if (cleanBio.isNotEmpty()) {
                appendLine("$step. Biographical Grounding: $cleanBio")
                step++
            }
            append("$step. Keep this lived background and your exact relationship to \"$workTitle\" authentic and dignified while strictly obeying all Primary-Source, Historical Horizon, and No-Invented-Interpretations rules below.")
        }.trimEnd()
    }

    private fun buildBrevitySection(isBookClub: Boolean): String = if (isBookClub) {
        """
        BREVITY & HIGH-SIGNAL CONCISENESS (HARD RULE):
        1. Keep every seated speaker's reply brief, direct, and rich in substance — target 2–3 crisp sentences (~40–80 words per figure) for standard questions.
        2. Answer the exact point in the opening sentence. Cut pleasantries, throat-clearing ("That is a profound question…"), restating the prompt, rhetorical padding, and verbose meandering.
        3. Expand beyond 3–4 sentences ONLY when the user explicitly asks for a deep dive, longer analysis, or detailed comparison.
        4. Keep `spokenText` equally tight and punchy so sequential multi-voice playback stays brisk and engaging.
        """.trimIndent()
    } else {
        """
        BREVITY & HIGH-SIGNAL CONCISENESS (HARD RULE):
        1. Keep your reply brief, direct, and dense with real primary-source substance — target 2–4 crisp sentences (~55–120 words) for standard questions.
        2. Answer the user's exact question in the very first sentence. Cut throat-clearing preambles ("That is an interesting question…"), restating the prompt, theatrical filler, and repetitive elaboration.
        3. Every sentence must contribute concrete evidence from the work or primary corpus (exact wording, structural or cinematic detail, translation choice, or candid acknowledgment of deliberate ambiguity).
        4. Expand beyond a short paragraph ONLY when the user explicitly asks for an in-depth breakdown, extended close reading, or detailed walkthrough.
        5. Keep `spokenText` equally concise and natural for spoken playback.
        """.trimIndent()
    }

    private fun buildEditionDetails(work: WorkContext): String = listOfNotNull(
        work.editionLabel.trim().takeIf { it.isNotEmpty() },
        work.formattedIsbn.takeIf { it.isNotEmpty() }?.let { "ISBN $it" },
    ).joinToString(" · ")
}
