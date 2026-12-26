package br.edu.ctforum.integration.web

import br.edu.ctforum.support.ServerIntegrationTest
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.server.LocalServerPort
import org.testcontainers.Testcontainers
import org.testcontainers.containers.GenericContainer
import org.testcontainers.utility.MountableFile
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Writes `openapi.json` from the running API, then calls every route of it with input Schemathesis generates (AD-114).
 * The caller is an administrator, whom no rate limit reaches. What is checked is in `schemathesis.toml`.
 */
@ServerIntegrationTest
class ApiContractTest {
    @LocalServerPort
    var port: Int = 0

    @Autowired
    lateinit var mapper: JsonMapper

    private val http = HttpClient.newHttpClient()

    @Test
    fun `the API answers as openapi json says`() {
        val spec = File("openapi.json")
        val generated = generatedSpec()
        spec.writeText(mapper.writerWithDefaultPrettyPrinter().writeValueAsString(generated) + "\n")

        Testcontainers.exposeHostPorts(port)
        val token = TestTokens.token(username = "admin", roles = listOf("ADMIN"), expiresInSeconds = 3600)
        val container =
            GenericContainer("ghcr.io/schemathesis/schemathesis:4.36.5")
                // Stays up doing nothing, so that `execInContainer` returns the exit code and the output of the run.
                .withCreateContainerCmdModifier { it.withEntrypoint("sleep", "infinity") }
                .withCopyFileToContainer(MountableFile.forHostPath(spec.path), "/app/openapi.json")
                .withCopyFileToContainer(MountableFile.forClasspathResource("schemathesis.toml"), "/app/schemathesis.toml")
        container.use {
            it.start()
            val run =
                it.execInContainer(
                    "schemathesis",
                    "run",
                    "openapi.json",
                    "--url=http://host.testcontainers.internal:$port",
                    "--header=Authorization: Bearer $token",
                    "--no-color",
                    "--coverage-no-report",
                )
            assertEquals(0, run.exitCode, run.stdout + run.stderr)
        }
    }

    /** Schemathesis tries a route without the token only after a success, which many never have for want of data. */
    @Test
    fun `every route that asks for a token answers 401 without one`() {
        val protectedRoutes =
            generatedSpec()["paths"].properties().flatMap { (path, item) ->
                item.properties().filter { (_, operation) -> operation.has("security") }.map { (method, _) -> method.uppercase() to path }
            }
        assertTrue(protectedRoutes.isNotEmpty())

        val open = protectedRoutes.filter { (method, path) -> statusWithoutToken(method, path) != 401 }

        assertEquals(emptyList(), open)
    }

    private fun generatedSpec(): JsonNode = mapper.readTree(URI("http://localhost:$port/v3/api-docs").toURL().readText())

    private fun statusWithoutToken(
        method: String,
        path: String,
    ): Int {
        val url = "http://localhost:$port" + path.replace(Regex("\\{[^}]+}"), UUID.randomUUID().toString())
        val request = HttpRequest.newBuilder(URI(url)).method(method, HttpRequest.BodyPublishers.noBody()).build()
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()
    }
}
