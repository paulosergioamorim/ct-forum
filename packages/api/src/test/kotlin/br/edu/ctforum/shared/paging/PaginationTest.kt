package br.edu.ctforum.shared.paging

import br.edu.ctforum.shared.error.ApiException
import org.junit.jupiter.api.Test
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.SliceImpl
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** `limitOf` and `Slice.nextCursor` (plan api-cursor-page, criterion 3), no Spring context. */
class PaginationTest {
    private fun slice(
        hasNext: Boolean,
        vararg rows: Int,
    ) = SliceImpl(rows.toList(), PageRequest.ofSize(rows.size), hasNext)

    @Test
    fun `criterion 3 - an absent limit is 20 and 1 to 50 are kept`() {
        assertEquals(20, limitOf(null))
        assertEquals(1, limitOf(1))
        assertEquals(50, limitOf(50))
    }

    @Test
    fun `criterion 3 - a limit outside 1 to 50 is validation_failed`() {
        for (bad in listOf(0, -1, 51)) {
            val refused = assertFailsWith<ApiException>("$bad") { limitOf(bad) }
            assertEquals("validation_failed", refused.code, "$bad")
            assertEquals("limit must be between 1 and 50.", refused.detail, "$bad")
        }
    }

    @Test
    fun `criterion 3 - the next cursor is the lambda on the last row kept when something is left`() {
        assertEquals("cursor-of-3", slice(true, 1, 2, 3).nextCursor { "cursor-of-$it" })
    }

    @Test
    fun `criterion 3 - the last page has no cursor and never calls the lambda`() {
        assertNull(slice(false, 1, 2, 3).nextCursor { error("no row to point at") })
    }
}
