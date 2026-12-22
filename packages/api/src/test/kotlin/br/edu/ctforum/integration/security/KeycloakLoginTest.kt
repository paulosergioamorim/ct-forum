package br.edu.ctforum.integration.security

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.KeycloakServer
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertEquals

/**
 * End-to-end login against a real Keycloak (the dev realm file imported into a container):
 * real token, real decoder, real roles, and the realm's email-domain rule.
 */
@IntegrationTest
class KeycloakLoginTest {
    @Autowired
    lateinit var mvc: MockMvc

    private val http = HttpClient.newHttpClient()

    companion object {
        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri") { KeycloakServer.issuer }
        }
    }

    @Test
    fun `student logs in at keycloak and the api accepts the token`() {
        val token = KeycloakServer.accessToken("student", "student")
        mvc
            .get("/api/v1/me") { header("Authorization", "Bearer $token") }
            .andExpect {
                status { isOk() }
                jsonPath("$.roles") { value(org.hamcrest.Matchers.hasItem("STUDENT")) }
                jsonPath("$.nickname") { value("student") }
            }
    }

    @Test
    fun `deletion-email criterion 12 - the dev admin has the role through the group`() {
        val token = KeycloakServer.accessToken("admin", "admin")
        mvc
            .get("/api/v1/me") { header("Authorization", "Bearer $token") }
            .andExpect {
                status { isOk() }
                jsonPath("$.roles") { value(org.hamcrest.Matchers.hasItem("ADMIN")) }
            }

        val admin =
            KeycloakServer
                .read("/users?username=admin&exact=true")
                .toList()
                .single()["id"]
                .asString()
        val directRoles = KeycloakServer.read("/users/$admin/role-mappings/realm").toList().map { it["name"].asString() }
        org.junit.jupiter.api.Assertions
            .assertFalse("ADMIN" in directRoles, directRoles.toString())
    }

    @Test
    fun `criterion 4 - the tokens of forum-web and forum-e2e carry the audience of the api`() {
        val token = KeycloakServer.accessToken("student", "student")
        val payload =
            String(
                java.util.Base64
                    .getUrlDecoder()
                    .decode(token.split(".")[1]),
            )
        org.junit.jupiter.api.Assertions.assertTrue(
            Regex(""""aud":\s*(\[[^\]]*"forum-api"[^\]]*]|"forum-api")""").containsMatchIn(payload),
            payload,
        )
    }

    @Test
    fun `realm rejects a user whose email is outside the institutional domain`() {
        val admin = KeycloakServer.accessToken("admin", "admin", "master", "admin-cli")

        fun createUser(email: String): Int {
            val name = email.substringBefore("@").replace(".", "")
            val body = """{"username":"$name","email":"$email","firstName":"A","lastName":"B","enabled":true}"""
            val request =
                HttpRequest
                    .newBuilder(URI("${KeycloakServer.baseUrl}/admin/realms/forum/users"))
                    .header("Authorization", "Bearer $admin")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build()
            return http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode()
        }

        assertEquals(201, createUser("ana@uni.edu.br"))
        assertEquals(400, createUser("bob@gmail.com"))
        assertEquals(400, createUser("eve@uni.edu.br.evil.com"))
    }
}
