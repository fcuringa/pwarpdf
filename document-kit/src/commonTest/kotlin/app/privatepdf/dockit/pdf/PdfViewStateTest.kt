package app.privatepdf.dockit.pdf

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PdfViewStateTest {

    @Test
    fun defaultValues() {
        val state = PdfViewState()
        assertEquals(0, state.currentPage)
        assertNull(state.password)
        assertFalse(state.singlePage)
        assertFalse(state.horizontalScrolling)
        assertTrue(state.autoScale)
    }

    @Test
    fun customValues() {
        val state = PdfViewState(
            currentPage = 5,
            password = "secret",
            singlePage = true,
            horizontalScrolling = true,
            autoScale = false,
        )
        assertEquals(5, state.currentPage)
        assertEquals("secret", state.password)
        assertTrue(state.singlePage)
        assertTrue(state.horizontalScrolling)
        assertFalse(state.autoScale)
    }

    @Test
    fun copyWithUpdatedPage() {
        val original = PdfViewState(currentPage = 0)
        val updated = original.copy(currentPage = 3)
        assertEquals(3, updated.currentPage)
        assertEquals(0, original.currentPage)
    }

    @Test
    fun equality() {
        val a = PdfViewState(currentPage = 2, password = "pw")
        val b = PdfViewState(currentPage = 2, password = "pw")
        assertEquals(a, b)
    }
}
