# Memories

> **AI-Generated Project & Runtime AI Disclaimer:** This project — including its source code, Jetpack Compose UI, and documentation — is **AI-generated**, guided by human product direction and review. At runtime, Memories uses the **Google Gemini API** (Bring Your Own Key) to extrapolate conversational replies strictly from primary sources and synthesize speech via Gemini TTS. Responses and spoken voices are AI-generated interpretive companions — **never** real communications or verbatim transcripts from historical or living authors, directors, or translators — and may occasionally contain inaccuracies.

An Android voice-and-text companion for talking directly with the **author of a book you are reading** (with **side-by-side Translator Perspective** organized by **ISBN** for translated editions), the **director of a movie you are watching**, or a **Historical Figures Book Club** roundtable seating 2–3 thinkers around any book or film. Pin a passage or confusing scene, press and hold the microphone to ask your question aloud (or type), and hear brief, high-signal, primary-source-grounded responses delivered in **strictly consistent, non-overlapping Gemini TTS voices** with dignified, historically grounded accents.

## Screenshots

| Archive · Single Vertical List & Top Search | Side-by-Side Author & Translator (*Meditations*) | Historical Figures Book Club (*Meditations*) | Movie Chat · Akira Kurosawa (*Rashomon*) | Settings · Voice, Google-Only Sync & AI Disclosure |
| :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/01_library_books_movies.png" alt="Memories Archive screen showing clean user-owned vertical list of Books and Movies, top author/title-only search bar, Scan ISBN camera trigger, vivid blended right-edge cover/color previews, All/Books/Movies filter chips, and 3-tab bottom bar (Archive, Book Club, Settings)" width="195" /> | <img src="docs/screenshots/02_chat_book_author.png" alt="Book conversation with Marcus Aurelius showing the animated side-by-side Author (Charon, Original Koine Greek) and Translator (Gregory Hays, Iapetus, ISBN 978-0-8129-6825-5) switcher, tappable EN · Global Language Pill, pinned passage with Save Note, 5-bar waveform Gemini TTS player, primary-source citations, and extrapolation note" width="195" /> | <img src="docs/screenshots/05_book_club_roundtable.png" alt="Historical Figures Book Club roundtable on Meditations seating Marcus Aurelius (Charon), Seneca the Younger (Rasalgethi), and Fyodor Dostoevsky (Algenib), showing the Table Roster Strip, Play/Stop Table control, EN · Global Language Pill, pinned passage, distinct speaker cards with era subtitles and primary-source citations, and sequential multi-voice Table Audio queue strip with Next and Stop" width="195" /> | <img src="docs/screenshots/03_chat_movie_director.png" alt="Movie conversation with Akira Kurosawa about Rashomon showing locked Sadaltager voice bar with EN · Global Language Pill, pinned Grove Testimony scene with Save Note, 5-bar waveform TTS player, primary-source citations, and extrapolation note honoring intentional ambiguity" width="195" /> | <img src="docs/screenshots/04_settings_voice_firebase.png" alt="Memories Settings screen showing Voice and Accent defaults, optional Google-Sign-In-only Firebase Cloud Sync card with zero-PII summary, and the About Memories AI Disclosure card" width="195" /> |

### Full Live Conversation Showcase · Niccolò Machiavelli (*The Prince*)

A complete 10-message live Gemini dialogue with Niccolò Machiavelli on *The Prince* (Penguin Classics, ISBN `978-0-1404-4915-0`), showcasing the clean voice-free UI, primary-source citations (*The Prince*, *Discourses on Livy*, *Letter to Francesco Vettori*), honest ambiguity notes, bottom-docked Author / Translator / Foreword selector, and centered Hold-to-Speak voice dock:

<p align="center">
  <img src="docs/screenshots/machiavelli_the_prince_showcase.png" alt="Full 10-message live conversation with Niccolò Machiavelli about The Prince showing pinned Chapter XVII & XXV passage, concise primary-source-grounded replies with citations and extrapolation notes, bottom-docked Author/Translator/Foreword contributor selector, and centered Hold-to-Speak voice button" width="360" />
</p>

## Key Features

