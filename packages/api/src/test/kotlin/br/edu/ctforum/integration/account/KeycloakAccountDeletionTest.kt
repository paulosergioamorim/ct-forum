package br.edu.ctforum.integration.account

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.KeycloakServer
import br.edu.ctforum.support.TestClockConfig
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.JsonNode
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The identity of a deleted account against a real Keycloak with the dev realm file (plan lgpd door 5, criteria 29-32):
 * an administrator deletes the user there, by hand, and confirms it to the API.
 */
@IntegrationTest
@Import(TestClockConfig::class)
class KeycloakAccountDeletionTest : AccountErasureFixture() {
    @Autowired
    lateinit var mvc: MockMvc

    companion object {
        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri") { KeycloakServer.issuer }
        }
    }

    /** A person with an identity in Keycloak, able to log in. */
    private class Person(
        val username: String = "p${UUID.randomUUID().toString().replace("-", "").take(16)}",
        val email: String = "$username@uni.edu.br",
    ) {
        val sub: UUID = KeycloakServer.createUser(username, email, PASSWORD)

        fun token() = "Bearer ${KeycloakServer.accessToken(username, PASSWORD)}"

        fun login() = KeycloakServer.login(username, PASSWORD)

        private companion object {
            const val PASSWORD = "uma-senha-de-teste"
        }
    }

    private fun json(body: String): JsonNode = mapper.readTree(body)

    private fun me(token: String): JsonNode =
        json(
            mvc
                .get("/api/v1/me") { header("Authorization", token) }
                .andExpect { status { isOk() } }
                .andReturn()
                .response.contentAsString,
        )

    private fun refusedAsDeleted(token: String) =
        mvc.get("/api/v1/me") { header("Authorization", token) }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("account_deleted") }
        }

    @Test
    fun `door 5 - only forum-api-mailer has a service account, so the API holds no credential that deletes users (AD-107)`() {
        val clients = KeycloakServer.read("/clients").toList()
        assertTrue(clients.any { it["clientId"].asString() == "forum-api" && it["bearerOnly"].asBoolean() }, "$clients")
        assertEquals(
            listOf("forum-api-mailer"),
            clients.filter { it["serviceAccountsEnabled"].asBoolean() }.map { it["clientId"].asString() },
        )
    }

    @Test
    fun `Keycloak's own account deletion stays disabled`() {
        val actions = KeycloakServer.read("/authentication/required-actions").toList()
        assertTrue(actions.none { it["alias"].asString() == "delete_account" && it["enabled"].asBoolean() }, "$actions")
    }

    @Test
    fun `criteria 29 to 32 - an admin deletes the user in Keycloak and confirms, and the e-mail signs up as new, without the ban`() {
        val ana = Person()
        val token = ana.token()
        val nickname = me(token)["nickname"].asString()
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", ana.sub)
        mvc
            .post("/api/v1/me/deletion") {
                header("Authorization", token)
                contentType = MediaType.APPLICATION_JSON
                content = """{"nickname":"$nickname"}"""
            }.andExpect { status { isCreated() } }
        comeDue()
        job.run()
        // The API did not touch the identity: the person can still log in there, and is refused here.
        assertEquals(200, ana.login().statusCode())
        refusedAsDeleted(token)

        // The administrator of the dev realm, with a real token.
        val admin = "Bearer ${KeycloakServer.accessToken("admin", "admin")}"
        val list =
            mvc
                .get("/api/v1/admin/account-deletions") { header("Authorization", admin) }
                .andExpect { status { isOk() } }
                .andReturn()
                .response.contentAsString
        val item = json(list)["items"].toList().single { it["sub"].asString() == ana.sub.toString() }
        assertEquals("${KeycloakServer.baseUrl}/admin/master/console/#/forum/users/${ana.sub}/settings", item["consoleUrl"].asString())

        // What the "Delete" of the console does.
        assertEquals(204, KeycloakServer.admin("DELETE", "/users/${ana.sub}").statusCode())
        mvc
            .post("/api/v1/admin/account-deletions/${ana.sub}/confirmation") { header("Authorization", admin) }
            .andExpect { status { isNoContent() } }

        val login = ana.login()
        assertNotEquals(200, login.statusCode())
        assertEquals("invalid_grant", json(login.body())["error"].asString(), login.body())
        refusedAsDeleted(token)

        val again = Person(ana.username, ana.email)
        assertNotEquals(ana.sub, again.sub)
        val newToken = again.token()
        val profile = me(newToken)
        assertEquals(again.sub.toString(), profile["id"].asString())
        assertFalse(profile["banned"].asBoolean())
        // The old nickname is retired, so a new one was made; and a write is not refused by a ban.
        assertNotEquals(nickname, profile["nickname"].asString())
        mvc
            .patch("/api/v1/me") {
                header("Authorization", newToken)
                contentType = MediaType.APPLICATION_JSON
                content = """{"nickname":"v${again.username.take(16)}"}"""
            }.andExpect { status { isOk() } }
        refusedAsDeleted(token)
    }
}
