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
import org.springframework.test.web.servlet.put
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Plan phase-1, slice S7 (criteria 39-42 and 44). Criterion 43 is in [WriteGateCoverageTest]. */
@IntegrationTest
@Import(TestJwtConfig::class)
class BanTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private fun bearer(
        sub: UUID,
        vararg roles: String,
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun ban(
        actor: UUID,
        target: UUID,
        json: String = """{"reason":"spam in the forum"}""",
        vararg roles: String = arrayOf("MODERATOR"),
    ): ResultActionsDsl =
        mvc.put("/api/v1/moderation/users/$target/ban") {
            header("Authorization", bearer(actor, *roles))
            contentType = MediaType.APPLICATION_JSON
            content = json
        }

    private fun unban(
        actor: UUID,
        target: UUID,
        vararg roles: String = arrayOf("MODERATOR"),
    ): ResultActionsDsl =
        mvc.delete("/api/v1/moderation/users/$target/ban") {
            header("Authorization", bearer(actor, *roles))
        }

    /** A user who exists (the first `/me` creates the profile). */
    private fun student(): UUID =
        UUID.randomUUID().also { sub ->
            mvc.get("/api/v1/me") { header("Authorization", bearer(sub, "STUDENT")) }.andExpect { status { isOk() } }
        }

    private fun isBanned(sub: UUID) =
        mvc
            .get("/api/v1/me") { header("Authorization", bearer(sub, "STUDENT")) }
            .andReturn()
            .response.contentAsString
            .contains("\"banned\":true")

    private fun actions(
        target: UUID,
        action: String,
    ) = jdbc.queryForList("SELECT * FROM moderation_action WHERE target_id = ? AND action = ?", target, action)

    @Test
    fun `criterion 39 - a moderator bans a student, me shows banned and the action records who, whom and why`() {
        val moderator = UUID.randomUUID()
        val target = student()
        ban(moderator, target, """{"reason":"  spam in the forum  "}""").andExpect { status { isNoContent() } }

        assertEquals(true, isBanned(target))
        val rows = actions(target, "BAN")
        assertEquals(1, rows.size)
        assertEquals(moderator, rows[0]["actor_sub"])
        assertEquals("USER", rows[0]["target_type"])
        assertEquals("spam in the forum", rows[0]["reason"])
        assertEquals(7, (rows[0]["id"] as UUID).version(), "ids are UUID v7")
    }

    @Test
    fun `criterion 39 - an admin can ban too`() {
        val target = student()
        ban(UUID.randomUUID(), target, roles = arrayOf("ADMIN")).andExpect { status { isNoContent() } }
        assertEquals(true, isBanned(target))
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
        }
        unban(UUID.randomUUID(), target, "STUDENT").andExpect { status { isForbidden() } }
        assertEquals(false, isBanned(target))
    }

    @Test
    fun `criterion 40 - banning yourself is 422 cannot_ban_self`() {
        val moderator = UUID.randomUUID()
        ban(moderator, moderator).andExpect {
            status { isUnprocessableContent() }
            jsonPath("$.code") { value("cannot_ban_self") }
        }
        assertEquals(0, actions(moderator, "BAN").size)
    }

    @Test
    fun `criterion 40 - a sub without a profile is 404 user_not_found`() {
        val ghost = UUID.randomUUID()
        ban(UUID.randomUUID(), ghost).andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("user_not_found") }
        }
        unban(UUID.randomUUID(), ghost).andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("user_not_found") }
        }
        assertEquals(0, actions(ghost, "BAN").size)
    }

    @Test
    fun `criterion 41 - banning an already banned user is 204 with no second action`() {
        val moderator = UUID.randomUUID()
        val target = student()
        ban(moderator, target).andExpect { status { isNoContent() } }
        ban(moderator, target, """{"reason":"another reason"}""").andExpect { status { isNoContent() } }
        assertEquals(1, actions(target, "BAN").size)
        assertEquals("spam in the forum", actions(target, "BAN")[0]["reason"])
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
        assertEquals(1, actions(target, "UNBAN").size)
        assertEquals(moderator, actions(target, "UNBAN")[0]["actor_sub"])
        assertNull(actions(target, "UNBAN")[0]["reason"])
        patchNickname(target).andExpect { status { isOk() } }
    }

    @Test
    fun `criterion 42 - unbanning someone who is not banned is 204 with no action`() {
        val target = student()
        unban(UUID.randomUUID(), target).andExpect { status { isNoContent() } }
        assertEquals(0, actions(target, "UNBAN").size)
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

    private fun patchNickname(sub: UUID) =
        mvc.patch("/api/v1/me") {
            header("Authorization", bearer(sub, "STUDENT"))
            contentType = MediaType.APPLICATION_JSON
            content = """{"nickname":"n_${UUID.randomUUID().toString().replace("-", "").take(12)}"}"""
        }
}
