package com.frgorp.memories.data.isbn

import com.frgorp.memories.model.IsbnBookMetadata
import com.frgorp.memories.model.VoiceGender
import com.frgorp.memories.model.WorkType
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.file.Files
import java.util.concurrent.TimeUnit

class HttpIsbnLookupServiceTest {

    private lateinit var openLibraryServer: MockWebServer
    private lateinit var googleBooksServer: MockWebServer
    private lateinit var wikidataServer: MockWebServer
    private lateinit var wikipediaServer: MockWebServer

    @Before
    fun setUp() {
        openLibraryServer = MockWebServer().apply { start() }
        googleBooksServer = MockWebServer().apply { start() }
        wikidataServer = MockWebServer().apply { start() }
        wikipediaServer = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        runCatching { openLibraryServer.shutdown() }
        runCatching { googleBooksServer.shutdown() }
        runCatching { wikidataServer.shutdown() }
        runCatching { wikipediaServer.shutdown() }
    }

    private fun createService(
        openLibraryBaseUrl: String = openLibraryServer.url("/").toString(),
        googleBooksBaseUrl: String = googleBooksServer.url("/").toString(),
        wikidataBaseUrl: String = wikidataServer.url("/").toString(),
        wikipediaBaseUrl: String = wikipediaServer.url("/").toString(),
    ): HttpIsbnLookupService = HttpIsbnLookupService(
        httpClient = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .build(),
        openLibraryBaseUrl = openLibraryBaseUrl,
        googleBooksBaseUrl = googleBooksBaseUrl,
        wikidataBaseUrl = wikidataBaseUrl,
        wikipediaBaseUrl = wikipediaBaseUrl,
    )

