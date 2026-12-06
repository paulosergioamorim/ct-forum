package br.edu.ctforum.integration.security

import br.edu.ctforum.support.RateLimitedIntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import java.net.URI
import java.util.UUID

/** The filters read the path the way the routes are matched, so writing a letter as `%xx` escapes neither. */
@RateLimitedIntegrationTest
@Import(TestJwtConfig::class)
class EncodedPathTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private fun bearer(sub: UUID) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}")}"

    @Test
    fun `a banned user is refused on a write route with an encoded letter`() {
        val sub = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO user_profile (sub, nickname, created_at, banned_at) VALUES (?, ?, now(), now())",
            sub,
            "enc_${sub.toString().take(8)}",
        )
        for (path in listOf("/api/v%31/me", "/%61pi/v1/me", "/api/v1/m%65")) {
            mvc
                .patch(URI.create(path)) {
                    header("Authorization", bearer(sub))
                    contentType = MediaType.APPLICATION_JSON
                    content = """{"nickname":"outro_nome"}"""
                }.andExpect {
                    status { isForbidden() }
                    jsonPath("$.code") { value("user_banned") }
                }
        }
    }

    @Test
    fun `an encoded letter spends the same tokens as the plain route`() {
        val auth = bearer(UUID.randomUUID())
        repeat(3) { mvc.get(URI.create("/api/v1/me/%65xport")) { header("Authorization", auth) }.andExpect { status { isOk() } } }
        mvc.get("/api/v1/me/export") { header("Authorization", auth) }.andExpect { status { isTooManyRequests() } }
        mvc.get(URI.create("/api/v%31/me/export")) { header("Authorization", auth) }.andExpect { status { isTooManyRequests() } }
    }
}
