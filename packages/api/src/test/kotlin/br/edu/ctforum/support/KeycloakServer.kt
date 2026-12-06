package br.edu.ctforum.support

import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.utility.MountableFile
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Path
import java.time.Duration
import java.util.UUID
import kotlin.test.assertEquals

/** A real Keycloak with the dev realm file imported, one container for every suite that asks for it. */
object KeycloakServer {
    private val container: GenericContainer<*> by lazy {
        GenericContainer("quay.io/keycloak/keycloak:26.8")
            .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "admin")
            .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", "admin")
            .withCopyFileToContainer(
                MountableFile.forHostPath(Path.of("../infra/keycloak/forum-realm.json")),
                "/opt/keycloak/data/import/forum-realm.json",
            ).withCommand("start-dev", "--import-realm")
            .withExposedPorts(8080)
            .waitingFor(Wait.forHttp("/realms/forum").forPort(8080).withStartupTimeout(Duration.ofMinutes(3)))
            .also { it.start() }
    }

    private val http = HttpClient.newHttpClient()
    private val mapper = JsonMapper.builder().build()

    val baseUrl: String get() = "http://${container.host}:${container.getMappedPort(8080)}"

    val issuer: String get() = "$baseUrl/realms/forum"

    /** The answer of the token endpoint to a password login. */
    fun login(
        user: String,
        password: String,
        realm: String = "forum",
        client: String = "forum-e2e",
    ): HttpResponse<String> {
        val form =
            listOf("grant_type" to "password", "client_id" to client, "username" to user, "password" to password)
                .joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, Charsets.UTF_8)}" }
        val request =
            HttpRequest
                .newBuilder(URI("$baseUrl/realms/$realm/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build()
        return http.send(request, HttpResponse.BodyHandlers.ofString())
    }

    fun accessToken(
        user: String,
        password: String,
        realm: String = "forum",
        client: String = "forum-e2e",
    ): String {
        val response = login(user, password, realm, client)
        assertEquals(200, response.statusCode(), response.body())
        return mapper.readTree(response.body())["access_token"].asString()
    }

    /** A call to the admin API of the `forum` realm, as the administrator of Keycloak. */
    fun admin(
        method: String,
        path: String,
        body: String? = null,
    ): HttpResponse<String> {
        val request =
            HttpRequest
                .newBuilder(URI("$baseUrl/admin/realms/forum$path"))
                .header("Authorization", "Bearer ${accessToken("admin", "admin", "master", "admin-cli")}")
                .header("Content-Type", "application/json")
                .method(method, body?.let { HttpRequest.BodyPublishers.ofString(it) } ?: HttpRequest.BodyPublishers.noBody())
                .build()
        return http.send(request, HttpResponse.BodyHandlers.ofString())
    }

    fun read(path: String): JsonNode {
        val response = admin("GET", path)
        assertEquals(200, response.statusCode(), response.body())
        return mapper.readTree(response.body())
    }

    /** Creates a user who can log in with [password] at once, and answers its id, the `sub` of its tokens. */
    fun createUser(
        username: String,
        email: String,
        password: String,
    ): UUID {
        val body =
            """
            {"username":"$username","email":"$email","emailVerified":true,"enabled":true,"firstName":"A","lastName":"B",
             "credentials":[{"type":"password","value":"$password","temporary":false}]}
            """
        val response = admin("POST", "/users", body)
        assertEquals(201, response.statusCode(), response.body())
        return UUID.fromString(
            response
                .headers()
                .firstValue("Location")
                .get()
                .substringAfterLast('/'),
        )
    }
}
