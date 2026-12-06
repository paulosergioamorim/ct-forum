package br.edu.ctforum.integration.account

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestClockConfig
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The job with no Keycloak to reach, as in every suite that does not start one (plan lgpd criterion 30). Deleting the
 * identity for real is in `KeycloakAccountDeletionTest`.
 */
@IntegrationTest
@Import(TestJwtConfig::class, TestClockConfig::class)
class AccountDeletionJobTest : AccountErasureFixture() {
    @Autowired
    lateinit var mvc: MockMvc

    @Test
    fun `criterion 30 - while Keycloak cannot be reached the account is erased, the request stays and the token is refused`() {
        val ana = user()
        val token = "Bearer ${TestTokens.token(sub = ana.sub.toString(), username = ana.nickname)}"

        erase(ana)
        clock.advance(Duration.ofDays(30))
        job.run()

        assertTrue(isErased(ana))
        assertEquals(1, count("SELECT count(*) FROM account_deletion WHERE sub = ? AND identity_deleted_at IS NULL", ana.sub))
        assertEquals(setOf("account_deletion.sub"), placesNaming(ana.sub))
        mvc.get("/api/v1/me") { header("Authorization", token) }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("account_deleted") }
        }
    }
}
