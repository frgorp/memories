package com.frgorp.memories.model

import kotlinx.serialization.Serializable
import java.util.Locale

/**
 * Controls whether an author, translator, or director responds in the user's chosen explanation
 * language (cross-language comprehension) or in the work's own native language.
 */
@Serializable
enum class ResponseLanguageMode(
    val displayName: String,
    val shortLabel: String,
) {
    EXPLANATION_LANGUAGE(
        displayName = "Explain in My Language",
        shortLabel = "Explain",
    ),
    NATIVE_WORK_LANGUAGE(
        displayName = "Native Work Language",
        shortLabel = "Native",
    ),
}

/**
 * Curated language option paired with a verified BCP-47 tag supported by Gemini Chat & Gemini 3.8 TTS.
 */
@Serializable
data class LanguageOption(
    val bcp47Code: String,
    val displayName: String,
    val nativeName: String,
) {
    /** Compact pill badge (e.g., `EN`, `中文`, `日本語`, `ES`). */
    val compactBadge: String
        get() = LanguageCatalog.compactBadgeFor(bcp47Code)

    /** Readable combined label (e.g., `Mandarin Chinese (中文)` or `English`). */
    val displayWithNative: String
        get() = if (nativeName.equals(displayName, ignoreCase = true)) {
            displayName
        } else {
            "$displayName ($nativeName)"
        }
}

/**
 * Concrete response language resolved for a given book/film + settings + optional override.
 * Passed to both [com.frgorp.memories.domain.CreatorChatService] and
 * [com.frgorp.memories.domain.GeminiTtsService] so written replies, spoken prose, and
 * Gemini 3.8 TTS `speechConfig.languageCode` stay strictly aligned.
 */
@Serializable
data class ResolvedResponseLanguage(
    val mode: ResponseLanguageMode,
    val targetLanguageName: String,
    val targetNativeName: String,
    val bcp47LanguageCode: String,
    val workNativeLanguageName: String,
    val isCrossLanguage: Boolean,
    val isClassicalFallback: Boolean = false,
    val isBookOverride: Boolean = false,
) {
    /** Compact language badge for UI chips (e.g., `EN`, `中文`, `日本語`). */
    val compactBadge: String
        get() = LanguageCatalog.compactBadgeFor(bcp47LanguageCode)
}

/**
 * Curated language catalog and deterministic resolver mapping works, creators, global settings,
 * and per-book / per-conversation overrides to valid Gemini Chat & Gemini 3.8 TTS BCP-47 tags.
 */
object LanguageCatalog {

    const val DEFAULT_EXPLANATION_LANGUAGE_CODE: String = "en-US"

    val ENGLISH: LanguageOption = LanguageOption(
        bcp47Code = "en-US",
        displayName = "English",
        nativeName = "English",
    )
    val MANDARIN_CHINESE: LanguageOption = LanguageOption(
        bcp47Code = "zh-CN",
        displayName = "Mandarin Chinese",
        nativeName = "中文",
    )
    val JAPANESE: LanguageOption = LanguageOption(
        bcp47Code = "ja-JP",
        displayName = "Japanese",
        nativeName = "日本語",
    )
    val SPANISH: LanguageOption = LanguageOption(
        bcp47Code = "es-ES",
        displayName = "Spanish",
        nativeName = "Español",
    )
    val FRENCH: LanguageOption = LanguageOption(
        bcp47Code = "fr-FR",
        displayName = "French",
        nativeName = "Français",
    )
    val GERMAN: LanguageOption = LanguageOption(
        bcp47Code = "de-DE",
        displayName = "German",
        nativeName = "Deutsch",
    )
    val KOREAN: LanguageOption = LanguageOption(
        bcp47Code = "ko-KR",
        displayName = "Korean",
        nativeName = "한국어",
    )
    val ITALIAN: LanguageOption = LanguageOption(
        bcp47Code = "it-IT",
        displayName = "Italian",
        nativeName = "Italiano",
    )
    val RUSSIAN: LanguageOption = LanguageOption(
        bcp47Code = "ru-RU",
        displayName = "Russian",
        nativeName = "Русский",
    )
    val PORTUGUESE: LanguageOption = LanguageOption(
        bcp47Code = "pt-BR",
        displayName = "Portuguese",
        nativeName = "Português",
    )
    val SWEDISH: LanguageOption = LanguageOption(
        bcp47Code = "sv-SE",
        displayName = "Swedish",
        nativeName = "Svenska",
    )
    val GREEK: LanguageOption = LanguageOption(
        bcp47Code = "el-GR",
        displayName = "Greek",
        nativeName = "Ελληνικά",
    )

