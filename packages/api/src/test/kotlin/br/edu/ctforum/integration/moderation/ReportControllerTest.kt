package br.edu.ctforum.integration.moderation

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
import org.springframework.test.web.servlet.post
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals

/** `ReportController`: HTTP contract of reports. */
@IntegrationTest
@Import(TestJwtConfig::class)
class ReportControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    private val admin = bearer("ADMIN")
    private val moderator = bearer("MODERATOR")
    private val categoryId: String by lazy { createCategory() }

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    private fun idOf(result: ResultActionsDsl) = mapper.readTree(result.andReturn().response.contentAsString)["id"].asString()

    private fun createCategory(): String {
        val name = UUID.randomUUID().toString().replace("-", "")
        return idOf(
            mvc
                .post("/api/v1/categories") {
                    header("Authorization", admin)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("name" to "rep$name", "slug" to "rep${name.take(20)}")
                }.andExpect { status { isCreated() } },
        )
    }

    private fun publish(auth: String = bearer("STUDENT")) =
        idOf(
            mvc
                .post("/api/v1/categories/$categoryId/posts") {
                    header("Authorization", auth)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("title" to "Post a denunciar", "body" to "texto do post")
                }.andExpect { status { isCreated() } },
        )

    private fun comment(
        postId: String,
        auth: String = bearer("STUDENT"),
    ) = idOf(
        mvc
            .post("/api/v1/posts/$postId/comments") {
                header("Authorization", auth)
                contentType = MediaType.APPLICATION_JSON
                content = json("body" to "texto do comentário")
            }.andExpect { status { isCreated() } },
    )

    private fun report(
        kind: String,
        id: Any,
        auth: String = bearer("STUDENT"),
        vararg fields: Pair<String, Any?>,
    ) = mvc.post("/api/v1/$kind/$id/reports") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = if (fields.isEmpty()) json("reason" to "SPAM") else json(*fields)
    }

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.code") { value(code) }
    }

    private fun reports(targetId: String) =
        jdbc.queryForObject("SELECT count(*) FROM report WHERE target_id = ?", Int::class.java, UUID.fromString(targetId))!!

    @Test
    fun `criterion 34 - a post and a comment are reported with each reason, details optional up to 300`() {
        val postId = publish()
        val commentId = comment(postId)
        for ((reason, kind, id) in listOf(
            Triple("SPAM", "posts", postId),
            Triple("OFFENSIVE", "comments", commentId),
        )) {
            report(kind, id, bearer("STUDENT"), "reason" to reason).andExpect { status { isNoContent() } }
        }
        report("posts", postId, bearer("STUDENT"), "reason" to "OFF_TOPIC", "details" to "x".repeat(300))
            .andExpect { status { isNoContent() } }
        report("posts", postId, bearer("STUDENT"), "reason" to "OTHER", "details" to "  detalhe  ")
            .andExpect { status { isNoContent() } }
        assertEquals(3, reports(postId))
        assertEquals(
            "detalhe",
            jdbc.queryForObject(
                "SELECT details FROM report WHERE target_id = ? AND reason = 'OTHER'",
                String::class.java,
                UUID.fromString(postId),
            ),
        )
    }

    @Test
    fun `criterion 34 - details of 301 characters is 400 and registers nothing`() {
        val postId = publish()
        report("posts", postId, bearer("STUDENT"), "reason" to "SPAM", "details" to "x".repeat(301)).isProblem(400, "validation_failed")
        assertEquals(0, reports(postId))
    }

    @Test
    fun `criterion 35 - a missing or unknown reason is 400`() {
        val postId = publish()
        report("posts", postId, bearer("STUDENT"), "details" to "sem motivo").isProblem(400, "validation_failed")
        report("posts", postId, bearer("STUDENT"), "reason" to "BORING").isProblem(400, "validation_failed")
        report("posts", postId, bearer("STUDENT"), "reason" to null).isProblem(400, "validation_failed")
        assertEquals(0, reports(postId))
    }

    @Test
    fun `criterion 41 - a banned user gets 403 user_banned before any other check`() {
        val sub = UUID.randomUUID()
        val token = bearer("STUDENT", sub = sub)
        report("posts", publish(), token).andExpect { status { isNoContent() } }
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", sub)
        report("posts", UUID.randomUUID(), token, "reason" to "bad").isProblem(403, "user_banned")
        report("comments", publish(), token).isProblem(403, "user_banned")
    }

    @Test
    fun `criterion 42 - no token is 401`() {
        mvc
            .post("/api/v1/posts/${UUID.randomUUID()}/reports") {
                contentType = MediaType.APPLICATION_JSON
                content = json("reason" to "SPAM")
            }.andExpect { status { isUnauthorized() } }
    }
}
