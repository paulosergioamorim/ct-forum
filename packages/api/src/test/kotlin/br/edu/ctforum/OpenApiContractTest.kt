package br.edu.ctforum

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import tools.jackson.databind.json.JsonMapper
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@IntegrationTest
class OpenApiContractTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var mapper: JsonMapper

    private fun generated(): String =
        mvc
            .get("/v3/api-docs")
            .andExpect { status { isOk() } }
            .andReturn()
            .response.contentAsString

    @Test
    fun `docs describe the routes, the keycloak PKCE scheme and the shared error schema`() {
        val spec = mapper.readTree(generated())
        val paths = spec["paths"]
        assertTrue(paths.has("/health") && paths.has("/api/v1/me") && paths.has("/api/v1/categories"))
        assertTrue(!paths.has("/api/v1/admin/ping"))
        val flow = spec["components"]["securitySchemes"]["keycloak"]["flows"]["authorizationCode"]
        assertEquals("SHA-256", flow["x-usePkce"].asString())
        assertEquals("forum-web", flow["x-scalar-client-id"].asString())
        assertTrue(flow["authorizationUrl"].asString().endsWith("/protocol/openid-connect/auth"))
        assertTrue(spec["components"]["schemas"]["ProblemDetail"]["properties"].has("code"))
        val create = paths["/api/v1/categories"]["post"]["responses"]
        listOf("201", "400", "401", "403", "409", "500").forEach { assertTrue(create.has(it), "POST /categories documents $it") }
        assertTrue(!paths["/health"]["get"]["responses"].has("401"))
    }

    @Test
    fun `committed openapi json matches the generated spec`() {
        val file = File(System.getProperty("openapi.file"))
        val pretty = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(mapper.readTree(generated())) + "\n"
        if (System.getProperty("openapi.update") == "true") {
            file.writeText(pretty)
            return
        }
        assertTrue(file.exists(), "openapi.json is missing - run ./gradlew updateOpenApi")
        assertEquals(
            mapper.readTree(file.readText()),
            mapper.readTree(pretty),
            "openapi.json is out of date - run ./gradlew updateOpenApi and commit the result",
        )
    }
}