    val explanationLanguages: List<LanguageOption> = listOf(
        ENGLISH,
        MANDARIN_CHINESE,
        JAPANESE,
        SPANISH,
        FRENCH,
        GERMAN,
        KOREAN,
        ITALIAN,
        RUSSIAN,
        PORTUGUESE,
        SWEDISH,
        GREEK,
    )

    private val byExactCode: Map<String, LanguageOption> =
        explanationLanguages.associateBy { it.bcp47Code.lowercase(Locale.US) }

    private val byPrimarySubtag: Map<String, LanguageOption> =
        explanationLanguages.associateBy { primaryLanguageSubtag(it.bcp47Code) }

    /**
     * Resolves a BCP-47 code (e.g., `"en-US"`, `"zh-CN"`, `"en-GB"`, `"zh-TW"`, `"ja"`) to one of
     * the curated [explanationLanguages], defaulting cleanly to [ENGLISH] (`en-US`).
     */
    fun byCode(code: String): LanguageOption {
        val normalized = code.trim().replace('_', '-').lowercase(Locale.US)
        if (normalized.isEmpty()) return ENGLISH
        byExactCode[normalized]?.let { return it }
        val primary = primaryLanguageSubtag(normalized)
        return when (primary) {
            "cmn", "yue", "wuu" -> MANDARIN_CHINESE
            else -> byPrimarySubtag[primary] ?: ENGLISH
        }
    }

    /**
     * Extracts the lowercase primary BCP-47 language subtag (e.g., `"en-GB"` -> `"en"`).
     */
    fun primaryLanguageSubtag(bcp47Code: String): String =
        bcp47Code.trim().replace('_', '-').substringBefore('-').lowercase(Locale.US)

    /**
     * Returns `true` when both BCP-47 tags share the same primary language subtag (e.g. `en-US` and `en-GB`).
     */
    fun samePrimaryLanguage(codeA: String, codeB: String): Boolean {
        val a = primaryLanguageSubtag(codeA)
        val b = primaryLanguageSubtag(codeB)
        return a.isNotEmpty() && a == b
    }

    /**
     * Compact UI pill label for a BCP-47 code (e.g., `"en-US"` -> `"EN"`, `"zh-CN"` -> `"中文"`).
     */
    fun compactBadgeFor(bcp47Code: String): String = when (primaryLanguageSubtag(bcp47Code)) {
        "zh", "cmn", "yue" -> "中文"
        "ja" -> "日本語"
        "ko" -> "한국어"
        "ru" -> "RU"
        "el" -> "EL"
        "sv" -> "SV"
        "es" -> "ES"
        "fr" -> "FR"
        "de" -> "DE"
        "it" -> "IT"
        "pt" -> "PT"
        else -> "EN"
    }

    /**
     * Maps a [WorkContext] (and optional [CreatorPersona]) to a valid supported [LanguageOption]
     * for Gemini Chat and Gemini 3.8 TTS.
     */
    fun resolveWorkNativeLanguage(
        work: WorkContext,
        creator: CreatorPersona? = null,
    ): LanguageOption = detectWorkNativeLanguage(work, creator).option

