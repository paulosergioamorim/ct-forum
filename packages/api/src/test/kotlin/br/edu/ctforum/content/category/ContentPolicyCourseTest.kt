package br.edu.ctforum.content.category

import br.edu.ctforum.content.ContentPolicy
import br.edu.ctforum.shared.ApiException
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Criteria 27-29 and 32: the pure course rule, no Spring. */
class ContentPolicyCourseTest {
    private val ads = UUID.randomUUID()
    private val law = UUID.randomUUID()

    private fun denied(
        allowed: Set<UUID>,
        course: UUID?,
        staff: Boolean = false,
    ): ApiException {
        val e = assertFailsWith<ApiException> { ContentPolicy.requireCourseAllowed(allowed, course, staff) }
        assertEquals(HttpStatus.FORBIDDEN, e.status)
        assertEquals("course_not_allowed", e.code)
        return e
    }

    @Test
    fun `criterion 28 - an empty list is an open category, with or without a course`() {
        ContentPolicy.requireCourseAllowed(emptySet(), null, false)
        ContentPolicy.requireCourseAllowed(emptySet(), ads, false)
    }

    @Test
    fun `criterion 27 - a course in the list is accepted, also when the list has several`() {
        ContentPolicy.requireCourseAllowed(setOf(ads), ads, false)
        ContentPolicy.requireCourseAllowed(setOf(ads, law), law, false)
    }

    @Test
    fun `criterion 28 - no course or a course outside the list is 403 course_not_allowed`() {
        denied(setOf(ads), null)
        denied(setOf(ads), law)
        denied(setOf(ads, UUID.randomUUID()), law)
    }

    @Test
    fun `criterion 29 - staff skip the check`() {
        ContentPolicy.requireCourseAllowed(setOf(ads), null, true)
        ContentPolicy.requireCourseAllowed(setOf(ads), law, true)
    }
}
