package br.edu.ctforum.integration.account

import br.edu.ctforum.account.internal.AccountDeletionJob
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.request
import java.net.URI
import java.util.UUID
import kotlin.test.assertEquals

/** A token of an erased account (plan lgpd criterion 21). */
@IntegrationTest
@Import(TestJwtConfig::class)
class ErasedAccountControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var job: AccountDeletionJob

    private fun bearer(
        sub: UUID,
        nickname: String,
        vararg roles: String,
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = nickname, roles = roles.toList())}"

    private fun profiles(sub: UUID) = jdbc.queryForObject("SELECT count(*) FROM user_profile WHERE sub = ?", Int::class.java, sub)

    @Test
    fun `criterion 21 - every route answers 401 account_deleted to the token of an erased account, and nothing is created`() {
        val sub = UUID.randomUUID()
        val nickname = "bye_${sub.toString().take(8)}"
        val auth = bearer(sub, nickname, "STUDENT", "ADMIN")
        mvc.get("/api/v1/me") { header("Authorization", auth) }.andExpect { status { isOk() } }
        mvc
            .post("/api/v1/me/deletion") {
                header("Authorization", auth)
                contentType = MediaType.APPLICATION_JSON
                content = """{"nickname":"$nickname"}"""
            }.andExpect { status { isCreated() } }
        // Waiting for the date changes nothing.
        mvc.get("/api/v1/me") { header("Authorization", auth) }.andExpect { status { isOk() } }
        jdbc.update("UPDATE account_deletion SET effective_at = now() - interval '1 second' WHERE sub = ?", sub)
        job.run()

        val routes =
            listOf(
                HttpMethod.GET to "/api/v1/me",
                HttpMethod.GET to "/api/v1/me/export",
                HttpMethod.GET to "/api/v1/me/deletion",
                HttpMethod.DELETE to "/api/v1/me/deletion",
                HttpMethod.POST to "/api/v1/me/deletion",
                HttpMethod.PATCH to "/api/v1/me",
                HttpMethod.GET to "/api/v1/categories",
                HttpMethod.POST to "/api/v1/categories",
                HttpMethod.GET to "/api/v1/moderation/reports",
                HttpMethod.GET to "/api/v1/notifications",
                HttpMethod.PATCH to "/api/v%31/me",
            )
        routes.forEach { (method, path) ->
            mvc
                .request(method, URI.create(path)) {
                    header("Authorization", auth)
                    contentType = MediaType.APPLICATION_JSON
                    content = """{"nickname":"$nickname"}"""
                }.andExpect {
                    status { isUnauthorized() }
                    jsonPath("$.code") { value("account_deleted") }
                }
        }
        assertEquals(0, profiles(sub))
        val other = UUID.randomUUID()
        mvc.get("/api/v1/me") { header("Authorization", bearer(other, "ok_${other.toString().take(8)}", "STUDENT")) }.andExpect {
            status { isOk() }
        }
    }
}
