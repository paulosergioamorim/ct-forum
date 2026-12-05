package br.edu.ctforum.integration.profile

import br.edu.ctforum.profile.internal.CourseServiceImpl
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import java.util.UUID
import kotlin.test.assertEquals

/** `CourseService`: unique names (criterion 17). */
@IntegrationTest
@Import(TestJwtConfig::class)
class CourseServiceTest {
    @Autowired
    lateinit var courses: CourseServiceImpl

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

    @Test
    fun `rename changes the name, allows another case of its own and refuses another course's or an unknown id`() {
        val id = courses.create(unique("Antigo")).id
        val other = unique("Outro")
        courses.create(other)
        val renamed = unique("Novo")
        assertEquals(renamed, courses.rename(id, renamed).name)
        assertEquals(renamed.uppercase(), courses.rename(id, renamed.uppercase()).name)
        assertRefused(409, "course_name_taken") { courses.rename(id, other.lowercase()) }
        assertRefused(404, "course_not_found") { courses.rename(UUID.randomUUID(), unique("Nada")) }
    }

    @Test
    fun `list orders the courses by name ignoring case`() {
        val tag = unique("Ordem")
        val b = courses.create("$tag bravo").id
        val a = courses.create("$tag Alfa").id
        val c = courses.create("$tag Charlie").id

        assertEquals(listOf(a, b, c), courses.list().filter { it.name.startsWith(tag) }.map { it.id })
    }
}
