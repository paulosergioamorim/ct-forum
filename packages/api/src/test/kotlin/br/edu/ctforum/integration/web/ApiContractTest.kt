package br.edu.ctforum.integration.web

import br.edu.ctforum.support.ServerIntegrationTest
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.server.LocalServerPort
import org.testcontainers.Testcontainers
import org.testcontainers.containers.GenericContainer
import org.testcontainers.utility.MountableFile
import tools.jackson.databind.json.JsonMapper
import java.io.File
import java.net.URI
import kotlin.test.assertEquals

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

    @Test
    fun `the API answers as openapi json says`() {
        val spec = File("openapi.json")
        val generated = mapper.readTree(URI("http://localhost:$port/v3/api-docs").toURL().readText())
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
}
