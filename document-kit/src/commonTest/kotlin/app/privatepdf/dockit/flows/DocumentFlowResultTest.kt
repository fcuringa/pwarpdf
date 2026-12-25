package app.privatepdf.dockit.flows

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DocumentFlowResultTest {

    @Test
    fun successCarriesValue() {
        val result = DocumentFlowResult.Success(listOf(1, 2, 3))
        assertIs<DocumentFlowResult.Success<List<Int>>>(result)
        assertEquals(listOf(1, 2, 3), result.value)
    }

    @Test
    fun successWithUnit() {
        val result = DocumentFlowResult.Success(Unit)
        assertIs<DocumentFlowResult.Success<Unit>>(result)
        assertEquals(Unit, result.value)
    }

    @Test
    fun cancelledIsObject() {
        val result: DocumentFlowResult<Nothing> = DocumentFlowResult.Cancelled
        assertIs<DocumentFlowResult.Cancelled>(result)
        assertEquals(DocumentFlowResult.Cancelled, result)
    }

    @Test
    fun failureCarriesError() {
        val error = IllegalStateException("test error")
        val result = DocumentFlowResult.Failure(error)
        assertIs<DocumentFlowResult.Failure>(result)
        assertEquals(error, result.error)
    }

    @Test
    fun successEquality() {
        val a = DocumentFlowResult.Success("hello")
        val b = DocumentFlowResult.Success("hello")
        assertEquals(a, b)
    }

    @Test
    fun failureEquality() {
        val error = IllegalArgumentException("bad")
        val a = DocumentFlowResult.Failure(error)
        val b = DocumentFlowResult.Failure(error)
        assertEquals(a, b)
    }

    @Test
    fun cancelledEquality() {
        val a: DocumentFlowResult<Nothing> = DocumentFlowResult.Cancelled
        val b: DocumentFlowResult<Nothing> = DocumentFlowResult.Cancelled
        assertEquals(a, b)
    }

    @Test
    fun differentTypesAreNotEqual() {
        val success = DocumentFlowResult.Success(Unit)
        val cancelled: DocumentFlowResult<Unit> = DocumentFlowResult.Cancelled
        assertTrue(success != cancelled)
    }
}