    @Test
    fun resolvesOpenLibraryEditionWithAuthorTranslatorAndOriginalLanguage() = runTest {
        openLibraryServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/isbn/9780812968255.json" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """
                        {
                          "title": "Meditations",
                          "subtitle": "A New Translation, With An Introduction, By Gregory Hays",
                          "authors": [{"key": "/authors/OL133986A"}],
                          "publishers": ["Modern Library"],
                          "publish_date": "May 6, 2003",
                          "contributors": [
                            {"name": "Gregory Hays", "role": "Translator"},
                            {"name": "Gregory Hays", "role": "Introduction"}
                          ],
                          "translated_from": [{"key": "/languages/grc"}],
                          "languages": [{"key": "/languages/eng"}]
                        }
                        """.trimIndent(),
                    )
                "/authors/OL133986A.json" -> MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"name": "Marcus Aurelius"}""")
                else -> MockResponse().setResponseCode(404)
            }
        }

        val service = createService()
        val result = service.lookupByIsbn("978-0-8129-6825-5")

        assertTrue(result.isSuccess)
        val metadata: IsbnBookMetadata? = result.getOrThrow()
        assertNotNull(metadata)
        assertEquals("9780812968255", metadata!!.isbn)
        assertEquals("Meditations", metadata.title)
        assertEquals(listOf("Marcus Aurelius"), metadata.authors)
        assertEquals("Modern Library", metadata.publisher)
        assertEquals("2003", metadata.publishedYear)
        assertEquals("Modern Library 2003", metadata.editionLabel)
        assertEquals("Ancient Greek", metadata.originalLanguage)
        assertEquals("Gregory Hays", metadata.translatorName)
        assertEquals(HttpIsbnLookupService.SOURCE_OPEN_LIBRARY, metadata.sourceLabel)
        assertEquals(0, googleBooksServer.requestCount)
    }

    @Test
    fun resolvesOpenLibraryRedirectWorkAuthorsAndMultipleTranslatorsWithoutMislabelingLanguage() = runTest {
        openLibraryServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/isbn/9780374528379.json" -> MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", "/books/OL7353617M.json")
                "/books/OL7353617M.json" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """
                        {
                          "title": "The Brothers Karamazov",
                          "works": [{"key": "/works/OL166894W"}],
                          "publishers": ["Farrar, Straus and Giroux"],
                          "publish_date": "2002",
                          "edition_name": "FSG Classics",
                          "contributions": [
                            "Richard Pevear (Translator)",
                            "Larissa Volokhonsky (Translator)"
                          ],
                          "languages": [{"key": "/languages/eng"}]
                        }
                        """.trimIndent(),
                    )
                "/works/OL166894W.json" -> MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"authors": [{"author": {"key": "/authors/OL22242A"}}]}""")
                "/authors/OL22242A.json" -> MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"name": "Fyodor Dostoevsky"}""")
                else -> MockResponse().setResponseCode(404)
            }
        }

        val result = createService().lookupByIsbn("9780374528379")
        val metadata = result.getOrThrow()

        assertNotNull(metadata)
        assertEquals("The Brothers Karamazov", metadata!!.title)
        assertEquals(listOf("Fyodor Dostoevsky"), metadata.authors)
        assertEquals("FSG Classics", metadata.editionLabel)
        assertEquals("Richard Pevear & Larissa Volokhonsky", metadata.translatorName)
        // Because translators are present and `translated_from` is absent, do not falsely set "English"
        assertEquals("", metadata.originalLanguage)
        assertEquals(HttpIsbnLookupService.SOURCE_OPEN_LIBRARY, metadata.sourceLabel)
    }

    @Test
    fun mapsEditionLanguageForNonTranslatedOpenLibraryBookAndUsesByStatementFallback() = runTest {
        openLibraryServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/isbn/0141439513.json" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """
                        {
                          "title": "Pride and Prejudice",
                          "authors": [{"key": "/authors/OL21594A"}],
                          "by_statement": "by Jane Austen",
                          "publishers": ["Penguin Classics"],
                          "publish_date": "2003",
                          "languages": [{"key": "/languages/eng"}]
                        }
                        """.trimIndent(),
                    )
                "/authors/OL21594A.json" -> MockResponse().setResponseCode(404)
                else -> MockResponse().setResponseCode(404)
            }
        }

        val result = createService().lookupByIsbn("ISBN-10: 0-14-143951-3")
        val metadata = result.getOrThrow()

        assertNotNull(metadata)
        assertEquals("0141439513", metadata!!.isbn)
        assertEquals("Pride and Prejudice", metadata.title)
        assertEquals(listOf("Jane Austen"), metadata.authors)
        assertEquals("English", metadata.originalLanguage)
        assertEquals("", metadata.translatorName)
    }

    @Test
    fun fallsBackToGoogleBooksWhenOpenLibraryReturns404() = runTest {
        openLibraryServer.enqueue(MockResponse().setResponseCode(404))
        googleBooksServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "totalItems": 2,
                      "items": [
                        {
                          "volumeInfo": {
                            "title": "Other Book",
                            "authors": ["Someone Else"],
                            "industryIdentifiers": [
                              {"type": "ISBN_13", "identifier": "9780000000000"}
                            ]
                          }
                        },
                        {
                          "volumeInfo": {
                            "title": "Frankenstein",
                            "authors": ["Mary Shelley"],
                            "publisher": "Penguin Classics",
                            "publishedDate": "2003-04-29",
                            "language": "en",
                            "industryIdentifiers": [
                              {"type": "ISBN_13", "identifier": "9780141439471"}
                            ]
                          }
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
        )

        val result = createService().lookupByIsbn("9780141439471")
        val metadata = result.getOrThrow()

        assertNotNull(metadata)
        assertEquals("9780141439471", metadata!!.isbn)
        assertEquals("Frankenstein", metadata.title)
        assertEquals(listOf("Mary Shelley"), metadata.authors)
        assertEquals("Penguin Classics", metadata.publisher)
        assertEquals("2003", metadata.publishedYear)
        assertEquals("Penguin Classics 2003", metadata.editionLabel)
        assertEquals("English", metadata.originalLanguage)
        assertEquals(HttpIsbnLookupService.SOURCE_GOOGLE_BOOKS, metadata.sourceLabel)

        val recorded = googleBooksServer.takeRequest()
        assertEquals("/books/v1/volumes?q=isbn:9780141439471", recorded.path)
    }

    @Test
    fun fallsBackToGoogleBooksWhenOpenLibraryIsOfflineOrErrors() = runTest {
        openLibraryServer.shutdown()
        googleBooksServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "totalItems": 1,
                      "items": [
                        {
                          "volumeInfo": {
                            "title": "Meditations",
                            "subtitle": "Translated by Robin Hard",
                            "authors": ["Marcus Aurelius"],
                            "publisher": "Oxford University Press",
                            "publishedDate": "2011",
                            "language": "en"
                          }
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
        )

        val result = createService().lookupByIsbn("9780199573202")
        val metadata = result.getOrThrow()

        assertNotNull(metadata)
        assertEquals("Meditations", metadata!!.title)
        assertEquals(listOf("Marcus Aurelius"), metadata.authors)
        assertEquals("Robin Hard", metadata.translatorName)
        assertEquals("", metadata.originalLanguage)
        assertEquals(HttpIsbnLookupService.SOURCE_GOOGLE_BOOKS, metadata.sourceLabel)
    }

    @Test
    fun returnsSuccessNullGracefullyWhenNotFoundOrBothServicesOffline() = runTest {
        openLibraryServer.enqueue(MockResponse().setResponseCode(404))
        googleBooksServer.enqueue(MockResponse().setResponseCode(200).setBody("""{"totalItems": 0}"""))

        val notFound = createService().lookupByIsbn("9780812968255")
        assertTrue(notFound.isSuccess)
        assertNull(notFound.getOrThrow())

        // Both unreachable / offline
        openLibraryServer.shutdown()
        googleBooksServer.shutdown()
        val offline = createService().lookupByIsbn("9780812968255")
        assertTrue(offline.isSuccess)
        assertNull(offline.getOrThrow())
    }

    @Test
    fun skipsNetworkCallsAndReturnsNullForInvalidOrNonBookBarcodes() = runTest {
        val service = createService()

        val retail = service.lookupByIsbn("4006381333931")
        val blank = service.lookupByIsbn("   ")
        val badCheck = service.lookupByIsbn("9780812968254")

        assertTrue(retail.isSuccess)
        assertNull(retail.getOrThrow())
        assertTrue(blank.isSuccess)
        assertNull(blank.getOrThrow())
        assertTrue(badCheck.isSuccess)
        assertNull(badCheck.getOrThrow())

        assertEquals(0, openLibraryServer.requestCount)
        assertEquals(0, googleBooksServer.requestCount)
    }

    @Test
    fun searchWorksBooksQueriesOpenLibraryAndFallsBackToGoogleBooks() = runTest {
        openLibraryServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "docs": [
                        {
                          "title": "Invisible Cities",
                          "author_name": ["Italo Calvino"],
                          "first_publish_year": 1972,
                          "isbn": ["9780156453806"],
                          "language": ["ita"],
                          "publisher": ["Harcourt Brace"]
                        },
                        {
                          "title": "Invisible Cities",
                          "author_name": ["Italo Calvino"],
                          "first_publish_year": 1974
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
        )

        val results = createService().searchWorks("Invisible Cities", WorkType.BOOK).getOrThrow()
        assertEquals(1, results.size)
        val first = results.single()
        assertEquals("Invisible Cities", first.title)
        assertEquals("Italo Calvino", first.creatorName)
        assertEquals("1972", first.yearOrEra)
        assertEquals("9780156453806", first.isbn)
        assertEquals("Italian", first.originalLanguage)
        assertEquals(HttpIsbnLookupService.SOURCE_OPEN_LIBRARY, first.sourceLabel)

        // Fallback to Google Books when Open Library returns empty docs
        openLibraryServer.enqueue(MockResponse().setResponseCode(200).setBody("""{"docs": []}"""))
        googleBooksServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "items": [
                        {
                          "volumeInfo": {
                            "title": "The Odyssey",
                            "subtitle": "Translated by Emily Wilson",
                            "authors": ["Homer"],
                            "publisher": "W. W. Norton",
                            "publishedDate": "2018",
                            "industryIdentifiers": [
                              {"type": "ISBN_13", "identifier": "9780393356250"}
                            ]
                          }
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
        )

        val fallback = createService().searchWorks("The Odyssey", WorkType.BOOK).getOrThrow()
        assertEquals(1, fallback.size)
        assertEquals("The Odyssey", fallback.single().title)
        assertEquals("Homer", fallback.single().creatorName)
        assertEquals("Emily Wilson", fallback.single().translatorName)
        assertEquals("9780393356250", fallback.single().isbn)
        assertEquals(HttpIsbnLookupService.SOURCE_GOOGLE_BOOKS, fallback.single().sourceLabel)
    }

    @Test
    fun searchWorksMoviesQueriesWikidataAndResolvesDirectorYearOriginLanguageAndPrimarySources() = runTest {
        wikidataServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.contains("action=wbsearchentities") -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "search": [
                                {
                                  "id": "Q135465",
                                  "label": "Rashomon",
                                  "description": "1950 film directed by Akira Kurosawa"
                                },
                                {
                                  "id": "Q1076912",
                                  "label": "Rashomon",
                                  "description": "short story by Ryunosuke Akutagawa"
                                }
                              ]
                            }
                            """.trimIndent(),
                        )
                    path.contains("action=query") -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""{"query":{"search":[]}}""")
                    path.contains("ids=Q135465") && path.contains("claims") -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "entities": {
                                "Q135465": {
                                  "labels": {"en": {"value": "Rashomon"}},
                                  "descriptions": {"en": {"value": "1950 film directed by Akira Kurosawa"}},
                                  "sitelinks": {"enwiki": {"title": "Rashomon"}},
                                  "claims": {
                                    "P57": [{"mainsnak": {"datavalue": {"value": {"id": "Q8006"}}}}],
                                    "P495": [{"mainsnak": {"datavalue": {"value": {"id": "Q17"}}}}],
                                    "P364": [{"mainsnak": {"datavalue": {"value": {"id": "Q5287"}}}}],
                                    "P577": [{"mainsnak": {"datavalue": {"value": {"time": "+1950-08-25T00:00:00Z"}}}}]
                                  }
                                }
                              }
                            }
                            """.trimIndent(),
                        )
                    path.contains("action=wbgetentities") && path.contains("props=labels") -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "entities": {
                                "Q8006": {"labels": {"en": {"value": "Akira Kurosawa"}}},
                                "Q17": {"labels": {"en": {"value": "Japan"}}},
                                "Q5287": {"labels": {"en": {"value": "Japanese"}}}
                              }
                            }
                            """.trimIndent(),
                        )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        wikipediaServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "title": "Rashomon",
                      "thumbnail": {
                        "source": "https://upload.wikimedia.org/wikipedia/commons/rashomon_poster.jpg"
                      }
                    }
                    """.trimIndent(),
                ),
        )

        val movies = createService().searchWorks("Rashomon", WorkType.MOVIE).getOrThrow()
        assertEquals(1, movies.size)
        val rashomon = movies.single()
        assertEquals(WorkType.MOVIE, rashomon.workType)
        assertEquals("Rashomon", rashomon.title)
        assertEquals("Akira Kurosawa", rashomon.creatorName)
        assertEquals("1950", rashomon.yearOrEra)
        assertEquals("Japan", rashomon.eraAndOrigin)
        assertEquals("Japanese", rashomon.originalLanguage)
        assertEquals(
            "https://upload.wikimedia.org/wikipedia/commons/rashomon_poster.jpg",
            rashomon.coverImageUrl,
        )
        assertTrue(rashomon.primarySources.any { it.contains("Rashomon (1950)") })
        assertTrue(rashomon.primarySources.any { it.contains("Akira Kurosawa") })
        assertEquals(HttpIsbnLookupService.SOURCE_WIKIDATA, rashomon.sourceLabel)

        // Single-character query skips network
        val countBefore = wikidataServer.requestCount
        val tooShort = createService().searchWorks("R", WorkType.MOVIE).getOrThrow()
        assertTrue(tooShort.isEmpty())
        assertEquals(countBefore, wikidataServer.requestCount)

        // Offline degrades to empty list without failing
        wikidataServer.shutdown()
        val offline = createService().searchWorks("Stalker", WorkType.MOVIE)
        assertTrue(offline.isSuccess)
        assertTrue(offline.getOrThrow().isEmpty())
    }

    @Test
    fun coverImageLoaderFetchesCachesAndReturnsNullGracefullyOnFailure() = runTest {
        val tempDir = Files.createTempDirectory("memories-cover-test").toFile()
        try {
            val samplePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4)
            openLibraryServer.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "image/png")
                    .setBody(Buffer().write(samplePng)),
            )
            openLibraryServer.enqueue(MockResponse().setResponseCode(404))

            val loader = HttpCoverImageLoader(
                cacheDir = tempDir,
                httpClient = OkHttpClient.Builder().build(),
            )

            val okUrl = openLibraryServer.url("/cover.png").toString()
            val first = loader.loadCoverBytes(okUrl)
            assertArrayEquals(samplePng, first)
            assertEquals(1, openLibraryServer.requestCount)

            // Cached in memory (and on disk) -> zero extra HTTP calls
            val second = loader.loadCoverBytes(okUrl)
            assertArrayEquals(samplePng, second)
            assertEquals(1, openLibraryServer.requestCount)

            // 404 returns null cleanly and caches miss for the session
            val missUrl = openLibraryServer.url("/missing.jpg").toString()
            assertNull(loader.loadCoverBytes(missUrl))
            assertNull(loader.loadCoverBytes(missUrl))
            assertEquals(2, openLibraryServer.requestCount)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun researchCreatorResolvesFemaleGenderLifespanOriginNotableWorksAndCaches() = runTest {
        wikidataServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.contains("action=wbsearchentities") && path.contains("Jane") -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "search": [
                                {"id": "Q99999", "label": "Jane Austen", "description": "2007 biographical film by Julian Jarrold"},
                                {"id": "Q36322", "label": "Jane Austen", "description": "English novelist"}
                              ]
                            }
                            """.trimIndent(),
                        )

                    path.contains("action=wbgetentities") && path.contains("Q36322") -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "entities": {
                                "Q36322": {
                                  "labels": {"en": {"value": "Jane Austen"}},
                                  "descriptions": {"en": {"value": "English novelist"}},
                                  "claims": {
                                    "P31": [{"mainsnak": {"datavalue": {"value": {"id": "Q5"}}}}],
                                    "P21": [{"mainsnak": {"datavalue": {"value": {"id": "Q6581072"}}}}],
                                    "P569": [{"mainsnak": {"datavalue": {"value": {"time": "+1775-12-16T00:00:00Z"}}}}],
                                    "P570": [{"mainsnak": {"datavalue": {"value": {"time": "+1817-07-18T00:00:00Z"}}}}],
                                    "P27": [{"mainsnak": {"datavalue": {"value": {"id": "Q145"}}}}],
                                    "P19": [{"mainsnak": {"datavalue": {"value": {"id": "Q211867"}}}}],
                                    "P103": [{"mainsnak": {"datavalue": {"value": {"id": "Q1860"}}}}],
                                    "P800": [
                                      {"mainsnak": {"datavalue": {"value": {"id": "Q170583"}}}},
                                      {"mainsnak": {"datavalue": {"value": {"id": "Q211740"}}}}
                                    ]
                                  }
                                }
                              }
                            }
                            """.trimIndent(),
                        )

                    path.contains("action=wbgetentities") && path.contains("Q145") -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "entities": {
                                "Q145": {"labels": {"en": {"value": "United Kingdom"}}},
                                "Q211867": {"labels": {"en": {"value": "Steventon"}}},
                                "Q1860": {"labels": {"en": {"value": "English"}}},
                                "Q170583": {"labels": {"en": {"value": "Pride and Prejudice"}}},
                                "Q211740": {"labels": {"en": {"value": "Persuasion"}}}
                              }
                            }
                            """.trimIndent(),
                        )

                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val service = createService()
        val first = service.researchCreator("Jane Austen", WorkType.BOOK).getOrThrow()
        assertNotNull(first)
        assertEquals("Jane Austen", first?.name)
        assertEquals(VoiceGender.FEMALE, first?.voiceGender)
        assertEquals("1775–1817", first?.lifespan)
        assertEquals("Steventon, United Kingdom (1775–1817)", first?.eraAndOrigin)
        assertEquals("English", first?.nativeLanguage)
        assertTrue(first!!.shortBio.contains("English novelist"))
        assertTrue(first.primarySources.contains("Pride and Prejudice"))
        assertTrue(first.primarySources.contains("Persuasion"))
        assertTrue(first.accentHint.contains("Steventon"))

        // Second lookup hits in-memory cache with zero additional HTTP requests
        val reqCount = wikidataServer.requestCount
        val cached = service.researchCreator("Jane Austen", WorkType.BOOK).getOrThrow()
        assertEquals(first, cached)
        assertEquals(reqCount, wikidataServer.requestCount)
    }

    @Test
    fun researchCreatorHandlesBceDatesAndOfflineGracefully() = runTest {
        wikidataServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.contains("action=wbsearchentities") && path.contains("Plato") -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""{"search":[{"id":"Q859","label":"Plato","description":"ancient Greek philosopher"}]}""")
                    path.contains("action=wbgetentities") && path.contains("Q859") -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "entities": {
                                "Q859": {
                                  "labels": {"en": {"value": "Plato"}},
                                  "descriptions": {"en": {"value": "ancient Greek philosopher"}},
                                  "claims": {
                                    "P31": [{"mainsnak": {"datavalue": {"value": {"id": "Q5"}}}}],
                                    "P21": [{"mainsnak": {"datavalue": {"value": {"id": "Q6581097"}}}}],
                                    "P569": [{"mainsnak": {"datavalue": {"value": {"time": "-0427-00-00T00:00:00Z"}}}}],
                                    "P570": [{"mainsnak": {"datavalue": {"value": {"time": "-0347-00-00T00:00:00Z"}}}}]
                                  }
                                }
                              }
                            }
                            """.trimIndent(),
                        )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val service = createService()
        val plato = service.researchCreator("Plato", WorkType.BOOK).getOrThrow()
        assertNotNull(plato)
        assertEquals(VoiceGender.MALE, plato?.voiceGender)
        assertEquals("427 BCE–347 BCE", plato?.lifespan)

        wikidataServer.shutdown()
        val offline = service.researchCreator("Virginia Woolf", WorkType.BOOK)
        assertTrue(offline.isSuccess)
        assertNull(offline.getOrThrow())
    }

    @Test
    fun openLibraryAndGoogleBooksSplitCommaSeparatedAuthorsAndExtractForewordAuthor() = runTest {
        openLibraryServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.contains("/isbn/9780140449150.json") -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "title": "The Prince",
                              "by_statement": "Niccolò Machiavelli ; translated by George Bull ; with an introduction by Anthony Grafton",
                              "publishers": ["Penguin Classics"],
                              "publish_date": "2003",
                              "authors": [{"key": "/authors/OL1A"}],
                              "contributors": [
                                {"name": "George Bull", "role": "Translator"},
                                {"name": "Anthony Grafton", "role": "Introduction"}
                              ]
                            }
                            """.trimIndent(),
                        )
                    path.contains("/authors/OL1A.json") -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""{"name": "Niccolò Machiavelli, George Bull, Anthony Grafton"}""")
                    path.contains("/search.json") -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "docs": [
                                {
                                  "title": "Good Omens",
                                  "author_name": ["Neil Gaiman, Terry Pratchett"],
                                  "first_publish_year": 1990
                                }
                              ]
                            }
                            """.trimIndent(),
                        )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val service = createService()
        val prince = service.lookupByIsbn("9780140449150").getOrThrow()
        assertNotNull(prince)
        assertEquals(listOf("Niccolò Machiavelli"), prince!!.authors)
        assertEquals("George Bull", prince.translatorName)
        assertEquals("Anthony Grafton", prince.forewordAuthorName)
        assertEquals("Introduction", prince.forewordRoleLabel)

        val searchResults = service.searchWorks("Good Omens", WorkType.BOOK).getOrThrow()
        assertEquals(1, searchResults.size)
        assertEquals("Neil Gaiman", searchResults.single().creatorName)
        assertEquals(listOf("Terry Pratchett"), searchResults.single().coAuthorNames)
    }

    @Test
    fun searchHistoricalFiguresReturnsResearchedPeopleWithGenderPersonalityAccentAndSources() = runTest {
        wikidataServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.contains("action=wbsearchentities") -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "search": [
                                {"id": "Q60025", "label": "Hannah Arendt", "description": "German-American political theorist and philosopher"},
                                {"id": "Q77777", "label": "Hannah Arendt", "description": "2012 biographical film"}
                              ]
                            }
                            """.trimIndent(),
                        )
                    path.contains("action=wbgetentities") && path.contains("Q60025") -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "entities": {
                                "Q60025": {
                                  "labels": {"en": {"value": "Hannah Arendt"}},
                                  "descriptions": {"en": {"value": "German-American political theorist and philosopher"}},
                                  "claims": {
                                    "P31": [{"mainsnak": {"datavalue": {"value": {"id": "Q5"}}}}],
                                    "P21": [{"mainsnak": {"datavalue": {"value": {"id": "Q6581072"}}}}],
                                    "P569": [{"mainsnak": {"datavalue": {"value": {"time": "+1906-10-14T00:00:00Z"}}}}],
                                    "P570": [{"mainsnak": {"datavalue": {"value": {"time": "+1975-12-04T00:00:00Z"}}}}],
                                    "P27": [{"mainsnak": {"datavalue": {"value": {"id": "Q183"}}}}],
                                    "P106": [{"mainsnak": {"datavalue": {"value": {"id": "Q4964182"}}}}],
                                    "P800": [{"mainsnak": {"datavalue": {"value": {"id": "Q1151065"}}}}]
                                  }
                                }
                              }
                            }
                            """.trimIndent(),
                        )
                    path.contains("action=wbgetentities") && path.contains("Q183") -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "entities": {
                                "Q183": {"labels": {"en": {"value": "Germany"}}},
                                "Q4964182": {"labels": {"en": {"value": "philosopher"}}},
                                "Q1151065": {"labels": {"en": {"value": "The Human Condition"}}}
                              }
                            }
                            """.trimIndent(),
                        )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val figures = createService().searchHistoricalFigures("Hannah", limit = 5).getOrThrow()
        assertEquals(1, figures.size)
        val arendt = figures.single()
        assertEquals("Hannah Arendt", arendt.name)
        assertEquals(VoiceGender.FEMALE, arendt.voiceGender)
        assertEquals("1906–1975", arendt.lifespan)
        assertTrue(arendt.intellectualStyle.contains("Speak as if you were Hannah Arendt"))
        assertTrue(arendt.intellectualStyle.contains("1900s Germany"))
        assertTrue(arendt.intellectualStyle.contains("philosopher"))
        assertTrue(arendt.intellectualStyle.contains("The Human Condition"))
        assertTrue(arendt.accentHint.contains("Germany"))
        assertTrue(arendt.primarySources.contains("The Human Condition"))
    }

    @Test
    fun openLibraryIsbnLookupPrefersCanonicalWorkAuthorOverTranslatorInEditionAuthors() = runTest {
        openLibraryServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path == "/isbn/9780140449150.json" -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "title": "The Prince",
                              "by_statement": "Niccolò Machiavelli ; translated by George Bull",
                              "authors": [{"key": "/authors/OL_BULL"}],
                              "works": [{"key": "/works/OL_PRINCE_W"}],
                              "publishers": ["Penguin Classics"],
                              "publish_date": "2003"
                            }
                            """.trimIndent(),
                        )
                    path == "/works/OL_PRINCE_W.json" -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "title": "The Prince",
                              "authors": [{"author": {"key": "/authors/OL_MACHIAVELLI"}}]
                            }
                            """.trimIndent(),
                        )
                    path == "/authors/OL_MACHIAVELLI.json" -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""{"name": "Niccolò Machiavelli"}""")
                    path == "/authors/OL_BULL.json" -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""{"name": "George Bull"}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val meta = createService().lookupByIsbn("9780140449150").getOrThrow()
        assertNotNull(meta)
        assertEquals("Niccolò Machiavelli", meta!!.primaryAuthor)
        assertEquals("George Bull", meta.translatorName)
        assertTrue(
            "Translator must not remain in coAuthors",
            meta.coAuthors.none { it.equals("George Bull", ignoreCase = true) },
        )
    }

    @Test
    fun openLibraryIsbnLookupRecognizesPrologueAuthorDistinctFromMainAuthorAndTranslator() = runTest {
        openLibraryServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path == "/isbn/9780140449150.json" -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "title": "The Prince",
                              "by_statement": "Niccolò Machiavelli ; translated by George Bull ; prologue by Tim Parks",
                              "works": [{"key": "/works/OL_PRINCE_W"}],
                              "publishers": ["Penguin Classics"],
                              "publish_date": "2003"
                            }
                            """.trimIndent(),
                        )
                    path == "/works/OL_PRINCE_W.json" -> MockResponse()
                        .setResponseCode(200)
                        .setBody(
                            """
                            {
                              "title": "The Prince",
                              "authors": [{"author": {"key": "/authors/OL_MACHIAVELLI"}}]
                            }
                            """.trimIndent(),
                        )
                    path == "/authors/OL_MACHIAVELLI.json" -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""{"name": "Niccolò Machiavelli"}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val meta = createService().lookupByIsbn("9780140449150").getOrThrow()
        assertNotNull(meta)
        assertEquals("Niccolò Machiavelli", meta!!.primaryAuthor)
        assertEquals("George Bull", meta.translatorName)
        assertEquals("Tim Parks", meta.forewordAuthorName)
        assertEquals("Prologue", meta.forewordRoleLabel)
    }
}
