# AGENTS.md — Memories Project Guide

This document records the product philosophy, non-negotiable invariants, architecture decisions, and key file responsibilities for **Memories** (`com.frgorp.memories`) so humans and AI agents can evolve the app safely without regressing core design choices.

> **Living Document Rule (Mandatory):** Treat `AGENTS.md` as a living source of truth. Whenever you change a product invariant, Gemini API contract, voice/accent rule, ISBN/translator behavior, Firebase schema, dependency version, screenshot pipeline, or key file responsibility, you **MUST** update `AGENTS.md` in the same change before finishing.

---

## 1. Product Philosophy & Non-Negotiable Invariants

Memories is an Android voice-and-text reading and film-viewing companion where users talk directly with the **author of a book** (`WorkType.BOOK`, with **side-by-side Translator Perspective** organized by **ISBN** for translated editions) or the **director of a movie** (`WorkType.MOVIE`) about specific passages, chapters, scenes, or confusing plotlines.

### Non-Negotiable Invariants
1. **Strict Primary-Source Fidelity (Books, Translations & Movies):**
   - **Books (`WorkType.BOOK`, Author perspective):** Extrapolate the author's thought process strictly from their surviving primary works, letters, diaries/journals, notebooks, speeches/treatises, original-language text, and documented historical context. Explicitly forbid modern forums (Reddit, Quora, blogs), crowd consensus, Wikipedia summaries, or other people's secondary commentaries and literary criticism.
   - **Movies (`WorkType.MOVIE`, Director perspective):** Ground creative and narrative explanations strictly in the film itself (screenplay, dialogue, visual framing, camera movement, editing rhythm, motifs, sound/score) and the director's own primary materials (recorded interviews, commentaries, essays/books such as Tarkovsky's *Sculpting in Time* or Kurosawa's *Something Like an Autobiography*, production notes/storyboards). Explicitly forbid Reddit fan theories, YouTube "ending explained" videos, online forums, and third-party critics' interpretations.
   - **Historical Horizon:** Deceased creators must stay strictly within their documented lifespan and historical constraints (`CreatorPersona.historicalConstraints`) with zero anachronistic references.
2. **No Invented Interpretations & Intentional Ambiguity (Books, Translations & Movies):**
   - Responses must **never** fabricate interpretations, hidden symbolic keys, canon backstories, unspoken motives, or definitive "answers" that are not attested in the primary work or surviving primary sources.
   - Both authors and directors frequently leave passages, character motives, symbols, or plotlines **deliberately vague, unresolved, or open to the reader's or viewer's own interpretation**.
   - Whenever a user asks about something intentionally ambiguous OR not settled by primary sources, the persona (Author, Director, or Translator) **MUST explicitly tell the reader or viewer that it was left open to their own interpretation** (or that surviving primary sources do not resolve it), point only to concrete details in the primary work/records (wording, structure, framing, documented remarks), and record that boundary in `extrapolationNote` (`null` ONLY when directly settled by primary sources).
3. **ISBN Disambiguation & Side-by-Side Author / Translator Epistemic Boundary:**
   - **ISBN Organization:** Books are organized and disambiguated by normalized ISBN-10/13 (`IsbnUtils.disambiguationKey` → `"isbn:<normalized>"`, falling back to `"work:<title>::<creator>"`) so different translations of the same book (e.g., *Meditations* Hays `9780812968255` vs. Hard `9780199573202`) stay cleanly separated in the Archive and Search.
   - **Author (`SpeakerPerspective.CREATOR`) — Original Text + Multi-Translation Triangulation:** On translated books, the author is **NOT** restricted to any single English edition. They extrapolate directly from the **original-language primary text** (`WorkContext.originalLanguage`) and surviving corpus, and may triangulate across multiple scholarly translations or note where the reader's specific ISBN edition diverges in nuance.
   - **Translator (`SpeakerPerspective.TRANSLATOR`) — Strictly Scoped to THEIR ISBN Edition:** The translator speaks **exclusively to their own translation / ISBN edition** (`work.translatorName`, `work.editionLabel`, `work.formattedIsbn`, `work.translatorPrimarySources`, `work.translatorNotes`). They explain their lexical/stylistic choices against the original-language wording and what primary textual evidence suggests the author was thinking, explicitly refusing to speak on behalf of other translators' editions and honoring intentional ambiguity in the original text.
   - **Non-Translated Fallback:** For original-language English books (`!work.isTranslation`) and all movies, both prompt builders and repositories gracefully fall back to `SpeakerPerspective.CREATOR`.
