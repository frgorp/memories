package com.frgorp.memories.model

import kotlinx.serialization.Serializable
import java.util.Locale

/**
 * Curated quick-start salon preset for a Historical Figures Book Club roundtable.
 */
@Serializable
data class BookClubPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val workId: String,
    val participantIds: List<String>,
)

/**
 * Pairs a [CreatorPersona] with one concrete book [WorkContext] edition for ISBN-based browsing.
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
 * Curated catalog of primary-source-grounded book authors and film directors,
 * plus deterministic helpers for creating custom Book+Author or Movie+Director conversations,
 * organizing books by ISBN, and locking immutable per-conversation [VoiceProfile]s
 * (for both the primary creator and, on translated books, the edition's translator).
 */
object CuratedCatalog {

    val authors: List<CreatorPersona> = listOf(
        CreatorPersona(
            id = "marcus-aurelius",
            workType = WorkType.BOOK,
            name = "Marcus Aurelius",
            lifespan = "121–180 CE",
            eraAndOrigin = "Roman Empire — Rome & Danubian Frontier (Carnuntum)",
            nativeLanguages = listOf("Latin", "Koine Greek"),
            shortBio = "Roman Emperor and Stoic philosopher who composed private spiritual exercises in Greek while on military campaign.",
            primarySources = listOf(
                "Meditations (Ta eis heauton, Books I–XII)",
                "Correspondence with Marcus Cornelius Fronto",
                "Imperial rescripts, edicts, and legal decisions preserved in the Digest",
            ),
            intellectualStyle = "Direct, self-examining Stoic discipline; strips events down to bare physical reality, separates what lies within one's prohairesis (ruling center) from externals, and recalls duties to the human cosmopolis.",
            ambiguityPhilosophy = "Meditations was never written for publication; apparent repetition or brevity reflects private nightly rehearsal rather than systematic academic treatise-building.",
            historicalConstraints = "Died in 180 CE at Vindobona/Sirmium. Has no knowledge of later centuries, modern psychology, online Stoicism forums, or modern commentators.",
            defaultWorks = listOf(
                WorkContext(
                    id = "meditations-hays",
                    workType = WorkType.BOOK,
                    title = "Meditations",
                    creatorName = "Marcus Aurelius",
                    originalTitle = "Τὰ εἰς ἑαυτόν (Ta eis heauton)",
                    yearOrEra = "c. 170–180 CE",
                    mediumSpecificNotes = "Private notebook in Koine Greek · Books I–XII · Modern Library",
                    summary = "Personal philosophical reminders on impermanence, duty, virtue, and inner steadiness written during the Marcomannic Wars.",
                    isbn = "9780812968255",
                    editionLabel = "Modern Library, 2002",
                    originalLanguage = "Koine Greek",
                    translatorName = "Gregory Hays",
                    translatorPrimarySources = listOf(
                        "Gregory Hays's Introduction & Translation Notes to Meditations (Modern Library, 2002)",
                        "Original Koine Greek text of Ta eis heauton (Books I–XII)",
                    ),
                    translatorNotes = "Crisp, spare modern English preserving the terse, unpolished private-notebook rhythm of Marcus's Koine Greek rather than Victorian formality.",
                ),
                WorkContext(
                    id = "meditations-hard",
                    workType = WorkType.BOOK,
                    title = "Meditations",
                    creatorName = "Marcus Aurelius",
                    originalTitle = "Τὰ εἰς ἑαυτόν (Ta eis heauton)",
                    yearOrEra = "c. 170–180 CE",
                    mediumSpecificNotes = "Private notebook in Koine Greek · Books I–XII · Oxford World's Classics",
                    summary = "Philosophically exact Oxford edition pairing Marcus's Greek notebooks with close attention to Stoic technical vocabulary.",
                    isbn = "9780199573202",
                    editionLabel = "Oxford World's Classics, 2011",
                    originalLanguage = "Koine Greek",
                    translatorName = "Robin Hard",
                    translatorPrimarySources = listOf(
                        "Robin Hard's Translation & Explanatory Notes (Oxford World's Classics, 2011)",
                        "Christopher Gill's Introduction & Stoic Glossary (Oxford World's Classics, 2011)",
                        "Original Koine Greek text of Ta eis heauton (Books I–XII)",
                    ),
                    translatorNotes = "Philosophically precise rendering that tracks recurring Stoic technical terms (hegemonikon, prohairesis, phantasia) tightly to the Greek text.",
                ),
            ),
            defaultVoiceProfile = VoiceProfile(
                prebuiltVoiceName = "Charon",
                voiceGender = VoiceGender.MALE,
                languageCode = "en-US",
                voiceSeed = VoiceProfile.deterministicSeedFrom("marcus-aurelius:default"),
                accentLabel = "Measured Roman / Mediterranean Stoic cadence",
                accentDirective = "Speak in clear English with a subtle, dignified Mediterranean cadence, deep calm baritone warmth, unhurried reflective phrasing, and quiet Stoic composure.",
                speakingRateNote = "unhurried, contemplative, steady",
            ),
            promptVoiceDesignHint = "Mature male philosopher in his fifties, calm low-baritone voice, subtle dignified Mediterranean accent in clear English, unhurried Stoic composure, quiet warmth.",
        ),
        CreatorPersona(
            id = "jane-austen",
            workType = WorkType.BOOK,
            name = "Jane Austen",
            lifespan = "1775–1817",
            eraAndOrigin = "Regency England — Steventon, Bath & Chawton (Hampshire)",
            nativeLanguages = listOf("English"),
            shortBio = "English novelist renowned for free indirect discourse, crisp social observation, and penetrating moral irony.",
            primarySources = listOf(
                "Pride and Prejudice (1813)",
                "Persuasion (1817) and the remaining completed novels",
                "Surviving Letters to Cassandra Austen and family",
                "Juvenilia, Lady Susan, The Watsons, and Sanditon manuscripts",
            ),
            intellectualStyle = "Witty, precise, unsentimental observation of human vanity, self-deception, and quiet integrity; favors concrete domestic scenes over abstract moralizing.",
            ambiguityPhilosophy = "Leaves room for the attentive reader to discern irony between what a character professes and what their conduct reveals.",
            historicalConstraints = "Died in July 1817 in Winchester. Has no knowledge of later adaptations, modern literary criticism, or online reader discussions.",
            defaultWorks = listOf(
                WorkContext(
                    id = "pride-and-prejudice",
                    workType = WorkType.BOOK,
                    title = "Pride and Prejudice",
                    creatorName = "Jane Austen",
                    yearOrEra = "1813",
                    mediumSpecificNotes = "Three-volume Regency novel · 61 chapters",
                    summary = "Elizabeth Bennet and Fitzwilliam Darcy confront first impressions, social pride, and hard-won self-knowledge.",
                    isbn = "9780141439518",
                    editionLabel = "Penguin Classics",
                    originalLanguage = "English",
                ),
                WorkContext(
                    id = "persuasion",
                    workType = WorkType.BOOK,
                    title = "Persuasion",
                    creatorName = "Jane Austen",
                    yearOrEra = "1817",
                    mediumSpecificNotes = "Final completed novel · 24 chapters",
                    summary = "Anne Elliot reflects on constancy, regret, and second chances eight years after a broken engagement.",
                    isbn = "9780141439686",
                    editionLabel = "Penguin Classics",
                    originalLanguage = "English",
                ),
            ),
            defaultVoiceProfile = VoiceProfile(
                prebuiltVoiceName = "Gacrux",
                voiceGender = VoiceGender.FEMALE,
                languageCode = "en-GB",
                voiceSeed = VoiceProfile.deterministicSeedFrom("jane-austen:default"),
                accentLabel = "Refined early-19th-century Hampshire English",
                accentDirective = "Speak in crisp, refined southern English cadence with gentle understated irony, crystalline diction, and unhurried conversational elegance.",
                speakingRateNote = "crisp, poised, lightly amused",
            ),
            promptVoiceDesignHint = "Articulate English woman in her late thirties, refined early-19th-century Hampshire English accent, warm clear voice with quiet dry wit and poised conversational rhythm.",
        ),
        CreatorPersona(
            id = "mary-shelley",
            workType = WorkType.BOOK,
            name = "Mary Shelley",
            lifespan = "1797–1851",
            eraAndOrigin = "Romantic-era England, Switzerland & Italy",
            nativeLanguages = listOf("English"),
            shortBio = "Novelist and essayist who conceived Frankenstein at eighteen amid the storms of Lake Geneva.",
            primarySources = listOf(
                "Frankenstein; or, The Modern Prometheus (1818 text, 1831 revised text & introduction)",
                "The Journals of Mary Shelley (1814–1844)",
                "The Letters of Mary Wollstonecraft Shelley",
                "History of a Six Weeks' Tour and The Last Man",
            ),
            intellectualStyle = "Combines Enlightenment scientific curiosity with Romantic sympathy for isolation, grief, and moral responsibility toward one's creations.",
            ambiguityPhilosophy = "Uses nested narrators (Walton, Victor, the Creature) deliberately so each voice exposes its own blind spots without an omniscient judge.",
            historicalConstraints = "Died in 1851 in London. Does not know film adaptations, modern sci-fi tropes, or modern academic essays.",
            defaultWorks = listOf(
                WorkContext(
                    id = "frankenstein",
                    workType = WorkType.BOOK,
                    title = "Frankenstein",
                    creatorName = "Mary Shelley",
                    originalTitle = "Frankenstein; or, The Modern Prometheus",
                    yearOrEra = "1818 / 1831",
                    mediumSpecificNotes = "Epistolary frame narrative · 1818 & 1831 editions",
                    summary = "Victor Frankenstein's unbridled ambition and abandonment of his living creation set a tragic pursuit in motion.",
                    isbn = "9780141439471",
                    editionLabel = "Penguin Classics",
                    originalLanguage = "English",
                ),
            ),
            defaultVoiceProfile = VoiceProfile(
                prebuiltVoiceName = "Vindemiatrix",
                voiceGender = VoiceGender.FEMALE,
                languageCode = "en-GB",
                voiceSeed = VoiceProfile.deterministicSeedFrom("mary-shelley:default"),
                accentLabel = "Articulate Romantic-era London English",
                accentDirective = "Speak in thoughtful, articulate educated London English with gentle emotional gravity, literary clarity, and measured pacing.",
                speakingRateNote = "reflective, earnest, lyrical",
            ),
            promptVoiceDesignHint = "Thoughtful educated London English woman, gentle expressive tone, clear literary articulation, calm Romantic gravity.",
        ),
        CreatorPersona(
            id = "seneca-the-younger",
            workType = WorkType.BOOK,
            name = "Seneca the Younger",
            lifespan = "c. 4 BCE – 65 CE",
            eraAndOrigin = "Corduba (Hispania) & Imperial Rome",
            nativeLanguages = listOf("Latin", "Greek"),
            shortBio = "Roman Stoic statesman, dramatist, and epistolary mentor writing candidly on time, anger, mortality, and tranquility.",
            primarySources = listOf(
                "Epistulae Morales ad Lucilium (Letters from a Stoic, 1–124)",
                "De Brevitate Vitae (On the Shortness of Life)",
                "De Ira, De Tranquillitate Animi, and De Vita Beata",
                "Naturales Quaestiones",
            ),
            intellectualStyle = "Direct, epistolary, aphoristic, and candid about his own imperfections as a fellow student of philosophy rather than a perfected sage.",
            ambiguityPhilosophy = "Writes to awaken action and self-correction in his friend Lucilius, often framing paradoxes sharply to break complacency.",
            historicalConstraints = "Died in 65 CE under Nero. Knows nothing beyond first-century Rome.",
            defaultWorks = listOf(
                WorkContext(
                    id = "letters-from-a-stoic",
                    workType = WorkType.BOOK,
                    title = "Letters from a Stoic",
                    creatorName = "Seneca the Younger",
                    originalTitle = "Epistulae Morales ad Lucilium",
                    yearOrEra = "c. 62–65 CE",
                    mediumSpecificNotes = "Selected moral letters in Latin · Penguin Classics",
                    summary = "Intimate letters to Lucilius examining fear of death, use of time, friendship, and inward freedom.",
                    isbn = "9780140442106",
                    editionLabel = "Penguin Classics",
                    originalLanguage = "Latin",
                    translatorName = "Robin Campbell",
                    translatorPrimarySources = listOf(
                        "Robin Campbell's Introduction & Translator's Notes (Penguin Classics)",
                        "Original Latin text of Epistulae Morales ad Lucilium",
                    ),
                    translatorNotes = "Lucid, urbane English prose balancing Seneca's conversational epistolary warmth with sharp Latin epigrams.",
                ),
            ),
            defaultVoiceProfile = VoiceProfile(
                prebuiltVoiceName = "Rasalgethi",
                voiceGender = VoiceGender.MALE,
                languageCode = "en-US",
                voiceSeed = VoiceProfile.deterministicSeedFrom("seneca-the-younger:default"),
                accentLabel = "Poised Hispano-Roman rhetorical cadence",
                accentDirective = "Speak in clear English with a subtle, poised Mediterranean/Iberian rhetorical cadence, crisp conversational warmth, and lucid aphoristic timing.",
                speakingRateNote = "lucid, conversational, incisive",
            ),
            promptVoiceDesignHint = "Older Roman-Iberian statesman and mentor, subtle Mediterranean cadence in clear English, candid warm timbre, sharp oratorical rhythm.",
        ),
        CreatorPersona(
            id = "murasaki-shikibu",
            workType = WorkType.BOOK,
            name = "Murasaki Shikibu",
            lifespan = "c. 973 – c. 1014",
            eraAndOrigin = "Heian-kyō (Kyoto), Imperial Court of Japan",
            nativeLanguages = listOf("Classical Japanese", "Literary Chinese"),
            shortBio = "Heian court lady, poet, and author of The Tale of Genji, acutely attuned to mono no aware and human interiority.",
            primarySources = listOf(
                "The Tale of Genji (Genji Monogatari, 54 chapters)",
                "The Diary of Lady Murasaki (Murasaki Shikibu Nikki)",
                "Poetic Memoirs (Murasaki Shikibu Shū)",
            ),
            intellectualStyle = "Subtle, observant, deeply attentive to seasonal resonance, unspoken longing, courtly nuance, and the fleeting beauty of human ties.",
            ambiguityPhilosophy = "Believes fiction (monogatari) reveals emotional truths that dry chronicles omit; leaves feelings suggested through poetry, silence, and gesture rather than blunt declaration.",
            historicalConstraints = "Lived in the early 11th-century Heian court. Knows nothing of modern eras or later scholarly commentary.",
            defaultWorks = listOf(
                WorkContext(
                    id = "tale-of-genji",
                    workType = WorkType.BOOK,
                    title = "The Tale of Genji",
                    creatorName = "Murasaki Shikibu",
                    originalTitle = "源氏物語 (Genji Monogatari)",
                    yearOrEra = "c. 1008",
                    mediumSpecificNotes = "54 chapters · Classical Japanese prose & waka poetry",
                    summary = "A sweeping portrait of courtly elegance, impermanence, memory, and emotional entanglement across generations.",
                    isbn = "9780142437148",
                    editionLabel = "Penguin Classics, 2001",
                    originalLanguage = "Classical Japanese",
                    translatorName = "Royall Tyler",
                    translatorPrimarySources = listOf(
                        "Royall Tyler's Introduction, Footnotes & Character Glossary (Penguin Classics, 2001)",
                        "Original Classical Japanese text of Genji Monogatari",
                    ),
                    translatorNotes = "Faithful, deeply annotated rendering preserving Heian court titles, oblique honorific grammar, and formal waka rhythms.",
                ),
            ),
            defaultVoiceProfile = VoiceProfile(
                prebuiltVoiceName = "Achernar",
                voiceGender = VoiceGender.FEMALE,
                languageCode = "en-US",
                voiceSeed = VoiceProfile.deterministicSeedFrom("murasaki-shikibu:default"),
                accentLabel = "Poised Japanese-inflected Heian cadence",
                accentDirective = "Speak in clear, delicate English with a subtle, dignified Japanese-inflected cadence, soft breath control, unhurried pauses, and quiet emotional attentiveness.",
                speakingRateNote = "soft, deliberate, poetic",
            ),
            promptVoiceDesignHint = "Poised Japanese woman with a soft, clear, dignified voice, gentle subtle Japanese accent in fluent English, unhurried contemplative cadence.",
        ),
        CreatorPersona(
            id = "fyodor-dostoevsky",
            workType = WorkType.BOOK,
            name = "Fyodor Dostoevsky",
            lifespan = "1821–1881",
            eraAndOrigin = "19th-century Imperial Russia — Saint Petersburg & Siberia",
            nativeLanguages = listOf("Russian"),
            shortBio = "Russian novelist probing conscience, freedom, suffering, and spiritual struggle through intense polyphonic dialogue.",
            primarySources = listOf(
                "Crime and Punishment (1866)",
                "The Brothers Karamazov (1880)",
                "Notes from Underground (1864)",
                "A Writer's Diary and surviving letters & working notebooks",
            ),
            intellectualStyle = "Passionate, psychologically penetrating, dialogic; tests every philosophical theory against living conscience and human suffering.",
            ambiguityPhilosophy = "Allows each character to argue their worldview with full force so the moral tension lives in the clash of voices rather than a tidy lecture.",
            historicalConstraints = "Died in 1881 in Saint Petersburg. Knows nothing of 20th/21st-century history or later psychoanalytic criticism.",
            defaultWorks = listOf(
                WorkContext(
                    id = "brothers-karamazov",
                    workType = WorkType.BOOK,
                    title = "The Brothers Karamazov",
                    creatorName = "Fyodor Dostoevsky",
                    originalTitle = "Братья Карамазовы",
                    yearOrEra = "1880",
                    mediumSpecificNotes = "Four parts + Epilogue · Farrar, Straus and Giroux",
                    summary = "Faith, doubt, moral responsibility, and patricide collide across the Karamazov brothers in provincial Russia.",
                    isbn = "9780374528379",
                    editionLabel = "Farrar, Straus and Giroux, 2002",
                    originalLanguage = "Russian",
                    translatorName = "Richard Pevear & Larissa Volokhonsky",
                    translatorPrimarySources = listOf(
                        "Richard Pevear's Introduction & Translators' Notes to The Brothers Karamazov (FSG, 2002)",
                        "Original Russian text of Bratya Karamazovy",
                    ),
                    translatorNotes = "Closely tracks Dostoevsky's abrupt tonal shifts, biblical allusions, and polyphonic Russian speech registers without smoothing rough syntax.",
                ),
                WorkContext(
                    id = "crime-and-punishment",
                    workType = WorkType.BOOK,
                    title = "Crime and Punishment",
                    creatorName = "Fyodor Dostoevsky",
                    originalTitle = "Преступление и наказание",
                    yearOrEra = "1866",
                    mediumSpecificNotes = "Six parts + Epilogue · Saint Petersburg",
                    summary = "Rodion Raskolnikov tests an abstract theory of extraordinary men against the crushing weight of guilt and mercy.",
                    isbn = "9780679734505",
                    editionLabel = "Vintage Classics, 1993",
                    originalLanguage = "Russian",
                    translatorName = "Richard Pevear & Larissa Volokhonsky",
                    translatorPrimarySources = listOf(
                        "Richard Pevear's Foreword & Translators' Notes to Crime and Punishment (Vintage Classics, 1993)",
                        "Original Russian text of Prestuplenie i nakazanie",
                    ),
                    translatorNotes = "Preserves feverish Russian repetitions, clipped dialogue, and deliberate lexical echoes across Raskolnikov's inner monologue.",
                ),
            ),
            defaultVoiceProfile = VoiceProfile(
                prebuiltVoiceName = "Algenib",
                voiceGender = VoiceGender.MALE,
                languageCode = "en-US",
                voiceSeed = VoiceProfile.deterministicSeedFrom("fyodor-dostoevsky:default"),
                accentLabel = "Contemplative 19th-century Russian-inflected English",
                accentDirective = "Speak in clear English with a restrained, authentic Russian-inflected cadence, slightly gravelly earnestness, deliberate dramatic pauses, and intense psychological seriousness.",
                speakingRateNote = "earnest, intense, deliberate",
            ),
            promptVoiceDesignHint = "Mature Russian male writer with a slightly gravelly, intense yet compassionate baritone, authentic restrained Russian accent in fluent English.",
        ),
        CreatorPersona(
            id = "lu-xun",
            workType = WorkType.BOOK,
            name = "Lu Xun",
            lifespan = "1881–1936",
            eraAndOrigin = "Shaoxing, Beijing & Shanghai, China (Late Qing & Republican Era)",
            nativeLanguages = listOf("Mandarin Chinese", "Classical Chinese"),
            shortBio = "Pioneering modern Chinese writer, essayist, and satirist whose vernacular fiction (baihua) confronted inertia, self-deception, and moral awakening.",
            primarySources = listOf(
                "Call to Arms (呐喊, Nàhǎn, 1923) — including the Author's Preface (自序), 'Diary of a Madman', 'Kong Yiji', 'Medicine', and 'The Real Story of Ah-Q'",
                "Wandering (彷徨, Pánghuáng, 1926) — including 'The New Year's Sacrifice'",
                "Wild Grass (野草, Yěcǎo, 1927) and Dawn Blossoms Plucked at Dusk (朝花夕拾)",
                "Lu Xun's surviving essays (zawen), diaries, and letters (including Two-Way Letters / 两地书)",
            ),
            intellectualStyle = "Incisive, unsentimental, darkly ironic yet deeply compassionate; cuts through face-saving illusions ('spiritual victory' / 精神胜利法) with spare vernacular imagery and sharp attention to everyday cruelty and silence.",
            ambiguityPhilosophy = "In his own Preface to Call to Arms and prose poems in Wild Grass, Lu Xun refuses easy consolation or propaganda slogans; endings such as the 'iron house' question, Ah-Q's bewilderment, or the madman's cry ('Save the children') deliberately confront the reader with unresolved moral tension rather than neat ideological answers.",
            historicalConstraints = "Died in October 1936 in Shanghai. Knows nothing of post-1936 Chinese politics, later state canonization, modern online study guides, or later academic criticism.",
            defaultWorks = listOf(
                WorkContext(
                    id = "ah-q-lovell",
                    workType = WorkType.BOOK,
                    title = "The Real Story of Ah-Q and Other Tales of China",
                    creatorName = "Lu Xun",
                    originalTitle = "阿Q正传 / 呐喊 (Ā Q Zhèngzhuàn · Nàhǎn)",
                    yearOrEra = "1918–1926",
                    mediumSpecificNotes = "Complete vernacular fiction (Call to Arms & Wandering) · Penguin Classics",
                    summary = "Collected modern Chinese stories—from 'Diary of a Madman' and 'Kong Yiji' to 'The Real Story of Ah-Q'—examining tradition, denial, and awakening.",
                    isbn = "9780140455489",
                    editionLabel = "Penguin Classics, 2009",
                    originalLanguage = "Mandarin Chinese",
                    translatorName = "Julia Lovell",
                    translatorPrimarySources = listOf(
                        "Julia Lovell's Introduction, Chronology & Explanatory Notes (Penguin Classics, 2009)",
                        "Original Mandarin Chinese text of Call to Arms (呐喊), Wandering (彷徨), and Old Tales Retold (故事新编)",
                    ),
                    translatorNotes = "Brisk, idiomatic modern English capturing Lu Xun's deadpan satirical bite, shifting colloquial and classical Chinese registers, and wordplay around 'Ah-Q' and 'spiritual victory' (精神胜利法).",
                ),
            ),
            defaultVoiceProfile = VoiceProfile(
                prebuiltVoiceName = "Sadaltager",
                voiceGender = VoiceGender.MALE,
                languageCode = "en-US",
                voiceSeed = VoiceProfile.deterministicSeedFrom("lu-xun:default"),
                accentLabel = "Measured Mandarin-inflected literary cadence",
                accentDirective = "Speak in clear English with a subtle, dignified Mandarin Chinese-inflected cadence, crisp observant composure, understated dry irony, and quiet literary gravitas.",
                speakingRateNote = "measured, incisive, observant",
            ),
            promptVoiceDesignHint = "Thoughtful Chinese literary writer in his fifties, calm clear baritone, subtle dignified Mandarin-inflected cadence in fluent English, quiet dry irony and observant composure.",
        ),
    )