- **Clean, User-Owned Archive with Instant Visual Identification**:
  - **Zero Sample Clutter:** Your Archive contains only the Books, Movies, and Reading/Viewing Notes you add — no hardcoded sample library or cluttered horizontal carousels.
  - **Single Vertical Scrollview & Top Author/Title Search:** Browse all 1-on-1 dialogues in one clean vertical list with an always-visible search bar at the top that matches **author/director and title only** (never conversational message content).
  - **Vivid Right-Edge Cover & Poster Previews:** Each card blends the real book cover or film poster (fetched from Open Library Covers, Google Books, or Wikipedia / Wikimedia Commons — never AI-generated) into the right edge so you can spot chats at a glance, falling back cleanly to a deterministic signature color when no reliable image is available.
- **Dedicated Historical Figures Book Club Tab (`BookClubScreen`)**:
  - **Dedicated Bottom-Nav Page & Historical Figure Autocomplete:** Access all multi-figure roundtables from the **Book Club** tab alongside **Archive** and **Settings**, with its own vertical list, search bar, and **`+ New Club`** builder (`BookClubSetupDialog`) for seating 2–3 historical figures around any Book (by ISBN) or Film — or quick-seating figures and works already in your Archive. Typing any historical figure's name in a seat autocompletes via keyless Wikidata human facts and automatically populates their **personality/intellectual sensibility, voice gender, lifespan, accent cadence, and primary works**.
  - **Table Roster Strip & 1-Tap Moderation (`ChatScreen`):** Address **`All at Table`** (receiving all seated perspectives in a single structured Gemini roundtable turn where later speakers react naturally to earlier ones) or tap any seated figure chip (distinctly accented in Terracotta, Scholarly Sage, and Cinema Slate with their locked Gemini voice badge) to direct a question to one thinker, plus 1-tap **`"Invite <Figure> to weigh in"`** moderation chips.
  - **Distinct Locked Multi-Voice TTS & Sequential Audio Queue:** `CuratedCatalog.resolveClubVoiceProfiles(...)` guarantees zero duplicate Gemini prebuilt voices across seated participants. When Auto-Speak is on or you tap **`Play Table`**, replies play sequentially in each figure's distinct locked Gemini voice without overlap, with **`Next`** and **`Stop`** queue controls right above the composer.
  - **Cross-Era Primary-Source Priority:** Each seated figure grounds replies primarily in their own surviving writings and historical horizon (allowing credible third-party historical/biographical context only at much lower weight when surviving primary text is sparse, e.g., ancient thinkers) — reacting honestly as a historical reader when encountering a later work, never citing forums or fan theories, and honoring deliberate ambiguity.
- **Keyless Autocomplete & Automatic Creator Research (Voice Gender, Era & Primary Sources)**:
  - **Live Book & Movie Autocomplete:** Typing any book or film title in **`+ New Work`** or **`+ New Club`** queries Open Library / Google Books (books) and Wikidata + Wikipedia (films) with zero extra API keys, automatically populating Author/Director, Year, Origin, Primary Sources, Accent Hint, Cover/Poster URL, and (for books) ISBN, Edition, Original Language, and Translator.
  - **Automatic Author/Director Research Before Voice Casting:** Before locking a conversation's voice profile (both 1-on-1 and Book Club), Memories queries keyless Wikidata structured human facts (`P31=Q5`, gender `P21`, lifespan `P569`/`P570`, birthplace/citizenship, native language, notable works) so female and male authors, directors, and historical figures automatically receive gender-accurate Gemini voices, verified lifespans, and real primary sources — while always honoring any voice or gender you pick manually.
- **Hold-to-Speak Voice Input & Books/Movies Companion (`WorkType.BOOK` & `WorkType.MOVIE`)**:
  - **Press-and-Hold Microphone:** Press and hold the microphone button to speak naturally without premature cutoffs mid-thought (accumulates speech segments while held and submits the complete transcript on release), alongside a full text composer.
  - Pin a specific **book passage** (chapter/section, page, quote, plus edition ISBN) or **movie scene / plotline** (scene label, runtime timestamp, dialogue or confusing plotline) directly into the conversation header and bookmark favorite passages or scenes for later.
