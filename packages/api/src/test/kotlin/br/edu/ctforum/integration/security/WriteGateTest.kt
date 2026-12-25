package br.edu.ctforum.integration.security

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import gateprobe.GateProbeController
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.util.UUID
import kotlin.test.assertEquals

@IntegrationTest
@Import(TestJwtConfig::class, GateProbeController::class)
class WriteGateTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private fun bearer(sub: UUID) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "gate_${sub.toString().take(8)}")}"

    private fun write(sub: UUID) = mvc.post("/api/v1/_gate/write") { header("Authorization", bearer(sub)) }

    @Test
    fun `a write by someone who never called me creates the profile and goes through`() {
        val sub = UUID.randomUUID()
        write(sub).andExpect { status { isOk() } }
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM user_profile WHERE sub = ?", Int::class.java, sub))
    }

    @Test
    fun `a banned user gets 403 user_banned on a write but can still read`() {
        val sub = UUID.randomUUID()
        write(sub).andExpect { status { isOk() } }
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", sub)

        write(sub).andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("user_banned") }
        }
        mvc.get("/api/v1/_gate/read") { header("Authorization", bearer(sub)) }.andExpect { status { isOk() } }
    }

    @Test
    fun `writes work again right after the ban is lifted`() {
        val sub = UUID.randomUUID()
        write(sub).andExpect { status { isOk() } }
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", sub)
        write(sub).andExpect { status { isForbidden() } }
        jdbc.update("UPDATE user_profile SET banned_at = NULL WHERE sub = ?", sub)
        write(sub).andExpect { status { isOk() } }
    }

    @Test
    fun `a write without a token is still 401, not user_banned`() {
        mvc.post("/api/v1/_gate/write").andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("unauthenticated") }
        }
    }
}
