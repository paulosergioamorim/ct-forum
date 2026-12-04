package br.edu.ctforum.integration.content.category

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
import org.springframework.test.web.servlet.put
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals

/** The course restriction as the controllers see it (criteria 29 and 33). */
@IntegrationTest
@Import(TestJwtConfig::class)
class CategoryControllerCourseTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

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
    fun `the allowed courses sent over HTTP are stored, answered and listed`() {
        val ads = course()
        val id = category(ads)
        assertEquals(listOf(ads), allowedOf(id))
        patchCategory(id, "allowedCourseIds" to emptyList<String>()).andExpect {
            status { isOk() }
            jsonPath("$.allowedCourseIds.length()") { value(0) }
        }
        assertEquals(emptyList(), allowedOf(id))
    }
}
