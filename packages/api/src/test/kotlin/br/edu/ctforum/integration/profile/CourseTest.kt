package br.edu.ctforum.integration.profile

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Criteria 16-24 (S3). */
@IntegrationTest
@Import(TestJwtConfig::class)
class CourseTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var mapper: JsonMapper

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private val admin = bearer("ADMIN")

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    /** Letters only and unique, so tests do not collide on the case-insensitive name. */
    private fun unique(prefix: String) =
        prefix +
            UUID
                .randomUUID()
                .toString()
                .filter { it.isLetter() }
                .take(12)

    private fun create(
        name: String,
        auth: String = admin,
    ) = mvc.post("/api/v1/courses") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("name" to name)
    }

    private fun rename(
        id: Any,
        name: String,
        auth: String = admin,
    ) = mvc.patch("/api/v1/courses/$id") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("name" to name)
    }

    private fun createdId(name: String): String {
        val response = create(name).andExpect { status { isCreated() } }.andReturn().response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun me(
        auth: String,
        body: String,
    ) = mvc.patch("/api/v1/me") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.code") { value(code) }
    }

    @Test
    fun `criterion 16 - an admin creates a course, the name is 3 to 80 characters after trim`() {
        val name = unique("ADS")
        create("  $name  ").andExpect {
            status { isCreated() }
            jsonPath("$.name") { value(name) }
            jsonPath("$.id") { exists() }
        }
        create("AB").isProblem(400, "validation_failed")
        create("  AB  ").isProblem(400, "validation_failed")
        create("   ").isProblem(400, "validation_failed")
        mvc
            .post("/api/v1/courses") {
                header("Authorization", admin)
                contentType = MediaType.APPLICATION_JSON
                content = "{}"
            }.isProblem(400, "validation_failed")
        create(unique("x").padEnd(81, 'x')).isProblem(400, "validation_failed")
        create(unique("y").padEnd(80, 'y')).andExpect { status { isCreated() } }
    }

    @Test
    fun `criterion 17 - a name taken in another case is 409 course_name_taken`() {
        val name = unique("Direito")
        createdId(name)
        create(name.lowercase()).isProblem(409, "course_name_taken")
        create(name.uppercase()).isProblem(409, "course_name_taken")
    }

    @Test
    fun `criterion 18 - an admin renames, an unknown course is 404 and a name of another course is 409`() {
        val id = createdId(unique("Antigo"))
        val other = unique("Outro")
        createdId(other)
        val novo = unique("Novo")
        rename(id, novo).andExpect {
            status { isOk() }
            jsonPath("$.id") { value(id) }
            jsonPath("$.name") { value(novo) }
        }
        rename(id, novo.uppercase()).andExpect { status { isOk() } }
        rename(id, other.lowercase()).isProblem(409, "course_name_taken")
        rename(UUID.randomUUID(), unique("Nada")).isProblem(404, "course_not_found")
        rename(id, "ab").isProblem(400, "validation_failed")
    }

    @Test
    fun `criterion 19 - a student and a moderator get 403 forbidden on POST and PATCH`() {
        val id = createdId(unique("Curso"))
        for (auth in listOf(bearer("STUDENT"), bearer("MODERATOR"))) {
            create(unique("Curso"), auth).isProblem(403, "forbidden")
            rename(id, unique("Curso"), auth).isProblem(403, "forbidden")
        }
        mvc.post("/api/v1/courses") { contentType = MediaType.APPLICATION_JSON }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 20 - everyone logged in lists all courses in case insensitive alphabetical order`() {
        jdbc.update("DELETE FROM course")
        val b = createdId("bravo")
        val a = createdId("Alfa")
        val c = createdId("Charlie")
        val list = mvc.get("/api/v1/courses") { header("Authorization", bearer("STUDENT")) }.andExpect { status { isOk() } }.andReturn()
        val ids: List<String> =
            mapper
                .readTree(list.response.contentAsString)
                .iterator()
                .asSequence()
                .map { it["id"].asString() }
                .toList()
        assertEquals(listOf(a, b, c), ids)
        jdbc.update("DELETE FROM course")
        mvc.get("/api/v1/courses") { header("Authorization", bearer("STUDENT")) }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(0) }
        }
        mvc.get("/api/v1/courses").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 21 - patch me stores the course and me returns it, null before any choice`() {
        val id = createdId(unique("Curso"))
        val sub = UUID.randomUUID()
        val auth = bearer("STUDENT", sub = sub)
        mvc.get("/api/v1/me") { header("Authorization", auth) }.andExpect { jsonPath("$.courseId") { value(null) } }
        me(auth, json("courseId" to id)).andExpect {
            status { isOk() }
            jsonPath("$.courseId") { value(id) }
        }
        mvc.get("/api/v1/me") { header("Authorization", auth) }.andExpect { jsonPath("$.courseId") { value(id) } }
    }

    @Test
    fun `criterion 22 - an unknown course is 404 and the profile is unchanged`() {
        val id = createdId(unique("Curso"))
        val sub = UUID.randomUUID()
        val auth = bearer("STUDENT", sub = sub)
        me(auth, json("courseId" to id)).andExpect { status { isOk() } }
        me(auth, json("courseId" to UUID.randomUUID())).isProblem(404, "course_not_found")
        me(auth, json("courseId" to UUID.randomUUID(), "nickname" to unique("nick_"))).isProblem(404, "course_not_found")
        assertEquals(UUID.fromString(id), jdbc.queryForObject("SELECT course_id FROM user_profile WHERE sub = ?", UUID::class.java, sub))
        assertTrue(jdbc.queryForObject("SELECT nickname FROM user_profile WHERE sub = ?", String::class.java, sub)!!.startsWith("u_"))
    }

    @Test
    fun `criterion 23 - each field is optional, neither is 400`() {
        val id = createdId(unique("Curso"))
        val auth = bearer("STUDENT")
        val nick = unique("nick_")
        me(auth, json("courseId" to id)).andExpect {
            status { isOk() }
            jsonPath("$.nickname") { isNotEmpty() }
        }
        me(auth, json("nickname" to nick)).andExpect {
            status { isOk() }
            jsonPath("$.nickname") { value(nick) }
            jsonPath("$.courseId") { value(id) }
        }
        me(auth, json("nickname" to null, "courseId" to null)).isProblem(400, "validation_failed")
        me(auth, "{}").isProblem(400, "validation_failed")
        me(auth, json("nickname" to "a b")).isProblem(400, "validation_failed")
    }

    @Test
    fun `criterion 24 - a banned user gets 403 user_banned on PATCH me`() {
        val id = createdId(unique("Curso"))
        val sub = UUID.randomUUID()
        jdbc.update("INSERT INTO user_profile (sub, nickname, created_at, banned_at) VALUES (?, ?, now(), now())", sub, unique("ban_"))
        me(bearer("STUDENT", sub = sub), json("courseId" to id)).isProblem(403, "user_banned")
    }
}