4. **Locked Per-Conversation Voice Consistency (`lockedVoiceProfile` + `lockedTranslatorVoiceProfile`):**
   - Every conversation locks `lockedVoiceProfile` at creation via `CuratedCatalog.resolveVoiceProfileForConversation(...)`: `prebuiltVoiceName`, optional `designedVoiceId` + `designedVoiceExpiresAtIso`, `voiceGender`, `languageCode`, deterministic positive 31-bit `voiceSeed` (FNV-1a), immutable `accentDirective`, `accentPolicy`, `accentIntensity`, and sticky `ttsModel`.
   - Translated book conversations ALSO lock a distinct `lockedTranslatorVoiceProfile` via `CuratedCatalog.resolveTranslatorVoiceProfileForConversation(...)`, guaranteed to use a different verified Gemini prebuilt voice and deterministic seed derived from the edition ISBN + translator name so Author and Translator sound unmistakably distinct and stay consistent across turns.
   - Changing global Settings later MUST NOT mutate existing conversations' locked voices.
   - Every synthesized turn records `ChatMessage.voiceSignature`, `speakerPerspective`, and `speakerDisplayName` for end-to-end consistency auditing.
   - Clearing an expired or 400/404-invalidated Gemini 3.8 `designedVoiceId` (`updateLockedVoiceProfileDesign` / `updateLockedTranslatorVoiceProfileDesign` with `null, null`) MUST preserve all locked base fields (`prebuiltVoiceName`, `voiceSeed`, `accentDirective`, `ttsModel`).
5. **Reasonable, Dignified Configurable Accents:**
   - Apply historically and culturally grounded, always-intelligible accents suited to each author, director, or scholarly translator when `accentPolicy != AccentPolicy.NEUTRAL && accentIntensity != AccentIntensity.OFF` — never caricature or exaggeration.
   - When `accentPolicy == AccentPolicy.NEUTRAL` or `accentIntensity == AccentIntensity.OFF`, `GeminiTtsServiceImpl.buildStyleDirective(...)` MUST explicitly suppress regional accent coloring and skip Gemini 3.8 prompted voice design.
6. **Local-First Persistence, Google-Sign-In-Only Optional Firebase Sync, Zero-Secret-Sync & Strict Zero-PII (Penpal Parity):**
   - The app MUST launch and work 100% locally/offline when Firebase is unconfigured (`FirebaseConfig.isConfigured == false`), with **no** `google-services.json` and **no** `com.google.gms.google-services` Gradle plugin.
   - **Google Sign-In ONLY:** Optional Firebase Cloud Sync allows **only** Google Sign-In (`google.com` provider via Jetpack Credential Manager); anonymous sign-in is disallowed in `CloudSyncService`, `FirebaseCloudSyncService`, `SettingsScreen`, and `firestore.rules` (`request.auth.token.firebase.sign_in_provider == 'google.com'`).
   - **Strict Zero-PII:** `AuthUser` retains **only** `uid: String` and `providerId: String = "google.com"` — no email, display name, or photo URL is stored in app state or written to Firestore. `firestore.rules` explicitly sets `allow read, write: if false;` on `/users/{userId}` root documents and `FirestoreCodec.FORBIDDEN_CLOUD_KEYS` rejects PII keys (`email`, `displayName`, `photoUrl`, `phoneNumber`, `userName`, `userEmail`, `fullName`) alongside secret/local keys (`geminiApiKey`, `firebaseConfigOverride`, `localAudioPath`).
   - **BYOK secrets & device-local audio URIs stay local:** `AppSettings.toSyncableSettings()` strips secrets and `Conversation.sanitizedForCloud()` / `restoreLocalAudioPathsFrom(...)` keeps local audio paths on-device.
   - **First-Class Reading & Viewing Notes (`SavedReference`):** Notes carry optional normalized `isbn` and UTC `updatedAtIso`, support local CRUD (`saveReference`, `updateSavedReference`, `deleteSavedReference`), and auto-sync to `users/{uid}/references/{referenceId}` via LWW merge when signed in with Google.
