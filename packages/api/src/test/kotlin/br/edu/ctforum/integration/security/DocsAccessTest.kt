package br.edu.ctforum.integration.security

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get

/** Who answers without a token, with the docs off (criteria 5, 7 and 8 of security-hardening, AD-066). */
@IntegrationTest
@TestPropertySource(properties = ["forum.docs.enabled=false"])
@Import(TestJwtConfig::class)
class DocsAccessTest {
    @Autowired
    lateinit var mvc: MockMvc

    private fun bearer() = "Bearer ${TestTokens.token()}"

    @Test
    fun `criterion 5 - with the docs off a stranger gets 401 and a signed in user gets 404`() {
        listOf("/docs", "/v3/api-docs").forEach { path ->
            mvc.get(path).andExpect {
                status { isUnauthorized() }
                jsonPath("$.code") { value("unauthenticated") }
            }
            mvc.get(path) { header("Authorization", bearer()) }.andExpect {
                status { isNotFound() }
                jsonPath("$.code") { value("not_found") }
            }
        }
    }

    @Test
    fun `criterion 7 - only health answers without a token`() {
        mvc.get("/health").andExpect { status { isOk() } }
        listOf("/", "/actuator/health", "/foo", "/api/v1/foo").forEach { path ->
            mvc.get(path).andExpect {
                status { isUnauthorized() }
                jsonPath("$.code") { value("unauthenticated") }
            }
        }
    }

    @Test
    fun `criterion 8 - a signed in user asking for a route that does not exist gets 404 not_found`() {
        listOf("/foo", "/api/v1/foo").forEach { path ->
            mvc.get(path) { header("Authorization", bearer()) }.andExpect {
                status { isNotFound() }
                jsonPath("$.code") { value("not_found") }
            }
        }
    }
}
