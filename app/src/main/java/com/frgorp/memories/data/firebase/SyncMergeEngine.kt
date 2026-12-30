package com.frgorp.memories.data.firebase

import com.frgorp.memories.model.AppSettings
import com.frgorp.memories.model.ChatMessage
import com.frgorp.memories.model.Conversation
import com.frgorp.memories.model.SavedReference
import com.frgorp.memories.model.SyncableSettings
import com.frgorp.memories.model.VoiceProfile
import java.time.Instant

/**
 * Result of merging local [AppSettings] with remote [SyncableSettings] using per-setting
 * UTC ISO-8601 Last-Write-Wins resolution.
 *
 * Invariant: [mergedLocal] ALWAYS preserves local-only [AppSettings.geminiApiKey] and
 * [AppSettings.firebaseConfigOverride]; [mergedSyncable] never contains them.
 */
data class SettingsMergeResult(
    val mergedLocal: AppSettings,
    val mergedSyncable: SyncableSettings,
    val localChanged: Boolean,
    val shouldPushToRemote: Boolean,
    val localWinningKeys: Set<String> = emptySet(),
    val remoteWinningKeys: Set<String> = emptySet(),
)

/**
 * Result of merging local and remote [Conversation] collections by ID.
 *
 * Invariant: [mergedLocal] restores device-local [ChatMessage.localAudioPath] values while
 * [sanitizedForCloud] and [conversationsToPush] strictly strip them.
 */
data class ConversationMergeResult(
    val mergedLocal: List<Conversation>,
    val sanitizedForCloud: List<Conversation>,
    val conversationsToPush: List<Conversation>,
    val localChanged: Boolean,
    val conversationIdsToDeleteRemotely: List<String> = emptyList(),
    val tombstonesToClear: Set<String> = emptySet(),
)

/**
 * Detailed result of merging local and remote [SavedReference] collections by ID.
 */
data class SavedReferenceMergeResult(
    val merged: List<SavedReference>,
    val referencesToPush: List<SavedReference>,
    val localChanged: Boolean,
    val referenceIdsToDeleteRemotely: List<String> = emptyList(),
    val tombstonesToClear: Set<String> = emptySet(),
)

/**
 * Pure, deterministic synchronization merge engine mirroring Penpal's local-first,
 * zero-secret-sync, per-setting UTC ISO-8601 LWW architecture.
 */
object SyncMergeEngine {

    /** Maximum tolerated future clock drift (5 minutes) before a timestamp is rejected. */
    const val MAX_FUTURE_DRIFT_MS: Long = 5L * 60L * 1000L

    /** Safe Cloud Firestore WriteBatch chunk size (below Firestore's 500-op hard limit). */
    const val DEFAULT_WRITE_BATCH_LIMIT: Int = 450

    /**
     * Parses a UTC ISO-8601 timestamp into epoch millis, returning `null` if blank, malformed,
     * or further in the future than `nowMs + MAX_FUTURE_DRIFT_MS`.
     */
    fun parseUtcMillis(iso: String?, nowMs: Long): Long? {
        if (iso.isNullOrBlank()) return null
        val ms = runCatching { Instant.parse(iso.trim()).toEpochMilli() }.getOrNull() ?: return null
        if (ms > nowMs + MAX_FUTURE_DRIFT_MS) return null
        return ms
    }

    /**
     * Returns `true` when [iso] parses as a valid timestamp that exceeds `nowMs + MAX_FUTURE_DRIFT_MS`.
     */
    fun isFutureDrifted(iso: String?, nowMs: Long): Boolean {
        if (iso.isNullOrBlank()) return false
        val ms = runCatching { Instant.parse(iso.trim()).toEpochMilli() }.getOrNull() ?: return false
        return ms > nowMs + MAX_FUTURE_DRIFT_MS
    }

