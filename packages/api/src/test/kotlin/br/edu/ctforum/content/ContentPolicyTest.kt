package br.edu.ctforum.content

import br.edu.ctforum.content.internal.ContentPolicyImpl
import br.edu.ctforum.content.internal.MarkdownImpl
import br.edu.ctforum.shared.ApiException
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The pure rules of `ContentPolicy`, no Spring. */
class ContentPolicyTest {
    private val policy = ContentPolicyImpl(MarkdownImpl())

    @Test
    fun `lgpd criterion 25 - the evidence of a removal is kept 90 days`() {
        val removedAt = Instant.parse("2026-01-01T00:00:00Z")
        assertEquals(Instant.parse("2026-04-01T00:00:00Z"), policy.evidenceEndsAt(removedAt))
        assertEquals(removedAt, policy.evidenceCutoff(Instant.parse("2026-04-01T00:00:00Z")))
    }

    /** Pure rules, no Spring: authorship (criterion 15) and state (criterion 17). */
    @Nested
    inner class Authorship {
        private val author = UUID.randomUUID()
        private val other = UUID.randomUUID()

        private fun failure(
            actor: UUID,
            status: ContentStatus,
        ) = assertFailsWith<ApiException> { policy.requireAuthorOfActive(author, actor, status) }

        @Test
        fun `criterion 15 and 17 - the author of an active item may change it`() {
            policy.requireAuthorOfActive(author, author, ContentStatus.ACTIVE)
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
            assertTrue(policy.isVisible(ContentStatus.ACTIVE))
            assertFalse(policy.isVisible(ContentStatus.DELETED_BY_AUTHOR))
            assertFalse(policy.isVisible(ContentStatus.REMOVED_BY_MODERATOR))
        }
    }

    /** Criteria 1-6: the edit window with a fixed clock, no Spring. */
    @Nested
    inner class EditWindow {
        private val author = UUID.randomUUID()
        private val other = UUID.randomUUID()
        private val createdAt = Instant.parse("2026-12-01T10:00:00Z")

        private fun clockAfter(elapsed: Duration) = Clock.fixed(createdAt.plus(elapsed), ZoneOffset.UTC)

        private fun edit(
            elapsed: Duration,
            actor: UUID = author,
            status: ContentStatus = ContentStatus.ACTIVE,
        ) = policy.requireEditable(author, actor, status, createdAt, clockAfter(elapsed).instant())

        @Test
        fun `criterion 6 - the window is one constant of 15 minutes`() {
            assertEquals(Duration.ofMinutes(15), ContentPolicyImpl.EDIT_WINDOW)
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
            policy.requireAuthorOfActive(author, author, ContentStatus.ACTIVE)
        }
    }

    @Nested
    inner class Mention {
        private fun nicknames(body: String) = policy.mentionedNicknames(body)

        @Test
        fun `criterion 17 - a mention is an at sign at the start or after a non nickname character, without case`() {
            assertEquals(listOf("student"), nicknames("@Student"))
            assertEquals(listOf("student"), nicknames("(@student)"))
            assertEquals(listOf("student"), nicknames("oi,\n@STUDENT!"))
            assertEquals(listOf("student"), nicknames("@@student"))
            assertEquals(emptyList(), nicknames("a@student.com"))
            assertEquals(emptyList(), nicknames("a_@student"))
            assertEquals(emptyList(), nicknames("9@student"))
            assertEquals(listOf("student_x"), nicknames("@student_x"))
            assertEquals(emptyList(), nicknames("@ student, @, student"))
        }

        @Test
        fun `criterion 20 - the first ten users in order of appearance, repeats once, unknown names and the author out`() {
            val author = UUID.randomUUID()
            val owners = (1..12).associate { "u$it" to UUID.randomUUID() } + ("me" to author)
            val body = "@me @ghost @u1 @U1 " + (2..12).joinToString(" ") { "@u$it" }

            val mentioned = policy.mentionedUsers(nicknames(body), owners, author, null)

            assertEquals((1..10).map { owners.getValue("u$it") }, mentioned.toList())
        }

        @Test
        fun `the person answered stays mentioned without taking one of the ten places`() {
            val owners = (1..12).associate { "u$it" to UUID.randomUUID() }
            val answered = owners.getValue("u1")
            val body = (1..12).joinToString(" ") { "@u$it" }

            val mentioned = policy.mentionedUsers(nicknames(body), owners, UUID.randomUUID(), answered)

            assertEquals((1..11).map { owners.getValue("u$it") }, mentioned.toList())
        }

        @Test
        fun `criterion 24 - an edit adds the nicknames the body did not have, without case, in the new order`() {
            val added = policy.addedNicknames(nicknames("@Ana @bia"), nicknames("@caio @ANA @duda @bia"))

            assertEquals(listOf("caio", "duda"), added)
            assertEquals(emptyList(), policy.addedNicknames(nicknames("@ana"), nicknames("sem ninguém")))
        }
    }

