package app.privatepdf.dockit.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class DocumentModelTest {

    @Test
    fun documentFileEqualityWithSameBytes() {
        val bytes = byteArrayOf(1, 2, 3)
        val a = DocumentFile("doc.pdf", "application/pdf", bytes)
        val b = DocumentFile("doc.pdf", "application/pdf", bytes)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test
    fun documentFileInequalityWithDifferentBytes() {
        val a = DocumentFile("doc.pdf", "application/pdf", byteArrayOf(1, 2, 3))
        val b = DocumentFile("doc.pdf", "application/pdf", byteArrayOf(4, 5, 6))
        assertNotEquals(a, b)
    }

    @Test
    fun documentFileInequalityWithDifferentName() {
        val bytes = byteArrayOf(1, 2, 3)
        val a = DocumentFile("a.pdf", "application/pdf", bytes)
        val b = DocumentFile("b.pdf", "application/pdf", bytes)
        assertNotEquals(a, b)
    }

    @Test
    fun scannedPageEqualityWithSameData() {
        val data = byteArrayOf(10, 20, 30)
        val a = ScannedPage(data, 0)
        val b = ScannedPage(data, 0)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test
    fun scannedPageInequalityWithDifferentPageIndex() {
        val data = byteArrayOf(10, 20, 30)
        val a = ScannedPage(data, 0)
        val b = ScannedPage(data, 1)
        assertNotEquals(a, b)
    }

    @Test
    fun documentSourceLocalFileEquality() {
        val a = DocumentSource.LocalFile("/tmp/doc.pdf")
        val b = DocumentSource.LocalFile("/tmp/doc.pdf")
        assertEquals(a, b)
    }

    @Test
    fun documentSourceLocalBytesEquality() {
        val bytes = byteArrayOf(1, 2, 3)
        val a = DocumentSource.LocalBytes(bytes)
        val b = DocumentSource.LocalBytes(bytes)
        assertEquals(a, b)
    }

    @Test
    fun documentSourceLocalBytesInequality() {
        val a = DocumentSource.LocalBytes(byteArrayOf(1, 2, 3))
        val b = DocumentSource.LocalBytes(byteArrayOf(4, 5, 6))
        assertNotEquals(a, b)
    }

    @Test
    fun documentTypeValues() {
        assertEquals(2, DocumentType.entries.size)
        assertTrue(DocumentType.entries.contains(DocumentType.PDF))
        assertTrue(DocumentType.entries.contains(DocumentType.IMAGE))
    }
}
