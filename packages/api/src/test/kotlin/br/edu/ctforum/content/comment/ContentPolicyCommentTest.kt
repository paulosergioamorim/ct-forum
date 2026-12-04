package br.edu.ctforum.content.comment

import br.edu.ctforum.content.ContentPolicy
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.shared.ApiException
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Pure comment rules, no Spring: depth (criterion 26) and parent state (criterion 27). */
class ContentPolicyCommentTest {
    @Test
    fun `criterion 24 - a comment under a post is at depth 1`() {
        assertEquals(1, ContentPolicy.childDepth(null))
    }

    @Test
    fun `criterion 26 - a reply is one deeper than its parent, a parent at level 5 gives 6`() {
        for (parent in 1..5) assertEquals(parent + 1, ContentPolicy.childDepth(parent))
        assertEquals(6, ContentPolicy.MAX_DEPTH)
    }

    @Test
    fun `criterion 26 - a parent at level 6 gives 422 max_depth_exceeded`() {
        val e = assertFailsWith<ApiException> { ContentPolicy.childDepth(6) }
        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, e.status)
        assertEquals("max_depth_exceeded", e.code)
    }

    @Test
    fun `criterion 27 - only an active post or parent accepts replies`() {
        ContentPolicy.requireActive(ContentStatus.ACTIVE)
        for (status in listOf(ContentStatus.DELETED_BY_AUTHOR, ContentStatus.REMOVED_BY_MODERATOR)) {
            val e = assertFailsWith<ApiException> { ContentPolicy.requireActive(status) }
            assertEquals(HttpStatus.CONFLICT, e.status)
            assertEquals("content_removed", e.code)
        }
    }
}
