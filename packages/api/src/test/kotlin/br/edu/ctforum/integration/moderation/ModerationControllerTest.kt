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
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `ModerationController`: HTTP contract of bans and removals. */
@IntegrationTest
@Import(TestJwtConfig::class)
class ModerationControllerTest {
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
                    content = json("name" to "rem$name", "slug" to "rem${name.take(20)}")
                }.andExpect { status { isCreated() } },
        )
    }

    private fun publish(auth: String = bearer("STUDENT")) =
        idOf(
            mvc
                .post("/api/v1/categories/$categoryId/posts") {
                    header("Authorization", auth)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("title" to "Post a moderar", "body" to "texto do post")
                }.andExpect { status { isCreated() } },
        )

    private fun comment(
        postId: String,
        auth: String = bearer("STUDENT"),
        parent: String? = null,
    ) = idOf(
        mvc
            .post("/api/v1/posts/$postId/comments") {
                header("Authorization", auth)
                contentType = MediaType.APPLICATION_JSON
                content = json("body" to "texto do comentário", "parentId" to parent)
            }.andExpect { status { isCreated() } },
    )

    private fun remove(
        kind: String,
        id: Any,
        auth: String = moderator,
        reason: String? = "conteúdo ofensivo",
    ) = mvc.post("/api/v1/moderation/$kind/$id/removal") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("reason" to reason)
    }

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.code") { value(code) }
    }

    private fun actions(targetId: String) =
        jdbc.queryForList("SELECT action, target_type, reason FROM moderation_action WHERE target_id = ?", UUID.fromString(targetId))

    private fun token(
        sub: UUID,
        vararg roles: String,
    ) = bearer(roles = roles, sub = sub)

    private fun ban(
        actor: UUID,
        target: UUID,
        json: String = """{"reason":"spam in the forum"}""",
        vararg roles: String = arrayOf("MODERATOR"),
    ): ResultActionsDsl =
        mvc.put("/api/v1/moderation/users/$target/ban") {
            header("Authorization", token(actor, *roles))
            contentType = MediaType.APPLICATION_JSON
            content = json
        }

    private fun unban(
        actor: UUID,
        target: UUID,
        vararg roles: String = arrayOf("MODERATOR"),
    ): ResultActionsDsl =
        mvc.delete("/api/v1/moderation/users/$target/ban") {
            header("Authorization", token(actor, *roles))
        }

    /** A user who exists (the first `/me` creates the profile). */
    private fun student(): UUID =
        UUID.randomUUID().also { sub ->
            mvc.get("/api/v1/me") { header("Authorization", token(sub, "STUDENT")) }.andExpect { status { isOk() } }
        }

    private fun isBanned(sub: UUID) =
        mvc
            .get("/api/v1/me") { header("Authorization", token(sub, "STUDENT")) }
            .andReturn()
            .response.contentAsString
            .contains("\"banned\":true")

    private fun actionsOf(
        target: UUID,
        action: String,
    ) = jdbc.queryForList("SELECT * FROM moderation_action WHERE target_id = ? AND action = ?", target, action)

    @Test
    fun `criterion 39 - a moderator bans a student, me shows banned and the action records who, whom and why`() {
        val moderator = UUID.randomUUID()
        val target = student()
        ban(moderator, target, """{"reason":"  spam in the forum  "}""").andExpect { status { isNoContent() } }

        assertEquals(true, isBanned(target))
        val rows = actionsOf(target, "BAN")
        assertEquals(1, rows.size)
        assertEquals(moderator, rows[0]["actor_sub"])
        assertEquals("USER", rows[0]["target_type"])
        assertEquals("spam in the forum", rows[0]["reason"])
        assertEquals(7, (rows[0]["id"] as UUID).version(), "ids are UUID v7")
    }

    @Test
    fun `criterion 39 - reason lengths count after trim, 2 and 301 fail, 3 and 300 pass`() {
        val actor = UUID.randomUUID()
        val target = student()
        for (bad in listOf("ab", "  ab  ", "a".repeat(301), "   ", "")) {
            ban(actor, target, """{"reason":"$bad"}""").andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value("validation_failed") }
            }
        }
        ban(actor, target, "{}").andExpect { status { isBadRequest() } }
        assertEquals(false, isBanned(target))
        ban(actor, target, """{"reason":"abc"}""").andExpect { status { isNoContent() } }
        unban(actor, target).andExpect { status { isNoContent() } }
        ban(actor, target, """{"reason":"${"a".repeat(300)}"}""").andExpect { status { isNoContent() } }
    }

    @Test
    fun `criterion 40 - a student cannot ban and nothing changes`() {
        val target = student()
        ban(UUID.randomUUID(), target, roles = arrayOf("STUDENT")).andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("forbidden") }
            jsonPath("$.title") { value("Access denied") }
        }
        unban(UUID.randomUUID(), target, "STUDENT").andExpect { status { isForbidden() } }
        assertEquals(false, isBanned(target))
    }

    @Test
    fun `criterion 42 and 44 - unban is 204, banned false, one UNBAN action, and writes work again`() {
        val moderator = UUID.randomUUID()
        val target = student()
        ban(moderator, target).andExpect { status { isNoContent() } }
        patchNickname(target).andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("user_banned") }
        }

        unban(moderator, target).andExpect { status { isNoContent() } }

        assertEquals(false, isBanned(target))
        assertEquals(1, actionsOf(target, "UNBAN").size)
        assertEquals(moderator, actionsOf(target, "UNBAN")[0]["actor_sub"])
        assertNull(actionsOf(target, "UNBAN")[0]["reason"])
        patchNickname(target).andExpect { status { isOk() } }
    }

    @Test
    fun `criterion 43 - a banned moderator cannot ban or unban`() {
        val moderator = student()
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", moderator)
        val target = student()
        ban(moderator, target).andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("user_banned") }
        }
        unban(moderator, target).andExpect { jsonPath("$.code") { value("user_banned") } }
    }

    @Test
    fun `a ban route without a token is 401`() {
        mvc
            .put("/api/v1/moderation/users/${UUID.randomUUID()}/ban") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"reason":"spam"}"""
            }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 45 - the reason is 3 to 300 characters after trim, and a bad one removes nothing`() {
        val id = publish()
        for (bad in listOf(null, "", "  ab  ", "x".repeat(301))) remove("posts", id, reason = bad).isProblem(400, "validation_failed")
        mvc.get("/api/v1/posts/$id") { header("Authorization", moderator) }.andExpect { jsonPath("$.status") { value("ACTIVE") } }
        assertEquals(0, actions(id).size)

        remove("posts", id, reason = "  abc  ").andExpect { status { isNoContent() } }
        assertEquals("abc", actions(id).single()["reason"])
        val other = publish()
        remove("posts", other, reason = "x".repeat(300)).andExpect { status { isNoContent() } }
    }

    @Test
    fun `criterion 47 - a student gets 403 forbidden, no token 401, and nothing is removed`() {
        val postId = publish()
        val commentId = comment(postId)
        remove("posts", postId, bearer("STUDENT")).isProblem(403, "forbidden")
        remove("comments", commentId, bearer("STUDENT")).isProblem(403, "forbidden")
        mvc
            .post("/api/v1/moderation/posts/$postId/removal") {
                contentType = MediaType.APPLICATION_JSON
                content = json("reason" to "sem token")
            }.andExpect { status { isUnauthorized() } }
        assertEquals(0, actions(postId).size + actions(commentId).size)
    }

    @Test
    fun `criterion 48 - no response of the API carries the reason of a removal or of a ban`() {
        val author = UUID.randomUUID()
        val authorToken = bearer("STUDENT", sub = author)
        val postId = publish(authorToken)
        val commentId = comment(postId, authorToken)
        val secret = "motivo-secreto-${UUID.randomUUID()}"
        remove("posts", postId, reason = secret).andExpect { status { isNoContent() } }
        remove("comments", commentId, reason = secret).andExpect { status { isNoContent() } }
        mvc
            .put("/api/v1/moderation/users/$author/ban") {
                header("Authorization", moderator)
                contentType = MediaType.APPLICATION_JSON
                content = json("reason" to secret)
            }.andExpect { status { isNoContent() } }

        val paths =
            listOf(
                "/api/v1/posts/$postId",
                "/api/v1/posts?categoryId=$categoryId&limit=50",
                "/api/v1/posts/$postId/comments",
                "/api/v1/me",
            )
        for (reader in listOf(authorToken, bearer("STUDENT"), moderator, admin)) {
            for (path in paths) {
                val body =
                    mvc
                        .get(path) { header("Authorization", reader) }
                        .andReturn()
                        .response.contentAsString
                assertFalse(secret in body, "$path leaked the reason: $body")
            }
        }
        assertTrue(actions(postId).single()["reason"].toString().contains(secret))
    }

    @Test
    fun `a moderator and an admin may each ban, remove a post and remove a comment`() {
        for ((role, who) in listOf("MODERATOR" to moderator, "ADMIN" to admin)) {
            val postId = publish()
            remove("comments", comment(postId), who).andExpect { status { isNoContent() } }
            remove("posts", postId, who).andExpect { status { isNoContent() } }
            ban(UUID.randomUUID(), student(), roles = arrayOf(role)).andExpect { status { isNoContent() } }
        }
    }

    @Test
    fun `removing a comment and unbanning answer 204`() {
        remove("comments", comment(publish())).andExpect { status { isNoContent() } }
        val target = student()
        ban(UUID.randomUUID(), target).andExpect { status { isNoContent() } }
        unban(UUID.randomUUID(), target).andExpect { status { isNoContent() } }
    }

    private fun patchNickname(sub: UUID) =
        mvc.patch("/api/v1/me") {
            header("Authorization", token(sub, "STUDENT"))
            contentType = MediaType.APPLICATION_JSON
            content = """{"nickname":"n_${UUID.randomUUID().toString().replace("-", "").take(12)}"}"""
        }
}
