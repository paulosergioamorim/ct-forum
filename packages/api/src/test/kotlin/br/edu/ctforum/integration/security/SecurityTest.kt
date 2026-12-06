package br.edu.ctforum.integration.security

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import java.util.UUID

@IntegrationTest
@Import(TestJwtConfig::class)
class SecurityTest {
    @Autowired
    lateinit var mvc: MockMvc

    // RBAC proof (moved from the Phase 0 /admin/ping): POST /categories is ADMIN-only. The body is valid, so a 2xx
    // answer means the role chain let the caller through, and 403 means it stopped before the controller.
    private fun ping(token: String? = null) =
        mvc.post("/api/v1/categories") {
            token?.let { header("Authorization", "Bearer $it") }
            contentType = MediaType.APPLICATION_JSON
            content = """{"name":"Security ${UUID.randomUUID()}","slug":"sec-${UUID.randomUUID().toString().take(8)}"}"""
        }

    @Test
    fun `no token returns 401 unauthenticated with Bearer challenge`() {
        ping().andExpect {
            status { isUnauthorized() }
            header { string("WWW-Authenticate", "Bearer") }
            jsonPath("$.code") { value("unauthenticated") }
        }
    }

    @Test
    fun `expired token returns 401`() {
        ping(TestTokens.token(roles = listOf("ADMIN"), expiresInSeconds = -1)).andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("unauthenticated") }
        }
    }

    @Test
    fun `criterion 2 - a token for another audience or none returns 401 unauthenticated with Bearer challenge`() {
        listOf(listOf("account"), emptyList(), null).forEach { audience ->
            ping(TestTokens.token(roles = listOf("ADMIN"), audience = audience)).andExpect {
                status { isUnauthorized() }
                header { string("WWW-Authenticate", "Bearer") }
                jsonPath("$.code") { value("unauthenticated") }
            }
        }
    }

    @Test
    fun `criterion 1 - a token whose audience also lists other clients is served`() {
        ping(TestTokens.token(roles = listOf("ADMIN"), audience = listOf("account", "forum-api"))).andExpect {
            status { isCreated() }
        }
    }

    @Test
    fun `token from another issuer returns 401`() {
        ping(TestTokens.token(roles = listOf("ADMIN"), issuer = "http://other/realms/x")).andExpect {
            status { isUnauthorized() }
        }
    }

    @Test
    fun `token signed with another key returns 401`() {
        ping(TestTokens.token(roles = listOf("ADMIN"), signingKey = TestTokens.foreignKey())).andExpect {
            status { isUnauthorized() }
        }
    }

    @Test
    fun `admin role is granted and the category is created`() {
        ping(TestTokens.token(roles = listOf("STUDENT", "ADMIN"))).andExpect {
            status { isCreated() }
        }
    }

    @Test
    fun `student and moderator get 403 forbidden`() {
        for (roles in listOf(listOf("STUDENT"), listOf("STUDENT", "MODERATOR"))) {
            ping(TestTokens.token(roles = roles)).andExpect {
                status { isForbidden() }
                jsonPath("$.code") { value("forbidden") }
            }
        }
    }

    @Test
    fun `token without realm_access claim gets 403, not 500`() {
        ping(TestTokens.token(roles = null)).andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("forbidden") }
        }
    }
}
