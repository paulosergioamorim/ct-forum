package br.edu.ctforum.integration.security

import br.edu.ctforum.security.internal.RateLimiter
import br.edu.ctforum.support.RateLimitedIntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import java.util.UUID
import kotlin.test.assertEquals

/** Plan phase-3 criteria 14-17 with the production limits: who is exempt and what is answered before the limit. */
@RateLimitedIntegrationTest
@Import(TestJwtConfig::class)
class RateLimitPrecedenceTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var limiter: RateLimiter

    private fun bearer(
        sub: UUID,
        vararg roles: String,
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun comment(
        auth: String?,
        body: String = """{"body":"texto"}""",
    ) = mvc.post("/api/v1/posts/${UUID.randomUUID()}/comments") {
        auth?.let { header("Authorization", it) }
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    @Test
    fun `criterion 14 - a moderator and an admin are never limited and get no bucket`() {
        val before = limiter.activeBuckets()
        listOf("MODERATOR", "ADMIN").forEach { role ->
            val auth = bearer(UUID.randomUUID(), role)
            repeat(20) { comment(auth).andExpect { status { isNotFound() } } }
        }
        assertEquals(before, limiter.activeBuckets())
    }

    @Test
    fun `criterion 15 - no token is 401 and spends nothing`() {
        val before = limiter.activeBuckets()
        repeat(20) { comment(null).andExpect { status { isUnauthorized() } } }
        assertEquals(before, limiter.activeBuckets())
    }

    @Test
    fun `criterion 16 - a banned user gets user_banned even with an empty bucket, and a ban attempt spends nothing`() {
        val sub = UUID.randomUUID()
        val auth = bearer(sub, "STUDENT")
        repeat(10) { comment(auth).andExpect { status { isNotFound() } } }
        comment(auth).andExpect { status { isTooManyRequests() } }
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", sub)
        comment(auth).andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("user_banned") }
        }

        val other = UUID.randomUUID()
        val otherAuth = bearer(other, "STUDENT")
        comment(otherAuth).andExpect { status { isNotFound() } }
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", other)
        repeat(20) { comment(otherAuth).andExpect { status { isForbidden() } } }
        jdbc.update("UPDATE user_profile SET banned_at = NULL WHERE sub = ?", other)
        repeat(9) { comment(otherAuth).andExpect { status { isNotFound() } } }
    }

    @Test
    fun `criterion 17 - an empty bucket answers 429 before the body is validated`() {
        val auth = bearer(UUID.randomUUID(), "STUDENT")
        repeat(10) { comment(auth).andExpect { status { isNotFound() } } }
        comment(auth, body = "not json").andExpect {
            status { isTooManyRequests() }
            jsonPath("$.code") { value("rate_limited") }
        }
    }
}
