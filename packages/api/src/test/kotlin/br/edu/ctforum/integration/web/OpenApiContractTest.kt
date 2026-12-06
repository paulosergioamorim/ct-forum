package br.edu.ctforum.integration.web

import br.edu.ctforum.support.IntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import tools.jackson.databind.JsonNode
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

    private data class Operation(
        val name: String,
        val node: JsonNode,
    )

    private fun spec(): JsonNode = mapper.readTree(generated())

    private fun operations(spec: JsonNode): List<Operation> =
        spec["paths"].properties().flatMap { (path, item) ->
            item.properties().map { (method, op) -> Operation("$method $path", op) }
        }

    private fun JsonNode.schemaRef(mediaType: String): String? =
        this["content"]
            ?.get(mediaType)
            ?.get("schema")
            ?.get("\$ref")
            ?.asString()

    @Test
    fun `openapi-codegen criterion 1 - every operation declares its success status and the body it sends`() {
        val spec = spec()
        val operations = operations(spec)
        assertEquals(44, operations.size)
        operations.forEach { (name, op) ->
            val success = op["responses"].properties().filter { it.key.startsWith("2") }
            assertEquals(1, success.size, "$name declares one success status")
            val (status, response) = success.single()
            if (status == "204") {
                assertTrue(!response.has("content"), "$name sends no body")
            } else {
                assertTrue(response["content"]["application/json"].has("schema"), "$name describes its body")
            }
        }
        val paths = spec["paths"]

        fun ok(
            path: String,
            method: String,
        ) = paths[path][method]["responses"]["200"].schemaRef("application/json")
        assertEquals("#/components/schemas/PostResponse", ok("/api/v1/posts/{id}", "get"))
        assertEquals("#/components/schemas/VoteResponse", ok("/api/v1/posts/{id}/vote", "delete"))
        assertTrue(paths["/api/v1/categories"]["post"]["responses"].has("201"))
        assertTrue(paths["/api/v1/posts/{id}"]["delete"]["responses"].has("204"))
    }

    @Test
    fun `openapi-codegen criteria 2 and 6 - every 4xx is a ProblemDetail`() {
        val spec = spec()
        operations(spec).forEach { (name, op) ->
            op["responses"].properties().filter { it.key.startsWith("4") }.forEach { (status, response) ->
                assertEquals(listOf("application/problem+json"), response["content"].propertyNames().toList(), "$name $status")
                assertEquals("#/components/schemas/ProblemDetail", response.schemaRef("application/problem+json"), "$name $status")
            }
        }
        val unknown = spec["paths"]["/api/v1/posts/{id}"]["get"]["responses"]["404"]
        assertTrue("post_not_found" in unknown["description"].asString())
    }

    @Test
    fun `openapi-codegen criteria 3 and 6 - every property of every schema is typed`() {
        val schemas = spec()["components"]["schemas"]
        assertEquals("integer", schemas["ProblemDetail"]["properties"]["status"]["type"].asString())
        val typing = listOf("type", "\$ref", "oneOf", "anyOf", "allOf")
        schemas.properties().forEach { (schema, node) ->
            node["properties"]?.properties()?.forEach { (property, value) ->
                assertTrue(typing.any { value.has(it) }, "$schema.$property has no type")
            }
        }
    }

    @Test
    fun `openapi-codegen criteria 4 and 5 - the 403 of the controller is shown and reads under a role declare one`() {
        val paths = spec()["paths"]

        fun forbidden(
            path: String,
            method: String,
        ) = paths[path][method]["responses"]["403"]?.get("description")?.asString()
        val vote = forbidden("/api/v1/posts/{id}/vote", "put").orEmpty()
        assertTrue("user_banned" in vote && "course_not_allowed" in vote, vote)
        assertEquals("Not an admin (`forbidden`) or banned (`user_banned`)", forbidden("/api/v1/courses", "post"))
        paths.properties().forEach { (path, item) ->
            if (path.startsWith("/api/v1/moderation") || path.startsWith("/api/v1/admin")) {
                item.properties().forEach { (method, op) -> assertTrue(op["responses"].has("403"), "$method $path") }
            }
        }
        assertEquals(null, forbidden("/api/v1/posts/{id}", "get"))
        assertEquals(null, forbidden("/api/v1/me/deletion", "post"))
        assertEquals(null, forbidden("/api/v1/me/deletion", "delete"))
    }
}