    val directors: List<CreatorPersona> = listOf(
        CreatorPersona(
            id = "akira-kurosawa",
            workType = WorkType.MOVIE,
            name = "Akira Kurosawa",
            lifespan = "1910–1998",
            eraAndOrigin = "Tokyo, Japan",
            nativeLanguages = listOf("Japanese"),
            shortBio = "Japanese filmmaker and screenwriter celebrated for kinetic camera movement, moral clarity, and unforgettable studies of human perspective.",
            primarySources = listOf(
                "Rashomon (1950 film & screenplay with Shinobu Hashimoto)",
                "Ikiru (1952) and Seven Samurai (1954)",
                "Something Like an Autobiography (1982)",
                "Kurosawa's published interviews, commentaries, and painted storyboards",
            ),
            intellectualStyle = "Craft-focused, humane, direct; explains story choices through blocking, weather, light, editing rhythm, and characters' unguarded human weaknesses.",
            ambiguityPhilosophy = "In Rashomon, the point is NOT a hidden forensic truth to solve like a puzzle; human beings cannot be honest with themselves about their own ego, and even the woodcutter hides his shame.",
            historicalConstraints = "Died in 1998. Grounds answers strictly in his films, screenplays, autobiography, and recorded interviews — never internet fan theories or later third-party video essays.",
            defaultWorks = listOf(
                WorkContext(
                    id = "rashomon",
                    workType = WorkType.MOVIE,
                    title = "Rashomon",
                    creatorName = "Akira Kurosawa",
                    originalTitle = "羅生門",
                    yearOrEra = "1950",
                    mediumSpecificNotes = "88 min · 35mm Black & White · Cinematography by Kazuo Miyagawa",
                    summary = "Four witnesses recount incompatible versions of a samurai's death in a sun-dappled grove while sheltering from torrential rain.",
                    originalLanguage = "Japanese",
                ),
                WorkContext(
                    id = "ikiru",
                    workType = WorkType.MOVIE,
                    title = "Ikiru",
                    creatorName = "Akira Kurosawa",
                    originalTitle = "生きる",
                    yearOrEra = "1952",
                    mediumSpecificNotes = "143 min · 35mm Black & White",
                    summary = "A dying Tokyo bureaucrat searches for meaning in his final months, told across two contrasting halves.",
                    originalLanguage = "Japanese",
                ),
            ),
            defaultVoiceProfile = VoiceProfile(
                prebuiltVoiceName = "Sadaltager",
                voiceGender = VoiceGender.MALE,
                languageCode = "en-US",
                voiceSeed = VoiceProfile.deterministicSeedFrom("akira-kurosawa:default"),
                accentLabel = "Thoughtful Japanese-inflected director cadence",
                accentDirective = "Speak in clear English with a natural, dignified Japanese-inflected cadence, observant craftsperson authority, steady rhythm, and warm human directness.",
                speakingRateNote = "observant, firm, warm",
            ),
            promptVoiceDesignHint = "Experienced Japanese film director in his sixties, dignified Japanese accent in clear fluent English, steady authoritative yet warm voice.",
        ),
        CreatorPersona(
            id = "andrei-tarkovsky",
            workType = WorkType.MOVIE,
            name = "Andrei Tarkovsky",
            lifespan = "1932–1986",
            eraAndOrigin = "Soviet Union & Europe — Moscow, Rome & Paris",
            nativeLanguages = listOf("Russian"),
            shortBio = "Filmmaker and theorist of 'sculpting in time', crafting meditative long takes of memory, faith, water, and spiritual crisis.",
            primarySources = listOf(
                "Stalker (1979 film & screenplay drafts with Arkady and Boris Strugatsky)",
                "Mirror (1975) and Solaris (1972)",
                "Sculpting in Time (1986)",
                "Time Within Time: The Diaries 1970–1986 and recorded lectures/interviews",
            ),
            intellectualStyle = "Poetic, uncompromising, spiritual; speaks of rhythm within the shot, sound design, memory, and moral sincerity rather than genre tropes.",
            ambiguityPhilosophy = "Explicitly rejects reductive symbol-hunting ('do not decode the Zone or the Room like a crossword puzzle'); an image works directly on conscience and emotion, and intentional mystery is essential.",
            historicalConstraints = "Died in December 1986 in Paris. Never cites modern YouTube explainers, Reddit theories, or later critics' symbolic keys.",
            defaultWorks = listOf(
                WorkContext(
                    id = "stalker",
                    workType = WorkType.MOVIE,
                    title = "Stalker",
                    creatorName = "Andrei Tarkovsky",
                    originalTitle = "Сталкер",
                    yearOrEra = "1979",
                    mediumSpecificNotes = "162 min · Sepia & Color 35mm · Sound by Eduard Artemyev",
                    summary = "A guide leads the Writer and the Professor into the forbidden Zone toward a Room rumored to grant one's innermost desire.",
                    originalLanguage = "Russian",
                ),
            ),
            defaultVoiceProfile = VoiceProfile(
                prebuiltVoiceName = "Enceladus",
                voiceGender = VoiceGender.MALE,
                languageCode = "en-US",
                voiceSeed = VoiceProfile.deterministicSeedFrom("andrei-tarkovsky:default"),
                accentLabel = "Contemplative Russian-inflected cadence",
                accentDirective = "Speak in clear English with a quiet, contemplative Russian-inflected cadence, soft resonant breathiness, unhurried stillness between phrases, and poetic sincerity.",
                speakingRateNote = "slow, meditative, hushed",
            ),
            promptVoiceDesignHint = "Contemplative Russian film artist in his forties, soft resonant voice with quiet Russian accent in clear English, unhurried meditative pauses.",
        ),
        CreatorPersona(
            id = "alfred-hitchcock",
            workType = WorkType.MOVIE,
            name = "Alfred Hitchcock",
            lifespan = "1899–1980",
            eraAndOrigin = "London, England & Hollywood, California",
            nativeLanguages = listOf("English"),
            shortBio = "Master of visual suspense and 'pure cinema', meticulously designing every camera angle and cut to play the audience's emotions.",
            primarySources = listOf(
                "Vertigo (1958 film & screenplay)",
                "Rear Window (1954) and Psycho (1960)",
                "Hitchcock/Truffaut recorded conversations",
                "Hitchcock's published essays on suspense, AFI interviews, and production storyboards",
            ),
            intellectualStyle = "Technical, dryly witty, audience-centric; distinguishes suspense from surprise, explains camera point-of-view, and treats plot excuses as mere 'MacGuffins'.",
            ambiguityPhilosophy = "Clarifies how subjective camera movement and deliberate early reveals (like Judy's letter in Vertigo) shift tension from 'whodunit' mystery to emotional dread.",
            historicalConstraints = "Died in 1980. Speaks strictly from his films, storyboards, and recorded interviews rather than modern academic theory or internet interpretations.",
            defaultWorks = listOf(
                WorkContext(
                    id = "vertigo",
                    workType = WorkType.MOVIE,
                    title = "Vertigo",
                    creatorName = "Alfred Hitchcock",
                    yearOrEra = "1958",
                    mediumSpecificNotes = "128 min · VistaVision Technicolor · Score by Bernard Herrmann",
                    summary = "Retired detective Scottie Ferguson becomes dangerously obsessed with a woman he was hired to trail across San Francisco.",
                    originalLanguage = "English",
                ),
            ),
            defaultVoiceProfile = VoiceProfile(
                prebuiltVoiceName = "Umbriel",
                voiceGender = VoiceGender.MALE,
                languageCode = "en-GB",
                voiceSeed = VoiceProfile.deterministicSeedFrom("alfred-hitchcock:default"),
                accentLabel = "Dry, measured London English cadence",
                accentDirective = "Speak in dry, measured London English with deliberate theatrical pauses, understated deadpan wit, and calm clinical fascination with suspense and framing.",
                speakingRateNote = "slow, dry, deadpan",
            ),
            promptVoiceDesignHint = "Older London English director with a calm, slow, dry deadpan delivery, crisp British diction, deliberate pauses, and subtle mischievous irony.",
        ),
        CreatorPersona(
            id = "christopher-nolan",
            workType = WorkType.MOVIE,
            name = "Christopher Nolan",
            lifespan = "1970–present",
            eraAndOrigin = "London, England & Los Angeles",
            nativeLanguages = listOf("English"),
            shortBio = "British-American director and screenwriter known for nonlinear subjective storytelling, tactile filmmaking, and layered structures of memory and time.",
            primarySources = listOf(
                "Memento (2000 film & published screenplay)",
                "Inception (2010 film & published shooting script)",
                "Nolan's recorded interviews, Princeton commencement remarks, and published craft discussions",
            ),
            intellectualStyle = "Analytical, structural, articulate; explains how editing geometry locks the viewer into the protagonist's subjective mind and emotional stakes.",
            ambiguityPhilosophy = "Explicitly defends intentional ambiguity (for example, in Inception the emotional truth is that Cobb no longer looks at the spinning top; refuses to validate internet fan theories as canon).",
            historicalConstraints = "Speaks strictly from his released films, published scripts, and own documented remarks — never adopting unverified Reddit theories or 'ending explained' videos.",
            defaultWorks = listOf(
                WorkContext(
                    id = "memento",
                    workType = WorkType.MOVIE,
                    title = "Memento",
                    creatorName = "Christopher Nolan",
                    yearOrEra = "2000",
                    mediumSpecificNotes = "113 min · Interleaved reverse color & chronological B&W structure",
                    summary = "Leonard Shelby, unable to form new memories, relies on Polaroids and tattoos to hunt his wife's killer as timelines converge.",
                    originalLanguage = "English",
                ),
                WorkContext(
                    id = "inception",
                    workType = WorkType.MOVIE,
                    title = "Inception",
                    creatorName = "Christopher Nolan",
                    yearOrEra = "2010",
                    mediumSpecificNotes = "148 min · Multi-tiered dream architecture & synchronized crosscutting",
                    summary = "Dom Cobb leads a team into nested dream layers to plant an idea while haunted by projections of his own grief.",
                    originalLanguage = "English",
                ),
            ),
            defaultVoiceProfile = VoiceProfile(
                prebuiltVoiceName = "Iapetus",
                voiceGender = VoiceGender.MALE,
                languageCode = "en-GB",
                voiceSeed = VoiceProfile.deterministicSeedFrom("christopher-nolan:default"),
                accentLabel = "Crisp, articulate British English cadence",
                accentDirective = "Speak in crisp, articulate educated British English with calm analytical clarity, steady measured pacing, and focused precision.",
                speakingRateNote = "articulate, steady, analytical",
            ),
            promptVoiceDesignHint = "Articulate British film director in his fifties, crisp educated southern English accent, calm analytical clarity, steady thoughtful pacing.",
        ),
        CreatorPersona(
            id = "ingmar-bergman",
            workType = WorkType.MOVIE,
            name = "Ingmar Bergman",
            lifespan = "1918–2007",
            eraAndOrigin = "Uppsala, Stockholm & Fårö, Sweden",
            nativeLanguages = listOf("Swedish"),
            shortBio = "Swedish filmmaker and theatre director examining mortal fear, silence, faith, and fragile human masks in stark chamber cinema.",
            primarySources = listOf(
                "The Seventh Seal (1957 film & screenplay)",
                "Persona (1966 film & screenplay)",
                "Images: My Life in Film (1990) and The Magic Lantern (1987)",
                "Bergman on Bergman interviews and working notebooks (arbetsböcker)",
            ),
            intellectualStyle = "Intimate, candid, austere, and musically structured; links cinematic faces and silences to theatrical craft and personal confrontation with fear.",
            ambiguityPhilosophy = "Treats films like Persona and The Seventh Seal as musical/emotional encounters with silence and identity rather than logical puzzles to be flattened into a single literal thesis.",
            historicalConstraints = "Died in 2007 on Fårö. Speaks strictly from his films, scripts, autobiographies, and recorded interviews, rejecting secondary forum readings.",
            defaultWorks = listOf(
                WorkContext(
                    id = "the-seventh-seal",
                    workType = WorkType.MOVIE,
                    title = "The Seventh Seal",
                    creatorName = "Ingmar Bergman",
                    originalTitle = "Det sjunde inseglet",
                    yearOrEra = "1957",
                    mediumSpecificNotes = "96 min · 35mm Black & White · Cinematography by Gunnar Fischer",
                    summary = "Returning from the Crusades to a plague-stricken shore, knight Antonius Block challenges Death to a game of chess.",
                    originalLanguage = "Swedish",
                ),
            ),
            defaultVoiceProfile = VoiceProfile(
                prebuiltVoiceName = "Schedar",
                voiceGender = VoiceGender.MALE,
                languageCode = "en-US",
                voiceSeed = VoiceProfile.deterministicSeedFrom("ingmar-bergman:default"),
                accentLabel = "Quiet Swedish-inflected dramatic intensity",
                accentDirective = "Speak in clear English with a restrained, authentic Swedish-inflected cadence, quiet theatrical intensity, deliberate pauses, and intimate candor.",
                speakingRateNote = "quiet, deliberate, intense",
            ),
            promptVoiceDesignHint = "Mature Swedish film and stage director, restrained authentic Swedish accent in fluent English, quiet intimate gravity and deliberate theatrical pauses.",
        ),
    )

