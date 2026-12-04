package br.edu.ctforum.integration.notification

import br.edu.ctforum.support.RateLimitedIntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import java.util.UUID

/** Plan notificacao-mencao criterion 33, with the production limits: marking as read is never limited. */
@RateLimitedIntegrationTest
@Import(TestJwtConfig::class)
class NotificationReadRateLimitTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Test
    fun `criterion 33 - a STUDENT who repeats the marking routes beyond any limit is never answered 429`() {
        val auth = "Bearer ${TestTokens.token(sub = UUID.randomUUID().toString(), username = "marcador", roles = listOf("STUDENT"))}"
        // The largest configured burst is 60 (votes).
        repeat(200) {
            mvc.post("/api/v1/notifications/read-all") { header("Authorization", auth) }.andExpect { status { isNoContent() } }
            mvc
                .post("/api/v1/notifications/${UUID.randomUUID()}/read") { header("Authorization", auth) }
                .andExpect { status { isNotFound() } }
        }
    }
}
