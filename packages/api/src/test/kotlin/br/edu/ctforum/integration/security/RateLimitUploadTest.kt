package br.edu.ctforum.integration.security

import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.RateLimitedIntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import java.time.Duration
import java.util.UUID

/** The upload limit with the production values (plan attachments criterion 17). Asking for a url needs no storage. */
@RateLimitedIntegrationTest
@Import(TestJwtConfig::class)
class RateLimitUploadTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var clock: MovableClock

    private fun bearer(role: String): String {
        val sub = UUID.randomUUID()
        return "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = listOf(role))}"
    }

    private fun ask(auth: String) =
        mvc.post("/api/v1/attachments") {
            header("Authorization", auth)
            contentType = MediaType.APPLICATION_JSON
            content = """{"fileName":"foto.png","contentType":"image/png","size":64}"""
        }

    @Test
    fun `criterion 17 - twenty uploads pass, the next is limited, and one token returns after 30 seconds`() {
        val auth = bearer("STUDENT")
        repeat(20) { ask(auth).andExpect { status { isCreated() } } }
        ask(auth).andExpect {
            status { isTooManyRequests() }
            header { string("Retry-After", "30") }
            jsonPath("$.code") { value("rate_limited") }
        }
        clock.advance(Duration.ofSeconds(29))
        ask(auth).andExpect { status { isTooManyRequests() } }
        clock.advance(Duration.ofSeconds(1))
        ask(auth).andExpect { status { isCreated() } }
        ask(auth).andExpect { status { isTooManyRequests() } }
    }

    @Test
    fun `criterion 17 - a moderator and an admin are not limited`() {
        listOf("MODERATOR", "ADMIN").forEach { role ->
            val auth = bearer(role)
            repeat(25) { ask(auth).andExpect { status { isCreated() } } }
        }
    }
}