- **Book ISBN Camera Scanning, Disambiguation & Multi-Speaker Edition Selector (Author, Co-Authors, Translator & Foreword Author)**:
  - **Camera ISBN Barcode Scanner & Auto-Lookup (CameraX + ML Kit):** Point your phone camera at any book's back-cover barcode (EAN-13 `978`/`979` Bookland, ISBN-10, or ISBN QR code) directly from the Archive masthead or **`+ New Work`** dialog (with torch toggle and manual fallback). Existing ISBNs reopen immediately; new books automatically prefill Title, split Author / Co-Authors, Year/Edition, Original Language, Translator, Foreword / Introduction Author, and Cover via Open Library with Google Books fallback (zero extra API keys required).
  - **Organize Books by ISBN (`IsbnUtils`):** Books are organized and searchable by validated **ISBN-10 / ISBN-13** so distinct translations of the same work (such as *Meditations* translated by Gregory Hays `ISBN 978-0-8129-6825-5` vs. Robin Hard `ISBN 978-0-1995-7320-2`) never collide, and comma-separated author metadata is split cleanly into distinct contributors.
  - **Choose Who Receives Your Question:** On editions with multiple contributors (such as *The Prince* with Author **Niccolò Machiavelli**, Translator **George Bull**, and Foreword/Introduction Author **Tim Parks**, or co-authored books), switch seamlessly between **Author**, **Co-Author(s)**, **Translator**, and **Foreword / Introduction Author** — each with their own personality, primary written corpus, and strictly distinct researched & locked Gemini TTS voice.
  - **Author Perspective (`SpeakerPerspective.CREATOR`) — Original Text & Multi-Translation Triangulation:** The author is **not** confined to any single English translation. They extrapolate directly from the **original-language primary text** (Koine Greek, Russian, Classical Japanese, Latin, etc.) and surviving corpus, and may triangulate across multiple scholarly translations or note where your ISBN edition shifts nuance.
  - **Translator Perspective (`SpeakerPerspective.TRANSLATOR`) — Strictly Scoped to Their Edition / ISBN:** Switch side-by-side to the edition's translator (with 1-tap **"Ask [Translator]"** passage comparison) to hear why *they* rendered the original-language passage the way they did, grounded strictly in their own introduction, notes, glossary, and the source text — never speaking on behalf of other translators' editions.
  - **Dual Locked Gemini TTS Voices:** Translated book conversations lock **two distinct Gemini TTS voice profiles** (`lockedVoiceProfile` for the Author and `lockedTranslatorVoiceProfile` for the Translator) so each speaker sounds unmistakably distinct and stays strictly consistent across every turn.
- **Cross-Language Explanation vs. Native Language (Global + Per-Book Override)**:
  - **Global Default (`Settings → Response Language`):** Choose whether authors, directors, and translators default to **Explain in My Language** (across 12 curated explanation languages: English, Mandarin Chinese `中文`, Japanese `日本語`, Spanish, French, German, Korean, Italian, Russian, Portuguese, Swedish, and Greek) or **Native Book / Film Language**, with a summary and one-tap reset for saved per-book overrides.
  - **Per-Book & Per-Chat Override (`BookLanguageDialog`):** Tap the compact **Language Pill** (`EN · Global`, `中文 · Native`, or `EN · Book`) in any Chat header—or choose a per-book preference when adding a work in **+ New Work**—to switch that specific book or film between **Follow Global Default**, **Explain in [Your Language]** (quotes key original-language terms with translations/romanization so you can read a Chinese or Japanese book while getting explanations in English), and **Answer in [Native Language]** (responds directly in Mandarin, Japanese, Russian, etc., with scholarly modern-TTS fallback for classical languages like Koine Greek, Latin, and Classical Japanese).
  - **Multilingual Locked-Voice Gemini 3.8 TTS & Voice Input:** Switching languages updates Gemini 3.8 TTS `speechConfig.languageCode` and adapts native vs. cross-language cadence while keeping the conversation's locked `prebuiltVoiceName`, `voiceSeed`, and `ttsModel` strictly identical. Android `SpeechRecognizer` microphone input automatically listens in the active resolved language locale (`en-US`, `zh-CN`, `ja-JP`, etc.).