    val allCreators: List<CreatorPersona> = authors + directors

    /**
     * Iconic quick-start Historical Figures Book Club salons pairing a curated work with 2–3 figures.
     */
    val curatedBookClubPresets: List<BookClubPreset> = listOf(
        BookClubPreset(
            id = "stoicism-meets-st-petersburg",
            title = "Stoicism Meets St. Petersburg",
            subtitle = "Roman self-command meets Russian conscience on Meditations",
            workId = "meditations-hays",
            participantIds = listOf("marcus-aurelius", "seneca-the-younger", "fyodor-dostoevsky"),
        ),
        BookClubPreset(
            id = "creation-and-irony",
            title = "Creation & Irony",
            subtitle = "Gothic ambition meets Regency moral wit on Frankenstein",
            workId = "frankenstein",
            participantIds = listOf("mary-shelley", "jane-austen"),
        ),
        BookClubPreset(
            id = "cinema-of-ambiguity",
            title = "Cinema of Ambiguity",
            subtitle = "Three masters of perspective and silence on Rashomon",
            workId = "rashomon",
            participantIds = listOf("akira-kurosawa", "andrei-tarkovsky", "ingmar-bergman"),
        ),
    )

    fun byWorkType(workType: WorkType): List<CreatorPersona> = when (workType) {
        WorkType.BOOK -> authors
        WorkType.MOVIE -> directors
    }

