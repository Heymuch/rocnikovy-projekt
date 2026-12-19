package cz.feicargo.commons.page

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PageTest {
    @Test
    fun `count pages including the incomplete last one`() {
        mapOf(0L to 0, 1L to 1, 19L to 1, 20L to 1, 21L to 2, 40L to 2, 41L to 3).forEach { (totalCount, totalPages) ->
            val page = Page(emptyList<String>(), PageRequest(size = 20), totalCount)

            assertEquals(totalPages, page.totalPages, "$totalCount items")
        }
    }

    @Test
    fun `map items and keep pagination`() {
        val request = PageRequest(page = 1, size = 2)

        assertEquals(Page(listOf(1, 3), request, 4), Page(listOf("a", "abc"), request, 4).map { it.length })
    }

    @Test
    fun `accept page request within limits`() {
        assertEquals(PageRequest(page = 0, size = 20), PageRequest())
        PageRequest(page = 0, size = 1)
        PageRequest(page = 1000, size = 100)
    }

    @Test
    fun `reject page request out of limits`() {
        val pageError = assertFailsWith<IllegalArgumentException> { PageRequest(page = -1) }
        assertEquals("Page must be greater than or equal to 0.", pageError.message)

        listOf(-1, 0, 101).forEach { size ->
            val sizeError = assertFailsWith<IllegalArgumentException> { PageRequest(size = size) }
            assertEquals("Page size must be between 1 and 100.", sizeError.message)
        }
    }
}
