package br.edu.ctforum.integration.web

import br.edu.ctforum.support.IntegrationTest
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

    @Test
    fun `criterion 20 - the counted routes document 429 rate_limited with Retry-After and no other route does`() {
        val spec = mapper.readTree(generated())
        val counted =
            setOf(
                "post /api/v1/categories/{categoryId}/posts",
                "post /api/v1/posts/{postId}/comments",
                "put /api/v1/posts/{id}/vote",
                "put /api/v1/comments/{id}/vote",
                "post /api/v1/posts/{id}/reports",
                "post /api/v1/comments/{id}/reports",
                "post /api/v1/attachments",
                "get /api/v1/me/export",
            )
        val documented = mutableSetOf<String>()
        spec["paths"].properties().forEach { (path, item) ->
            item.properties().forEach { (method, op) ->
                if (op["responses"]?.has("429") == true) {
                    documented += "$method $path"
                    val response = op["responses"]["429"]
                    assertTrue(response["headers"].has("Retry-After"), "$method $path documents Retry-After")
                    assertEquals(
                        "#/components/schemas/ProblemDetail",
                        response["content"]["application/problem+json"]["schema"]["\$ref"].asString(),
                    )
                }
            }
        }
        assertEquals(counted, documented)
        val codes = spec["components"]["schemas"]["ProblemDetail"]["properties"]["code"]["enum"]
        assertTrue((0 until codes.size()).any { codes[it].asString() == "rate_limited" })
    }
}
