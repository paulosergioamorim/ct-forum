package br.edu.ctforum.content

import br.edu.ctforum.content.ContentPolicy
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.shared.ApiException
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Criteria 1-6: the edit window with a fixed clock, no Spring. */
class ContentPolicyEditWindowTest {
    private val author = UUID.randomUUID()
    private val other = UUID.randomUUID()
    private val createdAt = Instant.parse("2026-12-01T10:00:00Z")

    private fun clockAfter(elapsed: Duration) = Clock.fixed(createdAt.plus(elapsed), ZoneOffset.UTC)

    private fun edit(
        elapsed: Duration,
        actor: UUID = author,
        status: ContentStatus = ContentStatus.ACTIVE,
    ) = ContentPolicy.requireEditable(author, actor, status, createdAt, clockAfter(elapsed).instant())

    @Test
    fun `criterion 6 - the window is one constant of 15 minutes`() {
        assertEquals(Duration.ofMinutes(15), ContentPolicy.EDIT_WINDOW)
    }

    @Test
    fun `criterion 1 - 14 min 59 s and exactly 15 min 00 s are accepted`() {
        edit(Duration.ofSeconds(14 * 60 + 59))
        edit(Duration.ofMinutes(15))
        edit(Duration.ZERO)
    }

    @Test
    fun `criteria 2 and 3 - 15 min 01 s is 422 edit_window_closed`() {
        val e = assertFailsWith<ApiException> { edit(Duration.ofSeconds(15 * 60 + 1)) }
        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, e.status)
        assertEquals("edit_window_closed", e.code)
        assertFailsWith<ApiException> { edit(Duration.ofDays(2)) }
    }

    @Test
    fun `criterion 5 - a non author gets not_author even long after the window`() {
        assertEquals("not_author", assertFailsWith<ApiException> { edit(Duration.ofDays(1), actor = other) }.code)
    }

    @Test
    fun `criterion 5 - removed content gets content_removed before the window`() {
        for (status in listOf(ContentStatus.DELETED_BY_AUTHOR, ContentStatus.REMOVED_BY_MODERATOR)) {
            assertEquals("content_removed", assertFailsWith<ApiException> { edit(Duration.ofDays(1), status = status) }.code)
        }
    }

    @Test
    fun `criterion 4 - deleting is not bound by the window`() {
        ContentPolicy.requireAuthorOfActive(author, author, ContentStatus.ACTIVE)
    }
}
