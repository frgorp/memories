package com.frgorp.memories.data.isbn

import com.frgorp.memories.model.IsbnBookMetadata
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class HttpIsbnLookupServiceTest {

    private lateinit var openLibraryServer: MockWebServer
    private lateinit var googleBooksServer: MockWebServer

    @Before
    fun setUp() {
        openLibraryServer = MockWebServer().apply { start() }
        googleBooksServer = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        runCatching { openLibraryServer.shutdown() }
        runCatching { googleBooksServer.shutdown() }
    }

    private fun createService(
        openLibraryBaseUrl: String = openLibraryServer.url("/").toString(),
        googleBooksBaseUrl: String = googleBooksServer.url("/").toString(),
    ): HttpIsbnLookupService = HttpIsbnLookupService(
        httpClient = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .build(),
        openLibraryBaseUrl = openLibraryBaseUrl,
        googleBooksBaseUrl = googleBooksBaseUrl,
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
}