    /**
     * Resolves the effective response language using strict precedence:
     * 1. [conversationOverride] (if non-null)
     * 2. [AppSettings.perBookLanguageOverrides] keyed by [WorkContext.disambiguationKey]
     * 3. [AppSettings.defaultResponseLanguageMode]
     */
    fun resolveResponseLanguage(
        work: WorkContext,
        creator: CreatorPersona?,
        settings: AppSettings,
        conversationOverride: ResponseLanguageMode? = null,
    ): ResolvedResponseLanguage {
        val bookOverride = settings.perBookLanguageOverrides[work.disambiguationKey]
        val effectiveOverride = conversationOverride ?: bookOverride
        val resolvedMode = effectiveOverride ?: settings.defaultResponseLanguageMode
        val isBookOverride = effectiveOverride != null

        val nativeDetection = detectWorkNativeLanguage(work, creator)
        val explanationOption = byCode(settings.preferredExplanationLanguageCode)

        val targetOption: LanguageOption
        val isCrossLanguage: Boolean
        val isClassicalFallback: Boolean

        when (resolvedMode) {
            ResponseLanguageMode.NATIVE_WORK_LANGUAGE -> {
                targetOption = nativeDetection.option
                isCrossLanguage = false
                isClassicalFallback = nativeDetection.isClassical
            }
            ResponseLanguageMode.EXPLANATION_LANGUAGE -> {
                targetOption = explanationOption
                isCrossLanguage = !samePrimaryLanguage(
                    targetOption.bcp47Code,
                    nativeDetection.option.bcp47Code,
                )
                isClassicalFallback = false
            }
        }

        return ResolvedResponseLanguage(
            mode = resolvedMode,
            targetLanguageName = targetOption.displayName,
            targetNativeName = targetOption.nativeName,
            bcp47LanguageCode = targetOption.bcp47Code,
            workNativeLanguageName = nativeDetection.workLanguageLabel,
            isCrossLanguage = isCrossLanguage,
            isClassicalFallback = isClassicalFallback,
            isBookOverride = isBookOverride,
        )
    }

    private data class NativeLanguageDetection(
        val option: LanguageOption,
        val workLanguageLabel: String,
        val isClassical: Boolean,
    )

    private fun detectWorkNativeLanguage(
        work: WorkContext,
        creator: CreatorPersona?,
    ): NativeLanguageDetection {
        // 1. Explicit originalLanguage on WorkContext takes highest priority.
        val workLangRaw = work.originalLanguage.trim()
        if (workLangRaw.isNotEmpty()) {
            matchLanguageDescriptor(workLangRaw)?.let { return it }
        }

        // 2. Creator's declared nativeLanguages (preferring specific/first matching entry).
        if (creator != null) {
            for (lang in creator.nativeLanguages) {
                matchLanguageDescriptor(lang.trim())?.let { return it }
            }
        }

        // 3. Curated creator/director/author identity fallback (works even when creator == null).
        val identityHint = listOf(
            creator?.id.orEmpty(),
            creator?.name.orEmpty(),
            work.creatorName,
            work.id,
        ).joinToString(" ").lowercase(Locale.US)

        matchCuratedIdentityHint(identityHint)?.let { return it }

        // 4. Era / origin geographic hint from creator metadata.
        val originHint = creator?.eraAndOrigin.orEmpty().lowercase(Locale.US)
        if (originHint.isNotBlank()) {
            matchOriginHint(originHint)?.let { return it }
        }

        return NativeLanguageDetection(
            option = ENGLISH,
            workLanguageLabel = workLangRaw.ifEmpty { ENGLISH.displayName },
            isClassical = false,
        )
    }

