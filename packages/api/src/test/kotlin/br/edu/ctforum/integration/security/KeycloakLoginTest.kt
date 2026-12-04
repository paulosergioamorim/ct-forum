package br.edu.ctforum.integration.security

import br.edu.ctforum.support.IntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.utility.MountableFile
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Path
import java.time.Duration
import kotlin.test.assertEquals

/**
 * End-to-end login against a real Keycloak (the dev realm file imported into a container):
 * real token, real decoder, real roles, and the realm's email-domain rule.
 */
@IntegrationTest
class KeycloakLoginTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var mapper: JsonMapper

    private val http = HttpClient.newHttpClient()

    companion object {
        private val keycloak: GenericContainer<*> =
            GenericContainer("quay.io/keycloak/keycloak:26.8")
                .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "admin")
                .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", "admin")
                .withCopyFileToContainer(
                    MountableFile.forHostPath(Path.of("../infra/keycloak/forum-realm.json")),
                    "/opt/keycloak/data/import/forum-realm.json",
                ).withCommand("start-dev", "--import-realm")
                .withExposedPorts(8080)
                .waitingFor(Wait.forHttp("/realms/forum").forPort(8080).withStartupTimeout(Duration.ofMinutes(3)))

        private fun baseUrl() = "http://${keycloak.host}:${keycloak.getMappedPort(8080)}"

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            keycloak.start()
            registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri") { "${baseUrl()}/realms/forum" }
        }
    }

    private fun form(vararg pairs: Pair<String, String>) =
        pairs.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, Charsets.UTF_8)}" }

    private fun accessToken(
        realm: String,
        client: String,
        user: String,
        password: String,
    ): String {
        val request =
            HttpRequest
                .newBuilder(URI("${baseUrl()}/realms/$realm/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(
                    HttpRequest.BodyPublishers.ofString(
                        form("grant_type" to "password", "client_id" to client, "username" to user, "password" to password),
                    ),
                ).build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        assertEquals(200, response.statusCode(), response.body())
        return mapper.readTree(response.body())["access_token"].asString()
    }

    @Test
    fun `student logs in at keycloak and the api accepts the token`() {
        val token = accessToken("forum", "forum-e2e", "student", "student")
        mvc
            .get("/api/v1/me") { header("Authorization", "Bearer $token") }
            .andExpect {
                status { isOk() }
                jsonPath("$.roles") { value(org.hamcrest.Matchers.hasItem("STUDENT")) }
                jsonPath("$.nickname") { value("student") }
            }
    }

    @Test
    fun `realm rejects a user whose email is outside the institutional domain`() {
        val admin = accessToken("master", "admin-cli", "admin", "admin")

        fun createUser(email: String): Int {
            val name = email.substringBefore("@").replace(".", "")
            val body = """{"username":"$name","email":"$email","firstName":"A","lastName":"B","enabled":true}"""
            val request =
                HttpRequest
                    .newBuilder(URI("${baseUrl()}/admin/realms/forum/users"))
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
