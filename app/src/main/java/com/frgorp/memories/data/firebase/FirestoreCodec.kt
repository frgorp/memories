package com.frgorp.memories.data.firebase

import com.frgorp.memories.model.AccentIntensity
import com.frgorp.memories.model.AccentPolicy
import com.frgorp.memories.model.ChatMessage
import com.frgorp.memories.model.ContextReference
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.CreatorPersona
import com.frgorp.memories.model.GeminiModels
import com.frgorp.memories.model.MessageRole
import com.frgorp.memories.model.PrimarySourceType
import com.frgorp.memories.model.ResponseLanguageMode
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SourceCitation
import com.frgorp.memories.model.SpeakerPerspective
import com.frgorp.memories.model.SyncableSettings
import com.frgorp.memories.model.VoiceGender
import com.frgorp.memories.model.VoiceProfile
import com.frgorp.memories.model.WorkContext
import com.frgorp.memories.model.WorkType

/**
 * Pure Kotlin Firestore `Map<String, Any?>` serializer/deserializer for Memories cloud documents.
 *
 * Security & Privacy Invariants:
 * 1. Never emits `geminiApiKey` or `firebaseConfigOverride` in any cloud payload.
 * 2. Never emits `localAudioPath` on conversation messages (`Conversation.sanitizedForCloud()`).
 * 3. Never emits user PII (`email`, `displayName`, `photoUrl`) for `users/{uid}` documents.
 */
object FirestoreCodec {

    /** Keys that must NEVER appear anywhere in any serialized Firestore payload (secrets, device paths, PII). */
    val FORBIDDEN_CLOUD_KEYS: Set<String> = setOf(
        "geminiApiKey",
        "firebaseConfigOverride",
        "localAudioPath",
        "email",
        "displayName",
        "photoUrl",
        "phoneNumber",
        "userName",
        "userEmail",
        "fullName",
    )

    /**
     * Recursively inspects a serialized Firestore payload to verify no forbidden secret or
     * device-local keys appear at any nesting depth.
     */
    fun containsForbiddenCloudKey(value: Any?): Boolean = when (value) {
        is Map<*, *> -> value.entries.any { (k, v) ->
            (k is String && k in FORBIDDEN_CLOUD_KEYS) || containsForbiddenCloudKey(v)
        }
        is Iterable<*> -> value.any { containsForbiddenCloudKey(it) }
        else -> false
    }

    // -------------------------------------------------------------------------
    // SyncableSettings <-> Firestore Map (`users/{uid}/meta/preferences`)
    // -------------------------------------------------------------------------