    private fun matchLanguageDescriptor(raw: String): NativeLanguageDetection? {
        if (raw.isEmpty()) return null
        val lower = raw.lowercase(Locale.US)

        // Exact or primary BCP-47 code match (e.g., "zh-CN", "ja-JP").
        if (lower in byExactCode) {
            val opt = byExactCode.getValue(lower)
            return NativeLanguageDetection(opt, opt.displayName, isClassical = false)
        }

        return when {
            lower.contains("classical chinese") || lower.contains("literary chinese") || lower.contains("文言") ->
                NativeLanguageDetection(MANDARIN_CHINESE, raw, isClassical = true)

            lower.contains("mandarin") || lower.contains("chinese") || lower.contains("cantonese") ||
                lower.contains("baihua") || lower.contains("中文") || lower.contains("汉语") ||
                lower.contains("漢語") || lower.contains("普通话") || lower.contains("國語") ||
                lower == "zh" || lower.startsWith("zh-") ->
                NativeLanguageDetection(MANDARIN_CHINESE, raw.ifEmpty { MANDARIN_CHINESE.displayName }, isClassical = false)

            lower.contains("classical japanese") || lower.contains("old japanese") || lower.contains("bungo") ->
                NativeLanguageDetection(JAPANESE, raw, isClassical = true)

            lower.contains("japanese") || lower.contains("日本語") || lower == "ja" || lower.startsWith("ja-") ->
                NativeLanguageDetection(JAPANESE, raw.ifEmpty { JAPANESE.displayName }, isClassical = false)

            lower.contains("koine greek") || lower.contains("ancient greek") ||
                lower.contains("attic greek") || lower.contains("classical greek") ||
                lower.contains("homeric greek") ->
                NativeLanguageDetection(GREEK, raw, isClassical = true)

            lower.contains("greek") || lower.contains("ελλην") || lower == "el" || lower.startsWith("el-") ->
                NativeLanguageDetection(GREEK, raw.ifEmpty { GREEK.displayName }, isClassical = false)

            lower.contains("spanish") || lower.contains("castilian") || lower.contains("español") ||
                lower == "es" || lower.startsWith("es-") ->
                NativeLanguageDetection(SPANISH, raw.ifEmpty { SPANISH.displayName }, isClassical = false)

            lower.contains("portuguese") || lower.contains("português") || lower == "pt" || lower.startsWith("pt-") ->
                NativeLanguageDetection(PORTUGUESE, raw.ifEmpty { PORTUGUESE.displayName }, isClassical = false)

            lower.contains("italian") || lower.contains("italiano") || lower == "it" || lower.startsWith("it-") ->
                NativeLanguageDetection(ITALIAN, raw.ifEmpty { ITALIAN.displayName }, isClassical = false)

            lower.contains("russian") || lower.contains("русск") || lower == "ru" || lower.startsWith("ru-") ->
                NativeLanguageDetection(RUSSIAN, raw.ifEmpty { RUSSIAN.displayName }, isClassical = false)

            lower.contains("french") || lower.contains("français") || lower == "fr" || lower.startsWith("fr-") ->
                NativeLanguageDetection(FRENCH, raw.ifEmpty { FRENCH.displayName }, isClassical = false)

            lower.contains("german") || lower.contains("deutsch") || lower == "de" || lower.startsWith("de-") ->
                NativeLanguageDetection(GERMAN, raw.ifEmpty { GERMAN.displayName }, isClassical = false)

            lower.contains("korean") || lower.contains("한국어") || lower == "ko" || lower.startsWith("ko-") ->
                NativeLanguageDetection(KOREAN, raw.ifEmpty { KOREAN.displayName }, isClassical = false)

            lower.contains("swedish") || lower.contains("svenska") || lower == "sv" || lower.startsWith("sv-") ->
                NativeLanguageDetection(SWEDISH, raw.ifEmpty { SWEDISH.displayName }, isClassical = false)

            lower.contains("old english") || lower.contains("middle english") ->
                NativeLanguageDetection(ENGLISH, raw, isClassical = true)

            lower.contains("english") || lower == "en" || lower.startsWith("en-") ->
                NativeLanguageDetection(ENGLISH, raw.ifEmpty { ENGLISH.displayName }, isClassical = false)

            (lower.contains("latin") || lower == "la") &&
                !lower.contains("latin american") &&
                !lower.contains("latin-american") &&
                !lower.contains("latino") ->
                NativeLanguageDetection(ITALIAN, raw.ifEmpty { "Latin" }, isClassical = true)

            else -> null
        }
    }