7. **Cross-Language Explanation vs. Native Language (Global + Per-Book Override):**
   - **Strict Resolution Precedence (`LanguageCatalog.resolveResponseLanguage`):** `conversation.responseLanguageOverride` → `settings.perBookLanguageOverrides[work.disambiguationKey]` → `settings.defaultResponseLanguageMode` (`EXPLANATION_LANGUAGE` default with `preferredExplanationLanguageCode = "en-US"`, or `NATIVE_WORK_LANGUAGE`).
   - **Cross-Language Explanation (`EXPLANATION_LANGUAGE`):** Explains concepts, passages, and scenes fluently in the user's chosen explanation language (12 curated BCP-47 languages in `LanguageCatalog.explanationLanguages`) while quoting key original-language terms with translations/romanization — without weakening primary-source fidelity, no-invented-interpretations, or single-ISBN translator scoping.
   - **Native Work Language (`NATIVE_WORK_LANGUAGE`):** Responds directly in the work's native language (e.g., Mandarin Chinese `zh-CN` for Lu Xun, Japanese `ja-JP` for Kurosawa, Russian `ru-RU` for Dostoevsky/Tarkovsky), using scholarly modern-TTS fallback flags (`isClassicalFallback = true`) for classical languages (`Koine Greek → el-GR`, `Latin → it-IT`, `Classical Japanese → ja-JP`, `Classical Chinese → zh-CN`).
   - **Multilingual Voice Lock & Locale Alignment:** Switching response languages MUST preserve the conversation's locked `prebuiltVoiceName`, `voiceSeed`, and `ttsModel` identically while updating Gemini 3.8 TTS `speechConfig.languageCode` (preserving regional English variants like `en-GB` on English turns), using natural native cadence instead of foreign-in-English accent directives on non-English native turns, falling back cleanly to locked `prebuiltVoiceName` without wiping a persisted `designedVoiceId` when a turn's primary language differs, and aligning `VoiceRecognizer.startListening(localeTag)` to `resolvedLanguage.bcp47LanguageCode`.
   - **Cloud Sync:** `defaultResponseLanguageMode`, `preferredExplanationLanguageCode`, `perBookLanguageOverrides` (keyed by `work.disambiguationKey`), and `Conversation.responseLanguageOverride` sync under existing per-key UTC ISO-8601 LWW + 5-minute drift guard and zero-PII Firestore rules.
8. **Transparent AI Disclaimer Invariant:**
   - Both in-app (Settings **About Memories · AI Disclosure** card + subtle Archive/Chat primary-source extrapolation notices) and `README.md` (top blockquote + closing disclosure section) MUST clearly state that the project is AI-generated under human direction/review and that runtime replies and synthesized voices are AI extrapolations via Gemini — never real communications from historical or living figures.

---

## 2. Curated Books & Movies Catalog & Custom Work Contract

All curated creators live in `com.frgorp.memories.model.CuratedCatalog` (compatibility alias `CuratedAuthorCatalog`), paired exclusively with verified studio voices from `GeminiVoiceCatalog` (30 voices total: 16 male, 14 female). Every curated book carries a check-digit-validated ISBN-13 and `originalLanguage`.

