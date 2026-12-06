package br.edu.ctforum.account

import br.edu.ctforum.account.internal.IdentityProperties
import br.edu.ctforum.account.internal.KeycloakUsers
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse

/**
 * Which answers count as "the user is gone" (plan lgpd criteria 29 and 30), against a server that answers what a real
 * Keycloak cannot be made to: redirects, the pages of a proxy, errors. The real one is in `KeycloakAccountDeletionTest`.
 */
class KeycloakUsersTest {
    private val calls = mutableListOf<String>()
    private var tokenAnswer = 200 to """{"access_token":"o-token"}"""
    private var deleteAnswer = 204 to ""

    private val server =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange -> answer(exchange) }
            start()
        }

    private val sub = UUID.randomUUID()

    private fun users(issuer: String = "http://127.0.0.1:${server.address.port}/auth/realms/forum") =
        KeycloakUsers(IdentityProperties(issuer, "forum-account", "um-segredo"))

    private fun answer(exchange: HttpExchange) {
        val body = exchange.requestBody.readBytes().decodeToString()
        val token = exchange.requestURI.path.endsWith("/token")
        calls +=
            "${exchange.requestMethod} ${exchange.requestURI.path} " +
            if (token) body else exchange.requestHeaders.getFirst("Authorization")
        val (status, text) = if (token) tokenAnswer else deleteAnswer
        exchange.responseHeaders.add("Content-Type", if (text.startsWith("{")) "application/json" else "text/html")
        if (status == 302) exchange.responseHeaders.add("Location", "/elsewhere")
        exchange.sendResponseHeaders(status, if (text.isEmpty()) -1 else text.toByteArray().size.toLong())
        if (text.isNotEmpty()) exchange.responseBody.write(text.toByteArray())
        exchange.close()
    }

    @AfterEach
    fun stop() = server.stop(0)

    @Test
    fun `criterion 29 - the user is deleted through the admin address of the realm, with a token of the service account`() {
        users().delete(sub)
        assertEquals(
            listOf(
                "POST /auth/realms/forum/protocol/openid-connect/token " +
                    "grant_type=client_credentials&client_id=forum-account&client_secret=um-segredo",
                "DELETE /auth/admin/realms/forum/users/$sub Bearer o-token",
            ),
            calls,
        )
    }

    @Test
    fun `criterion 29 - a user Keycloak does not find counts as deleted`() {
        deleteAnswer = 404 to """{"error":"User not found"}"""
        users().delete(sub)
    }

    @Test
    fun `criterion 30 - any other answer to the deletion is a failure, also a 404 that is not about the user`() {
        listOf(
            404 to "<html>Not Found</html>",
            404 to "",
            404 to """{"error":"Realm not found."}""",
            200 to "<html>welcome</html>",
            302 to "",
            401 to "",
            403 to """{"error":"HTTP 403 Forbidden"}""",
            500 to "",
        ).forEach {
            deleteAnswer = it
            assertFails("answer $it") { users().delete(sub) }
        }
    }

    @Test
    fun `criterion 30 - a refused or empty token is a failure, and nothing is deleted`() {
        listOf(401 to """{"error":"unauthorized_client"}""", 200 to "{}", 302 to "").forEach {
            tokenAnswer = it
            assertFails("answer $it") { users().delete(sub) }
        }
        assertFalse(calls.any { it.startsWith("DELETE") }, "$calls")
    }

    @Test
    fun `criterion 30 - a Keycloak that cannot be reached is a failure`() {
        assertFails { users("http://localhost:1/realms/forum").delete(sub) }
    }

    @Test
    fun `the configuration does not print the secret`() {
        assertFalse("um-segredo" in IdentityProperties("http://x/realms/forum", "forum-account", "um-segredo").toString())
    }
}
