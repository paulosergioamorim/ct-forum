package br.edu.ctforum.integration.content.comment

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
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals

/** `CommentVoteController`: HTTP contract of comment votes. */
@IntegrationTest
@Import(TestJwtConfig::class)
class CommentVoteControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    private val admin = bearer("ADMIN")
    private val postId: String by lazy { createPost() }

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    private fun idOf(result: ResultActionsDsl) = mapper.readTree(result.andReturn().response.contentAsString)["id"].asString()

    private fun createPost(): String {
        val name = UUID.randomUUID().toString().replace("-", "")
        val category =
            idOf(
                mvc
                    .post("/api/v1/categories") {
                        header("Authorization", admin)
                        contentType = MediaType.APPLICATION_JSON
                        content = json("name" to "cvote$name", "slug" to "cvote${name.take(20)}")
                    }.andExpect { status { isCreated() } },
            )
        return idOf(
            mvc
                .post("/api/v1/categories/$category/posts") {
                    header("Authorization", bearer("STUDENT"))
                    contentType = MediaType.APPLICATION_JSON
                    content = json("title" to "Post dos comentários")
                }.andExpect { status { isCreated() } },
        )
    }

    private fun comment(
        auth: String = bearer("STUDENT"),
        parent: String? = null,
    ): String =
        idOf(
            mvc
                .post("/api/v1/posts/$postId/comments") {
                    header("Authorization", auth)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("body" to "comentário", "parentId" to parent)
                }.andExpect { status { isCreated() } },
        )

    private fun voteOf(
        id: Any,
        auth: String,
        value: Int,
    ) = mvc.put("/api/v1/comments/$id/vote") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("value" to value)
    }

    private fun unvote(
        id: Any,
        auth: String,
    ) = mvc.delete("/api/v1/comments/$id/vote") { header("Authorization", auth) }

    private fun ResultActionsDsl.isVote(
        score: Int,
        myVote: Int,
    ) = andExpect {
        status { isOk() }
        jsonPath("$.score") { value(score) }
        jsonPath("$.myVote") { value(myVote) }
    }

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.code") { value(code) }
    }

    private fun scoreOf(id: String) = jdbc.queryForObject("SELECT score FROM comment WHERE id = ?", Int::class.java, UUID.fromString(id))!!

    private fun voteRows(id: String) =
        jdbc.queryForObject("SELECT count(*) FROM comment_vote WHERE comment_id = ?", Int::class.java, UUID.fromString(id))!!

    @Test
    fun `criterion 38 - a value other than 1 or -1 is 400 validation_failed and changes nothing`() {
        val id = comment()
        val me = bearer("STUDENT")
        for (bad in listOf("0", "2", "-2", "null")) {
            mvc
                .put("/api/v1/comments/$id/vote") {
                    header("Authorization", me)
                    contentType = MediaType.APPLICATION_JSON
                    content = """{"value":$bad}"""
                }.isProblem(400, "validation_failed")
        }
        assertEquals(0, voteRows(id))
    }

    @Test
    fun `criterion 38 - an unknown comment is 404 comment_not_found on put and delete, and no token is 401`() {
        val missing = UUID.randomUUID()
        voteOf(missing, bearer("STUDENT"), 1).isProblem(404, "comment_not_found")
        unvote(missing, bearer("STUDENT")).isProblem(404, "comment_not_found")
        mvc
            .put("/api/v1/comments/${comment()}/vote") {
                contentType = MediaType.APPLICATION_JSON
                content = json("value" to 1)
            }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 38 - a banned user gets user_banned on put and delete, ahead of validation`() {
        val id = comment()
        val sub = UUID.randomUUID()
        val banned = bearer("STUDENT", sub = sub)
        voteOf(id, banned, 1).andExpect { status { isOk() } }
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", sub)
        mvc
            .put("/api/v1/comments/$id/vote") {
                header("Authorization", banned)
                contentType = MediaType.APPLICATION_JSON
                content = """{"value":7}"""
            }.isProblem(403, "user_banned")
        unvote(id, banned).isProblem(403, "user_banned")
    }

    @Test
    fun `put and delete answer 200 with the score and myVote`() {
        val id = comment()
        val me = bearer("STUDENT")
        voteOf(id, me, 1).isVote(1, 1)
        unvote(id, me).isVote(0, 0)
        assertEquals(0, voteRows(id))
    }

    @Test
    fun `a vote of -1 sent over HTTP counts as -1`() {
        voteOf(comment(), bearer("STUDENT"), -1).isVote(-1, -1)
    }
}