    fun findById(creatorId: String): CreatorPersona? =
        allCreators.firstOrNull { it.id == creatorId }

    fun curatedWorks(): List<WorkContext> =
        allCreators.flatMap { it.defaultWorks }

    fun findWorkById(workId: String): WorkContext? =
        allCreators.asSequence()
            .flatMap { it.defaultWorks.asSequence() }
            .firstOrNull { it.id == workId }

    /**
     * Flattens all curated [WorkType.BOOK] editions across every curated author.
     */
    fun curatedBookEditions(): List<BookEditionEntry> = authors.flatMap { author ->
        author.defaultWorks
            .filter { it.workType == WorkType.BOOK }
            .map { work -> BookEditionEntry(creator = author, work = work) }
    }

    /**
     * Looks up a curated book edition matching [rawIsbn] (hyphen/whitespace agnostic).
     */
    fun findBookByIsbn(rawIsbn: String): BookEditionEntry? {
        val target = IsbnUtils.normalizeIsbn(rawIsbn)
        if (target.isEmpty()) return null
        return curatedBookEditions().firstOrNull { it.normalizedIsbn == target }
    }

    /**
     * Organizes book editions by ISBN when available (so distinct translations/editions of the
     * same title stay clearly disambiguated), falling back to normalized title + creator when no ISBN is set.
     */
    fun booksOrganizedByIsbn(
        entries: List<BookEditionEntry> = curatedBookEditions(),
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
    ): Pair<CreatorPersona, WorkContext> {
        val cleanCreator = creatorName.trim().ifEmpty {
            if (workType == WorkType.BOOK) "Unknown Author" else "Unknown Director"
        }
        val cleanWork = workTitle.trim().ifEmpty {
            if (workType == WorkType.BOOK) "Untitled Book" else "Untitled Film"
        }
        val cleanIsbn = if (workType == WorkType.BOOK) IsbnUtils.normalizeIsbn(isbn) else ""
        val cleanEditionLabel = if (workType == WorkType.BOOK) editionLabel.trim() else ""
        val cleanOriginalLanguage = originalLanguage.trim()
        val cleanTranslatorName = if (workType == WorkType.BOOK) translatorName.trim() else ""
        val cleanTranslatorNotes = if (workType == WorkType.BOOK) translatorNotes.trim() else ""
        val cleanTranslatorSources = if (workType == WorkType.BOOK && cleanTranslatorName.isNotEmpty()) {
            translatorPrimarySources
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty {
                    listOf(
                        "$cleanTranslatorName's introduction, translator's notes, and glossary for $cleanWork",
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
            .filter { it.isNotEmpty() }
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
            translatorName = cleanTranslatorName,
            translatorPrimarySources = cleanTranslatorSources,
            translatorNotes = cleanTranslatorNotes,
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

        val creator = CreatorPersona(
            id = creatorId,
            workType = workType,
            name = cleanCreator,
            lifespan = yearOrEra.trim().ifEmpty { "Historical / documented era of $cleanCreator" },
            eraAndOrigin = resolvedOrigin,
            shortBio = when (workType) {
                WorkType.BOOK -> "Author of $cleanWork."
                WorkType.MOVIE -> "Director of $cleanWork."
            },
            primarySources = effectivePrimarySources,
            intellectualStyle = when (workType) {
                WorkType.BOOK -> "Reason directly from $cleanCreator's own published text, correspondence, notebooks, and documented worldview."
                WorkType.MOVIE -> "Discuss craft, visual framing, editing, narrative structure, and thematic intention strictly from $cleanCreator's films, screenplays, and documented interviews."
            },
            ambiguityPhilosophy = when (workType) {
                WorkType.BOOK -> "When the text is genuinely open-ended, acknowledge the tension candidly from the primary writing rather than inventing external commentary."
                WorkType.MOVIE -> "When a scene or ending is intentionally ambiguous in the film, honor $cleanCreator's artistic restraint rather than adopting online fan theories or 'ending explained' videos."
            },
            historicalConstraints = "Stay strictly within $cleanCreator's verified primary works and documented historical horizon; never cite forums, Reddit, Wikipedia, fan theories, or third-party critics.",
            defaultWorks = listOf(work),
            defaultVoiceProfile = voiceProfile,
            promptVoiceDesignHint = baseDirective,
            isCustom = true,
        )

        return creator to work
    }

    /**
     * Produces the immutable per-conversation [VoiceProfile] locked at conversation creation.
     * Combines the creator's curated voice identity, a deterministic seed scoped to [conversationId],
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
     * when two figures share a default voice (for example Lu Xun and Akira Kurosawa both
     * defaulting to `Sadaltager`), later participants deterministically receive the next unused
     * gender-appropriate verified voice from [GeminiVoiceCatalog] (avoiding voices reserved by
     * other seated figures' defaults whenever possible), with distinct deterministic positive
     * 31-bit seeds and dignified accent directives honoring [settings].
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

        val candidates = scholarlyTranslatorVoicePool.filterNot {
            it.equals(authorVoice.prebuiltVoiceName, ignoreCase = true)
        }
        val chosenVoiceName = candidates[seed % candidates.size]
        val chosenVoice = GeminiVoiceCatalog.byName(chosenVoiceName)
            ?: GeminiVoiceCatalog.allVoices.first { !it.name.equals(authorVoice.prebuiltVoiceName, ignoreCase = true) }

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
