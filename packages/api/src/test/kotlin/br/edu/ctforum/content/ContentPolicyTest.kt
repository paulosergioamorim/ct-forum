package br.edu.ctforum.content

import br.edu.ctforum.content.ContentPolicy
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.shared.ApiException
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Pure rules, no Spring: authorship (criterion 15) and state (criterion 17). */
class ContentPolicyTest {
    private val author = UUID.randomUUID()
    private val other = UUID.randomUUID()

    private fun failure(
        actor: UUID,
        status: ContentStatus,
    ) = assertFailsWith<ApiException> { ContentPolicy.requireAuthorOfActive(author, actor, status) }

    @Test
    fun `criterion 15 and 17 - the author of an active item may change it`() {
        ContentPolicy.requireAuthorOfActive(author, author, ContentStatus.ACTIVE)
    }

    @Test
    fun `criterion 15 - someone else gets 403 not_author`() {
        val e = failure(other, ContentStatus.ACTIVE)
        assertEquals(HttpStatus.FORBIDDEN, e.status)
        assertEquals("not_author", e.code)
    }

    @Test
    fun `criterion 17 - the author of a deleted or removed item gets 409 content_removed`() {
        for (status in listOf(ContentStatus.DELETED_BY_AUTHOR, ContentStatus.REMOVED_BY_MODERATOR)) {
            val e = failure(author, status)
            assertEquals(HttpStatus.CONFLICT, e.status)
            assertEquals("content_removed", e.code)
        }
    }

    @Test
    fun `criterion 15 - authorship is checked before state`() {
        for (status in listOf(ContentStatus.DELETED_BY_AUTHOR, ContentStatus.REMOVED_BY_MODERATOR)) {
            assertEquals("not_author", failure(other, status).code)
        }
    }

    @Test
    fun `criterion 16 - only an active item shows its title, body and author`() {
        assertTrue(ContentPolicy.isVisible(ContentStatus.ACTIVE))
        assertFalse(ContentPolicy.isVisible(ContentStatus.DELETED_BY_AUTHOR))
        assertFalse(ContentPolicy.isVisible(ContentStatus.REMOVED_BY_MODERATOR))
    }
}
