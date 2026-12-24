package app.privatepdf.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PageRangesTest {
    @Test
    fun parsesSinglePagesRangesAndDistinctPageLists() {
        assertEquals(
            listOf(0..0, 2..4, 7..7),
            parsePageRanges(" 1, 3-5, 8 ", pageCount = 8),
        )
        assertEquals(
            listOf(0, 1, 2, 3, 4, 7),
            parsePageList("1-3,2-5,8", pageCount = 8),
        )
    }

    @Test
    fun rejectsInvalidRangesAndPageCounts() {
        listOf("", " ", "1,", "1--2", "2-1", "0", "9", "one", "1-2-3").forEach { input ->
            assertFailsWith<IllegalArgumentException>(input) {
                parsePageRanges(input, pageCount = 8)
            }
        }
        assertFailsWith<IllegalArgumentException> {
            parsePageRanges("1", pageCount = 0)
        }
    }
}
