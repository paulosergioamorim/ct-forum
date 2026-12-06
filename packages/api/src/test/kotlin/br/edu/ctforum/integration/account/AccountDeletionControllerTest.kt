package br.edu.ctforum.integration.account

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
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals

/** `AccountDeletionController`: `/api/v1/me/deletion` over HTTP (plan lgpd S2, criteria 7-11). */
@IntegrationTest
@Import(TestJwtConfig::class)
class AccountDeletionControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    /** A user who already called the API, so it has a profile and knows its nickname. */
    private inner class Caller(
        vararg roles: String = arrayOf("STUDENT"),
    ) {
        val sub: UUID = UUID.randomUUID()
        val auth = "Bearer ${TestTokens.token(sub = sub.toString(), username = "del_${sub.toString().take(8)}", roles = roles.toList())}"
        val nickname: String = body(mvc.get("/api/v1/me") { header("Authorization", auth) })["nickname"].asString()
    }

    private fun body(response: ResultActionsDsl): JsonNode = mapper.readTree(response.andReturn().response.contentAsString)

    private fun ask(
        auth: String,
        json: String,
    ) = mvc.post("/api/v1/me/deletion") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json
    }

    private fun ask(caller: Caller) = ask(caller.auth, """{"nickname":"${caller.nickname}"}""")

    private fun read(auth: String) = mvc.get("/api/v1/me/deletion") { header("Authorization", auth) }

    private fun cancel(auth: String) = mvc.delete("/api/v1/me/deletion") { header("Authorization", auth) }

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.code") { value(code) }
    }

    private fun createPost(
        auth: String,
        category: String,
    ) = mvc.post("/api/v1/categories/$category/posts") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = """{"title":"Um título","body":"corpo"}"""
    }

    private fun category(): String {
        val slug =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(20)
        val admin = Caller("ADMIN")
        return body(
            mvc.post("/api/v1/categories") {
                header("Authorization", admin.auth)
                contentType = MediaType.APPLICATION_JSON
                content = """{"name":"del$slug","slug":"del$slug"}"""
            },
        )["id"].asString()
    }

    @Test
    fun `criterion 7 - asking with the nickname, eraseContent omitted, answers 201 with effectiveAt 7 days later`() {
        val caller = Caller()
        val response =
            ask(caller).andExpect {
                status { isCreated() }
                jsonPath("$.eraseContent") { value(false) }
            }
        val asked = body(response)
        assertEquals(
            Instant.parse(asked["requestedAt"].asString()).plus(Duration.ofDays(7)),
            Instant.parse(asked["effectiveAt"].asString()),
        )
    }

    @Test
    fun `criterion 7 - the nickname in other letter case and eraseContent true answer 201`() {
        val caller = Caller()
        ask(caller.auth, """{"nickname":"${caller.nickname.uppercase()}","eraseContent":true}""").andExpect {
            status { isCreated() }
            jsonPath("$.eraseContent") { value(true) }
        }
    }

    @Test
    fun `criterion 7 - a moderator and an admin may ask too`() {
        listOf("MODERATOR", "ADMIN").forEach { role -> ask(Caller(role)).andExpect { status { isCreated() } } }
    }

    @Test
    fun `criterion 7 - a body without a nickname is 400 validation_failed`() {
        val caller = Caller()
        ask(caller.auth, """{"eraseContent":true}""").isProblem(400, "validation_failed")
        ask(caller.auth, """{"nickname":null}""").isProblem(400, "validation_failed")
        read(caller.auth).isProblem(404, "deletion_not_requested")
    }

    @Test
    fun `criterion 8 - a wrong nickname is 422 and a second request 409`() {
        val caller = Caller()
        ask(caller.auth, """{"nickname":"not_${caller.nickname.take(10)}"}""").isProblem(422, "nickname_mismatch")
        ask(caller).andExpect { status { isCreated() } }
        ask(caller).isProblem(409, "deletion_already_requested")
    }

    @Test
    fun `criterion 9 - reading answers 200 with the request, cancelling 204, and then both are 404`() {
        val caller = Caller()
        val asked = body(ask(caller))
        assertEquals(asked, body(read(caller.auth).andExpect { status { isOk() } }))

        cancel(caller.auth).andExpect {
            status { isNoContent() }
            content { string("") }
        }

        read(caller.auth).isProblem(404, "deletion_not_requested")
        cancel(caller.auth).isProblem(404, "deletion_not_requested")
    }

    @Test
    fun `criterion 21 - once erased, the cancellation does not reach the route and is 401 account_deleted`() {
        val caller = Caller()
        ask(caller).andExpect { status { isCreated() } }
        jdbc.update("UPDATE account_deletion SET erased_at = now() WHERE sub = ?", caller.sub)
        cancel(caller.auth).isProblem(401, "account_deleted")
    }

    @Test
    fun `criterion 10 - while it waits the account reads and writes as before, and signing in again does not cancel`() {
        val category = category()
        val caller = Caller()
        val before = body(createPost(caller.auth, category).andExpect { status { isCreated() } })["id"].asString()
        val asked = body(ask(caller))

        // A new token of the same account, as after signing in again.
        val again =
            "Bearer ${TestTokens.token(sub = caller.sub.toString(), username = "del_again", expiresInSeconds = 600)}"
        mvc.get("/api/v1/me") { header("Authorization", again) }.andExpect {
            status { isOk() }
            jsonPath("$.nickname") { value(caller.nickname) }
        }
        createPost(again, category).andExpect { status { isCreated() } }
        mvc.get("/api/v1/posts/$before") { header("Authorization", Caller().auth) }.andExpect {
            status { isOk() }
            jsonPath("$.title") { value("Um título") }
            jsonPath("$.author.nickname") { value(caller.nickname) }
        }
        assertEquals(asked, body(read(again).andExpect { status { isOk() } }))
    }

    @Test
    fun `criterion 11 - a banned user asks, reads and cancels the deletion, and every other write stays refused`() {
        val category = category()
        val caller = Caller()
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", caller.sub)

        ask(caller).andExpect { status { isCreated() } }
        read(caller.auth).andExpect { status { isOk() } }
        createPost(caller.auth, category).isProblem(403, "user_banned")
        mvc
            .patch("/api/v1/me") {
                header("Authorization", caller.auth)
                contentType = MediaType.APPLICATION_JSON
                content = """{"nickname":"outro_apelido"}"""
            }.isProblem(403, "user_banned")
        cancel(caller.auth).andExpect { status { isNoContent() } }
        createPost(caller.auth, category).isProblem(403, "user_banned")
    }

    @Test
    fun `the deletion routes without a token are 401 unauthenticated`() {
        mvc
            .post("/api/v1/me/deletion") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"nickname":"alguem"}"""
            }.isProblem(401, "unauthenticated")
        mvc.get("/api/v1/me/deletion").isProblem(401, "unauthenticated")
        mvc.delete("/api/v1/me/deletion").isProblem(401, "unauthenticated")
    }
}
