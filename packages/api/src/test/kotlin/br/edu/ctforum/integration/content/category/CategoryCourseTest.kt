package br.edu.ctforum.integration.content.category

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals

/** Criteria 25-33 (S4). */
@IntegrationTest
@Import(TestJwtConfig::class)
class CategoryCourseTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    @Autowired
    lateinit var entityManagerFactory: EntityManagerFactory

    private val admin = bearer("ADMIN")

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    private fun unique(prefix: String) =
        prefix +
            UUID
                .randomUUID()
                .toString()
                .filter { it.isLetter() }
                .take(12)

    private fun send(
        build: () -> ResultActionsDsl,
        expected: Int = 200,
    ): JsonNode =
        mapper.readTree(
            build()
                .andExpect { status { isEqualTo(expected) } }
                .andReturn()
                .response.contentAsString,
        )

    private fun course(): String =
        send(
            {
                mvc.post("/api/v1/courses") {
                    header("Authorization", admin)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("name" to unique("Curso"))
                }
            },
            201,
        )["id"].asString()

    private fun category(vararg allowed: String): String {
        val id = UUID.randomUUID().toString().replace("-", "")
        return send(
            {
                mvc.post("/api/v1/categories") {
                    header("Authorization", admin)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("name" to "cc$id", "slug" to "cc${id.take(20)}", "allowedCourseIds" to allowed.toList())
                }
            },
            201,
        )["id"].asString()
    }

    private fun patchCategory(
        id: String,
        vararg fields: Pair<String, Any?>,
    ) = mvc.patch("/api/v1/categories/$id") {
        header("Authorization", admin)
        contentType = MediaType.APPLICATION_JSON
        content = json(*fields)
    }

    /** A student whose profile holds [courseId] (or no course). */
    private fun student(courseId: String?): Pair<UUID, String> {
        val sub = UUID.randomUUID()
        val auth = bearer("STUDENT", sub = sub)
        mvc
            .patch("/api/v1/me") {
                header("Authorization", auth)
                contentType = MediaType.APPLICATION_JSON
                content = if (courseId == null) json("nickname" to unique("n_")) else json("courseId" to courseId)
            }.andExpect { status { isOk() } }
        return sub to auth
    }

    private fun newPost(
        categoryId: String,
        auth: String,
    ) = mvc.post("/api/v1/categories/$categoryId/posts") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("title" to "Um título", "body" to "corpo")
    }

    private fun newComment(
        postId: String,
        auth: String,
    ) = mvc.post("/api/v1/posts/$postId/comments") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("body" to "texto")
    }

    private fun votePost(
        postId: String,
        auth: String,
    ) = mvc.put("/api/v1/posts/$postId/vote") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("value" to 1)
    }

    private fun voteComment(
        commentId: String,
        auth: String,
    ) = mvc.put("/api/v1/comments/$commentId/vote") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("value" to 1)
    }

    private fun idOf(result: ResultActionsDsl): String =
        mapper
            .readTree(
                result
                    .andExpect { status { isCreated() } }
                    .andReturn()
                    .response.contentAsString,
            )["id"]
            .asString()

    private fun ResultActionsDsl.notAllowed() =
        andExpect {
            status { isForbidden() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("course_not_allowed") }
        }

    private fun allowedOf(categoryId: String): List<String> =
        send({ mvc.get("/api/v1/categories") { header("Authorization", bearer("STUDENT")) } })
            .iterator()
            .asSequence()
            .first { it["id"].asString() == categoryId }["allowedCourseIds"]
            .iterator()
            .asSequence()
            .map { it.asString() }
            .toList()

    @Test
    fun `criterion 25 - create and edit store the list, replace it, empty opens it and absent keeps it`() {
        val ads = course()
        val law = course()
        val id = category(ads, law)
        assertEquals(listOf(ads, law).sorted(), allowedOf(id))

        assertEquals(listOf(law), patchCategory(id, "allowedCourseIds" to listOf(law)).andReturn().responseAllowed())
        assertEquals(listOf(law), allowedOf(id))

        patchCategory(id, "description" to "só texto").andExpect { status { isOk() } }
        assertEquals(listOf(law), allowedOf(id))

        assertEquals(emptyList(), patchCategory(id, "allowedCourseIds" to emptyList<String>()).andReturn().responseAllowed())
        assertEquals(emptyList(), allowedOf(id))
        assertEquals(emptyList(), allowedOf(category()))
    }

    private fun org.springframework.test.web.servlet.MvcResult.responseAllowed(): List<String> =
        mapper
            .readTree(response.contentAsString)["allowedCourseIds"]
            .iterator()
            .asSequence()
            .map { it.asString() }
            .toList()

    @Test
    fun `criterion 26 - an unknown course is 404 and nothing is written`() {
        val ads = course()
        val id = category(ads)
        patchCategory(id, "allowedCourseIds" to listOf(course(), UUID.randomUUID().toString()), "description" to "nova")
            .andExpect {
                status { isNotFound() }
                jsonPath("$.code") { value("course_not_found") }
            }
        assertEquals(listOf(ads), allowedOf(id))
        assertEquals("", jdbc.queryForObject("SELECT description FROM category WHERE id = ?", String::class.java, UUID.fromString(id)))

        val before = jdbc.queryForObject("SELECT count(*) FROM category", Int::class.java)
        val name = unique("sem")
        mvc
            .post("/api/v1/categories") {
                header("Authorization", admin)
                contentType = MediaType.APPLICATION_JSON
                content = json("name" to name, "slug" to name.lowercase(), "allowedCourseIds" to listOf(UUID.randomUUID().toString()))
            }.andExpect {
                status { isNotFound() }
                jsonPath("$.code") { value("course_not_found") }
            }
        assertEquals(before, jdbc.queryForObject("SELECT count(*) FROM category", Int::class.java))
    }

    @Test
    fun `criterion 27 - a student of an allowed course posts, comments and votes`() {
        val ads = course()
        val id = category(ads, course())
        val (_, auth) = student(ads)
        val post = idOf(newPost(id, auth))
        val comment = idOf(newComment(post, auth))
        votePost(post, auth).andExpect { status { isOk() } }
        voteComment(comment, auth).andExpect { status { isOk() } }
    }

    @Test
    fun `criterion 28 - another course or none is 403 course_not_allowed on post, comment and both votes, and nothing is stored`() {
        val ads = course()
        val id = category(ads)
        val (_, insider) = student(ads)
        val post = idOf(newPost(id, insider))
        val comment = idOf(newComment(post, insider))
        val posts = jdbc.queryForObject("SELECT count(*) FROM post", Int::class.java)
        val comments = jdbc.queryForObject("SELECT count(*) FROM comment", Int::class.java)

        for (outsider in listOf(student(course()).second, student(null).second)) {
            newPost(id, outsider).notAllowed()
            newComment(post, outsider).notAllowed()
            votePost(post, outsider).notAllowed()
            voteComment(comment, outsider).notAllowed()
        }
        assertEquals(posts, jdbc.queryForObject("SELECT count(*) FROM post", Int::class.java))
        assertEquals(comments, jdbc.queryForObject("SELECT count(*) FROM comment", Int::class.java))
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM post_vote WHERE post_id = ?", Int::class.java, UUID.fromString(post)))
        assertEquals(0, jdbc.queryForObject("SELECT score FROM post WHERE id = ?", Int::class.java, UUID.fromString(post)))

        val open = category()
        val (_, nobody) = student(null)
        newPost(open, nobody).andExpect { status { isCreated() } }
    }

    @Test
    fun `criterion 29 - a moderator and an admin write in a restricted category without a course`() {
        val id = category(course())
        for (auth in listOf(bearer("MODERATOR"), bearer("ADMIN"))) {
            val post = idOf(newPost(id, auth))
            val comment = idOf(newComment(post, auth))
            votePost(post, auth).andExpect { status { isOk() } }
            voteComment(comment, auth).andExpect { status { isOk() } }
        }
    }

    @Test
    fun `criterion 30 and 31 - the author edits and deletes after changing course and everyone reads`() {
        val ads = course()
        val id = category(ads)
        val (sub, auth) = student(ads)
        val post = idOf(newPost(id, auth))
        val comment = idOf(newComment(post, auth))
        val gone = idOf(newComment(post, auth))
        student(course()).let { jdbc.update("UPDATE user_profile SET course_id = ? WHERE sub = ?", UUID.fromString(course()), sub) }

        mvc
            .patch("/api/v1/posts/$post") {
                header("Authorization", auth)
                contentType = MediaType.APPLICATION_JSON
                content = json("title" to "Editado")
            }.andExpect { status { isOk() } }
        mvc
            .patch("/api/v1/comments/$comment") {
                header("Authorization", auth)
                contentType = MediaType.APPLICATION_JSON
                content = json("body" to "editado")
            }.andExpect { status { isOk() } }
        mvc.delete("/api/v1/comments/$gone") { header("Authorization", auth) }.andExpect { status { isNoContent() } }

        val reader = student(null).second
        mvc.get("/api/v1/categories/$id/posts") { header("Authorization", reader) }.andExpect {
            status { isOk() }
            jsonPath("$.items.length()") { value(1) }
        }
        mvc.get("/api/v1/posts/$post") { header("Authorization", reader) }.andExpect { status { isOk() } }
        mvc.get("/api/v1/posts/$post/comments") { header("Authorization", reader) }.andExpect { status { isOk() } }
        mvc.get("/api/v1/posts/search?q=Editado&categoryId=$id") { header("Authorization", reader) }.andExpect {
            status { isOk() }
            jsonPath("$.items.length()") { value(1) }
        }
        mvc.delete("/api/v1/posts/$post") { header("Authorization", auth) }.andExpect { status { isNoContent() } }
    }

    @Test
    fun `criterion 33 - a banned user gets user_banned, not course_not_allowed`() {
        val id = category(course())
        val sub = UUID.randomUUID()
        jdbc.update("INSERT INTO user_profile (sub, nickname, created_at, banned_at) VALUES (?, ?, now(), now())", sub, unique("ban_"))
        newPost(id, bearer("STUDENT", sub = sub)).andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("user_banned") }
        }
    }

    @Test
    fun `criterion 32 - listing categories costs the same statements for 1 and for 6 restricted categories`() {
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        category(course())
        stats.clear()
        send({ mvc.get("/api/v1/categories") { header("Authorization", bearer("STUDENT")) } })
        val few = stats.prepareStatementCount
        repeat(5) { category(course(), course()) }
        stats.clear()
        send({ mvc.get("/api/v1/categories") { header("Authorization", bearer("STUDENT")) } })
        assertEquals(few, stats.prepareStatementCount)
        assertEquals(2, few)
    }

    @Test
    fun `criterion 32 - writing in a restricted category reads the course with one profile lookup`() {
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        val ads = course()
        val few = category(ads)
        val many = category(ads, course(), course(), course(), course())
        val (_, auth) = student(ads)
        newPost(few, auth).andExpect { status { isCreated() } }
        stats.clear()
        newPost(few, auth).andExpect { status { isCreated() } }
        val one = stats.prepareStatementCount
        stats.clear()
        newPost(many, auth).andExpect { status { isCreated() } }
        assertEquals(one, stats.prepareStatementCount)
    }
}
