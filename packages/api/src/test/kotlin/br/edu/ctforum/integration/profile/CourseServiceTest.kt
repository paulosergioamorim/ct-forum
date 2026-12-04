package br.edu.ctforum.integration.profile

import br.edu.ctforum.profile.CourseService
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import java.util.UUID

/** `CourseService`: unique names (criterion 17). */
@IntegrationTest
@Import(TestJwtConfig::class)
class CourseServiceTest {
    @Autowired
    lateinit var courses: CourseService

    /** Letters only and unique, so tests do not collide on the case-insensitive name. */
    private fun unique(prefix: String) =
        prefix +
            UUID
                .randomUUID()
                .toString()
                .filter { it.isLetter() }
                .take(12)

    @Test
    fun `criterion 17 - a name taken in another case is 409 course_name_taken`() {
        val name = unique("Direito")
        courses.create(name)
        assertRefused(409, "course_name_taken") { courses.create(name.lowercase()) }
        assertRefused(409, "course_name_taken") { courses.create(name.uppercase()) }
    }
}