    /** Criteria 27-29 and 32: the pure course rule, no Spring. */
    @Nested
    inner class CourseRestriction {
        private val ads = UUID.randomUUID()
        private val law = UUID.randomUUID()

        private fun denied(
            allowed: Set<UUID>,
            course: UUID?,
            staff: Boolean = false,
        ): ApiException {
            val e = assertFailsWith<ApiException> { policy.requireCourseAllowed(allowed, course, staff) }
            assertEquals(HttpStatus.FORBIDDEN, e.status)
            assertEquals("course_not_allowed", e.code)
            return e
        }

        @Test
        fun `criterion 28 - an empty list is an open category, with or without a course`() {
            policy.requireCourseAllowed(emptySet(), null, false)
            policy.requireCourseAllowed(emptySet(), ads, false)
        }

        @Test
        fun `criterion 27 - a course in the list is accepted, also when the list has several`() {
            policy.requireCourseAllowed(setOf(ads), ads, false)
            policy.requireCourseAllowed(setOf(ads, law), law, false)
        }

        @Test
        fun `criterion 28 - no course or a course outside the list is 403 course_not_allowed`() {
            denied(setOf(ads), null)
            denied(setOf(ads), law)
            denied(setOf(ads, UUID.randomUUID()), law)
        }

        @Test
        fun `criterion 29 - staff skip the check`() {
            policy.requireCourseAllowed(setOf(ads), null, true)
            policy.requireCourseAllowed(setOf(ads), law, true)
        }
    }

    /** Pure comment rules, no Spring: depth (criterion 26) and parent state (criterion 27). */
    @Nested
    inner class CommentRules {
        @Test
        fun `criterion 24 - a comment under a post is at depth 1`() {
            assertEquals(1, policy.childDepth(null))
        }

        @Test
        fun `criterion 26 - a reply is one deeper than its parent, a parent at level 5 gives 6`() {
            for (parent in 1..5) assertEquals(parent + 1, policy.childDepth(parent))
            assertEquals(6, ContentPolicyImpl.MAX_DEPTH)
        }

        @Test
        fun `criterion 26 - a parent at level 6 gives 422 max_depth_exceeded`() {
            val e = assertFailsWith<ApiException> { policy.childDepth(6) }
            assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, e.status)
            assertEquals("max_depth_exceeded", e.code)
        }

        @Test
        fun `criterion 27 - only an active post or parent accepts replies`() {
            policy.requireActive(ContentStatus.ACTIVE)
            for (status in listOf(ContentStatus.DELETED_BY_AUTHOR, ContentStatus.REMOVED_BY_MODERATOR)) {
                val e = assertFailsWith<ApiException> { policy.requireActive(status) }
                assertEquals(HttpStatus.CONFLICT, e.status)
                assertEquals("content_removed", e.code)
            }
        }
    }
}