    private fun matchCuratedIdentityHint(hint: String): NativeLanguageDetection? = when {
        hint.contains("lu-xun") || hint.contains("lu xun") || hint.contains("鲁迅") ->
            NativeLanguageDetection(MANDARIN_CHINESE, "Mandarin Chinese", isClassical = false)

        hint.contains("kurosawa") || hint.contains("rashomon") || hint.contains("ikiru") ->
            NativeLanguageDetection(JAPANESE, "Japanese", isClassical = false)

        hint.contains("murasaki") || hint.contains("genji") ->
            NativeLanguageDetection(JAPANESE, "Classical Japanese", isClassical = true)

        hint.contains("tarkovsky") || hint.contains("stalker") || hint.contains("dostoevsky") ->
            NativeLanguageDetection(RUSSIAN, "Russian", isClassical = false)

        hint.contains("bergman") || hint.contains("seventh-seal") ->
            NativeLanguageDetection(SWEDISH, "Swedish", isClassical = false)

        hint.contains("marcus-aurelius") || hint.contains("marcus aurelius") || hint.contains("meditations") ->
            NativeLanguageDetection(GREEK, "Koine Greek", isClassical = true)

        hint.contains("seneca") ->
            NativeLanguageDetection(ITALIAN, "Latin", isClassical = true)

        hint.contains("austen") || hint.contains("shelley") || hint.contains("hitchcock") || hint.contains("nolan") ->
            NativeLanguageDetection(ENGLISH, "English", isClassical = false)

        else -> null
    }

    private fun matchOriginHint(origin: String): NativeLanguageDetection? = when {
        origin.contains("china") || origin.contains("beijing") || origin.contains("shanghai") || origin.contains("shaoxing") ->
            NativeLanguageDetection(MANDARIN_CHINESE, "Mandarin Chinese", isClassical = false)

        origin.contains("japan") || origin.contains("tokyo") || origin.contains("kyoto") ->
            NativeLanguageDetection(JAPANESE, "Japanese", isClassical = false)

        origin.contains("russia") || origin.contains("soviet") || origin.contains("moscow") || origin.contains("petersburg") ->
            NativeLanguageDetection(RUSSIAN, "Russian", isClassical = false)

        origin.contains("sweden") || origin.contains("stockholm") || origin.contains("uppsala") ->
            NativeLanguageDetection(SWEDISH, "Swedish", isClassical = false)

        origin.contains("france") || origin.contains("paris") ->
            NativeLanguageDetection(FRENCH, "French", isClassical = false)

        origin.contains("germany") || origin.contains("berlin") || origin.contains("vienna") ->
            NativeLanguageDetection(GERMAN, "German", isClassical = false)

        origin.contains("spain") || origin.contains("madrid") || origin.contains("mexico") || origin.contains("argentina") ->
            NativeLanguageDetection(SPANISH, "Spanish", isClassical = false)

        origin.contains("korea") || origin.contains("seoul") ->
            NativeLanguageDetection(KOREAN, "Korean", isClassical = false)

        origin.contains("brazil") || origin.contains("portugal") || origin.contains("lisbon") ->
            NativeLanguageDetection(PORTUGUESE, "Portuguese", isClassical = false)

        origin.contains("greece") || origin.contains("athens") ->
            NativeLanguageDetection(GREEK, "Greek", isClassical = false)

        origin.contains("italy") || origin.contains("florence") || origin.contains("venice") ->
            NativeLanguageDetection(ITALIAN, "Italian", isClassical = false)

        else -> null
    }
}