- **Refined Editorial Motion & Clear "Waiting on Gemini" Latency Feedback**:
  - Calm damped springs, subtle screen transitions, animated Author ↔ Translator switcher rail, 5-bar acoustic TTS waveform, pulsing mic halo, and full `Settings.Global.ANIMATOR_DURATION_SCALE` reduced-motion support.
  - Clear, progressive **"Waiting on Gemini…"** cards and composer strips (with elapsed-second patience cues, compact **Cancel** controls scoped per conversation, 1-tap **Retry** on failed turns without retyping, and 1-tap **Open Settings** for missing/invalid Gemini API keys that preserve your conversation and draft on return).
- **Primary-Source Priority (with Lower-Weight Third-Party Context), High-Signal Brevity & No Invented Interpretations**:
  - **Brief, High-Signal Answers:** Authors, directors, and translators answer directly in the first sentence (targeting 2–4 crisp sentences for 1-on-1 replies and 2–3 sentences per Book Club speaker) without throat-clearing preambles or filler — expanding only when you explicitly ask for a deeper dive.
  - **Books (Authors & Translators):** Prioritizes the author's surviving works, letters, journals, notebooks, treatises, original-language text, and (in Translator mode) the translator's own edition notes. Credible third-party historical or biographical sources (e.g., ancient chroniclers or serious scholarship) are allowed at **much lower weight** as a subordinate supplement — especially for ancient figures with sparse surviving text — while Reddit, Quora, blogs, forums, and crowd consensus remain strictly excluded.
  - **Movies (Directors):** Grounds creative and narrative discussions primarily in the film itself (screenplay, dialogue, visual framing, editing, motifs, score) and the director's own primary materials (recorded interviews, commentaries, essays/books such as *Sculpting in Time* or *Something Like an Autobiography*, production notes), allowing credible third-party biographical/production histories only at much lower weight while strictly excluding Reddit fan theories, YouTube "ending explained" videos, and online forums.
  - **No Invented Interpretations & Intentional Ambiguity:** Neither authors, directors, nor translators ever fabricate hidden meanings, canon backstories, or definitive "answers" when primary sources do not settle a question. Whenever an author or director left a passage, symbol, motif, or plotline **deliberately vague, unresolved, or open to the reader's or viewer's own interpretation**, Memories explicitly says so, points only to concrete primary evidence, and leaves the interpretation to you.
  - Every reply can surface expandable **Primary Sources** citations and an **Extrapolation Note** clarifying how the response connects to primary evidence or deliberate ambiguity.
- **Strictly Consistent Gemini TTS Voices & Reasonable Accents**:
  - Powered by **Gemini 3.8 TTS** (`gemini-3.8-flash-lite-tts` default, automatic failover to `gemini-3.8-flash-tts`), keeping verbatim spoken prose cleanly separated from acting/accent notes via `speechMetadata.style` so directives are never spoken aloud.
  - **Locked Per-Conversation `VoiceProfile`:** At conversation creation, Memories locks the Gemini voice name, deterministic positive 31-bit `voiceSeed`, `languageCode`, sticky `ttsModel`, and immutable `accentDirective` onto the conversation. Changing global Settings later never drifts the voice of an existing conversation.
  - **Configurable Dignified Accents:** Choose **Historically Grounded**, **Subtle Hint**, or **Neutral** accent policy and **Off / Subtle / Moderate / Expressive** intensity, plus optional **Gemini 3.8 Prompted Voice Design** (`POST /v1beta/voices`) with automatic expiration handling and clean fallback to the locked prebuilt voice.
  - Feeds TTS-optimized `spokenText` directly to Gemini TTS, plays WAV/MP3 from a unified 50 MB LRU local audio cache (purged automatically when conversations are deleted), honors Android **AudioFocus** (ducking/pausing for calls or other media) and **`ACTION_AUDIO_BECOMING_NOISY`** (immediate pause when headphones or Bluetooth disconnect), and cancels in-flight TTS synthesis whenever you press the microphone.
