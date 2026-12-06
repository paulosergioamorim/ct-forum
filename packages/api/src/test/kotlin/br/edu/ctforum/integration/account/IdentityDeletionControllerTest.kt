package br.edu.ctforum.integration.account

import br.edu.ctforum.account.internal.AccountDeletionJob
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
import org.springframework.test.web.servlet.post
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals

/** `IdentityDeletionController`: `/api/v1/admin/account-deletions` over HTTP (plan lgpd S5, criteria 29 and 30). */
@IntegrationTest
@Import(TestJwtConfig::class)
class IdentityDeletionControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    @Autowired
    lateinit var job: AccountDeletionJob

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "adm_${sub.toString().take(8)}", roles = roles.toList())}"

    private val admin = bearer("ADMIN")

    private fun list(auth: String) = mvc.get("/api/v1/admin/account-deletions") { header("Authorization", auth) }

    private fun confirm(
        auth: String,
        sub: Any,
    ) = mvc.post("/api/v1/admin/account-deletions/$sub/confirmation") { header("Authorization", auth) }

    private fun items(): List<JsonNode> =
        mapper
            .readTree(
                list(admin)
                    .andExpect { status { isOk() } }
                    .andReturn()
                    .response.contentAsString,
            )["items"]
            .toList()

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.code") { value(code) }
    }

    /** An account that asked to leave, over HTTP; erased when [erased]. */
    private fun leaving(erased: Boolean = true): UUID {
        val sub = UUID.randomUUID()
        val auth = bearer("STUDENT", sub = sub)
        mvc
            .post("/api/v1/me/deletion") {
                header("Authorization", auth)
                contentType = MediaType.APPLICATION_JSON
                content = """{"nickname":"adm_${sub.toString().take(8)}"}"""
            }.andExpect { status { isCreated() } }
        if (erased) {
            jdbc.update("UPDATE account_deletion SET effective_at = now() - interval '1 second' WHERE sub = ?", sub)
            job.run()
        }
        return sub
    }

    @Test
    fun `criteria 29 and 30 - an admin lists an erased account, confirms it with 204, twice, and it leaves the list`() {
        val sub = leaving()
        val item = items().single { it["sub"].asString() == sub.toString() }
        assertEquals(setOf("sub", "erasedAt", "consoleUrl"), item.propertyNames().toSet())
        assertEquals("http://localhost:8180/admin/master/console/#/forum/users/$sub/settings", item["consoleUrl"].asString())

        repeat(2) {
            confirm(admin, sub).andExpect {
                status { isNoContent() }
                content { string("") }
            }
        }

        assertEquals(emptyList(), items().filter { it["sub"].asString() == sub.toString() })
    }

    @Test
    fun `criterion 30 - an unknown sub is 404, an account not erased 409 and a sub that is not an id 400`() {
        confirm(admin, UUID.randomUUID()).isProblem(404, "deletion_not_requested")
        confirm(admin, leaving(erased = false)).isProblem(409, "deletion_not_erased")
        confirm(admin, "not-an-id").isProblem(400, "validation_failed")
    }

    @Test
    fun `criterion 30 - moderators and students are 403 forbidden on both routes, and no token is 401`() {
        val sub = leaving()
        listOf("STUDENT", "MODERATOR").forEach { role ->
            list(bearer(role)).isProblem(403, "forbidden")
            confirm(bearer(role), sub).isProblem(403, "forbidden")
        }
        mvc.get("/api/v1/admin/account-deletions").isProblem(401, "unauthenticated")
        mvc.post("/api/v1/admin/account-deletions/$sub/confirmation").isProblem(401, "unauthenticated")
        assertEquals(1, items().count { it["sub"].asString() == sub.toString() })
    }

    @Test
    fun `a banned admin still reads the list and is refused the confirmation with user_banned`() {
        val sub = leaving()
        val bannedSub = UUID.randomUUID()
        val banned = bearer("ADMIN", sub = bannedSub)
        mvc.get("/api/v1/me") { header("Authorization", banned) }.andExpect { status { isOk() } }
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", bannedSub)

        list(banned).andExpect { status { isOk() } }
        confirm(banned, sub).isProblem(403, "user_banned")

        assertEquals(1, items().count { it["sub"].asString() == sub.toString() })
    }
}
