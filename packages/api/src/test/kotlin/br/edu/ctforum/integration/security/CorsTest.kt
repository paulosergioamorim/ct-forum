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
import org.springframework.test.web.servlet.options

/** Which browsers may call the API from another origin (criteria 1-6 of backend-url-cors, AD-075). */
@IntegrationTest
@TestPropertySource(properties = ["forum.cors.allowed-origins=https://forum.uni.edu.br,http://localhost:5173"])
@Import(TestJwtConfig::class)
class CorsTest {
    @Autowired
    lateinit var mvc: MockMvc

    private fun preflight(
        origin: String,
        method: String = "GET",
        headers: String = "authorization",
    ) = mvc.options("/api/v1/me") {
        header("Origin", origin)
        header("Access-Control-Request-Method", method)
        header("Access-Control-Request-Headers", headers)
    }

    @Test
    fun `criterion 1 - a preflight from a configured origin is answered without a token`() {
        preflight("http://localhost:5173").andExpect {
            status { isOk() }
            header { string("Access-Control-Allow-Origin", "http://localhost:5173") }
            header { string("Access-Control-Max-Age", "3600") }
            header { exists("Access-Control-Allow-Methods") }
            header { string("Access-Control-Allow-Headers", "authorization") }
            header { doesNotExist("Access-Control-Allow-Credentials") }
        }
    }

    @Test
    fun `criterion 2 - a call from a configured origin gets the allow origin header`() {
        mvc
            .get("/api/v1/me") {
                header("Origin", "https://forum.uni.edu.br")
                header("Authorization", "Bearer ${TestTokens.token()}")
            }.andExpect {
                status { isOk() }
                header { string("Access-Control-Allow-Origin", "https://forum.uni.edu.br") }
                header { doesNotExist("Access-Control-Allow-Credentials") }
            }
    }

    @Test
    fun `web-moderation criteria 15, 25 and 32 - a call from a configured origin may read Retry-After`() {
        mvc
            .get("/api/v1/me") {
                header("Origin", "http://localhost:5173")
                header("Authorization", "Bearer ${TestTokens.token()}")
            }.andExpect {
                header { string("Access-Control-Expose-Headers", "Retry-After") }
            }
    }

    @Test
    fun `criterion 3 - an origin that is not configured is refused, near misses included`() {
        listOf(
            "http://forum.uni.edu.br",
            "https://forum.uni.edu.br.evil.example",
            "https://forum.uni.edu.br:8443",
            "https://evil.example",
        ).forEach { origin ->
            preflight(origin).andExpect {
                status { isForbidden() }
                header { doesNotExist("Access-Control-Allow-Origin") }
            }
            mvc
                .get("/api/v1/me") {
                    header("Origin", origin)
                    header("Authorization", "Bearer ${TestTokens.token()}")
                }.andExpect {
                    status { isForbidden() }
                    header { doesNotExist("Access-Control-Allow-Origin") }
                }
        }
    }

    @Test
    fun `criterion 5 - both configured origins are accepted`() {
        listOf("https://forum.uni.edu.br", "http://localhost:5173").forEach { origin ->
            preflight(origin).andExpect {
                status { isOk() }
                header { string("Access-Control-Allow-Origin", origin) }
            }
        }
    }

    @Test
    fun `criterion 6 - PUT PATCH and DELETE are allowed, TRACE and other headers are not`() {
        listOf("PUT", "PATCH", "DELETE").forEach { method ->
            preflight("http://localhost:5173", method = method).andExpect { status { isOk() } }
        }
        preflight("http://localhost:5173", method = "TRACE").andExpect { status { isForbidden() } }
        preflight("http://localhost:5173", headers = "x-forwarded-for").andExpect { status { isForbidden() } }
        preflight("http://localhost:5173", headers = "authorization, content-type").andExpect { status { isOk() } }
    }
}

/** With nothing configured no origin is allowed and a call without `Origin` is untouched (criterion 4). */
@IntegrationTest
@Import(TestJwtConfig::class)
class CorsDefaultTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Test
    fun `criterion 4 - by default no origin gets a CORS header`() {
        mvc
            .options("/api/v1/me") {
                header("Origin", "http://localhost:5173")
                header("Access-Control-Request-Method", "GET")
            }.andExpect {
                status { isForbidden() }
                header { doesNotExist("Access-Control-Allow-Origin") }
            }
    }

    @Test
    fun `criterion 4 - a call without an Origin header behaves as before`() {
        mvc
            .get("/api/v1/me") { header("Authorization", "Bearer ${TestTokens.token()}") }
            .andExpect {
                status { isOk() }
                header { doesNotExist("Access-Control-Allow-Origin") }
            }
    }
}
