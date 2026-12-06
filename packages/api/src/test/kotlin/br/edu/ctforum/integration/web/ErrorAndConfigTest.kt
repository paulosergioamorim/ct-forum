package br.edu.ctforum.integration.web

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.web.servlet.function.RouterFunction
import org.springframework.web.servlet.function.RouterFunctions
import org.springframework.web.servlet.function.ServerResponse
import kotlin.test.assertEquals

/** Functional route: not picked up by component scan, so it never leaks into the OpenAPI spec. */
@TestConfiguration
class BoomConfig {
    @Bean
    fun boomRoute(): RouterFunction<ServerResponse> = RouterFunctions.route().GET("/test-boom") { error("secret internal detail") }.build()
}

@IntegrationTest
@Import(BoomConfig::class, TestJwtConfig::class)
class ErrorAndConfigTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Value($$"${spring.security.oauth2.resourceserver.jwt.issuer-uri}")
    lateinit var issuer: String

    @Test
    fun `unhandled exception returns 500 internal_error without leaking details`() {
        // The probe is not under /api/v1 and not public: a signed in caller reaches the handler that fails.
        mvc.get("/test-boom") { header("Authorization", "Bearer ${TestTokens.token()}") }.andExpect {
            status { isInternalServerError() }
            jsonPath("$.code") { value("internal_error") }
            content { string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret"))) }
            content { string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("at br.edu"))) }
        }
    }

    @Test
    fun `issuer defaults to the local Keycloak realm`() {
        assertEquals("http://localhost:8180/realms/forum", issuer)
    }
}
