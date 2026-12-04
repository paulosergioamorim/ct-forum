package br.edu.ctforum.integration.content.post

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

/** `PostVoteController`: HTTP contract of post votes. */
@IntegrationTest
@Import(TestJwtConfig::class)
class PostVoteControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    private val admin = bearer("ADMIN")
    private val categoryId: String by lazy { createCategory() }

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    private fun createCategory(): String {
        val id = UUID.randomUUID().toString().replace("-", "")
        val response =
            mvc
                .post("/api/v1/categories") {
                    header("Authorization", admin)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("name" to "vote$id", "slug" to "vote${id.take(20)}")
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun publish(auth: String = bearer("STUDENT")): String {
        val response =
            mvc
                .post("/api/v1/categories/$categoryId/posts") {
                    header("Authorization", auth)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("title" to "Post votado")
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun vote(
        id: Any,
        auth: String,
        body: String,
    ) = mvc.put("/api/v1/posts/$id/vote") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun voteOf(
        id: Any,
        auth: String,
        value: Int,
    ) = vote(id, auth, json("value" to value))

    private fun unvote(
        id: Any,
        auth: String,
    ) = mvc.delete("/api/v1/posts/$id/vote") { header("Authorization", auth) }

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

    private fun scoreOf(id: String) = jdbc.queryForObject("SELECT score FROM post WHERE id = ?", Int::class.java, UUID.fromString(id))!!

    private fun voteRows(id: String) =
        jdbc.queryForObject("SELECT count(*) FROM post_vote WHERE post_id = ?", Int::class.java, UUID.fromString(id))!!

    @Test
    fun `criterion 33 - a value other than 1 or -1 is 400 validation_failed and changes nothing`() {
        val id = publish()
        val me = bearer("STUDENT")
        for (body in listOf(
            json("value" to 0),
            json("value" to 2),
            json("value" to -2),
            json("value" to null),
            "{}",
            """{"value":"up"}""",
        )) {
            vote(id, me, body).isProblem(400, "validation_failed")
        }
        assertEquals(0, voteRows(id))
        assertEquals(0, scoreOf(id))
    }

    @Test
    fun `criterion 33 - no token is 401`() {
        val id = publish()
        mvc
            .put("/api/v1/posts/$id/vote") {
                contentType = MediaType.APPLICATION_JSON
                content = json("value" to 1)
            }.andExpect { status { isUnauthorized() } }
        mvc.delete("/api/v1/posts/$id/vote").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 33 - a banned user gets user_banned on put and delete, ahead of validation`() {
        val id = publish()
        val sub = UUID.randomUUID()
        val banned = bearer("STUDENT", sub = sub)
        voteOf(id, banned, 1).isVote(score = 1, myVote = 1)
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", sub)
        vote(id, banned, "{}").isProblem(403, "user_banned")
        voteOf(id, banned, -1).isProblem(403, "user_banned")
        unvote(id, banned).isProblem(403, "user_banned")
        assertEquals(1, scoreOf(id))
    }

    @Test
    fun `put and delete answer 200 with the score and myVote`() {
        val id = publish()
        val me = bearer("STUDENT")
        voteOf(id, me, 1).isVote(score = 1, myVote = 1)
        unvote(id, me).isVote(score = 0, myVote = 0)
        voteOf(UUID.randomUUID(), me, 1).isProblem(404, "post_not_found")
    }

    @Test
    fun `a vote of -1 sent over HTTP counts as -1`() {
        voteOf(publish(), bearer("STUDENT"), -1).isVote(score = -1, myVote = -1)
    }
}
