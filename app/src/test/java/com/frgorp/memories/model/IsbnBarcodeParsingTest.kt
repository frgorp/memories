package com.frgorp.memories.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IsbnBarcodeParsingTest {

    @Test
    fun acceptsValid978And979Isbn13Barcodes() {
        assertEquals("9780812968255", IsbnUtils.extractIsbnFromBarcode("9780812968255"))
        assertEquals("9780812968255", IsbnUtils.extractIsbnFromBarcode("  978-0-8129-6825-5  "))
        assertEquals("9780199573202", IsbnUtils.extractIsbnFromBarcode("ISBN-13: 978-0-19-957320-2"))
        assertEquals("9780141439518", IsbnUtils.extractIsbnFromBarcode("ISBN 978 0 14 143951 8"))
        assertEquals("9791032305690", IsbnUtils.extractIsbnFromBarcode("9791032305690"))
        assertEquals("9791032305690", IsbnUtils.extractIsbnFromBarcode("979-1-0323-0569-0"))
    }

    @Test
    fun acceptsValidIsbn10BarcodesIncludingTrailingX() {
        assertEquals("0141439513", IsbnUtils.extractIsbnFromBarcode("0141439513"))
        assertEquals("0141439513", IsbnUtils.extractIsbnFromBarcode("0-14-143951-3"))
        assertEquals("080442957X", IsbnUtils.extractIsbnFromBarcode("080442957x"))
        assertEquals("080442957X", IsbnUtils.extractIsbnFromBarcode("ISBN-10: 0-8044-2957-X"))
    }

    @Test
    fun stripsBooklandEan13SupplementalPriceAddOns() {
        // EAN-13 + 5-digit price/currency add-on (common on US/UK paperback back covers)
        assertEquals("9780812968255", IsbnUtils.extractIsbnFromBarcode("9780812968255 51600"))
        assertEquals("9780812968255", IsbnUtils.extractIsbnFromBarcode("978081296825551600"))
        assertEquals("9780812968255", IsbnUtils.extractIsbnFromBarcode("978-0-8129-6825-5 51600"))
        // EAN-13 + 2-digit supplemental add-on
        assertEquals("9780812968255", IsbnUtils.extractIsbnFromBarcode("9780812968255 01"))
        assertEquals("9780812968255", IsbnUtils.extractIsbnFromBarcode("978081296825501"))
    }

    @Test
    fun extractsExplicitIsbnFromStructuredQrOrUriPayloads() {
        assertEquals("9780812968255", IsbnUtils.extractIsbnFromBarcode("urn:isbn:978-0-8129-6825-5"))
        assertEquals("9780812968255", IsbnUtils.extractIsbnFromBarcode("https://openlibrary.org/isbn/9780812968255"))
        assertEquals("080442957X", IsbnUtils.extractIsbnFromBarcode("https://example.org/books?isbn=0-8044-2957-x"))
    }

    @Test
    fun rejectsNonBookRetailEan13UpcAndOtherBarcodes() {
        // Non-book retail EAN-13 prefixes (012..., 400..., 501...)
        assertNull(IsbnUtils.extractIsbnFromBarcode("0123456789012"))
        assertNull(IsbnUtils.extractIsbnFromBarcode("4006381333931")) // valid German retail EAN-13
        assertNull(IsbnUtils.extractIsbnFromBarcode("4006381333931 51600"))
        assertNull(IsbnUtils.extractIsbnFromBarcode("5012345678900"))
        // Valid retail EAN-13 whose trailing 10 digits (0141439513) happen to pass ISBN-10 mod-11
        assertNull(IsbnUtils.extractIsbnFromBarcode("4090141439513"))

        // UPC-A (12 digits), EAN-8 (8 digits), GTIN-14 (14 digits)
        assertNull(IsbnUtils.extractIsbnFromBarcode("036000291452"))
        assertNull(IsbnUtils.extractIsbnFromBarcode("96385074"))
        assertNull(IsbnUtils.extractIsbnFromBarcode("09780812968255"))
    }

    @Test
    fun rejectsInvalidCheckDigitsBlankAndUnrelatedQrPayloads() {
        assertNull(IsbnUtils.extractIsbnFromBarcode(""))
        assertNull(IsbnUtils.extractIsbnFromBarcode("   "))
        assertNull(IsbnUtils.extractIsbnFromBarcode("9780812968254")) // invalid ISBN-13 check digit
        assertNull(IsbnUtils.extractIsbnFromBarcode("9791032305691")) // invalid 979 check digit
        assertNull(IsbnUtils.extractIsbnFromBarcode("0804429579")) // invalid ISBN-10 check digit
        assertNull(IsbnUtils.extractIsbnFromBarcode("978081296825451600")) // invalid base with add-on
        assertNull(IsbnUtils.extractIsbnFromBarcode("urn:isbn:4006381333931"))
        assertNull(IsbnUtils.extractIsbnFromBarcode("https://example.com/product/9780812968255"))
        assertNull(IsbnUtils.extractIsbnFromBarcode("WIFI:T:WPA;S:Library;P:080442957X;;"))
    }

    @Test
    fun isbnBookMetadataHelpersAndSerializationRoundTrip() {
        val metadata = IsbnBookMetadata(
            isbn = "9780374528379",
            title = "The Brothers Karamazov",
            authors = listOf("Fyodor Dostoevsky"),
            publisher = "Farrar, Straus and Giroux",
            publishedYear = "2002",
            editionLabel = "FSG 2002",
            originalLanguage = "Russian",
            translatorName = "Richard Pevear & Larissa Volokhonsky",
            sourceLabel = "Open Library",
        )

        assertEquals("Fyodor Dostoevsky", metadata.primaryAuthor)
        assertEquals("Fyodor Dostoevsky", metadata.formattedAuthors)
        assertEquals("978-0-3745-2837-9", metadata.formattedIsbn)

        val encoded = Json.encodeToString(IsbnBookMetadata.serializer(), metadata)
        val decoded = Json.decodeFromString(IsbnBookMetadata.serializer(), encoded)
        assertEquals(metadata, decoded)
    }
}