    /**
     * Sanitizes a per-setting timestamp map to known [SyncableSettings.Keys.ALL] entries whose
     * timestamps are valid and within the 5-minute future clock-drift window.
     */
    fun sanitizeSettingUpdatedAt(
        raw: Map<String, String>,
        nowMs: Long,
    ): Map<String, String> {
        if (raw.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (key in SyncableSettings.Keys.ALL) {
            val parsed = parseUtcMillis(raw[key], nowMs)
            if (parsed != null) {
                out[key] = Instant.ofEpochMilli(parsed).toString()
            }
        }
        return out
    }

    /**
     * Returns the syncable setting keys whose values differ between [prev] and [next].
     * Local-only fields (`geminiApiKey`, `firebaseConfigOverride`) are intentionally ignored.
     */
    fun changedSyncableKeys(prev: AppSettings, next: AppSettings): Set<String> {
        val changed = LinkedHashSet<String>()
        if (prev.chatModel != next.chatModel) changed += SyncableSettings.Keys.CHAT_MODEL
        if (prev.ttsModel != next.ttsModel) changed += SyncableSettings.Keys.TTS_MODEL
        if (prev.autoSpeakReplies != next.autoSpeakReplies) changed += SyncableSettings.Keys.AUTO_SPEAK_REPLIES
        if (prev.accentPolicy != next.accentPolicy) changed += SyncableSettings.Keys.ACCENT_POLICY
        if (prev.accentIntensity != next.accentIntensity) changed += SyncableSettings.Keys.ACCENT_INTENSITY
        if (prev.usePromptedVoiceDesign != next.usePromptedVoiceDesign) {
            changed += SyncableSettings.Keys.USE_PROMPTED_VOICE_DESIGN
        }
        if (prev.showPrimarySourceCitations != next.showPrimarySourceCitations) {
            changed += SyncableSettings.Keys.SHOW_PRIMARY_SOURCE_CITATIONS
        }
        if (prev.strictPrimarySourceMode != next.strictPrimarySourceMode) {
            changed += SyncableSettings.Keys.STRICT_PRIMARY_SOURCE_MODE
        }
        if (prev.speechLocale != next.speechLocale) changed += SyncableSettings.Keys.SPEECH_LOCALE
        if (prev.defaultResponseLanguageMode != next.defaultResponseLanguageMode) {
            changed += SyncableSettings.Keys.DEFAULT_RESPONSE_LANGUAGE_MODE
        }
        if (prev.preferredExplanationLanguageCode != next.preferredExplanationLanguageCode) {
            changed += SyncableSettings.Keys.PREFERRED_EXPLANATION_LANGUAGE_CODE
        }
        if (prev.perBookLanguageOverrides != next.perBookLanguageOverrides) {
            changed += SyncableSettings.Keys.PER_BOOK_LANGUAGE_OVERRIDES
        }
        if (prev.firebaseSyncEnabled != next.firebaseSyncEnabled) {
            changed += SyncableSettings.Keys.FIREBASE_SYNC_ENABLED
        }
        return changed
    }

    /**
     * Stamps UTC ISO-8601 timestamps into [AppSettings.settingUpdatedAt] for every changed
     * syncable setting key (or explicitly supplied [explicitKeys]) and advances [AppSettings.settingsUpdatedAt].
     *
     * Changes exclusively to `geminiApiKey` or `firebaseConfigOverride` do not alter sync timestamps.
     */
    fun stampUpdatedSettings(
        prev: AppSettings,
        next: AppSettings,
        nowIso: String = Instant.now().toString(),
        explicitKeys: Set<String>? = null,
    ): AppSettings {
        val keysToStamp = (explicitKeys ?: changedSyncableKeys(prev, next))
            .filterTo(LinkedHashSet()) { it in SyncableSettings.Keys.ALL }
        if (keysToStamp.isEmpty()) {
            return next
        }

        val nowMs = parseRawInstantMillis(nowIso) ?: System.currentTimeMillis()
        val utcNow = Instant.ofEpochMilli(nowMs).toString()

        val nextMap = LinkedHashMap(sanitizeSettingUpdatedAt(prev.settingUpdatedAt, nowMs))
        for (key in keysToStamp) {
            nextMap[key] = utcNow
        }

        val safePrevOverall = parseUtcMillis(prev.settingsUpdatedAt, nowMs)
            ?.let { Instant.ofEpochMilli(it).toString() }
        val overall = latestIso(safePrevOverall, utcNow) ?: utcNow

        return next.copy(
            settingUpdatedAt = nextMap,
            settingsUpdatedAt = overall,
        )
    }

    /**
     * Performs per-setting UTC ISO-8601 LWW merge between local [AppSettings] and remote
     * [SyncableSettings], enforcing the 5-minute future clock-drift guard and strictly
     * preserving local-only `geminiApiKey` and `firebaseConfigOverride`.
     */
    fun mergeSettings(
        local: AppSettings,
        remote: SyncableSettings?,
        nowIso: String = Instant.now().toString(),
    ): SettingsMergeResult {
        val nowMs = parseRawInstantMillis(nowIso) ?: System.currentTimeMillis()

        if (remote == null) {
            val sanitizedLocalMap = sanitizeSettingUpdatedAt(local.settingUpdatedAt, nowMs)
            val safeOverall = parseUtcMillis(local.settingsUpdatedAt, nowMs)
                ?.let { Instant.ofEpochMilli(it).toString() }
                ?: latestIso(*sanitizedLocalMap.values.toTypedArray())
                ?: Instant.ofEpochMilli(nowMs).toString()
            val syncable = local.toSyncableSettings().copy(
                settingUpdatedAt = sanitizedLocalMap,
                settingsUpdatedAt = safeOverall,
            )
            return SettingsMergeResult(
                mergedLocal = local,
                mergedSyncable = syncable,
                localChanged = false,
                shouldPushToRemote = true,
                localWinningKeys = SyncableSettings.Keys.ALL,
                remoteWinningKeys = emptySet(),
            )
        }

        val localFieldTs = sanitizeSettingUpdatedAt(local.settingUpdatedAt, nowMs)
        val remoteFieldTs = sanitizeSettingUpdatedAt(remote.settingUpdatedAt, nowMs)

        // Only fall back to overall `settingsUpdatedAt` when no per-field timestamp map is present,
        // preventing an edit to one setting from artificially bumping timestamps of untouched settings.
        val hasLocalFieldMap = local.settingUpdatedAt.isNotEmpty()
        val hasRemoteFieldMap = remote.settingUpdatedAt.isNotEmpty()

        val localFallbackTs = if (!hasLocalFieldMap) {
            parseUtcMillis(local.settingsUpdatedAt, nowMs)?.let { Instant.ofEpochMilli(it).toString() }
        } else {
            null
        }
        val remoteFallbackTs = if (!hasRemoteFieldMap) {
            parseUtcMillis(remote.settingsUpdatedAt, nowMs)?.let { Instant.ofEpochMilli(it).toString() }
        } else {
            null
        }

        val mergedFieldTs = LinkedHashMap<String, String>()
        val localWinningKeys = LinkedHashSet<String>()
        val remoteWinningKeys = LinkedHashSet<String>()

        fun <T> resolveField(
            key: String,
            localVal: T,
            remoteVal: T,
        ): T {
            val rawLocalTs = local.settingUpdatedAt[key] ?: if (!hasLocalFieldMap) local.settingsUpdatedAt else null
            val rawRemoteTs = remote.settingUpdatedAt[key] ?: if (!hasRemoteFieldMap) remote.settingsUpdatedAt else null

            val lTs = localFieldTs[key] ?: localFallbackTs
            val rTs = remoteFieldTs[key] ?: remoteFallbackTs
            val localMs = parseUtcMillis(lTs, nowMs)
            val remoteMs = parseUtcMillis(rTs, nowMs)
            val remoteDrifted = isFutureDrifted(rawRemoteTs, nowMs)
            val localDrifted = isFutureDrifted(rawLocalTs, nowMs)

            val preferRemote = when {
                remoteDrifted && !localDrifted -> false
                localDrifted && !remoteDrifted -> true
                localMs != null && remoteMs != null -> remoteMs >= localMs
                localMs != null && remoteMs == null -> false
                localMs == null && remoteMs != null -> true
                else -> true // Neither has a valid timestamp (fresh device / legacy doc) -> prefer remote
            }

            val winnerTs = if (preferRemote) latestIso(rTs, lTs) else latestIso(lTs, rTs)
            if (winnerTs != null) {
                mergedFieldTs[key] = winnerTs
            }

            if (localVal != remoteVal) {
                if (preferRemote) {
                    remoteWinningKeys += key
                } else {
                    localWinningKeys += key
                }
            } else {
                // Values match, but if local has a strictly newer valid timestamp (or remote was drifted/missing),
                // mark local as winning metadata so cloud timestamps converge cleanly.
                if (remoteDrifted && !localDrifted) {
                    localWinningKeys += key
                } else if (localMs != null && (remoteMs == null || localMs > remoteMs)) {
                    localWinningKeys += key
                }
            }

            return if (preferRemote) remoteVal else localVal
        }

        val chatModel = resolveField(SyncableSettings.Keys.CHAT_MODEL, local.chatModel, remote.chatModel)
        val ttsModel = resolveField(SyncableSettings.Keys.TTS_MODEL, local.ttsModel, remote.ttsModel)
        val autoSpeakReplies = resolveField(
            SyncableSettings.Keys.AUTO_SPEAK_REPLIES,
            local.autoSpeakReplies,
            remote.autoSpeakReplies,
        )
        val accentPolicy = resolveField(
            SyncableSettings.Keys.ACCENT_POLICY,
            local.accentPolicy,
            remote.accentPolicy,
        )
        val accentIntensity = resolveField(
            SyncableSettings.Keys.ACCENT_INTENSITY,
            local.accentIntensity,
            remote.accentIntensity,
        )
        val usePromptedVoiceDesign = resolveField(
            SyncableSettings.Keys.USE_PROMPTED_VOICE_DESIGN,
            local.usePromptedVoiceDesign,
            remote.usePromptedVoiceDesign,
        )
        val showPrimarySourceCitations = resolveField(
            SyncableSettings.Keys.SHOW_PRIMARY_SOURCE_CITATIONS,
            local.showPrimarySourceCitations,
            remote.showPrimarySourceCitations,
        )
        val strictPrimarySourceMode = resolveField(
            SyncableSettings.Keys.STRICT_PRIMARY_SOURCE_MODE,
            local.strictPrimarySourceMode,
            remote.strictPrimarySourceMode,
        )
        val speechLocale = resolveField(
            SyncableSettings.Keys.SPEECH_LOCALE,
            local.speechLocale,
            remote.speechLocale,
        )
        val defaultResponseLanguageMode = resolveField(
            SyncableSettings.Keys.DEFAULT_RESPONSE_LANGUAGE_MODE,
            local.defaultResponseLanguageMode,
            remote.defaultResponseLanguageMode,
        )
        val preferredExplanationLanguageCode = resolveField(
            SyncableSettings.Keys.PREFERRED_EXPLANATION_LANGUAGE_CODE,
            local.preferredExplanationLanguageCode,
            remote.preferredExplanationLanguageCode,
        )
        val perBookLanguageOverrides = resolveField(
            SyncableSettings.Keys.PER_BOOK_LANGUAGE_OVERRIDES,
            local.perBookLanguageOverrides,
            remote.perBookLanguageOverrides,
        )
        val firebaseSyncEnabled = resolveField(
            SyncableSettings.Keys.FIREBASE_SYNC_ENABLED,
            local.firebaseSyncEnabled,
            remote.firebaseSyncEnabled,
        )

        val mergedOverallTs = latestIso(
            localFallbackTs,
            remoteFallbackTs,
            *mergedFieldTs.values.toTypedArray(),
        )

        val mergedSyncable = SyncableSettings(
            chatModel = chatModel,
            ttsModel = ttsModel,
            autoSpeakReplies = autoSpeakReplies,
            accentPolicy = accentPolicy,
            accentIntensity = accentIntensity,
            usePromptedVoiceDesign = usePromptedVoiceDesign,
            showPrimarySourceCitations = showPrimarySourceCitations,
            strictPrimarySourceMode = strictPrimarySourceMode,
            speechLocale = speechLocale,
            defaultResponseLanguageMode = defaultResponseLanguageMode,
            preferredExplanationLanguageCode = preferredExplanationLanguageCode,
            perBookLanguageOverrides = perBookLanguageOverrides,
            firebaseSyncEnabled = firebaseSyncEnabled,
            settingUpdatedAt = mergedFieldTs,
            settingsUpdatedAt = mergedOverallTs,
        )

        // Apply merged non-secret preferences while strictly keeping local geminiApiKey & firebaseConfigOverride.
        val mergedLocal = local.applySyncableSettings(mergedSyncable)

        val remoteAdvancedTimestamp = mergedFieldTs.any { (key, ts) ->
            val priorLocal = localFieldTs[key] ?: localFallbackTs
            priorLocal == null || ts != priorLocal
        }
        val localHadDriftedTimestamp =
            localFieldTs.size != local.settingUpdatedAt.filterKeys { it in SyncableSettings.Keys.ALL }.size ||
                isFutureDrifted(local.settingsUpdatedAt, nowMs)

        val localSyncableValuesChanged = remoteWinningKeys.isNotEmpty() ||
            remoteAdvancedTimestamp ||
            localHadDriftedTimestamp

        return SettingsMergeResult(
            mergedLocal = mergedLocal,
            mergedSyncable = mergedSyncable,
            localChanged = localSyncableValuesChanged,
            shouldPushToRemote = localWinningKeys.isNotEmpty() ||
                (isFutureDrifted(remote.settingsUpdatedAt, nowMs) && !isFutureDrifted(local.settingsUpdatedAt, nowMs)),
            localWinningKeys = localWinningKeys,
            remoteWinningKeys = remoteWinningKeys,
        )
    }

    /**
     * Merges local and remote conversations deterministically by `id`:
     * - Unions conversations by ID while honoring [deletedTombstones] (`id -> deletedEpochMs`):
     *   stale remote records (`<= tombstoneMs`) never resurrect and are scheduled for remote deletion,
     *   while strictly newer re-creations (`> tombstoneMs`) win and mark the tombstone for clearing.
     * - Deduplicates & chronologically merges messages by ID
     * - Preserves locked [VoiceProfile] invariants (base prebuiltVoiceName, seed, accentDirective, ttsModel)
     * - Restores device-local [ChatMessage.localAudioPath] via [Conversation.restoreLocalAudioPathsFrom]
     * - Produces sanitized cloud payloads via [Conversation.sanitizedForCloud] and identifies dirty deltas
     */
    fun mergeConversations(
        local: List<Conversation>,
        remote: List<Conversation>,
        deletedTombstones: Map<String, Long> = emptyMap(),
    ): ConversationMergeResult {
        val localById = local.associateBy { it.id }
        val sanitizedRemote = remote.map { it.sanitizedForCloud() }
        val remoteById = sanitizedRemote.associateBy { it.id }
        val allIds = LinkedHashSet<String>().apply {
            local.forEach { add(it.id) }
            sanitizedRemote.forEach { add(it.id) }
        }

        val mergedList = ArrayList<Conversation>(allIds.size)
        val idsToDeleteRemotely = ArrayList<String>()
        val tombstonesToClear = LinkedHashSet<String>()

        for (id in allIds) {
            val localConv = localById[id]
            val remoteConv = remoteById[id]
            val tombstoneMs = deletedTombstones[id]

            if (tombstoneMs != null) {
                val localNewer = localConv != null &&
                    effectiveConversationUpdatedEpochMs(localConv) > tombstoneMs
                val remoteNewer = remoteConv != null &&
                    effectiveConversationUpdatedEpochMs(remoteConv) > tombstoneMs

                when {
                    localNewer && remoteNewer -> {
                        tombstonesToClear += id
                        mergedList += mergeSingleConversation(localConv!!, remoteConv!!)
                            .restoreLocalAudioPathsFrom(localConv)
                    }
                    localNewer -> {
                        tombstonesToClear += id
                        mergedList += localConv!!
                    }
                    remoteNewer -> {
                        tombstonesToClear += id
                        mergedList += remoteConv!!.restoreLocalAudioPathsFrom(localConv)
                    }
                    else -> {
                        if (remoteConv != null) {
                            idsToDeleteRemotely += id
                        }
                    }
                }
            } else {
                val merged = when {
                    localConv != null && remoteConv != null -> mergeSingleConversation(localConv, remoteConv)
                    localConv != null -> localConv
                    else -> remoteConv!!
                }
                mergedList += merged.restoreLocalAudioPathsFrom(localConv)
            }
        }

        val sortedLocal = mergedList.sortedWith(
            compareByDescending<Conversation> { it.updatedAtEpochMs }
                .thenByDescending { it.updatedAtIso }
                .thenBy { it.id },
        )

        val sanitizedCloud = sortedLocal.map { it.sanitizedForCloud() }
        val toPush = sanitizedCloud.filter { candidate ->
            val existingRemote = remoteById[candidate.id]?.sanitizedForCloud()
            existingRemote == null || existingRemote != candidate
        }

        val localChanged = sortedLocal != local

        return ConversationMergeResult(
            mergedLocal = sortedLocal,
            sanitizedForCloud = sanitizedCloud,
            conversationsToPush = toPush,
            localChanged = localChanged,
            conversationIdsToDeleteRemotely = idsToDeleteRemotely,
            tombstonesToClear = tombstonesToClear,
        )
    }

    /**
     * Merges local and remote [SavedReference] lists by `id`, keeping the newer record per ID,
     * honoring [deletedTombstones], and sorting newest-first by [effectiveReferenceUpdatedEpochMs].
     */
    fun mergeSavedReferences(
        local: List<SavedReference>,
        remote: List<SavedReference>,
        deletedTombstones: Map<String, Long> = emptyMap(),
    ): List<SavedReference> = mergeSavedReferencesDetailed(local, remote, deletedTombstones).merged

    /**
     * Detailed saved reference merge that computes records to push, stale remote IDs to delete
     * (per [deletedTombstones]), and tombstones superseded by newer re-creations.
     */
    fun mergeSavedReferencesDetailed(
        local: List<SavedReference>,
        remote: List<SavedReference>,
        deletedTombstones: Map<String, Long> = emptyMap(),
    ): SavedReferenceMergeResult {
        val localById = local.associateBy { it.id }
        val remoteById = remote.associateBy { it.id }
        val allIds = LinkedHashSet<String>().apply {
            local.forEach { add(it.id) }
            remote.forEach { add(it.id) }
        }

        val mergedList = ArrayList<SavedReference>(allIds.size)
        val idsToDeleteRemotely = ArrayList<String>()
        val tombstonesToClear = LinkedHashSet<String>()

        for (id in allIds) {
            val l = localById[id]
            val r = remoteById[id]
            val tombstoneMs = deletedTombstones[id]

            if (tombstoneMs != null) {
                val localNewer = l != null && effectiveReferenceUpdatedEpochMs(l) > tombstoneMs
                val remoteNewer = r != null && effectiveReferenceUpdatedEpochMs(r) > tombstoneMs

                when {
                    localNewer && remoteNewer -> {
                        tombstonesToClear += id
                        mergedList += pickNewerReference(l!!, r!!)
                    }
                    localNewer -> {
                        tombstonesToClear += id
                        mergedList += l!!
                    }
                    remoteNewer -> {
                        tombstonesToClear += id
                        mergedList += r!!
                    }
                    else -> {
                        if (r != null) {
                            idsToDeleteRemotely += id
                        }
                    }
                }
            } else {
                val winner = when {
                    l != null && r != null -> pickNewerReference(l, r)
                    l != null -> l
                    else -> r!!
                }
                mergedList += winner
            }
        }

        val sorted = mergedList.sortedWith(
            compareByDescending<SavedReference> { effectiveReferenceUpdatedEpochMs(it) }
                .thenByDescending { it.savedAtEpochMs }
                .thenBy { it.id },
        )

        val toPush = sorted.filter { ref ->
            val existingRemote = remoteById[ref.id]
            existingRemote == null || existingRemote != ref
        }

        return SavedReferenceMergeResult(
            merged = sorted,
            referencesToPush = toPush,
            localChanged = sorted != local,
            referenceIdsToDeleteRemotely = idsToDeleteRemotely,
            tombstonesToClear = tombstonesToClear,
        )
    }

    /**
     * Splits write operations into Firestore-safe `WriteBatch` chunks (default 450, max 500).
     */
    fun <T> chunkForWriteBatch(
        items: List<T>,
        maxOps: Int = DEFAULT_WRITE_BATCH_LIMIT,
    ): List<List<T>> {
        require(maxOps in 1..500) { "Firestore WriteBatch maxOps must be within 1..500, got $maxOps" }
        if (items.isEmpty()) return emptyList()
        return items.chunked(maxOps)
    }

    private fun mergeSingleConversation(
        localConv: Conversation,
        remoteConv: Conversation,
    ): Conversation {
        val remoteIsNewer = compareRecency(
            remoteConv.updatedAtEpochMs,
            remoteConv.updatedAtIso,
            localConv.updatedAtEpochMs,
            localConv.updatedAtIso,
        ) > 0

        val mergedMessages = mergeMessages(localConv.messages, remoteConv.messages)
        val mergedVoiceProfile = mergeLockedVoiceProfile(
            localProfile = localConv.lockedVoiceProfile,
            remoteProfile = remoteConv.lockedVoiceProfile,
            remoteIsNewer = remoteIsNewer,
        )
        val mergedTranslatorVoiceProfile = when {
            localConv.lockedTranslatorVoiceProfile != null && remoteConv.lockedTranslatorVoiceProfile != null ->
                mergeLockedVoiceProfile(
                    localProfile = localConv.lockedTranslatorVoiceProfile,
                    remoteProfile = remoteConv.lockedTranslatorVoiceProfile,
                    remoteIsNewer = remoteIsNewer,
                )
            localConv.lockedTranslatorVoiceProfile != null -> localConv.lockedTranslatorVoiceProfile
            else -> remoteConv.lockedTranslatorVoiceProfile
        }
        val mergedForewordVoiceProfile = when {
            localConv.lockedForewordVoiceProfile != null && remoteConv.lockedForewordVoiceProfile != null ->
                mergeLockedVoiceProfile(
                    localProfile = localConv.lockedForewordVoiceProfile,
                    remoteProfile = remoteConv.lockedForewordVoiceProfile,
                    remoteIsNewer = remoteIsNewer,
                )
            localConv.lockedForewordVoiceProfile != null -> localConv.lockedForewordVoiceProfile
            else -> remoteConv.lockedForewordVoiceProfile
        }
        val mergedCoAuthorVoiceProfiles = mergeLockedParticipantVoiceProfiles(
            localProfiles = localConv.lockedCoAuthorVoiceProfiles,
            remoteProfiles = remoteConv.lockedCoAuthorVoiceProfiles,
            remoteIsNewer = remoteIsNewer,
        )
        val mergedClubParticipants = if (localConv.clubParticipants.isNotEmpty()) {
            localConv.clubParticipants
        } else {
            remoteConv.clubParticipants
        }
        val mergedParticipantVoiceProfiles = mergeLockedParticipantVoiceProfiles(
            localProfiles = localConv.lockedParticipantVoiceProfiles,
            remoteProfiles = remoteConv.lockedParticipantVoiceProfiles,
            remoteIsNewer = remoteIsNewer,
        )

        val metadataSource = if (remoteIsNewer) remoteConv else localConv
        val mergedActiveClubSpeakerId = if (mergedClubParticipants.size >= 2) {
            metadataSource.activeClubSpeakerId?.takeIf { speakerId ->
                mergedClubParticipants.any { it.id == speakerId }
            }
        } else {
            null
        }
        val earliestCreatedAt = minOf(localConv.createdAtEpochMs, remoteConv.createdAtEpochMs)
        val latestMessageMs = mergedMessages.maxOfOrNull { it.createdAtEpochMs } ?: 0L
        val latestUpdatedMs = maxOf(localConv.updatedAtEpochMs, remoteConv.updatedAtEpochMs, latestMessageMs)
        val latestUpdatedIso = latestIso(
            localConv.updatedAtIso,
            remoteConv.updatedAtIso,
            Instant.ofEpochMilli(latestUpdatedMs).toString(),
        ) ?: Instant.ofEpochMilli(latestUpdatedMs).toString()

        return metadataSource.copy(
            id = localConv.id,
            creator = if (mergedClubParticipants.isNotEmpty()) mergedClubParticipants.first() else metadataSource.creator,
            lockedVoiceProfile = mergedVoiceProfile,
            lockedTranslatorVoiceProfile = mergedTranslatorVoiceProfile,
            lockedForewordVoiceProfile = mergedForewordVoiceProfile,
            lockedCoAuthorVoiceProfiles = mergedCoAuthorVoiceProfiles,
            clubParticipants = mergedClubParticipants,
            lockedParticipantVoiceProfiles = mergedParticipantVoiceProfiles,
            activeClubSpeakerId = mergedActiveClubSpeakerId,
            messages = mergedMessages,
            createdAtEpochMs = earliestCreatedAt,
            updatedAtEpochMs = latestUpdatedMs,
            updatedAtIso = latestUpdatedIso,
        ).restoreLocalAudioPathsFrom(localConv)
    }

    /**
     * Merges per-participant locked Book Club [VoiceProfile]s while strictly preserving all
     * immutable base fields (`prebuiltVoiceName`, `voiceSeed`, `accentDirective`, `ttsModel`, etc.)
     * from [localProfiles] and syncing only mutable Gemini 3.8 prompted design ID/expiry.
     */
    private fun mergeLockedParticipantVoiceProfiles(
        localProfiles: Map<String, VoiceProfile>,
        remoteProfiles: Map<String, VoiceProfile>,
        remoteIsNewer: Boolean,
    ): Map<String, VoiceProfile> {
        if (localProfiles.isEmpty() && remoteProfiles.isEmpty()) return emptyMap()
        val allIds = LinkedHashSet<String>().apply {
            addAll(localProfiles.keys)
            addAll(remoteProfiles.keys)
        }
        val merged = LinkedHashMap<String, VoiceProfile>(allIds.size)
        for (creatorId in allIds) {
            val localProfile = localProfiles[creatorId]
            val remoteProfile = remoteProfiles[creatorId]
            merged[creatorId] = when {
                localProfile != null && remoteProfile != null -> mergeLockedVoiceProfile(
                    localProfile = localProfile,
                    remoteProfile = remoteProfile,
                    remoteIsNewer = remoteIsNewer,
                )
                localProfile != null -> localProfile
                else -> remoteProfile!!
            }
        }
        return merged
    }

    /**
     * Keeps all immutable locked [VoiceProfile] fields from [localProfile] intact while syncing
     * only the mutable optional Gemini 3.8 prompted voice design ID/expiry from the newer copy.
     */
    private fun mergeLockedVoiceProfile(
        localProfile: VoiceProfile,
        remoteProfile: VoiceProfile,
        remoteIsNewer: Boolean,
    ): VoiceProfile {
        val designSource = if (remoteIsNewer) remoteProfile else localProfile
        return localProfile.copy(
            designedVoiceId = designSource.designedVoiceId,
            designedVoiceExpiresAtIso = if (designSource.designedVoiceId == null) {
                null
            } else {
                designSource.designedVoiceExpiresAtIso
            },
        )
    }

    private fun mergeMessages(
        localMessages: List<ChatMessage>,
        remoteMessages: List<ChatMessage>,
    ): List<ChatMessage> {
        val byId = LinkedHashMap<String, ChatMessage>()
        val orderIndex = HashMap<String, Int>()
        var nextIndex = 0

        for (msg in localMessages) {
            byId[msg.id] = msg
            orderIndex.putIfAbsent(msg.id, nextIndex++)
        }

        for (remoteMsg in remoteMessages) {
            val existing = byId[remoteMsg.id]
            if (existing == null) {
                byId[remoteMsg.id] = remoteMsg
                orderIndex.putIfAbsent(remoteMsg.id, nextIndex++)
            } else {
                byId[remoteMsg.id] = existing.copy(
                    text = existing.text.ifBlank { remoteMsg.text },
                    contextReference = existing.contextReference ?: remoteMsg.contextReference,
                    citations = if (existing.citations.isNotEmpty()) existing.citations else remoteMsg.citations,
                    reasoningNote = existing.reasoningNote ?: remoteMsg.reasoningNote,
                    localAudioPath = existing.localAudioPath ?: remoteMsg.localAudioPath,
                    voiceSignature = existing.voiceSignature ?: remoteMsg.voiceSignature,
                    speakerDisplayName = existing.speakerDisplayName.ifBlank { remoteMsg.speakerDisplayName },
                    speakerCreatorId = existing.speakerCreatorId ?: remoteMsg.speakerCreatorId,
                    spokenText = existing.spokenText ?: remoteMsg.spokenText,
                )
            }
        }

        return byId.values.sortedWith(
            compareBy<ChatMessage> { it.createdAtEpochMs }
                .thenBy { orderIndex[it.id] ?: Int.MAX_VALUE }
                .thenBy { it.id },
        )
    }

    /**
     * Resolves the canonical epoch millisecond LWW timestamp for a [Conversation] using
     * `updatedAtIso` when valid, alongside `updatedAtEpochMs` and `createdAtEpochMs`.
     */
    fun effectiveConversationUpdatedEpochMs(conversation: Conversation): Long {
        val parsedIso = parseRawInstantMillis(conversation.updatedAtIso)
        return maxOf(
            parsedIso ?: 0L,
            conversation.updatedAtEpochMs,
            conversation.createdAtEpochMs,
        )
    }

    /**
     * Resolves the canonical LWW timestamp for a [SavedReference] using `updatedAtIso.ifBlank { createdAtIso }`,
     * where `createdAtIso` is derived from `savedAtEpochMs`.
     */
    fun effectiveReferenceUpdatedIso(reference: SavedReference): String {
        val explicit = reference.updatedAtIso.trim()
        if (explicit.isNotEmpty()) return explicit
        return if (reference.savedAtEpochMs > 0L) {
            Instant.ofEpochMilli(reference.savedAtEpochMs).toString()
        } else {
            ""
        }
    }

    /**
     * Resolves the epoch millisecond ordering key for a [SavedReference] from [effectiveReferenceUpdatedIso].
     */
    fun effectiveReferenceUpdatedEpochMs(reference: SavedReference): Long {
        val effectiveIso = effectiveReferenceUpdatedIso(reference)
        return parseRawInstantMillis(effectiveIso) ?: reference.savedAtEpochMs
    }

    private fun pickNewerReference(local: SavedReference, remote: SavedReference): SavedReference {
        val remoteIso = effectiveReferenceUpdatedIso(remote)
        val localIso = effectiveReferenceUpdatedIso(local)
        val cmp = compareRecency(
            effectiveReferenceUpdatedEpochMs(remote),
            remoteIso,
            effectiveReferenceUpdatedEpochMs(local),
            localIso,
        )
        return if (cmp > 0) remote else local
    }

    private fun compareRecency(
        aEpochMs: Long,
        aIso: String,
        bEpochMs: Long,
        bIso: String,
    ): Int {
        val aParsed = parseRawInstantMillis(aIso)
        val bParsed = parseRawInstantMillis(bIso)
        if (aParsed != null && bParsed != null && aParsed != bParsed) {
            return aParsed.compareTo(bParsed)
        }
        if (aEpochMs != bEpochMs) {
            return aEpochMs.compareTo(bEpochMs)
        }
        return aIso.compareTo(bIso)
    }

    private fun parseRawInstantMillis(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        return runCatching { Instant.parse(iso.trim()).toEpochMilli() }.getOrNull()
    }

    private fun latestIso(vararg values: String?): String? {
        var bestStr: String? = null
        var bestMs: Long? = null
        for (raw in values) {
            if (raw.isNullOrBlank()) continue
            val trimmed = raw.trim()
            val parsedMs = parseRawInstantMillis(trimmed)
            if (bestStr == null) {
                bestStr = parsedMs?.let { Instant.ofEpochMilli(it).toString() } ?: trimmed
                bestMs = parsedMs
                continue
            }
            val isNewer = when {
                parsedMs != null && bestMs != null -> parsedMs > bestMs
                parsedMs != null && bestMs == null -> true
                parsedMs == null && bestMs != null -> false
                else -> trimmed > bestStr
            }
            if (isNewer) {
                bestStr = parsedMs?.let { Instant.ofEpochMilli(it).toString() } ?: trimmed
                bestMs = parsedMs
            }
        }
        return bestStr
    }
}
