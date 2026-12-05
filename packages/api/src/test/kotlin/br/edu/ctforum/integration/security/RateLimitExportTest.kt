package br.edu.ctforum.integration.security

import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.RateLimitedIntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.head
import java.time.Duration
import java.util.UUID

/** The export limit with the production values (plan lgpd criterion 6). */
@RateLimitedIntegrationTest
@Import(TestJwtConfig::class)
class RateLimitExportTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var clock: MovableClock

    private fun bearer(role: String): String {
        val sub = UUID.randomUUID()
        return "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = listOf(role))}"
    }

    private fun export(auth: String) = mvc.get("/api/v1/me/export") { header("Authorization", auth) }

    @Test
    fun `criterion 6 - a STUDENT gets three exports, then 429 with Retry-After, and one more every 20 minutes`() {
        val auth = bearer("STUDENT")
        repeat(3) { export(auth).andExpect { status { isOk() } } }
        export(auth).andExpect {
            status { isTooManyRequests() }
            header { string("Retry-After", "1200") }
            jsonPath("$.code") { value("rate_limited") }
        }
        clock.advance(Duration.ofMinutes(20).minusSeconds(1))
        export(auth).andExpect {
            status { isTooManyRequests() }
            header { string("Retry-After", "1") }
        }
        clock.advance(Duration.ofSeconds(1))
        export(auth).andExpect { status { isOk() } }
        export(auth).andExpect { status { isTooManyRequests() } }
        export(bearer("STUDENT")).andExpect { status { isOk() } }
    }

    @Test
    fun `criterion 6 - HEAD runs the export too, so it spends the same tokens`() {
        val auth = bearer("STUDENT")
        repeat(3) { mvc.head("/api/v1/me/export") { header("Authorization", auth) }.andExpect { status { isOk() } } }
        export(auth).andExpect { status { isTooManyRequests() } }
    }

    @Test
    fun `criterion 6 - a moderator and an admin are not limited`() {
        listOf("MODERATOR", "ADMIN").forEach { role ->
            val auth = bearer(role)
            repeat(6) { export(auth).andExpect { status { isOk() } } }
        }
    }
}