| ID | Medium | Creator | Curated Work(s), ISBN-13 & Edition | Translator | Prebuilt Voice | Accent Profile |
| --- | --- | --- | --- | --- | --- | --- |
| `marcus-aurelius` | `BOOK` | Marcus Aurelius | *Meditations* (`9780812968255`, Modern Library 2002)<br>*Meditations* (`9780199573202`, Oxford World's Classics 2011) | Gregory Hays<br>Robin Hard | `Charon` (M) | Measured Roman / Mediterranean Stoic cadence |
| `jane-austen` | `BOOK` | Jane Austen | *Pride and Prejudice* (`9780141439518`, Penguin Classics)<br>*Persuasion* (`9780141439686`, Penguin Classics) | — (English) | `Gacrux` (F) | Refined early-19th-century Hampshire English |
| `mary-shelley` | `BOOK` | Mary Shelley | *Frankenstein* (`9780141439471`, Penguin Classics) | — (English) | `Vindemiatrix` (F) | Articulate Romantic-era London English |
| `seneca-the-younger` | `BOOK` | Seneca the Younger | *Letters from a Stoic* (`9780140442106`, Penguin Classics) | Robin Campbell | `Rasalgethi` (M) | Poised Hispano-Roman rhetorical cadence |
| `murasaki-shikibu` | `BOOK` | Murasaki Shikibu | *The Tale of Genji* (`9780142437148`, Penguin Classics 2001) | Royall Tyler | `Achernar` (F) | Poised Japanese-inflected Heian cadence |
| `fyodor-dostoevsky` | `BOOK` | Fyodor Dostoevsky | *The Brothers Karamazov* (`9780374528379`, FSG 2002)<br>*Crime and Punishment* (`9780679734505`, Vintage 1993) | Richard Pevear & Larissa Volokhonsky | `Algenib` (M) | Contemplative 19th-century Russian-inflected English |
| `lu-xun` | `BOOK` | Lu Xun | *The Real Story of Ah-Q and Other Tales of China* (`9780140455489`, Penguin Classics 2009, Mandarin Chinese) | Julia Lovell | `Sadaltager` (M) | Measured Mandarin-inflected literary cadence |
| `akira-kurosawa` | `MOVIE` | Akira Kurosawa | *Rashomon* (1950, Japanese), *Ikiru* (1952, Japanese) | — | `Sadaltager` (M) | Thoughtful Japanese-inflected director cadence |
| `andrei-tarkovsky` | `MOVIE` | Andrei Tarkovsky | *Stalker* (1979) | — | `Enceladus` (M) | Contemplative Russian-inflected cadence |
| `alfred-hitchcock` | `MOVIE` | Alfred Hitchcock | *Vertigo* (1958) | — | `Umbriel` (M) | Dry, measured London English cadence |
| `christopher-nolan` | `MOVIE` | Christopher Nolan | *Memento* (2000), *Inception* (2010) | — | `Iapetus` (M) | Crisp, articulate British English cadence |
| `ingmar-bergman` | `MOVIE` | Ingmar Bergman | *The Seventh Seal* (1957) | — | `Schedar` (M) | Quiet Swedish-inflected dramatic intensity |

### Custom Books & Movies Contract
- `CuratedCatalog.createCustomCreatorAndWork(...)` constructs a primary-source-guarded `Pair<CreatorPersona, WorkContext>` for any user-supplied `WorkType.BOOK` (including optional `isbn`, `editionLabel`, `originalLanguage`, `translatorName`, `translatorNotes`, `translatorPrimarySources`) or `WorkType.MOVIE`, automatically aligning `voiceGender` to any chosen `preferredVoiceName` from `GeminiVoiceCatalog`.
- `CuratedCatalog.booksOrganizedByIsbn(...)`, `groupWorksByIsbn(...)`, `curatedBookEditions()`, and `findBookByIsbn(...)` power ISBN-disambiguated Archive browsing and lookup.
- `ContextReference` (alias `PassageReference`) unifies both book passages (`sectionOrScene`, `pageOrTimestamp`, `excerptOrPlotline`, `readerQuestionContext`) and movie scenes/plotlines under one `@Serializable` model.

---

## 3. Architecture & Technical Decisions

### Toolchain & Dependencies (Pinned for Zero Kotlin Metadata Conflicts)
- **JDK / Gradle / AGP / Kotlin:** JDK 17 (`JavaVersion.VERSION_17`, `jvmTarget = "17"`), Gradle Wrapper `8.7`, AGP `8.6.1`, Kotlin `2.0.21` (`android`, `plugin.compose`, `plugin.serialization`), `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`.
- **UI & Editorial Motion System:** Jetpack Compose Material 3 (`androidx.compose:compose-bom:2024.10.01`, `material-icons-extended`), Unidirectional Data Flow (`MemoriesUiState` + `MemoriesViewModel` + stateless screens in `ui/screens/`), custom editorial **Archival Study** (warm parchment light) & **Candlelit Screening Room** (warm espresso dark) palettes with semantic tokens: Terracotta = Books/Author, **Scholarly Sage** = Translator, Cinema Slate = Movies/Director, Burnished Brass = Locked Voice.
  - **Motion & Reduced-Motion Guardrail (`ui/theme/Motion.kt` & `ui/theme/Theme.kt`):** Centralized `MemoriesMotion` (`ArchivalEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)`, calm damped springs `dampingRatio = 0.85f`–`0.88f` with zero cartoonish bounce, `archivalPressScale`), `LocalReducedMotion` / `LocalAnimationsEnabled` reading Android's `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` safely at runtime with explicit `MemoriesTheme(reducedMotion = true)` override for deterministic Robolectric/Roborazzi screenshots (expressive frozen frames, zero `waitForIdle()` hangs).
  - **Transitions, Micro-Interactions & Gemini Latency Feedback:** `AnimatedContent` screen transitions (Library ↔ Chat horizontal glide + fade; Library ↔ Settings calm crossfade) + `AnimatedVisibility` bottom bar; animated Author ↔ Translator switcher with sliding Terracotta/Sage accent rail, flowing active composer accent, and dynamically flipping Pinned Passage quick-ask chip; custom 5-bar `Canvas` `AnimatedVoiceWaveform` (Playing / Synthesizing / Paused / Idle) + morphing TTS button + gap-free scrubber; pulsing mic listening halo + animated `VoiceInputStatusStrip`; prominent `WaitingOnGeminiCard` (3-dot breathing indicator, speaker-specific primary-source status, elapsed-second counter & 4s patience reassurance skipped under `LocalReducedMotion`), always-visible `ComposerGeminiWaitingStrip` (chat, Gemini TTS, and turn-1 `"Designing locked voice via Gemini…"` via `isDesigningVoice`), and morphing Send spinner; smooth `AnimatedVisibility` + rotating chevrons for ISBN search, pinned cards, banners, Primary Sources citations, Runtime Firebase Configuration, and collapsible custom-work sections; inset bookplate `archivalMarginRule`; `SyncStatusPill` `AnimatedContent` + spinning `CloudSync`; `animateItem()` list choreography, smart new-turn auto-scroll, and subtle `LocalHapticFeedback`.
- **Camera ISBN Scanning & Bibliographic Lookup:** CameraX `1.4.1` (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`) + ML Kit `barcode-scanning:17.3.0` + matching `com.google.guava:guava:32.1.3-android` (zero `kotlin-stdlib:2.1.x` conflicts). `IsbnBarcodeAnalyzer` scans `EAN_13`/`EAN_8`/`QR_CODE`, validates via `IsbnUtils.extractIsbnFromBarcode` (978/979 Bookland + ISBN-10 + price add-on stripping; rejects non-book retail EAN-13), debounces/locks on first valid ISBN, and always closes `ImageProxy`. `IsbnScannerSheet` / stateless `IsbnScannerSheetContent` renders a Burnished Brass reticle + sweeping beam (`LocalReducedMotion`-safe), torch toggle, permission/no-camera fallbacks, and clean `DisposableEffect` teardown (`unbindAll()`, `close()`, `shutdown()`). `HttpIsbnLookupService` resolves non-curated ISBNs via Open Library (`/isbn/{isbn}.json` + author/work/translator extraction) with Google Books fallback and graceful offline `Result.success(null)`.
- **Networking & Serialization:** OkHttp `4.12.0` (+ `mockwebserver:4.12.0` in tests), `kotlinx-serialization-json:1.7.3`, Coroutines `1.9.0` (+ `kotlinx-coroutines-play-services:1.9.0`).
- **Firebase & Auth:** Firebase Android BoM `34.9.0` (`firebase-auth`, `firebase-firestore` — **no `-ktx` suffixes**, removed in BoM 34.0.0+; avoid BoM `35.x` on Kotlin `2.0.21` due to `kotlin-stdlib:2.1.21` pull). Native Google Sign-In ONLY via Jetpack Credential Manager (`androidx.credentials:credentials:1.3.0`, `credentials-play-services-auth:1.3.0`, `googleid:1.1.1`).
- **Manifest & Permissions:** `INTERNET`, `RECORD_AUDIO`, `CAMERA` (with `<uses-feature android:name="android.hardware.camera" android:required="false" />`), Android 11+ `<queries>` for `android.speech.RecognitionService`, `android:allowBackup="false"`, and mandatory removal of `com.google.firebase.provider.FirebaseInitProvider` via `tools:node="remove"` so programmatic initialization succeeds cleanly without `google-services.json`.

### Gemini Chat & Gemini 3.8 TTS Layer (`data/gemini/`)
- **Chat (`GeminiCreatorChatService` + `PrimarySourcePromptBuilder`):**
  - Endpoint: `POST {baseUrl}/models/{chatModel}:generateContent?key={apiKey}` (default `gemini-3.5-flash-lite`; selectable `gemini-3.6-flash`, `gemini-3.8-flash`).
  - Supports both `SpeakerPerspective.CREATOR` (original text + multi-translation triangulation on translated books; film/director primary craft on movies) and `SpeakerPerspective.TRANSLATOR` (strict single-ISBN/edition isolation on translated books), attaching `[Speaker: <Name> (Author|Translator, ISBN ...)]` multi-turn history markers when switching perspectives, and accepts `resolvedLanguage: ResolvedResponseLanguage?` to direct Cross-Language Explanation vs. Native Work Language (including classical-language fallback guidance).
  - Requests structured JSON (`responseMimeType = "application/json"`, `responseSchema`: `replyText`, `spokenText`, `citations` including `TRANSLATOR_NOTES` & `ORIGINAL_LANGUAGE_TEXT`, `extrapolationNote`) with a resilient fenced-JSON and plain-text fallback parser.
  - Filters Gemini 3 thinking parts (`thought == true`) before parsing candidate text, retries transient 408/429/5xx errors, closes OkHttp `Response` safely on coroutine cancellation, maps HTTP/network errors to `MemoriesException`, and redacts API keys in all log paths.
- **TTS (`GeminiTtsServiceImpl`) & Audio (`data/audio/`):**
  - Endpoint: `POST {baseUrl}/models/{ttsModel}:generateContent?key={apiKey}` (default `gemini-3.8-flash-lite-tts`; studio/failover `gemini-3.8-flash-tts`).
  - **Gemini 3.8 Payload:** Sends verbatim `text` (sanitized by `SpeechTextSanitizer` to strip markdown/URLs/citation brackets while keeping `<short|medium|long pause>` tags) alongside `speechMetadata.style` (aware of `resolvedLanguage` so native non-English turns use natural native cadence rather than foreign-in-English accent directives), `generationConfig.seed`, `responseModalities: ["AUDIO"]`, resolved `speechConfig.languageCode`, and `speechConfig.voiceConfig.prebuiltVoiceConfig.voiceName` (falling back safely to locked `prebuiltVoiceName` + `voiceSeed` if a `designedVoiceId` language differs from the turn's language).
  - **Failover & Legacy Compatibility:** Auto-retries once with locked `prebuiltVoiceName` when a `designedVoiceId` fails with HTTP 400/404 (and `MemoriesViewModel` clears stale `designedVoiceId` on the appropriate author or translator locked profile before recording `voiceSignature`); fails over from `gemini-3.8-flash-lite-tts` to `gemini-3.8-flash-tts` on 404/429/5xx while preserving the exact locked voice and seed; for legacy non-3.8 models, omits `speechMetadata`/`seed`, prepends style directive to text, maps `voice_*` IDs back to `prebuiltVoiceName`, and retries once without `languageCode` on HTTP 400.
  - **Optional Prompted Voice Design:** `POST {baseUrl}/voices?key={apiKey}` (`store: true`, `type: "prompted"`, `model: "gemini-3.8-flash-tts"`); skipped cleanly when accent is `NEUTRAL`/`OFF`.
  - **Audio Decoding, Caching & Playback:** `PcmWavCodec` passes through `audio/wav` and `audio/mpeg`/`mp3`, and wraps raw signed 16-bit LE mono PCM (`audio/L16;codec=pcm;rate=...`, default 24 kHz) in a 44-byte RIFF/WAVE header (and `MemoriesViewModel` caches `.mp3` raw without corrupting with WAV headers). `AudioCacheStore` atomically stores per-message `.wav` files under `filesDir/audio_cache/{conversationId}/{messageId}.wav`. `AndroidAudioPlayer` uses `MediaPlayer` (`USAGE_MEDIA` / `CONTENT_TYPE_SPEECH`) with atomic generation tokens (`playbackGeneration`) for race-free preemptive cancellation and synchronous completion/error safety. `AndroidVoiceRecognizer` wraps `SpeechRecognizer` strictly on the Main looper with graceful permission/availability fallback.

### Local Storage, `.env` -> `BuildConfig`, & Programmatic Firebase Sync (`data/local/`, `data/firebase/`, `di/`)
- **`.env` Resolution (`app/build.gradle.kts`):** Priority order is shell `MEMORIES_*` → `.env` `MEMORIES_*` → shell `EXPO_PUBLIC_*` → `.env` `EXPO_PUBLIC_*` (Android-specific Firebase keys override generic keys within each tier). Exposed as `BuildConfig.{GEMINI_API_KEY, FIREBASE_API_KEY, FIREBASE_PROJECT_ID, FIREBASE_APP_ID, FIREBASE_STORAGE_BUCKET, FIREBASE_MESSAGING_SENDER_ID, GOOGLE_WEB_CLIENT_ID}`.
- **Local Persistence:** `DataStoreSettingsRepository` persists `AppSettings` in Jetpack Preferences DataStore, auto-stamps per-key UTC ISO-8601 `settingUpdatedAt`, resolves `effectiveFirebaseConfig` field-by-field, and preserves local secrets on cloud merges. `LocalConversationRepository` stores conversations (including `lockedTranslatorVoiceProfile` and `activeSpeakerPerspective`) and saved references atomically via `Mutex`-guarded JSON under `filesDir/memories_store`.
- **Programmatic Firebase & Sync:** `FirebaseRuntimeManager` initializes/reconfigures a named `FirebaseApp` (`"memories-sync"`) via `FirebaseOptions.Builder()`. `DefaultAppContainer` wires all production implementations (zero stub classes in `app/src/main`) and reactively collects `settingsRepository.effectiveFirebaseConfig` so persisted DataStore overrides or runtime Settings edits automatically reconfigure `FirebaseCloudSyncService`.
- **Firestore Schema & Rules (`firestore.rules` + `FirestorePaths`):**
  - `users/{uid}` root doc — explicitly denied (`allow read, write: if false;`) to prevent storing user-profile PII
  - `users/{uid}/meta/preferences` — non-secret `SyncableSettings` (`SetOptions.mergeFields(...)` so cleared `perBookLanguageOverrides` / `settingUpdatedAt` map keys replace atomically)
  - `users/{uid}/conversations/{conversationId}` — sanitized `Conversation`s including ISBN/translator metadata, both locked voice profiles, and speaker perspective (`WriteBatch <= 450`)
  - `users/{uid}/references/{referenceId}` — first-class Reading & Viewing Notes (`SavedReference` with `isbn` + `updatedAtIso`) (`WriteBatch <= 450`)
  - All rules strictly enforce `isGoogleOwner(userId)`: `request.auth != null && request.auth.uid == userId && request.auth.token.firebase.sign_in_provider == 'google.com'`.
- **LWW Merge (`SyncMergeEngine`):** Per-setting UTC ISO-8601 Last-Write-Wins with a **5-minute future clock-drift guard** (`MAX_FUTURE_DRIFT_MS = 300_000L`), conversation ID merging with chronological message deduplication and immutable preservation of both `lockedVoiceProfile` and `lockedTranslatorVoiceProfile`, note LWW merge by `updatedAtIso`, and chunked write batching (`<= 450` ops).

### Headless Compose Screenshot Pipeline (Robolectric + Roborazzi)
- Uses **Robolectric `4.14.1`** (`@GraphicsMode(GraphicsMode.Mode.NATIVE)`, `@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = android.app.Application::class)`) + **Roborazzi `1.50.0` libraries ONLY** (`roborazzi`, `roborazzi-compose`, matching `kotlin-stdlib:2.0.21`) directly inside `:app:testDebugUnitTest`.
- **Why no Paparazzi or `roborazzi-gradle-plugin`:** Paparazzi refuses `com.android.application` modules, and `roborazzi-gradle-plugin:1.50.0` requires Gradle `8.14.3` vs. our cached Gradle `8.7`. Passing `RoborazziOptions(taskType = RoborazziTaskType.Record)` gated by `-Dmemories.recordScreenshots=true` captures crisp `822×1782` PNGs directly to `docs/screenshots/` on JDK 17 + Gradle 8.7 with zero plugin conflicts.

---

## 4. Key Files Map

| Path | Responsibility |
| --- | --- |
| `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `app/build.gradle.kts` | Gradle 8.7 / AGP 8.6.1 / Kotlin 2.0.21 build, `.env` → `BuildConfig` parsing, Firebase BoM `34.9.0`, Compose BOM `2024.10.01`, Robolectric/Roborazzi test config |
| `firestore.rules`, `.env.example`, `local.properties.example`, `.gitignore` | Firestore per-UID security rules, env/SDK templates, and secret-file gitignore protections |
| `app/src/main/AndroidManifest.xml` | `INTERNET`, `RECORD_AUDIO`, `CAMERA` (`required="false"`), `RecognitionService` `<queries>`, `FirebaseInitProvider` removal, `MemoriesApplication` & `MainActivity` |
| `app/src/main/java/com/frgorp/memories/MemoriesApplication.kt`, `MainActivity.kt` | Application container lifecycle, edge-to-edge Compose host, Credential Manager Google ID token callback, activity lifecycle audio/mic cleanup |
| `app/src/main/java/com/frgorp/memories/di/AppContainer.kt` | `AppContainer` contract & production `DefaultAppContainer` with `HttpIsbnLookupService` and reactive Firebase reconfiguration (zero stubs in production) |
| `app/src/main/java/com/frgorp/memories/model/{Voice,Creator,Conversation,Audio,Settings,Language}Models.kt`, `IsbnUtils.kt`, `CuratedCatalog.kt` | Shared `@Serializable` models (`WorkType`, `SpeakerPerspective`, `ResponseLanguageMode`, `LanguageOption`, `ResolvedResponseLanguage`, `LanguageCatalog`, `IsbnUtils` + `extractIsbnFromBarcode` + `IsbnBookMetadata`, `CreatorPersona`, `WorkContext`, `ContextReference`, `SavedReference` with `isbn`/`updatedAtIso`, `VoiceProfile`, `GeminiVoiceCatalog`, `Conversation` with `responseLanguageOverride`, `AppSettings`, `SyncableSettings`, zero-PII `AuthUser`, `FirebaseConfig`, `FirestorePaths`) & 12 curated creators / 10 ISBN-disambiguated book editions (including Lu Xun) |
| `app/src/main/java/com/frgorp/memories/domain/*.kt` | Core interfaces (`CreatorChatService`, `GeminiTtsService`, `IsbnLookupService`, `AudioPlayer`, `VoiceRecognizer`, `SettingsRepository`, `ConversationRepository`, Google-only `CloudSyncService`, `MemoriesException`) |
| `app/src/main/java/com/frgorp/memories/data/isbn/HttpIsbnLookupService.kt` | Keyless OkHttp ISBN bibliographic lookup (Open Library primary + Google Books fallback, graceful offline `null`) |
| `app/src/main/java/com/frgorp/memories/data/gemini/*.kt` | `PrimarySourcePromptBuilder` (Author multi-translation triangulation + Translator strict single-ISBN isolation + No Invented Interpretations), `GeminiCreatorChatService`, `GeminiTtsServiceImpl`, `GeminiHttpSupport` |
| `app/src/main/java/com/frgorp/memories/data/audio/*.kt` | `PcmWavCodec`, `AudioCacheStore`, `AndroidAudioPlayer`, `AndroidVoiceRecognizer` |
| `app/src/main/java/com/frgorp/memories/data/local/*.kt` | `DataStoreSettingsRepository`, `LocalConversationRepository` (conversations + Reading/Viewing Notes CRUD) |
| `app/src/main/java/com/frgorp/memories/data/firebase/*.kt` | `FirebaseRuntimeManager`, Google-only `FirebaseCloudSyncService`, `GoogleSignInHelper`, `SyncMergeEngine`, zero-PII `FirestoreCodec` |
| `app/src/main/java/com/frgorp/memories/ui/{MemoriesApp,MemoriesNavigation,MemoriesViewModel}.kt` | Top-level Compose scaffold (`AnimatedContent` transitions), UDF state/ViewModel, global + per-book Response Language resolution & overrides, ISBN scan/auto-lookup, Reading & Viewing Notes CRUD, Author/Translator perspective & dual locked-voice multilingual TTS orchestration |
| `app/src/main/java/com/frgorp/memories/ui/{camera,screens,components,theme}/*.kt` | CameraX/ML Kit `IsbnBarcodeAnalyzer` & `IsbnScannerSheet`, stateless Library (Scan ISBN trigger, ISBN disambiguation, empty search state, per-book language badges, Reading & Viewing Notes, auto-lookup custom dialog with per-book language selector), Chat (animated Author/Translator switcher, tappable `ResponseLanguagePill` + `BookLanguageDialog`, `WaitingOnGeminiCard` & composer waiting strip, 5-bar waveform TTS bar, mic halo, rotating-chevron citations), Settings (BYOK + **Response Language** global/override card + Voice/Accents + Google-only zero-PII Firebase sync + AI Disclosure), archival components (`BookLanguageDialog`, `ResponseLanguagePill`, `PerBookLanguageBadge`, `NoteEditorDialog`, `AnimatedVoiceWaveform`, `archivalMarginRule`, `SyncStatusPill`), light/dark themes, and `Motion.kt` |
| `app/src/test/java/com/frgorp/memories/**` | JVM + MockWebServer + Robolectric/Roborazzi unit, contract, DI integration (`AppContainerIntegrationTest`), and README screenshot test suites |
| `docs/screenshots/01..04_*.png` | Headlessly rendered portrait PNGs embedded in `README.md` |

---

## 5. Verification, Screenshot Regeneration & Git Hygiene

### Verified Local Commands (JDK 17 + Android SDK 35)
```bash
# Full unit test suite (model/ISBN contracts, Gemini MockWebServer, audio, local/Firebase sync, ViewModel, DI integration, screenshot assertions)
JAVA_HOME=/usr/local/google/home/ffred/.cache/mulingo-toolchain/jdk-17 \
ANDROID_HOME=/usr/local/google/home/ffred/.cache/classicmaclauncher-sdk \
./gradlew :app:testDebugUnitTest

# Debug APK assembly + Android Lint
JAVA_HOME=/usr/local/google/home/ffred/.cache/mulingo-toolchain/jdk-17 \
ANDROID_HOME=/usr/local/google/home/ffred/.cache/classicmaclauncher-sdk \
./gradlew :app:assembleDebug :app:lintDebug

# Regenerate README screenshots into docs/screenshots/ (visually inspect every PNG after regenerating!)
JAVA_HOME=/usr/local/google/home/ffred/.cache/mulingo-toolchain/jdk-17 \
ANDROID_HOME=/usr/local/google/home/ffred/.cache/classicmaclauncher-sdk \
./gradlew :app:testDebugUnitTest -Dmemories.recordScreenshots=true --tests "*ReadmeScreenshotTest"
```

### Secret & Git Hygiene Checklist
- Never commit `.env`, `.env.local`, `.env.*.local`, `local.properties`, `google-services.json`, or signing keystores (`*.keystore`, `*.jks`, `*.p12`, `*.key`) — all enforced in `.gitignore`.
- Never log raw `geminiApiKey` or Firebase API keys in Logcat, exception messages, or tests (`FirebaseConfig.redactedSummary()` and `GeminiHttpSupport` redaction helpers must be used instead).
- Update `AGENTS.md` whenever architecture, invariants, catalog entries, or file responsibilities change.