    fun toFirestoreMap(settings: SyncableSettings): Map<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        map["chatModel"] = settings.chatModel
        map["ttsModel"] = settings.ttsModel
        map["autoSpeakReplies"] = settings.autoSpeakReplies
        map["accentPolicy"] = settings.accentPolicy.name
        map["accentIntensity"] = settings.accentIntensity.name
        map["usePromptedVoiceDesign"] = settings.usePromptedVoiceDesign
        map["showPrimarySourceCitations"] = settings.showPrimarySourceCitations
        map["strictPrimarySourceMode"] = settings.strictPrimarySourceMode
        map["speechLocale"] = settings.speechLocale
        map["defaultResponseLanguageMode"] = settings.defaultResponseLanguageMode.name
        map["preferredExplanationLanguageCode"] = settings.preferredExplanationLanguageCode
        val encodedBookOverrides = LinkedHashMap<String, String>(settings.perBookLanguageOverrides.size)
        for ((workKey, mode) in settings.perBookLanguageOverrides) {
            val cleanKey = workKey.trim()
            if (cleanKey.isNotEmpty()) {
                encodedBookOverrides[cleanKey] = mode.name
            }
        }
        map["perBookLanguageOverrides"] = encodedBookOverrides
        map["firebaseSyncEnabled"] = settings.firebaseSyncEnabled
        map["settingUpdatedAt"] = LinkedHashMap(
            settings.settingUpdatedAt.filterKeys { it in SyncableSettings.Keys.ALL },
        )
        if (settings.settingsUpdatedAt != null) {
            map["settingsUpdatedAt"] = settings.settingsUpdatedAt
            map["updatedAt"] = settings.settingsUpdatedAt
        }
        return map
    }

    fun fromFirestoreSettingsMap(data: Map<String, Any?>): SyncableSettings {
        val defaults = SyncableSettings()
        val rawMap = data["settingUpdatedAt"] as? Map<*, *>
        val parsedTimestamps = LinkedHashMap<String, String>()
        if (rawMap != null) {
            for ((k, v) in rawMap) {
                if (k is String && k in SyncableSettings.Keys.ALL && v is String && v.isNotBlank()) {
                    parsedTimestamps[k] = v.trim()
                }
            }
        }
        val rawOverrides = data["perBookLanguageOverrides"] as? Map<*, *>
        val parsedBookOverrides = LinkedHashMap<String, ResponseLanguageMode>()
        if (rawOverrides != null) {
            for ((k, v) in rawOverrides) {
                val cleanKey = (k as? String)?.trim().orEmpty()
                val parsedMode = parseNullableEnum<ResponseLanguageMode>(v)
                if (cleanKey.isNotEmpty() && parsedMode != null) {
                    parsedBookOverrides[cleanKey] = parsedMode
                }
            }
        }

        val overallTs = (data["settingsUpdatedAt"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: (data["updatedAt"] as? String)?.trim()?.takeIf { it.isNotEmpty() }

        return SyncableSettings(
            chatModel = data.stringOrDefault("chatModel", defaults.chatModel),
            ttsModel = data.stringOrDefault("ttsModel", defaults.ttsModel),
            autoSpeakReplies = data.booleanOrDefault("autoSpeakReplies", defaults.autoSpeakReplies),
            accentPolicy = parseEnum(data["accentPolicy"], defaults.accentPolicy),
            accentIntensity = parseEnum(data["accentIntensity"], defaults.accentIntensity),
            usePromptedVoiceDesign = data.booleanOrDefault(
                "usePromptedVoiceDesign",
                defaults.usePromptedVoiceDesign,
            ),
            showPrimarySourceCitations = data.booleanOrDefault(
                "showPrimarySourceCitations",
                defaults.showPrimarySourceCitations,
            ),
            strictPrimarySourceMode = data.booleanOrDefault(
                "strictPrimarySourceMode",
                defaults.strictPrimarySourceMode,
            ),
            speechLocale = data.stringOrDefault("speechLocale", defaults.speechLocale),
            defaultResponseLanguageMode = parseEnum(
                data["defaultResponseLanguageMode"],
                defaults.defaultResponseLanguageMode,
            ),
            preferredExplanationLanguageCode = data
                .stringOrDefault("preferredExplanationLanguageCode", defaults.preferredExplanationLanguageCode)
                .trim()
                .ifEmpty { defaults.preferredExplanationLanguageCode },
            perBookLanguageOverrides = parsedBookOverrides,
            firebaseSyncEnabled = data.booleanOrDefault(
                "firebaseSyncEnabled",
                defaults.firebaseSyncEnabled,
            ),
            settingUpdatedAt = parsedTimestamps,
            settingsUpdatedAt = overallTs,
        )
    }

    // -------------------------------------------------------------------------
    // Conversation <-> Firestore Map (`users/{uid}/conversations/{id}`)
    // -------------------------------------------------------------------------

    fun toFirestoreMap(conversation: Conversation): Map<String, Any?> {
        val sanitized = conversation.sanitizedForCloud()
        val encodedParticipantVoices = LinkedHashMap<String, Any?>(
            sanitized.lockedParticipantVoiceProfiles.size,
        )
        for ((creatorId, profile) in sanitized.lockedParticipantVoiceProfiles) {
            val cleanId = creatorId.trim()
            if (cleanId.isNotEmpty()) {
                encodedParticipantVoices[cleanId] = toFirestoreMap(profile)
            }
        }
        return linkedMapOf(
            "id" to sanitized.id,
            "title" to sanitized.title,
            "creator" to toFirestoreMap(sanitized.creator),
            "work" to toFirestoreMap(sanitized.work),
            "lockedVoiceProfile" to toFirestoreMap(sanitized.lockedVoiceProfile),
            "lockedTranslatorVoiceProfile" to sanitized.lockedTranslatorVoiceProfile?.let { toFirestoreMap(it) },
            "lockedForewordVoiceProfile" to sanitized.lockedForewordVoiceProfile?.let { toFirestoreMap(it) },
            "lockedCoAuthorVoiceProfiles" to sanitized.lockedCoAuthorVoiceProfiles.mapValues { (_, profile) ->
                toFirestoreMap(profile)
            },
            "activeSpeakerPerspective" to sanitized.activeSpeakerPerspective.name,
            "activeCoAuthorName" to sanitized.activeCoAuthorName,
            "responseLanguageOverride" to sanitized.responseLanguageOverride?.name,
            "clubParticipants" to sanitized.clubParticipants.map { toFirestoreMap(it) },
            "lockedParticipantVoiceProfiles" to encodedParticipantVoices,
            "activeClubSpeakerId" to sanitized.activeClubSpeakerId,
            "messages" to sanitized.messages.map { toFirestoreMap(it) },
            "createdAtEpochMs" to sanitized.createdAtEpochMs,
            "updatedAtEpochMs" to sanitized.updatedAtEpochMs,
            "updatedAtIso" to sanitized.updatedAtIso,
            "isArchived" to sanitized.isArchived,
        )
    }

    fun fromFirestoreConversationMap(data: Map<String, Any?>): Conversation? {
        val id = (data["id"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val creatorMap = data["creator"].asStringKeyMap() ?: return null
        val workMap = data["work"].asStringKeyMap() ?: return null
        val voiceMap = data["lockedVoiceProfile"].asStringKeyMap() ?: return null

        val creator = fromFirestoreCreatorMap(creatorMap) ?: return null
        val work = fromFirestoreWorkMap(workMap) ?: return null
        val lockedVoice = fromFirestoreVoiceProfileMap(voiceMap) ?: return null
        val lockedTranslatorVoice = data["lockedTranslatorVoiceProfile"]
            .asStringKeyMap()
            ?.let(::fromFirestoreVoiceProfileMap)
        val lockedForewordVoice = data["lockedForewordVoiceProfile"]
            .asStringKeyMap()
            ?.let(::fromFirestoreVoiceProfileMap)
        val rawCoAuthorVoices = data["lockedCoAuthorVoiceProfiles"].asStringKeyMap()
        val lockedCoAuthorVoiceProfiles = LinkedHashMap<String, VoiceProfile>()
        if (rawCoAuthorVoices != null) {
            for ((coAuthorName, rawProfile) in rawCoAuthorVoices) {
                val cleanName = coAuthorName.trim()
                val decodedProfile = rawProfile.asStringKeyMap()?.let(::fromFirestoreVoiceProfileMap)
                if (cleanName.isNotEmpty() && decodedProfile != null) {
                    lockedCoAuthorVoiceProfiles[cleanName] = decodedProfile
                }
            }
        }
        val activeCoAuthorName = (data["activeCoAuthorName"] as? String)?.trim()?.takeIf { it.isNotEmpty() }

        val clubParticipants = (data["clubParticipants"] as? List<*>)
            ?.mapNotNull { item -> item.asStringKeyMap()?.let(::fromFirestoreCreatorMap) }
            .orEmpty()

        val rawParticipantVoices = data["lockedParticipantVoiceProfiles"].asStringKeyMap()
        val lockedParticipantVoiceProfiles = LinkedHashMap<String, VoiceProfile>()
        if (rawParticipantVoices != null) {
            for ((creatorId, rawProfile) in rawParticipantVoices) {
                val cleanId = creatorId.trim()
                val decodedProfile = rawProfile.asStringKeyMap()?.let(::fromFirestoreVoiceProfileMap)
                if (cleanId.isNotEmpty() && decodedProfile != null) {
                    lockedParticipantVoiceProfiles[cleanId] = decodedProfile
                }
            }
        }
        val activeClubSpeakerId = (data["activeClubSpeakerId"] as? String)?.trim()?.takeIf { it.isNotEmpty() }

        val messages = (data["messages"] as? List<*>)
            ?.mapNotNull { item -> item.asStringKeyMap()?.let(::fromFirestoreMessageMap) }
            .orEmpty()

        val createdAtEpochMs = data.longOrDefault("createdAtEpochMs", 0L)
        val updatedAtEpochMs = data.longOrDefault("updatedAtEpochMs", createdAtEpochMs)
        val updatedAtIso = data.stringOrDefault("updatedAtIso", "")

        return Conversation(
            id = id,
            title = data.stringOrDefault("title", work.title),
            creator = creator,
            work = work,
            lockedVoiceProfile = lockedVoice,
            messages = messages,
            createdAtEpochMs = createdAtEpochMs,
            updatedAtEpochMs = updatedAtEpochMs,
            updatedAtIso = updatedAtIso,
            isArchived = data.booleanOrDefault("isArchived", false),
            lockedTranslatorVoiceProfile = lockedTranslatorVoice,
            lockedForewordVoiceProfile = lockedForewordVoice,
            lockedCoAuthorVoiceProfiles = lockedCoAuthorVoiceProfiles,
            activeSpeakerPerspective = parseEnum(data["activeSpeakerPerspective"], SpeakerPerspective.CREATOR),
            activeCoAuthorName = activeCoAuthorName,
            responseLanguageOverride = parseNullableEnum<ResponseLanguageMode>(data["responseLanguageOverride"]),
            clubParticipants = clubParticipants,
            lockedParticipantVoiceProfiles = lockedParticipantVoiceProfiles,
            activeClubSpeakerId = activeClubSpeakerId,
        )
    }

    // -------------------------------------------------------------------------
    // SavedReference <-> Firestore Map (`users/{uid}/references/{id}`)
    // -------------------------------------------------------------------------

    fun toFirestoreMap(reference: SavedReference): Map<String, Any?> = linkedMapOf(
        "id" to reference.id,
        "creatorId" to reference.creatorId,
        "creatorName" to reference.creatorName,
        "workType" to reference.workType.name,
        "reference" to toFirestoreMap(reference.reference),
        "savedAtEpochMs" to reference.savedAtEpochMs,
        "updatedAtIso" to reference.updatedAtIso,
        "isbn" to reference.isbn,
    )

    fun fromFirestoreReferenceMap(data: Map<String, Any?>): SavedReference? {
        val id = (data["id"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val creatorId = (data["creatorId"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val refMap = data["reference"].asStringKeyMap() ?: return null
        val contextRef = fromFirestoreContextReferenceMap(refMap) ?: return null
        val workType = parseEnum(data["workType"], contextRef.workType)

        return SavedReference(
            id = id,
            creatorId = creatorId,
            creatorName = data.stringOrDefault("creatorName", ""),
            workType = workType,
            reference = contextRef,
            savedAtEpochMs = data.longOrDefault("savedAtEpochMs", 0L),
            updatedAtIso = data.stringOrDefault("updatedAtIso", ""),
            isbn = data.stringOrDefault("isbn", ""),
        )
    }

    // -------------------------------------------------------------------------
    // Nested model codecs
    // -------------------------------------------------------------------------

    private fun toFirestoreMap(creator: CreatorPersona): Map<String, Any?> = linkedMapOf(
        "id" to creator.id,
        "workType" to creator.workType.name,
        "name" to creator.name,
        "lifespan" to creator.lifespan,
        "eraAndOrigin" to creator.eraAndOrigin,
        "nativeLanguages" to creator.nativeLanguages,
        "shortBio" to creator.shortBio,
        "primarySources" to creator.primarySources,
        "intellectualStyle" to creator.intellectualStyle,
        "ambiguityPhilosophy" to creator.ambiguityPhilosophy,
        "historicalConstraints" to creator.historicalConstraints,
        "defaultWorks" to creator.defaultWorks.map { toFirestoreMap(it) },
        "defaultVoiceProfile" to toFirestoreMap(creator.defaultVoiceProfile),
        "promptVoiceDesignHint" to creator.promptVoiceDesignHint,
        "isCustom" to creator.isCustom,
    )

    private fun fromFirestoreCreatorMap(data: Map<String, Any?>): CreatorPersona? {
        val id = (data["id"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val name = (data["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val defaultVoiceMap = data["defaultVoiceProfile"].asStringKeyMap() ?: return null
        val defaultVoice = fromFirestoreVoiceProfileMap(defaultVoiceMap) ?: return null
        val defaultWorks = (data["defaultWorks"] as? List<*>)
            ?.mapNotNull { it.asStringKeyMap()?.let(::fromFirestoreWorkMap) }
            .orEmpty()

        return CreatorPersona(
            id = id,
            workType = parseEnum(data["workType"], WorkType.BOOK),
            name = name,
            lifespan = data.stringOrDefault("lifespan", ""),
            eraAndOrigin = data.stringOrDefault("eraAndOrigin", ""),
            nativeLanguages = data.stringList("nativeLanguages"),
            shortBio = data.stringOrDefault("shortBio", ""),
            primarySources = data.stringList("primarySources"),
            intellectualStyle = data.stringOrDefault("intellectualStyle", ""),
            ambiguityPhilosophy = data.stringOrDefault("ambiguityPhilosophy", ""),
            historicalConstraints = data.stringOrDefault("historicalConstraints", ""),
            defaultWorks = defaultWorks,
            defaultVoiceProfile = defaultVoice,
            promptVoiceDesignHint = data.stringOrDefault("promptVoiceDesignHint", ""),
            isCustom = data.booleanOrDefault("isCustom", false),
        )
    }

    private fun toFirestoreMap(work: WorkContext): Map<String, Any?> = linkedMapOf(
        "id" to work.id,
        "workType" to work.workType.name,
        "title" to work.title,
        "creatorName" to work.creatorName,
        "originalTitle" to work.originalTitle,
        "yearOrEra" to work.yearOrEra,
        "mediumSpecificNotes" to work.mediumSpecificNotes,
        "summary" to work.summary,
        "activeReference" to work.activeReference?.let { toFirestoreMap(it) },
        "isbn" to work.isbn,
        "editionLabel" to work.editionLabel,
        "originalLanguage" to work.originalLanguage,
        "translatorName" to work.translatorName,
        "translatorPrimarySources" to work.translatorPrimarySources,
        "translatorNotes" to work.translatorNotes,
        "coAuthorNames" to work.coAuthorNames,
        "forewordAuthorName" to work.forewordAuthorName,
        "forewordRoleLabel" to work.forewordRoleLabel,
        "forewordPrimarySources" to work.forewordPrimarySources,
        "forewordNotes" to work.forewordNotes,
        "coverImageUrl" to work.coverImageUrl,
    )

    private fun fromFirestoreWorkMap(data: Map<String, Any?>): WorkContext? {
        val id = (data["id"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val title = (data["title"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val activeRef = data["activeReference"].asStringKeyMap()?.let(::fromFirestoreContextReferenceMap)

        return WorkContext(
            id = id,
            workType = parseEnum(data["workType"], WorkType.BOOK),
            title = title,
            creatorName = data.stringOrDefault("creatorName", ""),
            originalTitle = data.stringOrDefault("originalTitle", ""),
            yearOrEra = data.stringOrDefault("yearOrEra", ""),
            mediumSpecificNotes = data.stringOrDefault("mediumSpecificNotes", ""),
            summary = data.stringOrDefault("summary", ""),
            activeReference = activeRef,
            isbn = data.stringOrDefault("isbn", ""),
            editionLabel = data.stringOrDefault("editionLabel", ""),
            originalLanguage = data.stringOrDefault("originalLanguage", ""),
            translatorName = data.stringOrDefault("translatorName", ""),
            translatorPrimarySources = data.stringList("translatorPrimarySources"),
            translatorNotes = data.stringOrDefault("translatorNotes", ""),
            coAuthorNames = data.stringList("coAuthorNames"),
            forewordAuthorName = data.stringOrDefault("forewordAuthorName", ""),
            forewordRoleLabel = data.stringOrDefault("forewordRoleLabel", "Foreword"),
            forewordPrimarySources = data.stringList("forewordPrimarySources"),
            forewordNotes = data.stringOrDefault("forewordNotes", ""),
            coverImageUrl = data.stringOrDefault("coverImageUrl", ""),
        )
    }

    private fun toFirestoreMap(ref: ContextReference): Map<String, Any?> = linkedMapOf(
        "workType" to ref.workType.name,
        "workTitle" to ref.workTitle,
        "sectionOrScene" to ref.sectionOrScene,
        "pageOrTimestamp" to ref.pageOrTimestamp,
        "excerptOrPlotline" to ref.excerptOrPlotline,
        "readerQuestionContext" to ref.readerQuestionContext,
    )

    private fun fromFirestoreContextReferenceMap(data: Map<String, Any?>): ContextReference? {
        val workTitle = data["workTitle"] as? String ?: return null
        return ContextReference(
            workType = parseEnum(data["workType"], WorkType.BOOK),
            workTitle = workTitle,
            sectionOrScene = data.stringOrDefault("sectionOrScene", ""),
            pageOrTimestamp = data.stringOrDefault("pageOrTimestamp", ""),
            excerptOrPlotline = data.stringOrDefault("excerptOrPlotline", ""),
            readerQuestionContext = data.stringOrDefault("readerQuestionContext", ""),
        )
    }

    private fun toFirestoreMap(profile: VoiceProfile): Map<String, Any?> = linkedMapOf(
        "prebuiltVoiceName" to profile.prebuiltVoiceName,
        "designedVoiceId" to profile.designedVoiceId,
        "designedVoiceExpiresAtIso" to profile.designedVoiceExpiresAtIso,
        "voiceGender" to profile.voiceGender.name,
        "languageCode" to profile.languageCode,
        "voiceSeed" to profile.voiceSeed,
        "accentLabel" to profile.accentLabel,
        "accentDirective" to profile.accentDirective,
        "accentPolicy" to profile.accentPolicy.name,
        "accentIntensity" to profile.accentIntensity.name,
        "ttsModel" to profile.ttsModel,
        "speakingRateNote" to profile.speakingRateNote,
    )

    private fun fromFirestoreVoiceProfileMap(data: Map<String, Any?>): VoiceProfile? {
        val prebuiltVoiceName = (data["prebuiltVoiceName"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null
        val seed = (data["voiceSeed"] as? Number)?.toInt()?.takeIf { it > 0 }
            ?: VoiceProfile.deterministicSeedFrom(prebuiltVoiceName)

        return VoiceProfile(
            prebuiltVoiceName = prebuiltVoiceName,
            designedVoiceId = (data["designedVoiceId"] as? String)?.takeIf { it.isNotBlank() },
            designedVoiceExpiresAtIso = (data["designedVoiceExpiresAtIso"] as? String)?.takeIf { it.isNotBlank() },
            voiceGender = parseEnum(data["voiceGender"], VoiceGender.MALE),
            languageCode = data.stringOrDefault("languageCode", "en-US"),
            voiceSeed = seed,
            accentLabel = data.stringOrDefault("accentLabel", ""),
            accentDirective = data.stringOrDefault("accentDirective", ""),
            accentPolicy = parseEnum(data["accentPolicy"], AccentPolicy.HISTORICAL_AUTHENTIC),
            accentIntensity = parseEnum(data["accentIntensity"], AccentIntensity.MODERATE),
            ttsModel = data.stringOrDefault("ttsModel", GeminiModels.DEFAULT_TTS_MODEL),
            speakingRateNote = data.stringOrDefault("speakingRateNote", "measured, thoughtful, unhurried"),
        )
    }

    /**
     * Serializes a [ChatMessage] for Cloud Firestore.
     * Intentionally omits `localAudioPath` so device-local cache paths never reach the cloud.
     */
    private fun toFirestoreMap(message: ChatMessage): Map<String, Any?> = linkedMapOf(
        "id" to message.id,
        "role" to message.role.name,
        "text" to message.text,
        "createdAtEpochMs" to message.createdAtEpochMs,
        "contextReference" to message.contextReference?.let { toFirestoreMap(it) },
        "citations" to message.citations.map { toFirestoreMap(it) },
        "reasoningNote" to message.reasoningNote,
        "voiceSignature" to message.voiceSignature,
        "speakerPerspective" to message.speakerPerspective.name,
        "speakerDisplayName" to message.speakerDisplayName,
        "speakerCreatorId" to message.speakerCreatorId,
        "spokenText" to message.spokenText?.trim()?.takeIf { it.isNotEmpty() },
    )

    private fun fromFirestoreMessageMap(data: Map<String, Any?>): ChatMessage? {
        val id = (data["id"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val text = data["text"] as? String ?: return null
        val citations = (data["citations"] as? List<*>)
            ?.mapNotNull { it.asStringKeyMap()?.let(::fromFirestoreCitationMap) }
            .orEmpty()
        val contextRef = data["contextReference"].asStringKeyMap()?.let(::fromFirestoreContextReferenceMap)

        return ChatMessage(
            id = id,
            role = parseEnum(data["role"], MessageRole.CREATOR),
            text = text,
            createdAtEpochMs = data.longOrDefault("createdAtEpochMs", 0L),
            contextReference = contextRef,
            citations = citations,
            reasoningNote = data["reasoningNote"] as? String,
            // Never hydrate a device-local audio path from cloud documents.
            localAudioPath = null,
            voiceSignature = data["voiceSignature"] as? String,
            speakerPerspective = parseEnum(data["speakerPerspective"], SpeakerPerspective.CREATOR),
            speakerDisplayName = data.stringOrDefault("speakerDisplayName", ""),
            speakerCreatorId = (data["speakerCreatorId"] as? String)?.trim()?.takeIf { it.isNotEmpty() },
            spokenText = (data["spokenText"] as? String)?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    private fun toFirestoreMap(citation: SourceCitation): Map<String, Any?> = linkedMapOf(
        "workTitle" to citation.workTitle,
        "location" to citation.location,
        "note" to citation.note,
        "sourceType" to citation.sourceType.name,
    )

    private fun fromFirestoreCitationMap(data: Map<String, Any?>): SourceCitation? {
        val workTitle = data["workTitle"] as? String ?: return null
        return SourceCitation(
            workTitle = workTitle,
            location = data.stringOrDefault("location", ""),
            note = data.stringOrDefault("note", ""),
            sourceType = parseEnum(data["sourceType"], PrimarySourceType.BOOK_PASSAGE),
        )
    }

    // -------------------------------------------------------------------------
    // Safe Map extraction helpers
    // -------------------------------------------------------------------------

    private fun Any?.asStringKeyMap(): Map<String, Any?>? {
        val raw = this as? Map<*, *> ?: return null
        val out = LinkedHashMap<String, Any?>(raw.size)
        for ((k, v) in raw) {
            if (k is String) {
                out[k] = v
            }
        }
        return out
    }

    private fun Map<String, Any?>.stringOrDefault(key: String, default: String): String =
        (this[key] as? String) ?: default

    private fun Map<String, Any?>.booleanOrDefault(key: String, default: Boolean): Boolean =
        (this[key] as? Boolean) ?: default

    private fun Map<String, Any?>.longOrDefault(key: String, default: Long): Long =
        (this[key] as? Number)?.toLong() ?: default

    private fun Map<String, Any?>.stringList(key: String): List<String> =
        (this[key] as? List<*>)?.mapNotNull { it as? String }.orEmpty()

    private inline fun <reified E : Enum<E>> parseEnum(raw: Any?, default: E): E {
        val name = (raw as? String)?.trim() ?: return default
        return enumValues<E>().firstOrNull { it.name.equals(name, ignoreCase = true) } ?: default
    }

    private inline fun <reified E : Enum<E>> parseNullableEnum(raw: Any?): E? {
        val name = (raw as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return enumValues<E>().firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}