- **Local-First Reading & Viewing Notes + Optional Google-Sign-In-Only Firebase Sync (Strict Zero-PII)**:
  - Works 100% offline/locally via **Jetpack DataStore** and atomic local JSON storage — no `google-services.json` required.
  - Create, edit, and bookmark **Reading & Viewing Notes** (linked to a book/ISBN or film scene with quotes and personal reflections) directly from the Archive or any Chat pinned passage/scene (**Save Note**).
  - Optional **Firebase Auth (Google Sign-In ONLY via Jetpack Credential Manager — no anonymous sign-in)** + **Cloud Firestore** sync initialized programmatically via `FirebaseOptions.Builder` (mirroring [Penpal](https://github.com/frgorp/penpal)).
  - **Strict Privacy & Zero-PII Invariants:** `AuthUser` retains **only** the opaque Firebase `uid` and provider ID — no email, display name, or photo URL is stored in state or Firestore. `firestore.rules` enforces `sign_in_provider == 'google.com'`, explicitly denies `/users/{uid}` root profile writes, and restricts access strictly to `users/{uid}/{meta,conversations,references}`. Your BYOK `geminiApiKey` and local Firebase overrides are **never** uploaded to Firestore, device-local audio cache paths are stripped before upload and restored on merge, and preferences/notes merge via UTC ISO-8601 Last-Write-Wins (with a 5-minute future clock-drift guard).

## Configuration & Firebase Setup

Memories builds and runs locally with **zero checked-in secrets** and **no `google-services.json`**.

1. **Android SDK (`local.properties`):**
   ```bash
   cp local.properties.example local.properties
   # Edit local.properties so sdk.dir points to your Android SDK (Platform 35 + Build-Tools 35.0.0)
   ```
2. **Optional build-time `.env` configuration** (gitignored; shell environment variables take precedence over `.env`, and matching `EXPO_PUBLIC_*` Penpal variables are accepted as a lower-priority fallback):
   ```bash
   make env-init   # Copies .env.example -> .env if .env does not already exist
   ```
   - `MEMORIES_GEMINI_API_KEY` — optional build-time default (you can also enter/update your BYOK key directly in the app's **Settings** screen; it is never synced to Firestore).
   - `MEMORIES_FIREBASE_API_KEY` / `MEMORIES_FIREBASE_ANDROID_API_KEY`, `MEMORIES_FIREBASE_PROJECT_ID`, `MEMORIES_FIREBASE_APP_ID` / `MEMORIES_FIREBASE_ANDROID_APP_ID`, `MEMORIES_FIREBASE_STORAGE_BUCKET`, `MEMORIES_FIREBASE_MESSAGING_SENDER_ID`, `MEMORIES_GOOGLE_WEB_CLIENT_ID` — optional Firebase Auth & Cloud Firestore configuration (can also be supplied at runtime under **Settings → Firebase Cloud Sync → Runtime Firebase Configuration**).
   - `FIREBASE_APP_DISTRIBUTION_APP_ID`, `FIREBASE_APP_DISTRIBUTION_GROUPS`, `FIREBASE_APP_DISTRIBUTION_TESTERS` — optional defaults for `make distribute` (never bundled into `BuildConfig` or the APK; automatically reuses `MEMORIES_FIREBASE_ANDROID_APP_ID` / `MEMORIES_FIREBASE_APP_ID` when unset).
3. **Deploy Firestore Security Rules (`firestore.rules`):**
   Enable **Authentication (Google Sign-In provider)** and **Cloud Firestore** in the Firebase Console, then deploy [`firestore.rules`](firestore.rules) to restrict `users/{userId}` subcollections (`meta/`, `conversations/`, `references/`) strictly to Google-authenticated owners (`request.auth.uid == userId && request.auth.token.firebase.sign_in_provider == 'google.com'`) while explicitly denying root `/users/{userId}` profile writes to prevent storing unnecessary PII.

## Building, Distributing & Testing

Memories uses **[mcj](https://github.com/frgorp/mcj)** (a native C++20 Android Java/Kotlin compiler + persistent K2 daemon + native DEX writer & APK repacker) in `Makefile` for fast incremental compilation (~1s hot edits, ~2.8s signed APK repacks), alongside Gradle for full R8 release builds, unit tests, Android Lint, and screenshot generation.

Requires **Android SDK 35** (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`) and **JDK 17–21** (for `mcjd` / Gradle). On a fresh clone, run one Gradle build (e.g. `./gradlew :app:assembleDebug` or `make apk-release`) first so `dependencies.pb`, `R.jar`, `BuildConfig.java`, and the base APK exist for `mcj` to repack incrementally.

```bash
# 1. Create gitignored .env (if needed) and verify mcj, Android SDK 35, and classpath readiness
make env-init
make apk-check

# 2. Optional: start the persistent hot mcjd Kotlin K2 daemon for ~1s incremental compiles
make daemon-start

# 3. Fast mcj compile check, DEX build, or signed sideloadable APK (./memories.apk)
make compile        # .class incremental check only (--no-dex)
make check          # incremental compile + native classes.dex (alias: make dex)
make apk            # incremental compile + classes.dex + signed ./memories.apk
make apk-clean      # clean mcj caches and rebuild ./memories.apk

# Full Gradle builds, unit tests, and Android Lint:
make apk-release    # R8-minified release APK (reloads .env into BuildConfig & bumps versionCode)
make test           # Run all JVM + Robolectric unit tests
make lint           # Run Android Lint on debug variant

# Regenerate the 5 portrait README screenshots headlessly via Roborazzi + Robolectric
./gradlew :app:testDebugUnitTest -Dmemories.recordScreenshots=true --tests "*ReadmeScreenshotTest"
```

Install the built APK onto a connected device via ADB:
```bash
adb install -r memories.apk
```

### Private APK Distribution (Firebase App Distribution)

To share `memories.apk` privately with invited testers (non-indexed, mirroring [Penpal](https://github.com/frgorp/penpal)), Memories includes `make distribute` powered by [Firebase App Distribution](https://firebase.google.com/docs/app-distribution):

```bash
# 1. One-time setup:
#    - In Firebase Console -> Release & Monitor -> App Distribution, click "Get started"
#    - Log in to the Firebase CLI once:
firebase login   # (or: npx firebase-tools login)

# 2. Verify Android App ID (auto-reuses MEMORIES_FIREBASE_ANDROID_APP_ID from .env), CLI, Auth, and APK
make distribute-check

# 3. Build ./memories.apk via mcj and upload privately
make distribute

# Optional: notify specific Firebase tester group(s) or tester email(s) and add custom release notes
make distribute GROUPS=friends NOTES="Updated voice & translator view"
make distribute TESTERS="alice@example.com,bob@example.com"

# Optional: build a full R8-minified release APK (with versionCode bump) and upload it
make apk-release && make distribute-only
```

Every `make apk-release` automatically increments Android `versionCode` (using `max(git commit count, previous local build + 1)`, persisted in gitignored `.memories-version-code`) and stamps `versionName` as `1.0.<versionCode>` via Gradle properties without dirtying `app/build.gradle.kts` in git. Override explicitly with `VERSION_NAME=1.2.0 VERSION_CODE=100 make apk-release`.

By default, release APKs sign with the local Android debug keystore (matching Penpal's sideloadable workflow and Firebase Google Sign-In SHA-1 registration); to sign with a dedicated release keystore instead, set `MEMORIES_RELEASE_STORE_FILE`, `MEMORIES_RELEASE_STORE_PASSWORD`, `MEMORIES_RELEASE_KEY_ALIAS`, and `MEMORIES_RELEASE_KEY_PASSWORD` in `.env` or your shell environment.

See [`AGENTS.md`](AGENTS.md) for the complete architecture guide, non-negotiable design invariants, and key files map.

## AI-Generated Project & Runtime AI Disclosure

This project — including its Kotlin source code, Jetpack Compose interface, test suites, and documentation — is **AI-generated**, directed and reviewed by a human developer.

At runtime, Memories calls the **Google Gemini API** (using your own API key) for primary-source-grounded dialogue and Gemini TTS speech synthesis. While prompts explicitly prohibit invented interpretations, secondary forum/critic consensus, and anachronisms — and instruct personas (authors, directors, and edition translators) to state clearly when an author or director left a work open to interpretation — AI models can still make occasional mistakes. Treat Memories as an exploratory reading and viewing companion rather than an authoritative scholarly transcript.
